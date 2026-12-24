package dev.akshobhya.screenlog.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

/** Statuses, places in films, collections and plans. */
class Extras(val tracks: List<Track> = emptyList(), val sittings: List<Sitting> = emptyList(), val shelves: List<Shelf> = emptyList(), val items: List<ShelfItem> = emptyList(), val plans: List<Plan> = emptyList(), val planned: List<PlanItem> = emptyList(), val follows: List<Follow> = emptyList())

/** Everything saved, in memory. shortcut: rebuilt on every change, fine for thousands of viewings; page it past ~50,000. */
@Immutable
class Lib(titles: List<Title>, episodes: List<Episode>, val viewings: List<Viewing>, kept: List<Rating>, recents: List<Recent>, extras: Extras = Extras(), today: LocalDate = LocalDate.now()) {
    val titles = titles.associateBy { it.key }
    val episodes = episodes.groupBy { it.show }
    val seen = viewings.groupBy { it.title }
    val ratings = opinions(viewings, kept)
    val rated = ratings.groupBy { it.title }
    val recents = recents.mapNotNull { this.titles[it.title] }
    val listed = titles.filter { it.listedAt != null }.sortedByDescending { it.listedAt }
    val taste = Taste(titles.mapNotNull { t -> rated[t.key]?.let(::scoreOf)?.let { t to it } })
    fun score(key: String) = rated[key]?.let(::scoreOf)
    /** Worked out once, when a screen first asks. */
    val map by lazy { TasteMap(this) }
    val plans = extras.plans
    val planned = extras.planned.groupBy { it.plan }
    val follows = extras.follows.associateBy { it.title }

    val tracks = extras.tracks.associateBy { it.title }
    val sittings = extras.sittings.groupBy { it.title }
    val shelves = extras.shelves
    val onShelf = extras.items.groupBy({ it.shelf }, { it.title })
    /** The minute you stopped a film at, while it's unfinished. */
    fun place(key: String): Int? = sittings[key]?.firstOrNull { it.viewing == null }?.minute

    /** Yours: listed, watched, scored, started or collected. A title you only looked at doesn't count. */
    val library = (rated.keys + seen.keys + tracks.keys + sittings.keys + extras.items.map { it.title }).let { mine -> titles.filter { it.listedAt != null || it.key in mine } }
    private val statuses = library.associate { t -> t.key to statusOf(t, tracks[t.key], place(t.key) != null, seen[t.key].orEmpty(), this.episodes[t.key].orEmpty(), today) }
    fun status(key: String): Status? = statuses[key]
    fun added(t: Title): Long = listOfNotNull(t.listedAt, seen[t.key]?.minOf { it.at }, tracks[t.key]?.at, sittings[t.key]?.minOf { it.at }).maxOrNull() ?: 0
    /** The last time you did anything with it. */
    fun touched(key: String): Long = listOfNotNull(seen[key]?.maxOf { it.at }, tracks[key]?.at, sittings[key]?.maxOf { it.at }).maxOrNull() ?: 0
}

/** Home's ideas of what to watch. [because] is the title the [similar] ones resemble. */
data class Ideas(val because: Title?, val similar: List<Title>, val films: List<Title>, val series: List<Title>) {
    /** Without anything you've seen or saved, and with no title in two rows. */
    fun newTo(l: Lib): Ideas {
        val used = HashSet<String>()
        fun List<Title>.fresh() = filter { l.seen[it.key] == null && l.titles[it.key]?.listedAt == null && used.add(it.key) }
        return Ideas(because, similar.fresh(), films.fresh(), series.fresh())
    }
}

/** The latest thing you watched and scored 7 or more, or else the latest you didn't score. */
fun likedLately(l: Lib): Title? {
    val latest = l.viewings.map { it.title }.distinct().mapNotNull(l.titles::get)
    return latest.firstOrNull { (l.score(it.key) ?: 0.0) >= 7 } ?: latest.firstOrNull { l.score(it.key) == null }
}

data class SearchAnswer(val found: Found, val correctedTo: String?)

class Repo(private val dao: LibraryDao, private val tmdb: Tmdb, private val builtIn: () -> List<String>, scope: CoroutineScope, private val radarFile: File) {
    val lib: StateFlow<Lib?> = combine(
        dao.titles(), dao.episodes(), dao.viewings(), combine(dao.ratings(), dao.recents(), ::Pair), combine(dao.tracks(), dao.sittings(), dao.shelves(), dao.shelfItems(), combine(dao.plans(), dao.planItems(), dao.follows(), ::Triple)) { a, b, c, d, (p, i, f) -> Extras(a, b, c, d, p, i, f) },
    ) { t, e, v, (r, last), x -> Lib(t, e, v, r, last, x) }
        .flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    @Volatile private var popular: List<String>? = null

    suspend fun search(text: String): SearchAnswer {
        val first = tmdb.search(text)
        if (first.titles.isNotEmpty() || first.people.isNotEmpty()) return SearchAnswer(first, null)
        val known = popular ?: runCatching { tmdb.popular() }.getOrDefault(emptyList()).also { popular = it }
        val better = withContext(Dispatchers.Default) {
            closestTitle(text, (lib.value?.titles?.values?.map { it.name }.orEmpty() + known + builtIn()).distinct())
        } ?: return SearchAnswer(first, null)
        return SearchAnswer(tmdb.search(better), better)
    }

    /** The last ideas loaded, so Home shows them at once when you come back to it. */
    @Volatile var ideas: Ideas? = null; private set
    private var ideasAt = 0L

    /** Asks TMDB again after three hours, or when you've watched something new you liked. */
    suspend fun loadIdeas(like: Title?): Ideas {
        ideas?.let { if (it.because?.key == like?.key && System.currentTimeMillis() - ideasAt < 3 * 3_600_000L) return it }
        return coroutineScope {
            val films = async { tmdb.row("trending/movie/week") }
            val series = async { tmdb.row("trending/tv/week") }
            val similar = like?.let { async { tmdb.row((if (it.isFilm) "movie/" else "tv/") + it.key.drop(1) + "/recommendations") } }
            Ideas(like, similar?.await().orEmpty(), films.await(), series.await())
        }.also { ideas = it; ideasAt = System.currentTimeMillis() }
    }

    suspend fun creditsOf(person: Int) = tmdb.creditsOf(person)

    /** Saves a search result so its page can open at once, without losing what is already known. */
    suspend fun remember(t: Title) { if (dao.title(t.key) == null) dao.save(t) }

    /** Loads the full page, unless it was loaded in the last three days. */
    suspend fun refresh(key: String) {
        val old = dao.title(key)
        if (old != null && System.currentTimeMillis() - old.fetchedAt < 3 * 86_400_000L) return
        val page = tmdb.open(key)
        if (page.episodes.isNotEmpty()) dao.saveEpisodes(key, page.episodes)
        dao.save(page.title.copy(listedAt = dao.title(key)?.listedAt))
        // Films marked before their length was known.
        if (page.title.isFilm && page.title.minutes != null) dao.fillMinutes(key, page.title.minutes)
    }

    suspend fun opened(key: String) = dao.saveRecent(Recent(key, System.currentTimeMillis()))
    suspend fun clearRecents() = dao.clearRecents()
    suspend fun list(key: String, on: Boolean) = dao.list(key, if (on) System.currentTimeMillis() else null)
    suspend fun relist(key: String, at: Long?) = dao.list(key, at)

    /** TMDB's terms allow keeping details for six months: renews yours a few at a time, and fills in titles saved without their full details. */
    suspend fun freshen(l: Lib) {
        val old = System.currentTimeMillis() - 150 * 86_400_000L
        dao.forget(old)
        l.follows.values.filter { System.currentTimeMillis() - it.checked > 86_400_000L }.sortedBy { it.checked }.take(10).forEach { try { check(it) } catch (_: TmdbProblem) { return } }
        l.library.filter { it.fetchedAt < old }.sortedByDescending { it.listedAt }.take(10).forEach { try { refresh(it.key) } catch (_: TmdbProblem) { return } }
    }

    /** Watching a film takes it off To watch. Null if it was already marked. */
    suspend fun watchFilm(t: Title, rewatch: Boolean) = dao.watch(listOf(Viewing(title = t.key, at = System.currentTimeMillis(), minutes = t.minutes ?: 0)), rewatch)

    suspend fun watchEpisodes(list: List<Episode>, rewatch: Boolean = false): Watched? {
        val now = System.currentTimeMillis()
        return dao.watch(list.map { Viewing(title = it.show, season = it.season, episode = it.number, at = now, minutes = it.minutes ?: 0) }, rewatch)
    }

    suspend fun log(v: Viewing) = dao.watch(listOf(v), true)
    suspend fun unwatch(w: Watched) = dao.unwatch(w)
    suspend fun edit(v: Viewing) = dao.editViewing(v.id, v.at, v.score, v.mood, v.note, v.spoiler, v.stood, v.keep, v.recommend, v.photo)

    /** Watching, paused or dropped; null clears it. What you've watched is never touched. Returns how to undo it. */
    suspend fun track(t: Title, state: Status?): suspend () -> Unit {
        remember(t)
        val was = dao.track(t.key); val listed = dao.title(t.key)?.listedAt
        if (state == null) dao.clearTrack(t.key) else dao.saveTrack(Track(t.key, state, System.currentTimeMillis()))
        if (state == Status.Dropped) dao.list(t.key, null)
        return { if (was == null) dao.clearTrack(t.key) else dao.saveTrack(was); dao.list(t.key, listed) }
    }

    /** Saves where you stopped a film, which also starts or resumes it. */
    suspend fun stopAt(t: Title, minute: Int): suspend () -> Unit {
        val was = dao.track(t.key)
        val id = dao.sit(Sitting(title = t.key, at = System.currentTimeMillis(), minute = minute)); dao.clearTrack(t.key)
        return { dao.removeSitting(id); if (was != null) dao.saveTrack(was) }
    }
    suspend fun removeSitting(s: Sitting): suspend () -> Unit { dao.removeSitting(s.id); return { dao.sit(s) } }

    suspend fun saveShelf(s: Shelf): Long = dao.saveShelf(s).let { if (s.id != 0L) s.id else it }
    suspend fun deleteShelf(s: Shelf, titles: List<String>): suspend () -> Unit { dao.deleteShelf(s.id); return { dao.saveShelf(s); dao.arrange(s.id, titles) } }
    suspend fun arrange(shelf: Long, titles: List<String>) = dao.arrange(shelf, titles)
    suspend fun putOn(shelf: Long, t: Title, on: Boolean) { remember(t); dao.putOn(shelf, t.key, on) }

    suspend fun savePlan(p: Plan, items: List<PlanItem>): Long = dao.savePlan(p, items)
    suspend fun deletePlan(p: Plan, items: List<PlanItem>): suspend () -> Unit { dao.deletePlan(p.id); return { dao.savePlan(p, items) } }

    private val _radar = MutableStateFlow<Radar?>(null)
    val radar: StateFlow<Radar?> = _radar

    /** Asks TMDB at most twice a day, or once an hour when you ask for it yourself. The last answer stays on the phone, for when you're offline. */
    suspend fun loadRadar(now: Boolean = false) = withContext(Dispatchers.IO) {
        if (_radar.value == null) _radar.value = runCatching { Json.decodeFromString<Radar>(radarFile.readText()) }.getOrNull()
        val old = _radar.value; val age = System.currentTimeMillis() - (old?.at ?: 0)
        if (old != null && old.region == tmdb.country && age in 0 until (if (now) 3_600_000L else 12 * 3_600_000L)) return@withContext
        val new = Radar(System.currentTimeMillis(), tmdb.country, tmdb.releases(LocalDate.now()))
        _radar.value = new; runCatching { radarFile.writeText(Json.encodeToString(new)) }
    }

    suspend fun follow(t: Title, r: Release?) {
        remember(t); val f = Follow(t.key, System.currentTimeMillis(), r?.day ?: t.released, r?.how ?: How.Film, r?.sure ?: false); dao.saveFollow(f)
        try { check(f) } catch (_: TmdbProblem) { /* asked again the next time the app starts */ }
    }
    suspend fun unfollow(title: String) = dao.unfollow(title)
    suspend fun followAgain(f: Follow) = dao.saveFollow(f)

    /** Looks up the date again: films in your own country, series through their episodes. */
    private suspend fun check(f: Follow) {
        refresh(f.title); val now = System.currentTimeMillis()
        val new = if (f.title[0] == 'm') tmdb.release(f.title, LocalDate.now()).let { r -> f.copy(day = r?.first ?: dao.title(f.title)?.released, how = r?.second ?: How.Film, sure = r != null, checked = now) } else f.copy(checked = now)
        // Unfollowed while TMDB was answering.
        if (dao.follow(f.title) != null) dao.saveFollow(new)
    }

    /** Everything of yours, straight from the database. Titles you only looked at stay out. */
    suspend fun copy(l: Lib, choices: Choices): Copy {
        val items = dao.shelfItems().first(); val plans = dao.plans().first(); val planned = dao.planItems().first(); val follows = dao.follows().first(); val views = dao.viewings().first(); val ratings = dao.ratings().first()
        val mine = (l.library.map { it.key } + planned.map { it.title } + follows.map { it.title } + views.map { it.title } + ratings.map { it.title }).toSet()
        return Copy(at = System.currentTimeMillis(), titles = dao.titles().first().filter { it.key in mine }, episodes = dao.episodes().first().filter { it.show in mine }, viewings = views, ratings = ratings, tracks = dao.tracks().first(), sittings = dao.sittings().first(), shelves = dao.shelves().first(), items = items, plans = plans, planned = planned, follows = follows, choices = choices)
    }

    /** Finds a title from a spreadsheet: in your library, or else by asking TMDB. Null when nothing has that name and year. */
    suspend fun find(l: Lib, r: Row): Title? = l.titles.values.firstOrNull { matches(it, r) } ?: tmdb.search(r.name).titles.firstOrNull { matches(it, r) }
    suspend fun bring(b: Bring) = dao.bring(b)

    suspend fun remove(ids: List<Long>) = dao.remove(ids)
    suspend fun restore(viewings: List<Viewing>) = dao.restore(viewings)
    suspend fun rate(r: Rating) = dao.saveRating(r)
    suspend fun check(key: String) = tmdb.check(key)
}

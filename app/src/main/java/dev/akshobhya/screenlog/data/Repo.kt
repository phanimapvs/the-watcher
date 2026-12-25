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
class Extras(val tracks: List<Track> = emptyList(), val sittings: List<Sitting> = emptyList(), val shelves: List<Shelf> = emptyList(), val items: List<ShelfItem> = emptyList(), val plans: List<Plan> = emptyList(), val planned: List<PlanItem> = emptyList(), val follows: List<Follow> = emptyList(), val cast: Cast = Cast(), val smarts: List<Smart> = emptyList())
/** People and universes. */
class Cast(val artists: List<Artist> = emptyList(), val credits: List<Credit> = emptyList(), val fans: List<Fan> = emptyList(), val universes: List<Universe> = emptyList(), val items: List<UniverseItem> = emptyList())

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
    /** Cinema DNA, each worked out once, when a screen first asks. */
    val maps = java.util.concurrent.ConcurrentHashMap<Filter, TasteMap>()
    val map get() = dna(Filter())
    val plans = extras.plans
    val planned = extras.planned.groupBy { it.plan }
    val follows = extras.follows.associateBy { it.title }

    val artists = extras.cast.artists.associateBy { it.id }
    val byName by lazy { artists.values.groupBy { it.name } }
    val creditsOf = extras.cast.credits.groupBy { it.person }
    val creditsOn = extras.cast.credits.groupBy { it.title }
    val fans = extras.cast.fans.associateBy { it.person }
    /** Everyone by plain name, for questions. Directors and actors of older pages have a name only, so their number is 0. */
    val everyone by lazy { artists.values.groupBy { plain(it.name) }.let { known -> known + titles.flatMap { listOf(it.director) + it.cast.split('|') }.filter { ' ' in it }.distinct().map { Artist(0, it) }.groupBy { plain(it.name) }.filterKeys { it !in known } } }
    val universes = extras.cast.universes.filter { !it.hidden }.associateBy { it.id }
    val removed = extras.cast.universes.filter { it.hidden }.sortedBy { it.name }
    val inUniverse = removed.mapTo(HashSet()) { it.id }.let { gone -> extras.cast.items.filter { it.universe !in gone } }.groupBy { it.universe }
    /** A title can be part of several. */
    val universesOf = inUniverse.values.flatten().groupBy({ it.title }, { it.universe })

    val tracks = extras.tracks.associateBy { it.title }
    val sittings = extras.sittings.groupBy { it.title }
    val shelves = extras.shelves
    val smarts = extras.smarts
    val found = java.util.concurrent.ConcurrentHashMap<Triple<RuleSet, Set<String>, LocalDate>, Matches>()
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
        dao.titles(), dao.episodes(), dao.viewings(), combine(dao.ratings(), dao.recents(), ::Pair), combine(dao.tracks(), dao.sittings(), dao.shelves(), dao.shelfItems(), combine(combine(dao.plans(), dao.planItems(), dao.follows(), ::Triple), combine(dao.artists(), dao.credits(), dao.fans(), dao.universes(), dao.universeItems(), ::Cast), dao.smarts(), ::Triple)) { a, b, c, d, (x, cast, s) -> val (p, i, f) = x; Extras(a, b, c, d, p, i, f, cast, s) },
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

    private val explored = java.util.concurrent.ConcurrentHashMap<String, List<Pair<Title, String>>>()
    /** Three titles for a discovery zone, asked for only when you open it. TMDB hears the zone and at most three genres, never your history. */
    suspend fun explore(l: Lib, z: Zone): List<Pair<Title, String>> = explored[z.area.name + z.id] ?: coroutineScope {
        val today = LocalDate.now(); val like = withContext(Dispatchers.Default) { l.liked() }
        val near = async { tmdb.discover(z, like, 200, today) }; val any = async { tmdb.discover(z, emptyList(), 50, today) }
        val pool = l.titles.values + near.await() + any.await()
        withContext(Dispatchers.Default) { l.suggest(z, pool, today) }.onEach { (t, _) -> remember(t); try { refresh(t.key) } catch (_: TmdbProblem) { /* shown without its length and services */ } }.also { if (it.isNotEmpty()) explored[z.area.name + z.id] = it }
    }

    /** Loads someone's page and filmography, unless that was done in the last three days. */
    suspend fun loadPerson(id: Int) {
        if (System.currentTimeMillis() - (dao.artist(id)?.fetchedAt ?: 0) < 3 * DAY) return
        dao.saveFilmography(tmdb.person(id))
    }
    /** So a page can open at once with what a search result already told. */
    suspend fun meet(p: Person) = dao.saveCrew(listOf(Artist(p.id, p.name, p.photo, p.dept)), emptyList())

    suspend fun followPerson(id: Int) = dao.saveFan(Fan(id, System.currentTimeMillis(), checked = dao.artist(id)?.fetchedAt ?: 0))
    suspend fun saveFan(f: Fan) = dao.saveFan(f)
    suspend fun unfollowPerson(id: Int) = dao.dropFan(id)
    /** Filmographies of people you follow that have never been loaded, such as after bringing in a copy. */
    suspend fun meetFans(fans: Collection<Fan>) = fans.filter { it.checked == 0L }.take(10).forEach { look(it, emptySet(), LocalDate.now()) }

    /** Looks for new projects of people you follow: each at most once in three days, ten at a time. What it finds is on record afterwards, so nothing is news twice. */
    suspend fun checkPeople(today: LocalDate): List<News> {
        val due = dao.fans().first().filter { System.currentTimeMillis() - it.checked > 3 * DAY }.sortedBy { it.checked }.take(10)
        // Known before this round, so two people on the same new film make one piece of news.
        val found = LinkedHashMap<String, News>(); val known = dao.fansTitles().toSet()
        for (f in due) {
            val new = try { look(f, known, today) } catch (_: TmdbProblem) { break }
            if (f.notify) new.second.forEach { t -> found[t.key] = News(t, found[t.key]?.who.orEmpty() + new.first) }
        }
        return found.values.toList()
    }

    private suspend fun look(f: Fan, known: Set<String>, today: LocalDate): Pair<String, List<Title>> {
        val now = tmdb.person(f.person)
        val fan = dao.fan(f.person) ?: return now.artist.name to emptyList()
        dao.saveFilmography(now); dao.saveFan(fan.copy(checked = System.currentTimeMillis()))
        return now.artist.name to if (f.checked == 0L) emptyList() else news(known, now, today)
    }

    /** Puts the built-in universes in the library. Their titles stay out of yours until you watch or save them. */
    suspend fun seed(list: List<Seed>) = list.forEach { s ->
        dao.updateUniverse(Universe(s.id, s.name, s.category, s.about, source = From.Wikidata, storyBy = s.storyBy), s.titles.map { Title(it.key, it.name, it.released) }, s.titles.map { UniverseItem(s.id, it.key, From.Wikidata, story = it.story) })
    }

    /** Loads pictures, dates and cast. A TMDB collection is asked for again after a week, and so are titles that aren't out yet. */
    suspend fun loadUniverse(id: String) {
        val now = System.currentTimeMillis()
        val u = dao.universe(id) ?: return
        dao.saveUniverse(u.copy(opened = now))
        if (now - u.fetchedAt < 7 * DAY) return
        if (u.source == From.Tmdb) { val c = tmdb.collection(id.drop(1).toInt()); dao.updateUniverse(c.first.copy(fetchedAt = u.fetchedAt), c.second, c.second.map { UniverseItem(id, it.key, From.Tmdb, Relation.Other) }) }
        val today = LocalDate.now()
        val need = dao.itemsOf(id).mapNotNull { dao.title(it.title) }.filter { it.fetchedAt == 0L && (u.fetchedAt == 0L || it.poster == null || it.due(today) != Due.Out) }
        // A few at a time, so TMDB isn't flooded. A title TMDB no longer has doesn't stop the rest.
        need.chunked(6).forEach { some ->
            coroutineScope { some.map { async { try { tmdb.glance(it.key) } catch (_: TmdbProblem.Server) { null } } }.mapNotNull { it.await() } }.forEach { p -> dao.saveLight(p.title); dao.saveCrew(p.people, p.credits) }
        }
        dao.universe(id)?.let { dao.saveUniverse(it.copy(fetchedAt = now)) }
    }
    suspend fun findUniverses(text: String) = tmdb.collections(text)
    suspend fun saveUniverse(u: Universe) = dao.saveUniverse(u)
    suspend fun saveUniverseItems(items: List<UniverseItem>) = dao.saveItems(items)
    suspend fun putIn(universe: String, t: Title, on: Boolean) { remember(t); if (on) dao.saveItems(listOf(UniverseItem(universe, t.key))) else dao.dropItem(universe, t.key) }
    /** Your own and TMDB's are deleted; built-in ones only hide. Your titles stay either way. */
    suspend fun deleteUniverse(u: Universe): suspend () -> Unit {
        if (u.source == From.Wikidata) { dao.saveUniverse(u.copy(hidden = true, followed = null)); return { dao.saveUniverse(u) } }
        val items = dao.itemsOf(u.id); dao.deleteUniverse(u.id); return { dao.putUniverse(u, items) }
    }
    private val peeked = java.util.Collections.synchronizedSet(HashSet<String>())
    /** Pictures for a universe's card, before its page has been opened. Each title is asked for once per start. */
    suspend fun peek(list: List<Title>) {
        val new = list.filter { it.poster == null && it.fetchedAt == 0L && peeked.add(it.key) }
        val got = coroutineScope { new.map { t -> async { try { tmdb.glance(t.key).title } catch (_: TmdbProblem.Server) { null } catch (_: TmdbProblem) { peeked.remove(t.key); null } } }.mapNotNull { it.await() } }
        if (got.isNotEmpty()) dao.saveLights(got)
    }

    /** Saves a search result so its page can open at once, without losing what is already known. */
    suspend fun remember(t: Title) = dao.saveLight(t)

    /** Loads the full page, unless it was loaded in the last three days. */
    suspend fun refresh(key: String) {
        val old = dao.title(key)
        // Pages saved before the app kept people or keywords load once more.
        if (old != null && System.currentTimeMillis() - old.fetchedAt < 3 * 86_400_000L && dao.creditsOn(key) > 0 && old.language != null && old.keywords != null) return
        val page = tmdb.open(key)
        if (page.episodes.isNotEmpty()) dao.saveEpisodes(key, page.episodes)
        dao.save(page.title.copy(listedAt = dao.title(key)?.listedAt)); dao.saveCrew(page.people, page.credits)
        // Films marked before their length was known.
        if (page.title.isFilm && page.title.minutes != null) dao.fillMinutes(key, page.title.minutes)
    }

    // Straight from the database, for steps that follow each other before the library has caught up.
    suspend fun saved(key: String) = dao.title(key)
    suspend fun episodesOf(key: String) = dao.episodes().first().filter { it.show == key }
    suspend fun viewingsOf(key: String) = dao.viewings().first().filter { it.title == key }
    suspend fun ratingOf(key: String) = dao.ratings().first().firstOrNull { it.title == key && it.season == 0 && it.episode == 0 }
    /** A plain search, without guessing at typing mistakes. */
    suspend fun lookUp(name: String) = tmdb.search(name).titles

    suspend fun opened(key: String) = dao.saveRecent(Recent(key, System.currentTimeMillis()))
    suspend fun clearRecents() = dao.clearRecents()
    suspend fun list(key: String, on: Boolean) = dao.list(key, if (on) System.currentTimeMillis() else null)
    suspend fun relist(key: String, at: Long?) = dao.list(key, at)

    /** TMDB's terms allow keeping details for six months: renews yours a few at a time, and fills in titles saved without their full details. */
    suspend fun freshen(l: Lib) {
        val old = System.currentTimeMillis() - 150 * 86_400_000L
        dao.forget(old)
        l.follows.values.filter { System.currentTimeMillis() - it.checked > 86_400_000L }.sortedBy { it.checked }.take(10).forEach { try { check(it) } catch (_: TmdbProblem) { return } }
        // To watch is renewed monthly, because streaming services change. Titles saved before the app kept languages or keywords load once more, and one that TMDB no longer has doesn't stop the rest.
        val month = System.currentTimeMillis() - 30 * DAY
        l.library.filter { it.fetchedAt < old || it.language == null || it.keywords == null || it.listedAt != null && it.fetchedAt < month }.sortedByDescending { it.listedAt }.take(20).forEach { try { refresh(it.key) } catch (_: TmdbProblem.Server) { } catch (_: TmdbProblem) { return } }
        l.universes.values.firstOrNull { it.fetchedAt in 1 until old }?.let { u -> dao.saveUniverse(u.copy(fetchedAt = 0)); try { loadUniverse(u.id) } catch (_: TmdbProblem) { return } }
    }

    /** Watching a film takes it off To watch. Null if it was already marked. */
    suspend fun watchFilm(t: Title, rewatch: Boolean) = dao.watch(listOf(Viewing(title = t.key, at = System.currentTimeMillis(), minutes = t.minutes ?: 0)), rewatch)

    suspend fun watchEpisodes(list: List<Episode>, rewatch: Boolean = false, at: Long? = null): Watched? {
        val now = at ?: System.currentTimeMillis()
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

    suspend fun saveSmart(s: Smart): Long = dao.saveSmart(s).let { if (s.id != 0L) s.id else it }
    suspend fun deleteSmart(s: Smart): suspend () -> Unit { dao.deleteSmart(s.id); return { dao.saveSmart(s) } }
    suspend fun arrangeSmarts(ids: List<Long>) = dao.arrangeSmarts(ids)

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
        val mine = (l.library.map { it.key } + planned.map { it.title } + follows.map { it.title } + views.map { it.title } + ratings.map { it.title } + l.keptUniverses().flatMap { u -> l.inUniverse[u.id].orEmpty().map { it.title } }).toSet()
        val fans = dao.fans().first()
        return Copy(at = System.currentTimeMillis(), titles = dao.titles().first().filter { it.key in mine }, episodes = dao.episodes().first().filter { it.show in mine }, viewings = views, ratings = ratings, tracks = dao.tracks().first(), sittings = dao.sittings().first(), shelves = dao.shelves().first(), items = items, plans = plans, planned = planned, follows = follows, choices = choices,
            people = fans.mapNotNull { dao.artist(it.person) }, fans = fans, universes = l.keptUniverses(), members = l.keptUniverses().flatMap { l.inUniverse[it.id].orEmpty() }, smarts = dao.smarts().first())
    }

    /** Finds a title from a spreadsheet: in your library, or else by asking TMDB. Null when nothing has that name and year. */
    suspend fun find(l: Lib, r: Row): Title? = l.titles.values.firstOrNull { matches(it, r) } ?: tmdb.search(r.name).titles.firstOrNull { matches(it, r) }
    suspend fun bring(b: Bring) = dao.bring(b)

    suspend fun remove(ids: List<Long>) = dao.remove(ids)
    suspend fun restore(viewings: List<Viewing>) = dao.restore(viewings)
    suspend fun rate(r: Rating) = dao.saveRating(r)
    suspend fun check(key: String) = tmdb.check(key)
}

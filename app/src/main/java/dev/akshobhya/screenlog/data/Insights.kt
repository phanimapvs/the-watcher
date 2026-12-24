package dev.akshobhya.screenlog.data

import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

// What your own history says, worked out on the phone: tonight's picks, your taste map and your rewatches.

/** What watching [t] tonight would be: a film, or as many of the next episodes as the time allows. */
data class Fit(val t: Title, val minutes: Int, val episodes: List<Episode> = emptyList())

/** Null when it doesn't fit, or its length isn't known. [again] starts a finished series over. */
fun Lib.fit(t: Title, time: Int, today: LocalDate, again: Boolean = false): Fit? {
    if (t.isFilm) return sitting(t, today)?.takeIf { it <= time }?.let { Fit(t, it) }
    val eps = episodes[t.key].orEmpty(); val next = nextEpisode(eps, seen[t.key].orEmpty(), today)
    val run = if (next != null) unseen(eps, seen[t.key].orEmpty(), today).dropWhile { it != next } else if (again) airedEpisodes(eps, today) else return null
    var sum = 0
    val some = run.takeWhile { e -> val m = e.minutes ?: t.minutes ?: return@takeWhile false; (sum + m <= time).also { if (it) sum += m } }
    return if (some.isEmpty()) null else Fit(t, sum, some)
}

/** What you're in the mood for, as TMDB's genres, and the mood of ours that means the same. */
enum class Feel(val label: String, val mood: String?, vararg val genres: String) {
    Any("Surprise me", null),
    Relaxing("Relaxing", null, "Comedy", "Family", "Animation", "Music", "Documentary"),
    Emotional("Emotional", "Moving", "Drama", "Romance"),
    Thriller("Thriller", "Tense", "Thriller", "Crime", "Mystery"),
    Mind("Mind-bending", null, "Science Fiction", "Mystery", "Sci-Fi & Fantasy"),
    Funny("Funny", "Funny", "Comedy"),
    Inspirational("Inspirational", null, "History", "Documentary", "Music"),
    Dark("Dark", "Scary", "Horror", "Crime", "War", "Thriller"),
    Adventure("Adventure", null, "Adventure", "Action", "Fantasy", "Action & Adventure", "Sci-Fi & Fantasy"),
    Romantic("Romantic", null, "Romance"),
}

data class Night(
    val minutes: Int = 120, val feel: Feel = Feel.Any, val kind: Int = 0, val services: Set<String> = emptySet(),
    val rewatches: Boolean = false, val shorter: Boolean = false, val rated: Boolean = false,
)

/** Tonight's candidates: best first, then what would be new to you and why, then all of them shuffled. */
class Picks(val best: List<Fit>, val different: List<Pair<Fit, String>>, val surprise: List<Fit>)

fun Lib.tonight(n: Night, today: LocalDate, seed: Int = 0): Picks {
    fun feels(t: Title) = n.feel == Feel.Any || t.genreList.any { it in n.feel.genres } || n.feel.mood != null && rated[t.key].orEmpty().any { n.feel.mood in it.mood.split('|') }
    // Anything saved on the phone counts, also titles you only opened.
    val fits = titles.values.filter { t ->
        val s = status(t.key)
        (n.kind == 0 || t.isFilm == (n.kind == 1)) && s != Status.Dropped && (n.rewatches || s != Status.Completed) &&
            (n.services.isEmpty() || t.on(n.services)) && feels(t) && !t.upcoming(today)
    }.mapNotNull { fit(it, n.minutes, today, n.rewatches) }
    fun worth(f: Fit): Double {
        val full = f.minutes / n.minutes.toDouble(); val liked = score(f.t.key)?.div(10) ?: taste.match(f.t)?.div(100.0) ?: .6
        val mood = if (n.feel == Feel.Any) 0.0 else f.t.genreList.count { it in n.feel.genres } / f.t.genreList.size.coerceAtLeast(1).toDouble()
        return 3 * liked + (if (n.shorter) 3 * (1 - full) else full) + mood + (if (n.rated) 3 * (score(f.t.key) ?: f.t.vote ?: 5.0) / 10 else 0.0) + (if (f.t.listedAt != null) .4 else 0.0)
    }
    val best = fits.map { it to worth(it) }.sortedByDescending { it.second }.map { it.first }
    return Picks(best, best.mapNotNull { f -> newToYou(f.t)?.let { Triple(f, it.second, it.first) } }.sortedByDescending { it.third }.map { it.first to it.second }, fits.shuffled(Random(seed)))
}

fun Title.upcoming(today: LocalDate) = date(released)?.let { it > today } == true

/** How a title differs from everything you've watched, or null. With under three titles watched, everything would. */
private fun Lib.newToYou(t: Title): Pair<Int, String>? {
    if (seen.size < 3 || t.key in seen) return null
    val genre = t.genreList.firstOrNull { g -> map.genres.none { it.name == g && it.titles > 0 } }
    if (genre != null) return 3 to "Your first ${genre.lowercase()}"
    if (t.director.isNotEmpty() && map.directors.none { it.name == t.director && it.titles > 0 }) return 2 to "Nothing by ${t.director} in your history yet"
    val same = seen.keys.count { (it[0] == 'm') == t.isFilm }
    return if (same * 5 < seen.size) 1 to (if (t.isFilm) "You mostly watch series" else "You mostly watch films") else null
}

/** Why a title suits you, from what you scored. Null when your scores don't say. */
fun Lib.why(t: Title): String? {
    if (status(t.key) == Status.Completed) return null
    val liked = titles.values.filter { it.key != t.key }.mapNotNull { o -> score(o.key)?.takeIf { it >= 8 }?.let { o to it } }.sortedByDescending { it.second }
    fun gave(l: List<Pair<Title, Double>>) = "You gave " + l.take(2).joinToString(" and ") { (o, s) -> "${o.name} ${oneDecimal(s)}" }
    val by = liked.filter { t.director.isNotEmpty() && it.first.director == t.director }
    val cast = t.cast.split('|').filter { it.isNotEmpty() }.toSet()
    val with = liked.firstNotNullOfOrNull { (o, _) -> o.cast.split('|').firstOrNull { it in cast } }
    val near = liked.filter { (o, _) -> o.genreList.count { it in t.genreList } >= 2 }
    val first = when {
        by.isNotEmpty() -> gave(by) + ", also by ${t.director}."
        with != null -> gave(liked.filter { with in it.first.cast.split('|') }) + ", also with $with."
        near.isNotEmpty() -> gave(near) + ", also ${near[0].first.genreList.filter { it in t.genreList }.take(2).joinToString(" and ") { it.lowercase() }}."
        else -> null
    }
    val genre = map.genres.filter { it.name in t.genreList && it.scored >= ENOUGH && it.average!! >= 7.5 }.maxByOrNull { it.average!! }
        ?.let { "Your ${it.name.lowercase()} scores average ${oneDecimal(it.average!!)}, from ${it.scored} titles." }
    return listOfNotNull(first, genre).joinToString(" ").ifEmpty { null }
}

/** Fewer scores than this say little about a taste. */
const val ENOUGH = 3

/** A genre, person or decade: how much of it you watched, and how you scored it. */
data class Group(val name: String, val titles: Int, val minutes: Int, val scored: Int, val average: Double?, val first: Long?, val best: List<Title>)

/** One entry per name [of] gives, counting [views] and the scores that go with them. */
fun groups(views: Map<String, List<Viewing>>, titles: Collection<Title>, score: (String) -> Double?, of: (Title) -> List<String>): List<Group> =
    titles.filter { it.key in views || score(it.key) != null }.flatMap { t -> of(t).filter { it.isNotEmpty() }.distinct().map { it to t } }.groupBy({ it.first }, { it.second }).map { (name, list) ->
        val v = list.flatMap { views[it.key].orEmpty() }; val s = list.mapNotNull { t -> score(t.key)?.let { t to it } }.sortedByDescending { it.second }
        Group(name, list.count { it.key in views }, v.sumOf { it.minutes }, s.size, if (s.isEmpty()) null else s.map { it.second }.average(), v.minOfOrNull { it.at }, s.map { it.first })
    }

class TasteMap(private val l: Lib) {
    private fun by(only: (Title) -> Boolean = { true }, of: (Title) -> List<String>) = groups(l.seen, l.titles.values.filter(only), l::score, of)
    val genres = by { it.genreList }
    /** TMDB gives series a creator rather than a director. */
    val directors = by({ it.isFilm }) { listOf(it.director) }
    val actors = by { it.cast.split('|') }
    val decades = by { t -> listOfNotNull(t.year?.toIntOrNull()?.let { "${it / 10 * 10}s" }) }.sortedBy { it.name }
    val average = l.viewings.mapNotNull { it.score }.let { if (it.isEmpty()) null else it.average() to it.size }
    val films = l.viewings.filter { it.title[0] == 'm' }.sumOf { it.minutes }
    val series = l.viewings.sumOf { it.minutes } - films

    fun favourites(g: List<Group>, enough: Int = ENOUGH) = g.filter { it.scored >= enough }.sortedWith(compareByDescending<Group> { it.average }.thenByDescending { it.scored })
    fun mostWatched(g: List<Group>) = g.filter { it.titles > 0 }.sortedWith(compareByDescending<Group> { it.minutes }.thenByDescending { it.titles })
    /** Genres you first watched in the last three months, though you've been logging for longer. */
    fun fresh(now: Long) = (now - 90 * DAY).let { since -> if (genres.none { (it.first ?: now) < since }) emptyList() else genres.filter { (it.first ?: 0) >= since } }
    /** One title each, once you've watched ten. */
    fun rare(watched: Int) = if (watched < 10) emptyList() else genres.filter { it.titles == 1 }
}

const val DAY = 86_400_000L

/** A title you came back to. For a film [times] counts every viewing, for a series the episodes you saw again. */
data class Again(val t: Title, val times: Int, val last: Long, val scores: List<Pair<Long, Double>>)

fun scoresOver(views: List<Viewing>) = views.filter { it.score != null }.sortedBy { it.at }.map { it.at to it.score!! }

/** You had seen it before this viewing. */
fun Lib.isAgain(v: Viewing) = v.before || seen[v.title].orEmpty().any { it.season == v.season && it.episode == v.episode && (it.at < v.at || it.at == v.at && it.id < v.id) }

fun Lib.rewatched(): List<Again> = seen.mapNotNull { (key, views) ->
    val t = titles[key] ?: return@mapNotNull null
    // The latest time you came back, not the latest new episode.
    val back = views.filter(::isAgain)
    if (back.isEmpty()) null else Again(t, if (t.isFilm) back.size + 1 else back.size, back.maxOf { it.at }, if (t.isFilm) scoresOver(views) else emptyList())
}.sortedByDescending { it.last }

/** Films you scored 8 or more and last saw over a year ago. */
fun Lib.dueAgain(now: Long): List<Pair<Title, Long>> = seen.filterKeys { it[0] == 'm' && (score(it) ?: 0.0) >= 8 }
    .mapNotNull { (k, v) -> val last = v.maxOf { it.at }; titles[k]?.takeIf { now - last > 365 * DAY }?.let { it to last } }.sortedWith(compareByDescending<Pair<Title, Long>> { score(it.first.key) }.thenBy { it.second })

/** One thing that happens on a day of your week. */
sealed interface Coming { val t: Title }
data class Screening(val plan: Plan, val items: List<PlanItem>, override val t: Title) : Coming
data class Airs(override val t: Title, val e: Episode, val more: Int) : Coming
data class Opens(override val t: Title, val f: Follow?) : Coming

/** Your plans, new episodes of series you're watching, saved or follow, and saved or followed films coming out, by day. */
fun Lib.ahead(from: LocalDate, days: Long): Map<LocalDate, List<Coming>> {
    val to = from.plusDays(days); val out = sortedMapOf<LocalDate, List<Coming>>()
    fun put(d: LocalDate?, c: Coming) { if (d != null && d >= from && d < to) out[d] = out[d].orEmpty() + c }
    plans.sortedBy { it.minute ?: 9999 }.forEach { p -> planned[p.id]?.let { items -> items.firstNotNullOfOrNull { titles[it.title] }?.let { put(LocalDate.ofEpochDay(p.day), Screening(p, items, it)) } } }
    (library + follows.keys.mapNotNull(titles::get)).distinctBy { it.key }.forEach { t ->
        val s = status(t.key); val f = follows[t.key]; val eps = episodes[t.key].orEmpty().filter { it.season > 0 }
        if (f != null && (t.isFilm || eps.isEmpty())) put(comesOut(f, from), Opens(t, f))
        else if (t.isFilm) { if (t.listedAt != null) put(date(t.released), Opens(t, null)) }
        else if (s == Status.Watching || s == Status.Planned || f != null) eps.groupBy { it.aired }.forEach { (d, e) -> put(date(d), Airs(t, e[0], e.size - 1)) }
    }
    return out
}

/** How long one planned item takes. */
fun Lib.length(i: PlanItem): Int? = if (i.episode == 0) titles[i.title]?.minutes else (episodes[i.title].orEmpty().firstOrNull { it.season == i.season && it.number == i.episode }?.minutes ?: titles[i.title]?.minutes)
fun Lib.watched(i: PlanItem, since: LocalDate, zone: ZoneId) = seen[i.title].orEmpty().any { it.season == i.season && it.episode == i.episode && dayOf(it.at, zone) >= since }

// For the home screen widgets.

/** The series you touched last, its next episode, and how many of the aired ones you've seen. */
data class UpNext(val t: Title, val e: Episode, val seen: Int, val of: Int)

fun Lib.upNext(today: LocalDate): UpNext? = library.filter { !it.isFilm && status(it.key) == Status.Watching }.sortedByDescending { touched(it.key) }.firstNotNullOfOrNull { t ->
    val eps = episodes[t.key].orEmpty(); val views = seen[t.key].orEmpty(); val of = airedEpisodes(eps, today).size
    nextEpisode(eps, views, today)?.let { UpNext(t, it, of - unseen(eps, views, today).size, of) }
}

/** Something on To watch that fits [minutes]. Each [roll] gives the next one in the day's shuffled order, so nothing repeats until all have had a turn. */
fun Lib.listedFor(minutes: Int, today: LocalDate, roll: Int): Pair<Title, Int>? {
    val fits = listed.filter { status(it.key) == Status.Planned && !it.upcoming(today) }.mapNotNull { t -> sitting(t, today)?.takeIf { it <= minutes }?.let { t to it } }.sortedBy { it.first.key }
    return if (fits.isEmpty()) null else fits.shuffled(Random(today.toEpochDay()))[roll % fits.size]
}

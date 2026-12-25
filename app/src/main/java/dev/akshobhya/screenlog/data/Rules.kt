package dev.akshobhya.screenlog.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class Totals(val films: Int, val episodes: Int, val rewatches: Int, val minutes: Int, val average: Double?) {
    companion object {
        /** films and episodes count different things seen; rewatches count the extra viewings, and first ones of things you had seen before; minutes count every viewing. */
        fun of(viewings: List<Viewing>, ratings: List<Rating>): Totals {
            val distinct = viewings.distinctBy { Triple(it.title, it.season, it.episode) }
            val films = distinct.count { it.title[0] == 'm' }
            val scores = ratings.mapNotNull { it.score }
            return Totals(
                films, distinct.size - films, viewings.size - distinct.size + viewings.count { it.before }, viewings.sumOf { it.minutes },
                if (scores.isEmpty()) null else scores.average(),
            )
        }
    }
}

/** Null for anything that isn't a day in the years 1 to 9999: further away, it no longer fits in milliseconds. */
internal fun date(iso: String?) = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.takeIf { it.year in 1..9999 }

/** Regular episodes that are out. Specials, undated and future episodes never count as left. */
fun airedEpisodes(episodes: List<Episode>, today: LocalDate): List<Episode> =
    episodes.filter { e -> e.season > 0 && date(e.aired)?.let { it <= today } == true }

fun unseen(episodes: List<Episode>, viewings: List<Viewing>, today: LocalDate): List<Episode> {
    val seen = viewings.mapTo(HashSet()) { it.season to it.episode }
    return airedEpisodes(episodes, today).filter { (it.season to it.number) !in seen }
}

/** The first one you haven't seen after the furthest one you have, else the first gap. */
fun nextEpisode(episodes: List<Episode>, viewings: List<Viewing>, today: LocalDate): Episode? {
    val left = unseen(episodes, viewings, today)
    val far = viewings.maxOfOrNull { it.season * 10_000 + it.episode } ?: 0
    return left.firstOrNull { it.season * 10_000 + it.number > far } ?: left.firstOrNull()
}

enum class Length(val label: String, val hint: String) {
    Quick("Quick ones", "under 1h 30m"),
    Evening("A normal evening", "about 2 hours"),
    Long("A long night", "2h 15m or more"),
    Unknown("Length unknown", ""),
}

fun lengthOf(minutes: Int?): Length = when {
    minutes == null || minutes <= 0 -> Length.Unknown
    minutes < 90 -> Length.Quick
    minutes < 135 -> Length.Evening
    else -> Length.Long
}

fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

fun viewingsByDay(viewings: List<Viewing>, zone: ZoneId): Map<LocalDate, List<Viewing>> = viewings.groupBy { dayOf(it.at, zone) }

fun clock(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

/** Your score for a title: the one you gave it, else the average of its episodes. */
fun scoreOf(ratings: List<Rating>): Double? =
    ratings.firstOrNull { it.season == 0 && it.episode == 0 }?.score
        ?: ratings.mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.average()

fun oneDecimal(v: Double) = ((v * 10).roundToInt() / 10.0).toString()

/** How well a title fits your scores, or null until you've scored ten titles (before that it would be a guess). */
class Taste(scored: List<Pair<Title, Double>>) {
    private val ready = scored.size >= 10
    private val mean = scored.map { it.second }.average()
    private val genres = averages(scored) { it.genreList }
    private val directors = averages(scored) { listOf(it.director) }
    private val actors = averages(scored) { it.cast.split('|') }

    private fun averages(scored: List<Pair<Title, Double>>, of: (Title) -> List<String>) =
        scored.flatMap { (t, s) -> of(t).filter { it.isNotEmpty() }.map { it to s } }
            .groupBy({ it.first }, { it.second })
            // One lucky score shouldn't decide: pull small groups toward your overall average.
            .mapValues { (_, s) -> (s.sum() + 2 * mean) / (s.size + 2) }

    fun match(t: Title): Int? {
        if (!ready) return null
        val parts = listOf(
            t.genreList.mapNotNull(genres::get) to 2.0,
            listOfNotNull(directors[t.director]) to 2.0,
            t.cast.split('|').mapNotNull(actors::get) to 1.0,
        ).filter { it.first.isNotEmpty() }
        if (parts.isEmpty()) return null
        return (parts.sumOf { it.first.average() * it.second } / parts.sumOf { it.second } * 10).roundToInt().coerceIn(1, 99)
    }
}

enum class Status(val label: String) { Planned("Planned"), Watching("Watching"), Paused("Paused"), Completed("Completed"), Dropped("Dropped") }

/** Where you are with a title. Planned and completed follow from your list and your viewings, so they can't disagree with your history. */
fun statusOf(t: Title, track: Track?, midFilm: Boolean, viewings: List<Viewing>, episodes: List<Episode>, today: LocalDate): Status? {
    val plannedAgain = t.listedAt != null && viewings.all { it.at < t.listedAt }
    return when {
        track?.state == Status.Paused || track?.state == Status.Dropped -> track.state
        midFilm || track != null -> Status.Watching
        viewings.isEmpty() || t.isFilm && plannedAgain -> if (t.listedAt != null) Status.Planned else null
        t.isFilm -> Status.Completed
        // A series with more to come isn't finished, only up to date.
        episodes.any { it.season > 0 } && unseen(episodes, viewings, today).isEmpty() && airedEpisodes(episodes, today).size == episodes.count { it.season > 0 } -> Status.Completed
        else -> Status.Watching
    }
}

/** What you think of each thing now: your latest score for it, and your latest mood and note. */
fun opinions(viewings: List<Viewing>, kept: List<Rating>): List<Rating> {
    val newest = viewings.sortedWith(compareByDescending<Viewing> { it.at }.thenByDescending { it.id }).groupBy { Triple(it.title, it.season, it.episode) }
    val old = kept.associateBy { Triple(it.title, it.season, it.episode) }
    return newest.mapNotNull { (k, v) ->
        val score = v.firstNotNullOfOrNull { it.score }; val said = v.firstOrNull { it.mood.isNotEmpty() || it.note.isNotEmpty() }
        if (score == null && said == null) null else Rating(k.first, k.second, k.third, score, said?.mood.orEmpty(), said?.note.orEmpty(), said?.spoiler == true)
    } + old.filterKeys { it !in newest }.values
}

/** Collections that fill themselves from your library. Nothing about them is stored. */
enum class Auto(val label: String, val hint: String) {
    HighestRated("Highest rated", "Everything you scored 8 or more"),
    RecentlyAdded("Recently added", "The last 30 titles you added"),
    Watching("Currently watching", "Started and not finished"),
    Paused("Paused", "Waiting for you to come back"),
    Dropped("Dropped", "Not for you, for now"),
    NeverWatched("Never watched", "In your library, still unseen"),
    Rewatched("Rewatch library", "Seen more than once"),
    MyServices("On my services", "Streaming on the services you chose"),
}

fun Lib.auto(a: Auto, services: Set<String>): List<Title> = when (a) {
    Auto.HighestRated -> library.mapNotNull { t -> score(t.key)?.takeIf { it >= 8 }?.let { t to it } }.sortedByDescending { it.second }.map { it.first }
    Auto.RecentlyAdded -> library.sortedByDescending { added(it) }.take(30)
    Auto.Watching -> library.filter { status(it.key) == Status.Watching }
    Auto.Paused -> library.filter { status(it.key) == Status.Paused }
    Auto.Dropped -> library.filter { status(it.key) == Status.Dropped }
    Auto.NeverWatched -> library.filter { it.key !in seen }
    Auto.Rewatched -> library.filter { t -> seen[t.key].orEmpty().let { v -> v.any { it.before } || v.distinctBy { it.season to it.episode }.size < v.size } }
    Auto.MyServices -> library.filter { it.on(services) }
}

fun Title.on(services: Set<String>) = watchOn.split('|').any { it in services }

/** What Pick For Me may choose from. [rewatches] lets in titles you've finished. */
data class PickFilter(val listOnly: Boolean = false, val kind: Int = 0, val genres: Set<String> = emptySet(), val services: Set<String> = emptySet(), val minutes: Int? = null, val rewatches: Boolean = false)

/** How long watching [t] now would take: the rest of a film, or a series' next episode. */
fun Lib.sitting(t: Title, today: LocalDate): Int? =
    if (t.isFilm) t.minutes?.let { (it - (place(t.key) ?: 0)).coerceAtLeast(1) }
    else episodes[t.key].orEmpty().let { e -> (nextEpisode(e, seen[t.key].orEmpty(), today) ?: e.firstOrNull())?.minutes ?: t.minutes }

fun Lib.pickFrom(f: PickFilter, today: LocalDate): List<Title> = library.filter { t ->
    val s = status(t.key)
    (!f.listOnly || t.listedAt != null) && (f.kind == 0 || t.isFilm == (f.kind == 1)) && s != Status.Dropped && (f.rewatches || s != Status.Completed) &&
        (f.genres.isEmpty() || t.genreList.any { it in f.genres }) && (f.services.isEmpty() || t.on(f.services)) &&
        (f.minutes == null || sitting(t, today)?.let { it <= f.minutes } == true) && date(t.released)?.let { it > today } != true
}

/** A season's place in the whole run: where it starts, how many episodes it has and how many you've seen. */
data class Stretch(val season: Int, val from: Int, val count: Int, val seen: Int)

/** [eps] in order, without specials. */
fun stretches(eps: List<Episode>, seen: Set<Pair<Int, Int>>): List<Stretch> {
    var from = 0
    return eps.groupBy { it.season }.map { (s, list) -> Stretch(s, from, list.size, list.count { (s to it.number) in seen }).also { from += list.size } }
}

/** The day you'd watch the last of [left] episodes, starting today. */
fun finishOn(left: Int, perDay: Int, today: LocalDate): LocalDate = today.plusDays(((left - 1).coerceAtLeast(0) / perDay).toLong())

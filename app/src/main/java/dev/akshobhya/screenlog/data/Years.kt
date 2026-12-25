package dev.akshobhya.screenlog.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

// Your history by time: months, one period against another, and the yearbook.

/** Everything you watched between two dates. */
class Period(private val l: Lib, val views: List<Viewing>) {
    val by = views.groupBy { it.title }
    val titles = by.keys.mapNotNull(l.titles::get)
    val films = by.keys.count { it[0] == 'm' }
    val episodes = views.filter { it.title[0] != 'm' }.distinctBy { Triple(it.title, it.season, it.episode) }.size
    val minutes = views.sumOf { it.minutes }
    val filmMinutes = views.filter { it.title[0] == 'm' }.sumOf { it.minutes }
    val scores = views.mapNotNull { it.score }
    val average = if (scores.isEmpty()) null else scores.average()
    /** A film's latest score in this time, or the average of a series' episodes. */
    private fun score(key: String): Double? = scoreIn(by[key].orEmpty())
    val scored = titles.mapNotNull { t -> score(t.key)?.let { t to it } }.sortedByDescending { it.second }
    private val mean = if (scored.isEmpty()) null else scored.map { it.second }.average()
    val genres by lazy { groups(by, titles, ::score, mean) { t -> t.genreList.map { Tag(it) } }.sortedByDescending { it.minutes } }
    val directors by lazy { groups(by, titles, ::score, mean) { l.crew(it, Role.Director) } }
    /** Under five titles a comparison or a yearbook would say more than you did. */
    val enough get() = by.size >= 5
    /** How many of its titles, in percent, have this genre. */
    fun part(genre: String) = if (titles.isEmpty()) 0 else titles.count { genre in it.genreList } * 100 / titles.size
    fun share(minutes: Int) = if (this.minutes == 0) 0 else (minutes * 100L / this.minutes).toInt()
}

fun Lib.period(from: LocalDate, to: LocalDate, zone: ZoneId): Period {
    val a = from.atStartOfDay(zone).toInstant().toEpochMilli(); val b = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return Period(this, viewings.filter { it.at in a until b })
}

/** One month you watched something in, newest first. */
class Month(val at: YearMonth, val p: Period, val days: List<Pair<LocalDate, Int>>)

fun Lib.months(zone: ZoneId): List<Month> = viewings.groupBy { YearMonth.from(dayOf(it.at, zone)) }.toSortedMap(reverseOrder()).map { (m, v) ->
    Month(m, Period(this, v), v.groupingBy { dayOf(it.at, zone) }.eachCount().toList().sortedByDescending { it.first })
}

/** One thing that changed, in words. */
data class Shift(val what: String, val said: String)

/** What changed from [a] to [b], each only when both sides have enough behind it. */
fun Lib.shifts(a: Period, b: Period, before: String, after: String): List<Shift> {
    if (!a.enough || !b.enough) return emptyList()
    val out = ArrayList<Shift>()
    if (a.scores.size >= 5 && b.scores.size >= 5) {
        val d = b.average!! - a.average!!; val nums = "${oneDecimal(a.average)} from ${a.scores.size} scores, then ${oneDecimal(b.average)} from ${b.scores.size}."
        out += Shift("Your scores", (if (abs(d) < .3) "About the same: " else if (d > 0) "You scored higher in $after: " else "You were stricter in $after: ") + nums)
    }
    val ga = a.genres.firstOrNull(); val gb = b.genres.firstOrNull()
    if (ga != null && gb != null && a.minutes > 0 && b.minutes > 0) out += Shift("Your main genre", if (ga.name == gb.name) "${ga.name} led both times." else "From ${ga.name.lowercase()} in $before to ${gb.name.lowercase()} in $after.")
    // New to you means never watched before that time, not just missing from the other one.
    val start = b.views.minOf { it.at }; val past = viewings.filter { it.at < start }.map { it.title }.toSet().mapNotNull(titles::get); val known = past.flatMap { it.genreList }.toSet()
    val new = b.genres.map { it.name }.filter { it !in known }
    if (new.isNotEmpty()) out += Shift("New genres", "You watched ${new.take(3).joinToString(" and ") { it.lowercase() }} for the first time in $after.")
    val loved = b.directors.filter { it.scored >= 2 && it.average!! >= 8 && a.directors.none { d -> d.name == it.name && d.scored >= 2 && d.average!! >= 8 } }.sortedByDescending { it.adjusted }.take(2)
    if (loved.isNotEmpty()) out += Shift("New favourites", loved.joinToString(" ") { "${it.name}: ${it.scored} films, ${oneDecimal(it.average!!)} on average." })
    val fa = a.share(a.filmMinutes); val fb = b.share(b.filmMinutes)
    if (abs(fa - fb) >= 10) out += Shift(if (fb > fa) "More films" else "More series", "Films took $fa% of your time in $before and $fb% in $after.")
    val moved = (a.genres + b.genres).map { it.name }.distinct().maxByOrNull { abs(a.part(it) - b.part(it)) }?.takeIf { abs(a.part(it) - b.part(it)) >= 10 }
    if (moved != null) out += Shift(if (b.part(moved) > a.part(moved)) "More ${moved.lowercase()}" else "Less ${moved.lowercase()}", "In $before, ${a.part(moved)}% of your titles were ${moved.lowercase()}. In $after, ${b.part(moved)}% were.")
    fun new(what: String, of: (Title) -> List<String>) { val was = past.flatMap(of).toSet(); val now = b.titles.flatMap(of).distinct().filter { it !in was }; if (now.isNotEmpty()) out += Shift("$what new to you", now.take(3).joinToString(", ") + if (now.size > 3) " and ${now.size - 3} more." else ".") }
    new("Directors") { t -> crew(t, Role.Director).map { it.name } }; new("Composers") { t -> crew(t, Role.Composer).map { it.name } }; new("Decades") { listOfNotNull(it.decade) }
    val again = b.views.count { it.score != null && isAgain(it) }
    if (again > 0) out += Shift("Where the scores come from", "Of your ${b.scores.size} scores in $after, $again ${if (again == 1) "is" else "are"} for something you had already seen. The others are for new viewings.")
    return out
}

/** One page of the yearbook. */
data class Leaf(val kicker: String, val big: String, val said: String, val t: Title? = null, val photo: String? = null, val bars: List<Triple<String, Float, String>> = emptyList(), val notes: List<Shift> = emptyList())

fun Lib.yearOf(year: Int, zone: ZoneId) = period(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), zone)

/** Empty when the year has too little in it. A page is left out when its fact isn't there. */
fun Lib.yearbook(year: Int, zone: ZoneId): List<Leaf> {
    val p = yearOf(year, zone); if (!p.enough) return emptyList()
    fun n(i: Int, one: String, many: String = one + "s") = if (i == 1) "1 $one" else "$i $many"
    val out = ArrayList<Leaf>(); val best = p.scored.firstOrNull(); val worst = p.scored.lastOrNull()
    out += Leaf("Your year in films and series", "$year", listOfNotNull(if (p.films > 0) n(p.films, "film") else null, if (p.episodes > 0) n(p.episodes, "episode") else null).joinToString(" and ") + ".", best?.first ?: p.titles.first())
    if (p.films > 0) p.views.filter { it.title[0] == 'm' }.let { v -> out += Leaf("Films", "${p.films}", "The first was ${titles[v.minBy { it.at }.title]?.name}, the latest ${titles[v.maxBy { it.at }.title]?.name}.".takeIf { p.films > 1 } ?: "${titles[v[0].title]?.name}.", titles[v.maxBy { it.at }.title]) }
    p.by.filterKeys { it[0] != 'm' }.maxByOrNull { it.value.size }?.let { (k, v) -> titles[k]?.let { t -> out += Leaf("Episodes", "${p.episodes}", "${t.name} kept you longest, with ${n(v.distinctBy { it.season to it.episode }.size, "episode")}.", t) } }
    if (p.minutes >= 60) out += Leaf("Time", clock(p.minutes / 60 * 60), "That's ${oneDecimal(p.minutes / 1440.0).removeSuffix(".0")} days in front of a screen, on ${n(p.views.distinctBy { dayOf(it.at, zone) }.size, "different day")}.")
    if (best != null) out += Leaf("Your highest score", oneDecimal(best.second), "${best.first.name}.", best.first)
    if (worst != null && p.scored.size >= 5 && worst.second < 6) out += Leaf("Your lowest score", oneDecimal(worst.second), "${worst.first.name}. They can't all be good.", worst.first)
    p.genres.firstOrNull()?.takeIf { it.minutes > 0 }?.let { g -> out += Leaf("Most-watched genre", g.name, "${clock(g.minutes)} across ${n(g.titles, "title")}.", p.titles.firstOrNull { g.name in it.genreList }) }
    p.directors.filter { it.scored >= 2 }.maxWithOrNull(compareBy({ it.adjusted }, { it.scored }))?.let { d -> out += Leaf("Favourite director", d.name, "${d.scored} films, ${oneDecimal(d.average!!)} on average.", d.best.firstOrNull()) }
    p.views.filter(::isAgain).groupBy { it.title }.maxByOrNull { it.value.size }?.let { (k, v) -> titles[k]?.let { t -> out += Leaf("Back for more", t.name, if (!t.isFilm) "You watched ${n(v.size, "episode")} again." else if (v.size == 1) "You watched it again." else "You watched it again ${v.size} times.", t) } }
    if (p.scores.size >= 5) out += Leaf("Your average", oneDecimal(p.average!!), "From ${p.scores.size} scores.")
    val per = p.views.groupBy { dayOf(it.at, zone).monthValue }
    if (per.size > 1) (1..12).map { m -> val min = per[m].orEmpty().sumOf { it.minutes }; Triple(LocalDate.of(year, m, 1).format(DateTimeFormatter.ofPattern("MMM")).take(1), min.toFloat(), clock(min)) }.let { bars ->
        val top = per.maxBy { (_, v) -> v.sumOf { it.minutes } }
        out += Leaf("Month by month", LocalDate.of(year, top.key, 1).format(DateTimeFormatter.ofPattern("MMMM")), "Your busiest month, with ${clock(top.value.sumOf { it.minutes })}.", bars = bars)
    }
    p.views.filter { it.isMemory }.maxWithOrNull(compareBy({ listOf(it.photo.orEmpty(), it.keep, it.stood, it.note).count(String::isNotEmpty) }, { it.score ?: 0.0 }))?.let { v ->
        // Something you marked as a spoiler doesn't get a big page.
        titles[v.title]?.let { t -> out += Leaf("Most memorable", t.name, listOf(v.keep, v.stood, v.note).firstOrNull { it.isNotEmpty() }?.takeIf { !v.spoiler }?.let { "\u201C${it.take(160)}\u201D" } ?: "You kept a memory of it.", t, v.photo) }
    }
    shifts(yearOf(year - 1, zone), p, "${year - 1}", "$year").takeIf { it.isNotEmpty() }?.let { out += Leaf("How your taste moved", "${year - 1} to $year", "", notes = it.take(4)) }
    return out
}

/** You wrote or kept something about it, beyond a score. */
val Viewing.isMemory get() = note.isNotEmpty() || stood.isNotEmpty() || keep.isNotEmpty() || photo != null || recommend != null

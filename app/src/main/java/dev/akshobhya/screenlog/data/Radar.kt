package dev.akshobhya.screenlog.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId

// What's coming out, what you follow, and when to remind you.

enum class How(val label: String) { Cinema("In cinemas"), Digital("Digital release"), Series("New series"), Film("Film") }

/** One release. [sure] when TMDB lists this date for your country, not just one for the whole world. */
@Serializable data class Release(val t: Title, val day: String, val how: How, val sure: Boolean)
@Serializable data class Radar(val at: Long, val region: String, val list: List<Release>)

/** A title you follow. A film keeps the day it comes out here; a series' days come from its episodes. */
@Serializable
@Entity
data class Follow(@PrimaryKey val title: String, val at: Long, val day: String? = null, val how: How = How.Film, val sure: Boolean = false, val checked: Long = 0)

enum class Soon(val label: String) { Week("Releasing this week"), Later("Coming soon"), Recent("Recently released") }

/** The three parts of the page. They follow today's date, also when the list was loaded yesterday. */
fun soon(list: List<Release>, today: LocalDate): Map<Soon, List<Release>> = list.mapNotNull { r -> date(r.day)?.let { it to r } }.sortedBy { it.first }.groupBy({ (d, _) ->
    if (d < today) Soon.Recent else if (d < today.plusDays(7)) Soon.Week else Soon.Later
}, { it.second }).let { m -> Soon.entries.mapNotNull { s -> m[s]?.let { s to if (s == Soon.Recent) it.reversed() else it } }.toMap() }

/** The next day something you follow comes out, or the day it did. */
fun Lib.comesOut(f: Follow, today: LocalDate): LocalDate? {
    val days = if (f.title[0] == 'm') listOfNotNull(date(f.day)) else episodes[f.title].orEmpty().filter { it.season > 0 }.mapNotNull { date(it.aired) }.ifEmpty { listOfNotNull(date(titles[f.title]?.released)) }.sorted()
    return days.firstOrNull { it >= today } ?: days.lastOrNull()
}

data class Reminder(val at: Long, val id: Int, val title: String, val text: String, val go: String)

/** Everything to remind you of from [now] on, soonest first. */
fun Lib.reminders(now: Long, zone: ZoneId): List<Reminder> {
    val today = dayOf(now, zone)
    fun at(d: LocalDate, minute: Int) = d.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone).toInstant().toEpochMilli()
    val evenings = plans.filter { it.remind }.mapNotNull { p ->
        val items = planned[p.id].orEmpty(); val first = items.firstNotNullOfOrNull { titles[it.title] } ?: return@mapNotNull null
        val more = items.map { it.title }.distinct().size - 1; val length = span(p, items)
        Reminder(
            at(LocalDate.ofEpochDay(p.day), p.minute?.minus(30) ?: (18 * 60)), "p${p.id}".hashCode(), p.name.ifEmpty { first.name + if (more > 0) " and $more more" else "" },
            (p.minute?.let { "Starts at ${hhmm(it)}" } ?: "Planned for tonight") + if (length > 0) ", ${clock(length)}" else "", "marathon/${p.id}",
        )
    }
    val releases = follows.values.mapNotNull { f ->
        val t = titles[f.title] ?: return@mapNotNull null; val d = comesOut(f, if (at(today, 9 * 60) > now) today else today.plusDays(1)) ?: return@mapNotNull null
        Reminder(at(d, 9 * 60), f.title.hashCode(), t.name, if (!t.isFilm) "A new episode is out today" else if (!f.sure) "Should come out today, by an estimated date" else if (f.how == How.Cinema) "In cinemas today" else "Out today", "title/none/${t.key}")
    }
    return (evenings + releases).filter { it.at > now }.sortedBy { it.at }
}

/** One title of an evening, in minutes counted from the start of its day. */
data class Slot(val item: PlanItem, val from: Int, val to: Int, val known: Boolean)

fun Lib.schedule(p: Plan, items: List<PlanItem>): List<Slot> {
    var at = p.minute ?: 0
    return items.map { i -> val m = length(i); Slot(i, at, at + (m ?: 0), m != null).also { at = it.to + p.gap } }
}

/** Everything in a plan, with its breaks. */
fun Lib.span(plan: Plan, items: List<PlanItem>): Int = items.sumOf { length(it) ?: 0 } + plan.gap * (items.size - 1).coerceAtLeast(0)

/** Minutes past the time you have to stop; below 0 is time to spare. A stop before the start means the next morning. */
fun Lib.over(p: Plan, items: List<PlanItem>): Int? {
    val from = p.minute ?: return null; val stop = p.until ?: return null
    return from + span(p, items) - if (stop <= from) stop + 1440 else stop
}

fun hhmm(minute: Int): String = "%02d:%02d".format(minute / 60 % 24, minute % 60)

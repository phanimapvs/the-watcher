package dev.akshobhya.screenlog.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// Collections that follow rules. A rule can only be one of these traits, one of its operators and a checked value; nothing here ever becomes SQL.

enum class Op(val label: String) {
    Is("is"), IsNot("is not"), Below("below"), AtMost("at most"), Equal("exactly"), AtLeast("at least"), Above("above"), Within("in the last"), Before("not in the last")
}
enum class Shape { Pick, Person, World, Number, Days }

private val EITHER = listOf(Op.Is, Op.IsNot); private val NUMBERS = listOf(Op.Below, Op.AtMost, Op.Equal, Op.AtLeast, Op.Above); private val DAYS = listOf(Op.Within, Op.Before)

enum class Trait(val label: String, val group: String, val shape: Shape, val range: ClosedFloatingPointRange<Double> = 0.0..0.0, val role: Role? = null) {
    Kind("Type", "The title", Shape.Pick), Genre("Genre", "The title", Shape.Pick), Year("Release year", "The title", Shape.Number, 1870.0..2200.0), /** An episode's, for a series. */ Length("Length", "The title", Shape.Number, 1.0..1000.0),
    Language("Original language", "The title", Shape.Pick), Country("Country", "The title", Shape.Pick),
    State("Status", "You and the title", Shape.Pick), Score("Your score", "You and the title", Shape.Number, 0.0..10.0), Rewatches("Times rewatched", "You and the title", Shape.Number, 0.0..1000.0), PastYear("Viewings in the past year", "You and the title", Shape.Number, 0.0..10_000.0),
    Watched("Last watched", "You and the title", Shape.Days, 1.0..36_500.0), Added("Added", "You and the title", Shape.Days, 1.0..36_500.0), Mood("Mood you gave it", "You and the title", Shape.Pick), Personal("Your taste", "You and the title", Shape.Pick),
    Director("Director", "People", Shape.Person, role = Role.Director), Actor("Actor", "People", Shape.Person, role = Role.Actor), Composer("Composer", "People", Shape.Person, role = Role.Composer), Writer("Writer", "People", Shape.Person, role = Role.Writer), Camera("Cinematographer", "People", Shape.Person, role = Role.Camera),
    Streaming("Streaming", "Where", Shape.Pick), World("Universe", "Where", Shape.World);

    val ops get() = when (shape) { Shape.Number -> NUMBERS; Shape.Days -> DAYS; else -> EITHER }
}

/** A choice, with its name so it can still be read when the person or universe is no longer on the phone. */
@Serializable data class Choose(val id: String, val name: String)

@Serializable
data class Rule(val trait: Trait, val op: Op, val picks: List<Choose> = emptyList(), val number: Double? = null) {
    val valid get() = op in trait.ops && if (trait.shape == Shape.Number || trait.shape == Shape.Days) number != null && number in trait.range else picks.size in 1..20 && picks.all { it.id.length in 1..100 && it.name.length <= 200 }
    fun say(): String {
        val what = when {
            number == null -> picks.joinToString(" or ") { p -> if (p.id == "followed" || trait.shape == Shape.Pick && trait != Trait.Language && p.id.all { it in 'a'..'z' }) p.name.replaceFirstChar { it.lowercase() } else p.name }
            trait == Trait.Length -> clock(number.toInt())
            trait.shape == Shape.Days -> days(number.toInt())
            else -> number.toString().removeSuffix(".0")
        }
        return "${trait.label} ${op.label} $what"
    }
}
fun days(n: Int) = when { n % 365 == 0 -> (n / 365).let { if (it == 1) "year" else "$it years" }; n % 30 == 0 -> (n / 30).let { if (it == 1) "month" else "$it months" }; n == 1 -> "day"; else -> "$n days" }

/** One condition, or a few that belong together. [all]: every one has to be true; otherwise one is enough. */
@Serializable data class Part(val rules: List<Rule>, val all: Boolean = false)

/** [wide] also looks at universes and the work of people you follow, not only at your library. */
@Serializable
data class RuleSet(val parts: List<Part>, val all: Boolean = true, val wide: Boolean = false, val v: Int = 1) {
    val valid get() = v == 1 && parts.size in 1..15 && parts.all { p -> p.rules.size in 1..10 && p.rules.all { it.valid } }
    fun say(): String = parts.joinToString(if (all) ", and " else ", or ") { p -> p.rules.joinToString(if (p.all) " and " else " or ") { it.say() }.let { if (p.rules.size > 1 && parts.size > 1) "($it)" else it } }
    fun toJson(): String = Json.encodeToString(this)
}
fun rules(vararg r: Rule, wide: Boolean = false) = RuleSet(r.map { Part(listOf(it)) }, wide = wide)

enum class Sort(val label: String) { Newest("Recently released"), Oldest("Oldest release"), Best("Highest score"), Short("Shortest"), Long("Longest"), Added("Recently added") }

/** [rules] is a [RuleSet] as JSON, with its version inside. [changed] is when you last changed them. */
@Serializable
@Entity
data class Smart(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val about: String = "", val rules: String, val sort: Sort = Sort.Added, val pinned: Boolean = false, val cover: String? = null, val place: Int = 0, val at: Long, val changed: Long = at) {
    /** Null when a newer version of the app made it, or the rules are damaged: then it matches nothing, never everything. */
    fun read(): RuleSet? = readRules(rules)
}
fun readRules(json: String): RuleSet? = runCatching { Json.decodeFromString<RuleSet>(json) }.getOrNull()?.takeIf { it.valid }

/** [unsure]: titles that might match, but something the rules ask about isn't known. */
class Matches(val titles: List<Title>, val unsure: Int)

/** Streaming services change their lists; after this many days the app no longer relies on what it last heard. */
const val STREAMING_DAYS = 45L
fun Title.streamingKnown(now: Long) = fetchedAt > 0 && now - fetchedAt < STREAMING_DAYS * DAY

/** What fits [r]. Kept for as long as nothing in the library changes, so going back to a page doesn't look again. */
fun Lib.find(r: RuleSet, services: Set<String>, today: LocalDate): Matches = found.getOrPut(Triple(r, services, today)) { Judge(this, services, today).match(r) }

/** Checks titles against rules. The answer is yes, no, or null for "not known", and not known never counts as a match. */
class Judge(private val l: Lib, private val services: Set<String>, private val today: LocalDate, private val now: Long = System.currentTimeMillis(), private val zone: ZoneId = ZoneId.systemDefault()) {
    private val favourites by lazy { l.map.favourites(l.map.genres).take(3).map { it.name }.toSet() }

    fun match(s: RuleSet): Matches {
        var unsure = 0
        val yes = (if (s.wide) l.titles.values else l.library).filter { t -> val r = test(s, t); if (r == null) unsure++; r == true }
        return Matches(yes, unsure)
    }
    fun test(s: RuleSet, t: Title): Boolean? = join(s.all, s.parts.map { p -> join(p.all, p.rules.map { test(it, t) }) })

    private fun join(all: Boolean, r: List<Boolean?>): Boolean? = if (all) { if (false in r) false else if (null in r) null else true } else if (true in r) true else if (null in r) null else false

    fun test(r: Rule, t: Title): Boolean? = when (r.trait.shape) {
        Shape.Number -> number(r.trait, t)?.let { n -> val x = r.number!!; when (r.op) { Op.Below -> n < x; Op.AtMost -> n <= x; Op.Equal -> n == x; Op.AtLeast -> n >= x; else -> n > x } }
        Shape.Days -> (if (r.trait == Trait.Watched) l.seen[t.key]?.maxOf { it.at } else l.added(t).takeIf { it > 0 })?.let { at -> (dayOf(at, zone) > today.minusDays(r.number!!.toLong())) == (r.op == Op.Within) }
        else -> picked(r, t)?.let { it == (r.op == Op.Is) }
    }

    private fun number(x: Trait, t: Title): Double? = when (x) {
        Trait.Year -> t.year?.toDoubleOrNull()
        Trait.Length -> t.minutes?.toDouble()
        Trait.Score -> l.score(t.key)
        Trait.Rewatches -> l.seen[t.key].orEmpty().let { v -> v.size - v.distinctBy { it.season to it.episode }.size + v.count { it.before } }.toDouble()
        else -> l.seen[t.key].orEmpty().count { dayOf(it.at, zone) > today.minusDays(365) }.toDouble()
    }

    private fun picked(r: Rule, t: Title): Boolean? {
        val ids = r.picks.map { it.id }
        val has: Set<String> = when (r.trait) {
            Trait.Kind -> setOf(if (t.isFilm) "film" else "series")
            Trait.Genre -> t.genreList.toSet().ifEmpty { return null }
            Trait.Language -> setOf(t.language.orEmpty().ifEmpty { return null })
            Trait.Country -> t.country.split('|').filter { it.isNotEmpty() }.toSet().ifEmpty { return null }
            Trait.State -> states(t)
            Trait.Mood -> l.rated[t.key].orEmpty().flatMap { it.mood.split('|') }.filter { it.isNotEmpty() }.toSet().ifEmpty { return null }
            Trait.Personal -> {
                if ("favourite" in ids && (favourites.isEmpty() || t.genres.isEmpty())) return if (ids.size == 1) null else picked(r.copy(picks = r.picks.filter { it.id != "favourite" }), t).let { if (it == true) true else null }
                setOfNotNull("favourite".takeIf { t.genreList.any { it in favourites } }, "top".takeIf { (l.score(t.key) ?: 0.0) >= 8 }, "noted".takeIf { l.rated[t.key].orEmpty().any { it.note.isNotEmpty() } || l.seen[t.key].orEmpty().any { it.note.isNotEmpty() || it.keep.isNotEmpty() } })
            }
            Trait.Streaming -> {
                val known = t.streamingKnown(now)
                if (!known) return if (ids == listOf("unknown") || r.op == Op.Is && "unknown" in ids) true else null
                val on = t.watchOn.split('|').filter { it.isNotEmpty() }.toSet(); if ("mine" in ids && services.isEmpty()) return null
                if (on.any { it in services }) on + "mine" else on
            }
            Trait.World -> l.universesOf[t.key].orEmpty().let { u -> if (u.any { l.universes[it]?.followed != null }) u.toSet() + "followed" else u.toSet() }
            else -> {
                // Pages saved before the app kept people have names only.
                val known = l.creditsOn[t.key].orEmpty().filter { it.role == r.trait.role }.map { "${it.person}" }
                if (ids.any { it in known }) return true
                val names = when (r.trait) { Trait.Director -> listOf(t.director); Trait.Actor -> t.cast.split('|'); else -> emptyList() }.filter { it.isNotEmpty() }
                if (r.picks.any { p -> names.any { it.equals(p.name, true) } }) return true
                // A title known from someone's filmography lists only that person, so nobody else can be ruled out.
                if (t.fetchedAt == 0L || known.isEmpty() && names.isEmpty()) return null
                return false
            }
        }
        return ids.any { it in has }
    }

    private fun states(t: Title): Set<String> {
        val s = l.status(t.key); val seen = t.key in l.seen
        return setOfNotNull("unseen".takeIf { !seen }, "seen".takeIf { seen && (t.isFilm || l.finished(t, today)) }, "watching".takeIf { s == Status.Watching }, "paused".takeIf { s == Status.Paused }, "dropped".takeIf { s == Status.Dropped }, "listed".takeIf { t.listedAt != null })
    }
}

fun Lib.sorted(list: List<Title>, by: Sort): List<Title> = when (by) {
    // What isn't known goes last, whichever way the list runs.
    Sort.Newest -> list.sortedWith(compareByDescending<Title> { it.released ?: "" }.thenBy { it.name })
    Sort.Oldest -> list.sortedWith(compareBy<Title> { it.released ?: "9999" }.thenBy { it.name })
    Sort.Best -> list.sortedWith(compareByDescending<Title> { score(it.key) ?: -1.0 }.thenBy { it.name })
    Sort.Short -> list.sortedWith(compareBy<Title> { it.minutes ?: Int.MAX_VALUE }.thenBy { it.name })
    Sort.Long -> list.sortedWith(compareByDescending<Title> { it.minutes ?: 0 }.thenBy { it.name })
    Sort.Added -> list.sortedWith(compareByDescending<Title> { added(it) }.thenBy { it.name })
}

val STATES = listOf(Choose("unseen", "Not watched"), Choose("seen", "Watched"), Choose("watching", "Watching"), Choose("paused", "Paused"), Choose("dropped", "Dropped"), Choose("listed", "On To watch"))
val KINDS = listOf(Choose("film", "Film"), Choose("series", "Series"))
val MOODS = listOf("Tense", "Beautiful", "Moving", "Funny", "Slow", "Scary")

fun languageName(code: String): String = Locale(code).getDisplayLanguage(Locale.ENGLISH).ifEmpty { code }
fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.ENGLISH).ifEmpty { code }

/** What you can choose for a trait: what your titles have, most common first. */
fun Lib.choices(x: Trait, services: Set<String>): List<Choose> {
    fun common(of: (Title) -> List<String>, name: (String) -> String = { it }) = titles.values.flatMap(of).filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { Choose(it.key, name(it.key)) }
    return when (x) {
        Trait.Kind -> KINDS
        Trait.Genre -> common({ it.genreList })
        Trait.Language -> common({ listOfNotNull(it.language) }, ::languageName)
        Trait.Country -> common({ it.country.split('|') }, ::countryName)
        Trait.State -> STATES
        Trait.Mood -> MOODS.map { Choose(it, it) }
        Trait.Personal -> listOf(Choose("favourite", "A genre you score highest"), Choose("top", "Scored 8 or more"), Choose("noted", "Has your notes"))
        Trait.Streaming -> listOf(Choose("mine", "One of my services")) + (services.map { Choose(it, it) } + common({ it.watchOn.split('|') })).distinct().take(25) + Choose("unknown", "Not known or out of date")
        Trait.World -> listOf(Choose("followed", "Any you follow")) + universes.values.sortedWith(compareBy({ it.followed == null }, { it.name })).map { Choose(it.id, it.name) }
        else -> {
            val on = titles.values.flatMap { t -> creditsOn[t.key].orEmpty().filter { it.role == x.role } }.groupingBy { it.person }.eachCount()
            on.entries.mapNotNull { (id, n) -> artists[id]?.let { it to n } }.sortedWith(compareBy({ it.first.id !in fans }, { -it.second }, { it.first.name })).map { Choose("${it.first.id}", it.first.name) }
        }
    }
}

/** Starting points for a new collection. */
val STARTERS: List<Pair<String, RuleSet>> = listOf(
    "Short weekend watches" to rules(Rule(Trait.Kind, Op.Is, KINDS.take(1)), Rule(Trait.Length, Op.Below, number = 100.0), Rule(Trait.State, Op.Is, STATES.take(1))),
    "Loved, time to see again" to rules(Rule(Trait.Score, Op.AtLeast, number = 8.0), Rule(Trait.Watched, Op.Before, number = 365.0)),
    "Unfinished series" to rules(Rule(Trait.Kind, Op.Is, KINDS.drop(1)), Rule(Trait.State, Op.Is, STATES.slice(2..3))),
    "Saved long ago" to rules(Rule(Trait.State, Op.Is, listOf(STATES[5])), Rule(Trait.State, Op.Is, STATES.take(1)), Rule(Trait.Added, Op.Before, number = 180.0)),
    "On my services, not seen" to rules(Rule(Trait.Streaming, Op.Is, listOf(Choose("mine", "One of my services"))), Rule(Trait.State, Op.Is, STATES.take(1))),
)

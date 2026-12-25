package dev.akshobhya.screenlog.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate

// The people who make films and series, what they worked on, and who you follow.

enum class Role(val label: String, val many: String) {
    Director("Director", "Directors"), Actor("Actor", "Actors"), Composer("Composer", "Composers"), Writer("Writer", "Writers"), Camera("Cinematographer", "Cinematographers"), Producer("Producer", "Producers")
}

/** Someone by their TMDB number, so nobody is here twice. */
@Serializable
@Entity
data class Artist(
    @PrimaryKey val id: Int, val name: String, val photo: String? = null, /** TMDB's department they're known for. */ val dept: String = "", val about: String = "",
    /** 0 until their own page and filmography have been loaded. */
    val fetchedAt: Long = 0,
)

/** What someone did on a title. [job] is TMDB's own wording, [part] the character an actor plays. */
@Entity(primaryKeys = ["person", "title", "role"], indices = [Index("title")])
data class Credit(val person: Int, val title: String, val role: Role, @ColumnInfo(defaultValue = "") val job: String = "", @ColumnInfo(defaultValue = "") val part: String = "", /** Place in the credits. */ @ColumnInfo(defaultValue = "999") val place: Int = 999)

/** Someone you follow. [checked] is 0 until their filmography is known, so nothing in that first load counts as news. */
@Serializable
@Entity
data class Fan(@PrimaryKey val person: Int, val at: Long, val notify: Boolean = true, val checked: Long = 0)

/** Someone's page as TMDB has it now. */
class Filmography(val artist: Artist, val titles: List<Title>, val credits: List<Credit>)

fun roleOf(dept: String): Role? = when (dept) { "Acting" -> Role.Actor; "Directing" -> Role.Director; "Writing", "Creator" -> Role.Writer; "Camera" -> Role.Camera; "Production" -> Role.Producer; else -> null }

private val INDIAN = setOf("hi", "ta", "te", "ml", "kn", "bn", "mr", "pa", "gu", "or", "as")
private val COMPOSER = setOf("original music composer", "composer", "music", "music composer", "co-composer")
private val WRITER = setOf("writer", "screenplay", "story", "author", "novel", "teleplay", "co-writer", "original story", "creator", "book", "dialogue")

/** Which of our roles a crew job is, or null for jobs the app doesn't show. */
fun roleOf(job: String, language: String?): Role? = when (job.lowercase()) {
    "director", "co-director" -> Role.Director
    in COMPOSER -> Role.Composer
    // In Indian cinema the music director writes the music; elsewhere they lead or choose it.
    "music director" -> Role.Composer.takeIf { language in INDIAN }
    in WRITER -> Role.Writer
    "director of photography", "cinematography", "cinematographer" -> Role.Camera
    "producer", "executive producer", "co-producer" -> Role.Producer
    else -> null
}

/** How sure a release is. TMDB doesn't say whether a title without a date was announced. */
enum class Due { Out, Dated, Undated }
fun Title.due(today: LocalDate): Due = date(released).let { d -> if (d != null) if (d <= today) Due.Out else Due.Dated else if (year?.toIntOrNull()?.let { it < today.year } == true) Due.Out else Due.Undated }

/** A title someone worked on, and everything they did there. */
data class Work(val t: Title, val credits: List<Credit>) {
    val said get() = credits.sortedBy { it.role }.joinToString(", ") { if (it.role == Role.Actor) it.part.ifEmpty { "Actor" } else it.job.ifEmpty { it.role.label } }
}

/** Latest first; what has no date yet comes before everything else. */
fun Lib.worksOf(person: Int): List<Work> = creditsOf[person].orEmpty().groupBy { it.title }.mapNotNull { (k, c) -> titles[k]?.let { Work(it, c) } }
    .sortedWith(compareByDescending<Work> { it.t.released ?: "9999" }.thenBy { it.t.name })

/** What someone is known for, or else what they did most often. TMDB has no department for composers, only "Sound". */
fun Lib.mainRole(a: Artist): Role? = roleOf(a.dept) ?: creditsOf[a.id].orEmpty().groupingBy { it.role }.eachCount().maxByOrNull { it.value }?.key

/** Your history with someone's titles. The scores are yours for those titles, never for the person. */
class Record(val seen: List<Title>, val left: List<Title>, val scored: List<Pair<Title, Double>>, val viewings: Int, val minutes: Int) {
    val average = if (scored.isEmpty()) null else scored.map { it.second }.average()
}

fun Lib.recordOf(works: List<Work>, today: LocalDate): Record {
    val (seen, rest) = works.map { it.t }.partition { it.key in this.seen }; val views = seen.flatMap { this.seen.getValue(it.key) }
    return Record(seen, rest.filter { it.due(today) == Due.Out }, works.mapNotNull { w -> score(w.t.key)?.let { w.t to it } }.sortedByDescending { it.second }, views.size, views.sumOf { it.minutes })
}

/** The people on a title's page: the ones who made it, then the cast. */
fun Lib.peopleOf(title: String): List<Pair<Artist, List<Credit>>> = creditsOn[title].orEmpty().filter { it.role != Role.Producer }.groupBy { it.person }
    .mapNotNull { (id, c) -> artists[id]?.let { it to c.sortedBy { x -> x.role } } }
    .sortedWith(compareBy({ (_, c) -> when (c[0].role) { Role.Director -> 0; Role.Actor -> 2; else -> 1 } }, { (_, c) -> c.minOf { it.place } }))

/** Projects of someone you follow that weren't on record before. Old films added to TMDB late aren't news. */
fun news(known: Set<String>, now: Filmography, today: LocalDate): List<Title> = now.titles.filter { t -> t.key !in known && (t.due(today) != Due.Out || date(t.released)?.let { it > today.minusDays(60) } == true) }

/** One new project, and everyone you follow who is on it. */
data class News(val t: Title, val who: List<String>) {
    /** A credit never means that something is out, so this only says what TMDB lists. */
    fun text(today: LocalDate): String = "New on TMDB for ${who.joinToString(" and ")}. " + when (t.due(today)) {
        Due.Undated -> "No release date yet"; Due.Dated -> "Listed for ${date(t.released)!!.format(DAY_MONTH_YEAR)}"; Due.Out -> "Listed as released ${date(t.released)?.format(DAY_MONTH_YEAR) ?: t.year}"
    }
}
val DAY_MONTH_YEAR: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")

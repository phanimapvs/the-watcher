package dev.akshobhya.screenlog.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate

// Worlds that several films and series share, and your way through them.

/** Raise it whenever assets/universes.json changes. */
const val SEED = 2

/** Who says that a title belongs somewhere. */
enum class From(val label: String) { Wikidata("Wikidata"), Tmdb("TMDB's collection"), Mine("you") }

enum class Relation(val label: String) {
    Original("Original"), Sequel("Sequel"), Prequel("Prequel"), SpinOff("Spin-off"), Reboot("Reboot"), Crossover("Crossover"), Adaptation("Adaptation"), Shared("Shared universe"), Other("Other")
}

/** The built-in ones have a name as [id], a TMDB collection "c" and its number, your own "u" and the time you made it. */
@Serializable
@Entity
data class Universe(
    @PrimaryKey val id: String, val name: String, val category: String = "", val about: String = "", val poster: String? = null, val backdrop: String? = null, val source: From = From.Mine,
    /** Who the story order comes from; empty when nobody has confirmed one. */
    val storyBy: String = "", val fetchedAt: Long = 0, val followed: Long? = null, val opened: Long? = null,
    /** Built-in ones you removed. They stay here so an update of the list doesn't bring them back. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)

/** [story] is its place in the story, only when a source gives one. [place] is its place in your own order. */
@Serializable
@Entity(primaryKeys = ["universe", "title"], indices = [Index("title")])
data class UniverseItem(val universe: String, val title: String, val source: From = From.Mine, @ColumnInfo(defaultValue = "Shared") val relation: Relation = Relation.Shared, val story: Int? = null, val place: Int? = null)

@Serializable class SeedTitle(val key: String, val name: String, val released: String, val story: Int? = null)
@Serializable class Seed(val id: String, val name: String, val category: String, val about: String, val storyBy: String = "", val titles: List<SeedTitle>)

enum class Order(val label: String, val hint: String) {
    Release("Release", "By the day each came out"),
    Story("Story", "By when it happens"),
    Next("Recommended", "What you haven't seen yet, oldest first"),
    Mine("My order", "Drag titles into the order you like"),
}

data class Member(val t: Title, val item: UniverseItem)

private val byRelease = compareBy<Member>({ it.t.released ?: "9999" }, { it.t.name })
fun Lib.members(universe: String): List<Member> = inUniverse[universe].orEmpty().mapNotNull { i -> titles[i.title]?.let { Member(it, i) } }.sortedWith(byRelease)

/** In parts: only the story order has a second one, for titles whose place in the story nobody has confirmed. */
fun Lib.inOrder(all: List<Member>, by: Order, today: LocalDate): Pair<List<Member>, List<Member>> = when (by) {
    Order.Release -> all.sortedWith(byRelease) to emptyList()
    Order.Story -> all.partition { it.item.story != null }.let { (sure, rest) -> sure.sortedBy { it.item.story } to rest.sortedWith(byRelease) }
    Order.Next -> all.filter { !finished(it.t, today) }.sortedWith(compareBy<Member> { it.t.due(today) }.then(byRelease)) to emptyList()
    Order.Mine -> all.sortedWith(compareBy<Member> { it.item.place ?: Int.MAX_VALUE }.then(byRelease)) to emptyList()
}

/** A film you've seen, or a series with nothing left that has aired. */
fun Lib.finished(t: Title, today: LocalDate): Boolean = t.key in seen && (t.isFilm || episodes[t.key].orEmpty().let { airedEpisodes(it, today).isNotEmpty() && unseen(it, seen.getValue(t.key), today).isEmpty() })

/** Counts what is out; [soon] are the ones still to come. */
data class Progress(val films: Int, val filmsSeen: Int, val series: Int, val seriesSeen: Int, val soon: Int) {
    val total = films + series; val seen = filmsSeen + seriesSeen; val left = total - seen
    /** Rounded down, so 100 always means all of it. */
    val percent = if (total == 0) 0 else seen * 100 / total
    val part = if (total == 0) 0f else seen / total.toFloat()
}

fun Lib.progress(all: List<Member>, today: LocalDate): Progress {
    val (out, soon) = all.partition { it.t.due(today) == Due.Out }; val (films, series) = out.partition { it.t.isFilm }
    return Progress(films.size, films.count { finished(it.t, today) }, series.size, series.count { finished(it.t, today) }, soon.size)
}

/** A character, the titles they're in and who plays them. */
data class Figure(val name: String, val titles: List<Title>, val actors: List<Artist>)

/** Characters from the cast lists that are saved. Someone has to play them twice, or two unrelated "Guard"s would look like one person. */
fun Lib.figures(all: List<Member>): List<Figure> {
    val cast = all.flatMap { m -> creditsOn[m.t.key].orEmpty().filter { it.role == Role.Actor }.flatMap { c -> listOf(plainPart(c.part)).filter { it.isNotEmpty() }.map { Triple(it, m.t, c.person) } } }
    return cast.groupBy { it.first }.filterValues { rows -> rows.groupBy { it.third }.values.any { r -> r.distinctBy { it.second.key }.size > 1 } }
        .map { (name, rows) -> Figure(name, rows.map { it.second }.distinctBy { it.key }, rows.groupingBy { it.third }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { artists[it.key] }) }.sortedByDescending { it.titles.size }
}

/** "Tony Stark / Iron Man (voice)" and "Tony Stark" are the same character. Nobody plays a character called "Self". */
fun plainPart(part: String): String = part.replace(Regex("\\(.*?\\)"), "").substringBefore('/').trim().takeUnless { it.equals("self", true) || it.startsWith("self ", true) || it.equals("himself", true) || it.equals("herself", true) }.orEmpty()

/** Film series in your library that have no page of their own yet: the collection's number, its name and your titles from it. */
fun Lib.unopened(): List<Triple<Int, String, List<Title>>> = library.filter { it.collection != null && "c${it.collection}" !in universes && it.key !in universesOf }.groupBy { it.collection!! }.map { (n, t) -> Triple(n, t[0].collectionName, t) }.sortedByDescending { it.third.size }

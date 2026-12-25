package dev.akshobhya.screenlog.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

// Your data in and out of the app. A copy never holds the TMDB key: it isn't in the library, and there is no field for it here.

/** Everything you've saved. */
@Serializable
data class Copy(
    val format: String = FORMAT, val version: Int = 1, val at: Long = 0,
    val titles: List<Title> = emptyList(), val episodes: List<Episode> = emptyList(), val viewings: List<Viewing> = emptyList(), val ratings: List<Rating> = emptyList(),
    val tracks: List<Track> = emptyList(), val sittings: List<Sitting> = emptyList(), val shelves: List<Shelf> = emptyList(), val items: List<ShelfItem> = emptyList(),
    val plans: List<Plan> = emptyList(), val planned: List<PlanItem> = emptyList(), val follows: List<Follow> = emptyList(), val choices: Choices? = null,
    val people: List<Artist> = emptyList(), val fans: List<Fan> = emptyList(), val universes: List<Universe> = emptyList(), val members: List<UniverseItem> = emptyList(), val smarts: List<Smart> = emptyList(),
) { companion object { const val FORMAT = "the-watcher" } }

@Serializable data class Choices(val theme: String, val careful: Boolean, val services: Set<String>, val pace: Int, val evening: Int)

class BadFile(message: String) : Exception(message)

private val copies = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true; coerceInputValues = true }
fun Copy.toJson(): String = copies.encodeToString(this)

private val KEY = Regex("[mt]\\d{1,9}")
private val UNIVERSE = Regex("[a-z0-9-]{1,40}"); private val COLLECTION = Regex("c\\d{1,9}")
/** Universes with something of yours in them: made or followed by you, with titles you added or in your own order. The rest comes back by itself. */
fun Lib.keptUniverses() = universes.values.filter { u -> u.source == From.Mine || u.followed != null || inUniverse[u.id].orEmpty().any { it.place != null || it.source == From.Mine } }
val PHOTO = Regex("[0-9a-f-]{36}\\.jpg")
/** 1900 up to tomorrow: a little room for a phone in another time zone. */
private fun sane(at: Long) = at in -2_208_988_800_000L..System.currentTimeMillis() + DAY

/** Android can't read back a row of 2 MB, and would then fail at every start. Nothing real comes near this. */
private fun <T> List<T>.fit() = filter { it.toString().length < 200_000 }
private fun minutes(n: Int?) = n?.takeIf { it in 1..6000 }

/** Reads a copy, leaving out anything damaged. The list says what was left out. */
fun readCopy(text: String): Pair<Copy, List<String>> {
    val c = try { copies.decodeFromString<Copy>(text) } catch (e: SerializationException) { throw BadFile("This file is damaged, or isn't a copy made by The Watcher.") } catch (e: IllegalArgumentException) { throw BadFile("This file is damaged, or isn't a copy made by The Watcher.") }
    if (c.format != Copy.FORMAT || (c.at == 0L && c.titles.isEmpty())) throw BadFile("This isn't a copy made by The Watcher.")
    if (c.version > 1) throw BadFile("This copy was made by a newer version of The Watcher. Update the app first.")
    val titles = c.titles.fit().filter { KEY.matches(it.key) && it.name.isNotBlank() }.distinctBy { it.key }.map { it.copy(minutes = minutes(it.minutes)) }; val known = titles.mapTo(HashSet()) { it.key }
    val views = c.viewings.fit().filter { it.title in known && sane(it.at) && (it.score ?: 0.0) in 0.0..10.0 && it.minutes in 0..6000 && it.season >= 0 && it.episode >= 0 }.map { v -> v.copy(photo = v.photo?.takeIf(PHOTO::matches)) }
    val wrong = listOfNotNull((c.titles.size - titles.size).takeIf { it > 0 }?.let { "$it titles are damaged" }, (c.viewings.size - views.size).takeIf { it > 0 }?.let { "$it viewings are damaged" })
    val shelves = c.shelves.fit(); val onShelves = shelves.map { it.id }.toSet()
    // Up to the year 2243. A day that doesn't exist would stop the reminders, and with them the app.
    val plans = c.plans.fit().filter { it.day in 0..100_000 && (it.minute ?: 0) in 0..1439 && (it.until ?: 0) in 0..1439 && it.gap in 0..1440 }; val planned = plans.map { it.id }.toSet()
    val people = c.people.fit().filter { it.id > 0 && it.name.isNotBlank() }.distinctBy { it.id }; val met = people.map { it.id }.toSet()
    val worlds = c.universes.fit().filter { (if (it.source == From.Tmdb) COLLECTION else UNIVERSE).matches(it.id) && it.name.isNotBlank() }.distinctBy { it.id }; val where = worlds.map { it.id }.toSet()
    return c.copy(
        people = people, fans = c.fans.filter { it.person in met }.distinctBy { it.person }, universes = worlds, members = c.members.filter { it.universe in where && it.title in known }.distinctBy { it.universe to it.title },
        titles = titles, viewings = views, episodes = c.episodes.fit().filter { it.show in known }.distinctBy { Triple(it.show, it.season, it.number) }.map { it.copy(minutes = minutes(it.minutes)) }, ratings = c.ratings.fit().filter { it.title in known && (it.score ?: 0.0) in 0.0..10.0 },
        tracks = c.tracks.filter { it.title in known }, sittings = c.sittings.filter { it.title in known && it.minute in 0..6000 }, shelves = shelves, items = c.items.filter { it.title in known && it.shelf in onShelves },
        plans = plans, planned = c.planned.filter { it.title in known && it.plan in planned }, follows = c.follows.filter { it.title in known }, smarts = c.smarts.fit().filter { it.name.isNotBlank() && it.read() != null },
    ) to wrong
}

// The spreadsheet of viewings.

private val COLUMNS = listOf("Date", "Time", "Offset", "Title", "Year", "Type", "Season", "Episode", "Episode name", "Score", "Rewatch", "Mood", "Note", "Has spoilers", "What stood out", "What I'll remember", "Recommend", "Minutes", "TMDB")
/** A spreadsheet takes a cell that starts like this for a formula. An apostrophe in front makes it words; [said] takes it away again. */
private val FORMULA = Regex("^'*[=+@-]")
private fun words(s: String) = if (FORMULA.containsMatchIn(s)) "'$s" else s
private fun said(s: String) = if (s.startsWith("'") && FORMULA.containsMatchIn(s)) s.drop(1) else s
private fun cell(s: String) = if (s.any { it in "\",\n\r;" }) "\"" + s.replace("\"", "\"\"") + "\"" else s

fun Lib.toCsv(zone: ZoneId): String = viewings.sortedBy { it.at }.mapNotNull { v ->
    val t = titles[v.title] ?: return@mapNotNull null; val at = Instant.ofEpochMilli(v.at).atZone(zone); val yes = { b: Boolean? -> when (b) { true -> "Yes"; false -> "No"; null -> "" } }
    listOf(
        at.toLocalDate().toString(), at.format(DateTimeFormatter.ofPattern("HH:mm:ss")), at.offset.id.replace("Z", "+00:00"), words(t.name), t.year.orEmpty(), if (t.isFilm) "Film" else "Series", if (t.isFilm) "" else "${v.season}", if (t.isFilm) "" else "${v.episode}",
        if (t.isFilm) "" else episodes[v.title].orEmpty().firstOrNull { it.season == v.season && it.number == v.episode }?.name.orEmpty().let(::words), v.score?.toString().orEmpty(), yes(isAgain(v)), v.mood.replace("|", ", "), words(v.note), yes(v.spoiler), words(v.stood), words(v.keep), yes(v.recommend), "${v.minutes}", v.title,
    ).joinToString(",") { cell(it) }
    // The mark at the start tells Excel the letters are UTF-8.
}.let { "\uFEFF" + (listOf(COLUMNS.joinToString(",")) + it).joinToString("\r\n") + "\r\n" }

/** Cells may be quoted and hold commas, quotes and line breaks. Each row comes with the line it starts on. */
fun readRows(text: String): List<Pair<Int, List<String>>> {
    val s = text.removePrefix("\uFEFF"); val head = s.lineSequence().firstOrNull().orEmpty()
    val by = listOf(',', ';', '\t').maxBy { c -> head.count { it == c } }
    val rows = ArrayList<Pair<Int, List<String>>>(); var row = ArrayList<String>(); val cell = StringBuilder(); var quoted = false; var line = 1; var from = 1; var i = 0
    fun end() { row.add(cell.toString()); cell.clear(); if (row.any { it.isNotBlank() }) rows += from to row; row = ArrayList(); from = line }
    while (i < s.length) {
        val c = s[i]
        when {
            quoted && c == '"' && s.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
            c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
            c == '\n' && !quoted -> { line++; end() }
            c == '\r' && !quoted -> {}
            c == by && !quoted -> { row.add(cell.toString()); cell.clear() }
            else -> { if (c == '\n') line++; cell.append(c) }
        }
        i++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) end()
    return rows
}

/** One row of a spreadsheet, before its title is known for certain. */
data class Row(val line: Int, val key: String?, val name: String, val year: String?, val film: Boolean, val again: Boolean, val v: Viewing)

/** Reads this app's own spreadsheet, and others with a title and a date for each row, such as a Letterboxd diary. */
fun readCsv(text: String, zone: ZoneId): Pair<List<Row>, List<String>> {
    val rows = readRows(text); if (rows.isEmpty()) throw BadFile("This file is empty.")
    val head = rows[0].second.map { it.trim().lowercase() }
    fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> head.indexOf(n).takeIf { it >= 0 } }
    val title = col("title", "name", "film", "movie"); val day = col("watched date", "date watched", "watched", "date")
    if (title == null || day == null) throw BadFile("This spreadsheet needs a column for the title and one for the date you watched it. The first row has to name the columns.")
    val time = col("time"); val offset = col("offset"); val year = col("year", "release year"); val type = col("type"); val season = col("season"); val episode = col("episode"); val again = col("rewatch"); val mood = col("mood"); val note = col("note", "notes", "review")
    val spoiler = col("has spoilers"); val stood = col("what stood out"); val keep = col("what i'll remember"); val liked = col("recommend"); val minutes = col("minutes", "runtime"); val key = col("tmdb")
    // Letterboxd counts stars out of five.
    val stars = col("letterboxd uri") != null; val score = col("score", "rating", "your rating")
    val wrong = ArrayList<String>()
    val out = rows.drop(1).mapIndexedNotNull { i, (line, r) ->
        fun at(c: Int?) = c?.let(r::getOrNull)?.trim().orEmpty()
        fun no(why: String): Row? { wrong += "Line $line: $why"; return null }
        fun bool(c: Int?) = when (at(c).lowercase()) { "yes", "true", "1" -> true; "no", "false", "0" -> false; else -> null }
        val name = said(at(title)).ifEmpty { return@mapIndexedNotNull no("no title") }
        val d = date(at(day).take(10)) ?: return@mapIndexedNotNull no("\"${at(day).take(20)}\" isn't a date like 2026-12-24")
        // Without a time it counts as noon.
        val t = if (at(time).isEmpty()) LocalTime.NOON else runCatching { LocalTime.parse(at(time)) }.getOrNull() ?: return@mapIndexedNotNull no("\"${at(time).take(20)}\" isn't a time like 21:30")
        val z = if (at(offset).isEmpty()) zone else runCatching { ZoneOffset.of(at(offset)) }.getOrDefault(zone)
        val ms = d.atTime(t).atZone(z).toInstant().toEpochMilli().also { if (!sane(it)) return@mapIndexedNotNull no("$d is in the future or too long ago") }
        val points = at(score).replace(',', '.').let { if (it.isEmpty()) null else it.toDoubleOrNull()?.let { n -> if (stars) n * 2 else n }?.takeIf { n -> n in 0.0..10.0 } ?: return@mapIndexedNotNull no("\"${it.take(20)}\" isn't a score from 0 to 10") }
        val s = at(season).toIntOrNull() ?: 0; val e = at(episode).toIntOrNull() ?: 0
        val id = at(key).takeIf(KEY::matches); val film = if (id != null) id[0] == 'm' else at(type).lowercase() !in listOf("series", "tv", "show", "episode") && e == 0
        if (!film && (s < 0 || e < 1)) return@mapIndexedNotNull no("a series needs a season and an episode number")
        Row(line, id, name.take(300), at(year).take(4).takeIf { y -> y.length == 4 && y.all(Char::isDigit) }, film, bool(again) == true, Viewing(
            i + 1L, id.orEmpty(), if (film) 0 else s, if (film) 0 else e, ms, at(minutes).toIntOrNull()?.coerceIn(0, 6000) ?: 0, points, at(mood).split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("|").take(200), said(at(note)).take(5000), bool(spoiler) == true,
            stood = said(at(stood)).take(500), keep = said(at(keep)).take(500), recommend = bool(liked),
        ))
    }
    return out to wrong
}

/** Rows whose titles are known, as a copy like any other. [found] has the title for each name that needed looking up. */
fun Lib.fromRows(rows: List<Row>, found: Map<Row, Title>): Copy {
    val known = HashMap<String, Title>()
    val views = rows.mapNotNull { r ->
        val t = r.key?.let { titles[it] ?: Title(it, r.name, r.year) } ?: found[r] ?: return@mapNotNull null
        known.putIfAbsent(t.key, t)
        val length = if (r.v.minutes > 0) r.v.minutes else if (t.isFilm) t.minutes ?: 0 else length(PlanItem(0, 0, t.key, r.v.season, r.v.episode)) ?: 0
        r to r.v.copy(title = t.key, minutes = length)
    }
    // "Seen before" is only needed when the earlier time isn't in your history or in the file.
    val all = (viewings + views.map { it.second }).groupBy { Triple(it.title, it.season, it.episode) }
    return Copy(titles = known.values.toList(), viewings = views.map { (r, v) -> v.copy(before = r.again && all.getValue(Triple(v.title, v.season, v.episode)).none { it.at < v.at }) })
}

/** The same title by name, and by year when both have one. */
fun matches(t: Title, r: Row) = t.isFilm == r.film && plain(t.name) == plain(r.name) && (t.year?.toIntOrNull()?.let { y -> r.year == null || abs(y - r.year.toInt()) <= 1 } ?: true)

/** What importing a copy would add. Nothing you already have is changed, except that a film's place on To watch follows your history. */
class Bring(
    val titles: List<Title>, val relist: List<Title>, val unlist: List<String>, val episodes: Map<String, List<Episode>>, val viewings: List<Viewing>, /** Viewings you already have, by their number in the copy. */ val same: Map<Long, Long>,
    val ratings: List<Rating>, val tracks: List<Track>, val sittings: List<Sitting>, val shelves: List<Pair<Shelf, List<String>>>, val plans: List<Pair<Plan, List<PlanItem>>>, val follows: List<Follow>,
    val people: List<Artist> = emptyList(), val fans: List<Fan> = emptyList(), val universes: List<Pair<Universe, List<UniverseItem>>> = emptyList(), val smarts: List<Smart> = emptyList(),
) {
    val lists = (relist + titles).filter { it.listedAt != null }.distinctBy { it.key }.size
    val isEmpty get() = viewings.isEmpty() && lists == 0 && ratings.isEmpty() && tracks.isEmpty() && sittings.isEmpty() && shelves.isEmpty() && plans.isEmpty() && follows.isEmpty() && fans.isEmpty() && universes.isEmpty() && smarts.isEmpty()
}

fun Lib.bring(c: Copy, zone: ZoneId): Bring {
    val mine = library.mapTo(HashSet()) { it.key }
    // A viewing you have already: the same minute, or the same day when one of the two has no time.
    fun noTime(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalTime() == LocalTime.NOON
    fun same(a: Viewing, b: Viewing) = abs(a.at - b.at) < 60_000 || (noTime(a.at) || noTime(b.at)) && dayOf(a.at, zone) == dayOf(b.at, zone)
    val have = viewings.groupByTo(HashMap()) { Triple(it.title, it.season, it.episode) }.mapValuesTo(HashMap()) { it.value.toMutableList() }
    val new = ArrayList<Viewing>(); val links = HashMap<Long, Long>()
    c.viewings.sortedBy { it.at }.forEach { v ->
        val others = have.getOrPut(Triple(v.title, v.season, v.episode)) { ArrayList() }; val twin = others.firstOrNull { same(it, v) }
        if (twin != null) { if (twin !in new) links[v.id] = twin.id } else { new += v; others += v }
    }
    val latest = new.groupBy { it.title }.mapValues { (_, v) -> v.maxOf { it.at } }
    val byShelf = c.items.sortedBy { it.place }.groupBy({ it.shelf }, { it.title }); val byPlan = c.planned.sortedBy { it.place }.groupBy { it.plan }
    fun bare(items: List<PlanItem>) = items.map { Triple(it.title, it.season, it.episode) }
    return Bring(
        // A title known only from a list, such as a universe's, gets its full details from the copy.
        c.titles.filter { t -> titles[t.key].let { it == null || it.fetchedAt == 0L && t.fetchedAt > 0 } }.map { t -> titles[t.key]?.let { t.copy(listedAt = it.listedAt) } ?: t }, c.titles.filter { it.listedAt != null && it.key in titles && it.key !in mine }, listed.filter { it.isFilm && (latest[it.key] ?: 0) > it.listedAt!! }.map { it.key },
        c.episodes.groupBy { it.show }.filterKeys { episodes[it].isNullOrEmpty() }, new, links,
        // Scores you've changed your mind about since the copy stay as they are.
        c.ratings.filter { r -> rated[r.title].orEmpty().none { it.season == r.season && it.episode == r.episode } }, c.tracks.filter { it.title !in mine },
        c.sittings.filter { s -> sittings[s.title].orEmpty().none { it.at == s.at } && (s.viewing != null || s.title !in mine) },
        c.shelves.mapNotNull { s ->
            val here = shelves.firstOrNull { it.name.equals(s.name, true) }; val old = here?.let { onShelf[it.id] }.orEmpty(); val all = (old + byShelf[s.id].orEmpty()).distinct()
            if (here != null && all.size == old.size) null else (here ?: s.copy(id = 0)) to all
        },
        c.plans.mapNotNull { p -> val i = byPlan[p.id].orEmpty(); if (i.isEmpty() || plans.any { it.day == p.day && it.minute == p.minute && bare(planned[it.id].orEmpty()) == bare(i) }) null else p.copy(id = 0) to i },
        c.follows.filter { it.title !in follows },
        // Loaded again before anything counts as new.
        c.people.map { it.copy(fetchedAt = 0) }, c.fans.filter { it.person !in fans }.map { it.copy(checked = 0) },
        c.universes.mapNotNull { u ->
            val here = universes[u.id]; val mine = inUniverse[u.id].orEmpty().associateBy { it.title }; val items = c.members.filter { it.universe == u.id }
            if (here == null) return@mapNotNull u.copy(fetchedAt = 0) to items
            // Your order here wins over the one in the copy.
            val places = if (mine.values.any { it.place != null }) emptyList() else items.filter { it.place != null && it.title in mine }.map { mine.getValue(it.title).copy(place = it.place) }
            val more = items.filter { it.title !in mine && it.source == From.Mine }.map { if (mine.values.any { m -> m.place != null }) it.copy(place = null) else it }
            if (places.isEmpty() && more.isEmpty() && (here.followed != null || u.followed == null)) null else here.copy(followed = here.followed ?: u.followed) to places + more
        },
        c.smarts.filter { s -> smarts.none { it.name.equals(s.name, true) && it.rules == s.rules } }.map { it.copy(id = 0) },
    )
}

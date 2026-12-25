package dev.akshobhya.screenlog.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// Cinema DNA: what you watch, how you score it and what you haven't tried. All of it is counted here from your own viewings; nothing is stored.

/** How much is behind a number. It says nothing about how sure you are. */
enum class Sure(val label: String) { Limited("Limited data"), Emerging("Emerging"), Established("Established") }

/** Fewer scores than this say little about a taste. */
const val ENOUGH = 3
private const val MANY = 10
private const val PROFILE_ENOUGH = 10
private const val PROFILE_MANY = 25
/** How many scores at your usual average a small group is mixed with. */
const val PRIOR = 5.0

fun sureOf(scored: Int) = if (scored < ENOUGH) Sure.Limited else if (scored < MANY) Sure.Emerging else Sure.Established
fun adjusted(n: Int, average: Double, mean: Double, k: Double = PRIOR) = (n * average + k * mean) / (n + k)

/** What titles are grouped by. [id] is a person's TMDB number or a language's code. */
data class Tag(val name: String, val id: String = "")

/** A genre, person or decade: how much of it you watched, and how you scored it. Ranked by [adjusted], shown with [average]. */
data class Group(val name: String, val titles: Int, val minutes: Int, val scored: Int, val average: Double?, val adjusted: Double?, val first: Long?, val best: List<Title>, val seen: List<Title>, val id: String = "") {
    val sure get() = sureOf(scored)
    /** Everything behind the numbers: scored ones first. */
    val all get() = (best + seen).distinctBy { it.key }
}

/** One entry per tag [of] gives, counting [views] and the scores that go with them. A title counts once for each of its tags. [mean] is your average over all titles. */
fun groups(views: Map<String, List<Viewing>>, titles: Collection<Title>, score: (String) -> Double?, mean: Double?, of: (Title) -> List<Tag>): List<Group> =
    titles.filter { it.key in views || score(it.key) != null }.flatMap { t -> of(t).filter { it.name.isNotEmpty() }.distinct().map { it to t } }.groupBy({ it.first }, { it.second }).map { (tag, list) ->
        val v = list.flatMap { views[it.key].orEmpty() }; val s = list.mapNotNull { t -> score(t.key)?.let { t to it } }.sortedByDescending { it.second }
        val average = if (s.isEmpty()) null else s.map { it.second }.average()
        Group(tag.name, list.count { it.key in views }, v.sumOf { it.minutes }, s.size, average, average?.let { adjusted(s.size, it, mean ?: it) }, v.minOfOrNull { it.at }, s.map { it.first }, list.filter { it.key in views }, tag.id)
    }

/** What you gave a title in these viewings: the latest score of each film or episode. */
fun scoreIn(views: List<Viewing>) = scoreOf(opinions(views, emptyList()))

/** Who did [role] on a title. Pages saved before the app kept people have names only; a name only one person has still finds them. */
fun Lib.crew(t: Title, role: Role): List<Tag> {
    // TMDB gives series a creator rather than a director.
    if (role == Role.Director && !t.isFilm) return emptyList()
    val known = creditsOn[t.key].orEmpty().filter { it.role == role }.sortedBy { it.place }.mapNotNull { artists[it.person] }.map { Tag(it.name, "${it.id}") }
    return known.ifEmpty { (when (role) { Role.Director -> listOf(t.director); Role.Actor -> t.cast.split('|'); else -> emptyList() }).filter { it.isNotEmpty() }.map { n -> Tag(n, byName[n]?.singleOrNull()?.let { "${it.id}" }.orEmpty()) } }
}

/** Which viewings to look at. [kind]: 0 everything, 1 films, 2 series. The days count from 1970. */
data class Filter(val kind: Int = 0, val from: Long? = null, val to: Long? = null) {
    override fun toString() = "${kind}_${from ?: ""}_${to ?: ""}"
    companion object { fun of(s: String) = s.split('_').let { Filter(it[0].toInt(), it.getOrNull(1)?.toLongOrNull(), it.getOrNull(2)?.toLongOrNull()) } }
}

/** Keywords about the making of a title, not its story. */
private val NOT_STORY = setOf("aftercreditsstinger", "duringcreditsstinger", "woman director", "sequel", "remake", "based on novel or book", "based on true story", "based on comic", "based on manga")

class TasteMap(private val l: Lib, val f: Filter = Filter(), private val zone: ZoneId = ZoneId.systemDefault()) {
    private fun fits(key: String) = f.kind == 0 || (key[0] == 'm') == (f.kind == 1)
    private val views = if (f == Filter()) l.viewings else l.viewings.filter { v -> fits(v.title) && (f.from == null || dayOf(v.at, zone).toEpochDay() in f.from..(f.to ?: Long.MAX_VALUE)) }
    private val seen = if (f == Filter()) l.seen else views.groupBy { it.title }
    /** Without dates, what you think of a title now. Between dates, what you gave it then. */
    private val scores: Map<String, Double> = if (f.from == null) l.rated.keys.filter(::fits).mapNotNull { k -> l.score(k)?.let { k to it } }.toMap() else seen.mapNotNull { (k, v) -> scoreIn(v)?.let { k to it } }.toMap()
    private val pool = (seen.keys + scores.keys).mapNotNull(l.titles::get)

    /** Titles, each once however often you watched it. */
    val watched = pool.filter { it.key in seen }
    val scored = pool.mapNotNull { t -> scores[t.key]?.let { t to it } }.sortedWith(compareByDescending<Pair<Title, Double>> { it.second }.thenBy { it.first.name })
    fun score(key: String) = scores[key]
    /** How many scores you gave in all: every episode and every rewatch. */
    val given = views.count { it.score != null }
    val mean = if (scored.isEmpty()) null else scored.map { it.second }.average()
    val median = if (scored.isEmpty()) null else scored.map { it.second }.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
    /** The scores most titles have now, when at least two share one. */
    val usual = scored.groupBy { oneDecimal(it.second) }.let { g -> val top = g.maxOfOrNull { it.value.size } ?: 0; if (top < 2) emptyList() else g.filter { it.value.size == top }.keys.sortedBy { it.toDouble() } }
    val minutes = views.sumOf { it.minutes }
    val filmMinutes = views.filter { it.title[0] == 'm' }.sumOf { it.minutes }

    private fun by(of: (Title) -> List<Tag>) = groups(seen, pool, scores::get, mean, of)
    val genres by lazy { by { t -> t.genreList.map { Tag(it) } } }
    val directors by lazy { by { l.crew(it, Role.Director) } }
    val actors by lazy { by { l.crew(it, Role.Actor) } }
    val composers by lazy { by { l.crew(it, Role.Composer) } }
    val decades by lazy { by { t -> listOfNotNull(t.decade?.let { Tag(it) }) }.sortedBy { it.name } }
    val languages by lazy { by { t -> listOfNotNull(t.language?.ifEmpty { null }?.let { Tag(languageName(it), it) }) } }
    /** Subjects in three titles or more. */
    val themes by lazy { often(by { t -> t.keywordList.filter { it !in NOT_STORY }.map { Tag(it) } }).filter { it.titles >= ENOUGH } }
    fun people(role: Role) = when (role) { Role.Director -> directors; Role.Actor -> actors; else -> composers }

    /** The profile as a whole. That doesn't make every genre in it certain. */
    val sure by lazy { if (scored.size < PROFILE_ENOUGH) Sure.Limited else if (scored.size < PROFILE_MANY || genres.none { it.sure == Sure.Established }) Sure.Emerging else Sure.Established }

    fun favourites(g: List<Group>, enough: Int = ENOUGH) = g.filter { it.scored >= enough }.sortedWith(compareByDescending<Group> { it.adjusted }.thenByDescending { it.scored }.thenBy { it.name })
    /** By time. */
    fun mostWatched(g: List<Group>) = g.filter { it.titles > 0 }.sortedWith(compareByDescending<Group> { it.minutes }.thenByDescending { it.titles })
    /** By number of titles. */
    fun often(g: List<Group>) = g.filter { it.titles > 0 }.sortedWith(compareByDescending<Group> { it.titles }.thenByDescending { it.minutes }.thenBy { it.name })
    /** First watched in the last three months, though you've been logging for longer. */
    fun fresh(now: Long, g: List<Group> = genres) = (now - 90 * DAY).let { since -> if (views.none { it.at < since }) emptyList() else g.filter { (it.first ?: 0) >= since }.sortedByDescending { it.first } }
    /** One title each, once you've watched ten. */
    fun rare() = if (watched.size < 10) emptyList() else genres.filter { it.titles == 1 }
    fun share(n: Int) = if (watched.isEmpty()) 0 else (n * 100.0 / watched.size).roundToInt()

    /** The same numbers for any set of titles. */
    fun of(keys: Set<String>, name: String): Group? = groups(seen, pool.filter { it.key in keys }, scores::get, mean) { listOf(Tag(name)) }.firstOrNull()

    /** How your scores spread, 0 to 10, rounded to whole numbers. */
    fun spread(among: Set<String>? = null): List<List<Title>> = scored.filter { among == null || it.first.key in among }.groupBy { it.second.roundToInt() }.let { g -> (0..10).map { n -> g[n].orEmpty().map { it.first } } }

    /** Your average by when you watched: months, quarters or years, whichever fits in eight. Uses the scores from that time, also ones you changed since. */
    val trend: List<Slice> by lazy {
        val v = views.filter { it.score != null }.groupBy { YearMonth.from(dayOf(it.at, zone)) }
        fun quarter(m: YearMonth) = m.minusMonths((m.monthValue - 1) % 3L)
        val cut: (YearMonth) -> YearMonth = if (v.size <= 8) { m -> m } else if (v.keys.distinctBy(::quarter).size <= 8) ::quarter else { m -> m.withMonth(1) }
        val name: (YearMonth) -> String = if (v.size <= 8) { m -> m.format(DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH)) } else if (v.keys.distinctBy(::quarter).size <= 8) { m -> "Q${m.monthValue / 3 + 1} ${m.year % 100}" } else { m -> "${m.year}" }
        v.entries.groupBy({ cut(it.key) }, { it.value }).toSortedMap().entries.toList().takeLast(8).map { (m, x) ->
            val by = x.flatten().groupBy { it.title }.mapNotNull { (k, w) -> l.titles[k]?.let { t -> scoreIn(w)?.let { t to it } } }
            Slice(name(m), if (by.isEmpty()) 0.0 else by.map { it.second }.average(), by.map { it.first })
        }.filter { it.titles.isNotEmpty() }
    }

    /** One or two sentences, each only when the numbers are there. */
    fun summary(): List<String> {
        fun and(x: List<String>) = x.joinToString(" and ") { it.lowercase() }
        val most = often(genres).take(2); val best = favourites(genres).firstOrNull()
        return listOfNotNull(
            if (watched.size < ENOUGH || most.isEmpty()) null else "You most often watch ${and(most.map { it.name })}: ${most.joinToString(" and ") { "${it.titles}" }} of your ${watched.size} titles.",
            if (best == null) null else (if (genres.count { it.scored >= ENOUGH } > 1) "Among genres with enough scores, ${best.name.lowercase()} comes out highest" else "${best.name} is the only genre with enough scores so far") + ", averaging ${oneDecimal(best.average!!)} across ${best.scored} titles.",
        )
    }

    /** Works everything out ahead, so the screen doesn't have to. */
    fun ready() = apply { genres; directors; actors; composers; decades; languages; themes; trend; sure }
}

data class Slice(val name: String, val average: Double, val titles: List<Title>)

/** Kept until anything in the library changes, because every change makes a new library. */
fun Lib.dna(f: Filter): TasteMap = maps.getOrPut(f) { TasteMap(this, f) }

val Title.decade get() = year?.toIntOrNull()?.let { "${it / 10 * 10}s" }

/** Films by this person that are on the phone, out, and not watched. */
fun Lib.unseenBy(person: String, role: Role, today: LocalDate): List<Title> = person.toIntOrNull()?.let { creditsOf[it] }.orEmpty().filter { it.role == role }.mapNotNull { titles[it.title] }.filter { it.key !in seen && it.due(today) == Due.Out }

// Discovery zones.

enum class Area { Genre, Language, Decade }

/** Part of cinema your history says little about. That's never a sign that you dislike it. */
data class Zone(val area: Area, val id: String, val name: String, val seen: List<Title> = emptyList(), val scored: Int = 0) {
    fun has(t: Title) = when (area) { Area.Genre -> id in t.broad; Area.Language -> t.language == id; Area.Decade -> t.decade == id }
    val said get() = when { seen.isEmpty() -> "No recorded viewings"; seen.size < ENOUGH -> "Limited: ${seen.size} watched"; else -> "${seen.size} watched, " + if (scored == 0) "none scored" else "only $scored scored" }
}

/** Series share genres that films keep apart. */
val Title.broad get() = broaden(genreList)
private fun broaden(genres: List<String>) = genres.flatMap { when (it) { "Action & Adventure" -> listOf("Action", "Adventure"); "Sci-Fi & Fantasy" -> listOf("Science Fiction", "Fantasy"); "War & Politics" -> listOf("War"); else -> listOf(it) } }.toSet()

/** Languages with a lot of cinema to find, for saying which ones you have no viewings in. */
private val LANGUAGES = listOf("en", "hi", "te", "ta", "ml", "ko", "ja", "fr", "es", "it", "de", "zh", "fa", "sv", "da", "pt", "kn", "bn", "mr")

fun Lib.zone(a: Area, id: String): Zone = Zone(a, id, if (a == Area.Language) languageName(id) else id).let { z -> val s = map.watched.filter(z::has); z.copy(seen = s, scored = s.count { map.score(it.key) != null }) }

/** What you have watched or scored little of, least first. */
fun Lib.zones(a: Area, today: LocalDate): List<Zone> = when (a) { Area.Genre -> FILM_GENRES; Area.Language -> LANGUAGES; Area.Decade -> (1930..today.year step 10).map { "${it}s" }.reversed() }
    .map { zone(a, it) }.filter { it.seen.size < ENOUGH || it.scored < ENOUGH }.sortedBy { it.seen.size }

/** Up to three titles for a zone, out of [pool]: two close to what you like, one that isn't. */
fun Lib.suggest(z: Zone, pool: Collection<Title>, today: LocalDate): List<Pair<Title, String>> {
    val like = liked().filter { it != z.id }
    val all = pool.distinctBy { it.key }.map { titles[it.key]?.takeIf { x -> x.genres.isNotEmpty() } ?: it }.filter { z.has(it) && it.genres.isNotEmpty() && it.key !in seen && score(it.key) == null && status(it.key) != Status.Dropped && it.due(today) == Due.Out }
        .sortedByDescending { (taste.match(it)?.toDouble() ?: it.vote?.times(10) ?: 60.0) + if (it.listedAt != null) 5 else 0 }
    val (near, far) = all.partition { t -> like.any { it in t.broad } }
    val picks = near.take(2) + far.take(1)
    return (picks + (near + far).filter { it !in picks }).take(3).map { t ->
        val g = like.firstOrNull { it in t.broad }
        t to (why(t) ?: if (g != null) "It's ${g.lowercase()}, which you ${if (map.favourites(map.genres).any { it.name == g }) "score high" else "watch often"}." else "Its genres are outside your favourites, for some variety.")
    }
}
/** The genres you score highest, or watch most when there are too few scores. */
fun Lib.liked(): List<String> = map.favourites(map.genres).ifEmpty { map.often(map.genres) }.take(3).let { g -> broaden(g.map { it.name }) }.toList()

/** Directors you've seen nothing by, with films on the phone in genres you like. */
fun Lib.newDirectors(today: LocalDate): List<Pair<Tag, List<Title>>> {
    val like = liked().toSet(); val known = map.directors.mapTo(HashSet()) { it.name }
    return titles.values.filter { it.isFilm && it.key !in seen && it.due(today) == Due.Out && it.broad.any { g -> g in like } }.flatMap { t -> crew(t, Role.Director).filter { it.id.isNotEmpty() && it.name !in known }.map { it to t } }
        .groupBy({ it.first }, { it.second }).toList().sortedWith(compareByDescending<Pair<Tag, List<Title>>> { it.second.size }.thenBy { it.first.name })
}

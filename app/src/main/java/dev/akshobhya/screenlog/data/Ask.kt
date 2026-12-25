package dev.akshobhya.screenlog.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Questions in your own words. They become a [Step], which can only be one of the things below with checked values. Every answer is then read from the library, so nothing in it is made up.

enum class Do {
    Find, History, Tonight, Similar, Unusual, Genres, People, Follows, Next, Universe, Collections, MakeCollection, Taste, Rare,
    // These change something.
    Watch, Unwatch, Score, List, Unlist, Pause, Drop, Resume, FollowPerson, UnfollowPerson, FollowUniverse, UnfollowUniverse, AddUniverse, RemoveUniverse, AddToShelf,
    /** Titles the AI came up with. Each is looked up on TMDB before you see it. */
    Suggest, Open, Say;

    val changes get() = this in Watch..AddToShelf
}

/** A title, person or universe by name. [key] is set once you've said which one you mean. */
@Serializable data class Called(val name: String, val year: Int? = null, val kind: String? = null, val why: String = "", val key: String? = null)
/** One condition by name. It counts only after [resolve] has found what the names stand for. */
@Serializable data class Cond(val trait: Trait, val op: Op = Op.Is, val values: List<String> = emptyList(), val number: Double? = null)

/** [from] and [to] are days you watched something, [number] a score, [minutes] the time you have. [low] turns the order around: worst first. */
@Serializable
data class Step(
    @SerialName("do") val act: Do, val names: List<Called> = emptyList(), val rules: List<Cond> = emptyList(), val sort: Sort? = null, val low: Boolean = false, val limit: Int? = null,
    val from: String? = null, val to: String? = null, val number: Double? = null, val minutes: Int? = null, val feel: Feel? = null, val role: Role? = null, val season: Int? = null, val episode: Int? = null, val text: String = "",
) {
    fun values(t: Trait) = rules.filter { it.trait == t && it.op == Op.Is }.flatMap { it.values }
}

class Shown(val t: Title, val why: String = "")
/** [how] says what was looked for, [picks] are the choices when a question can mean several things, [more] what you could ask next. */
class Answer(
    val text: String, val how: String = "", val shown: List<Shown> = emptyList(), val facts: List<Pair<String, String>> = emptyList(), val links: List<Pair<String, String>> = emptyList(), val picks: List<Pair<String, Step>> = emptyList(),
    val more: List<String> = emptyList(), /** What was looked for, ready to become a smart collection. */ val rules: RuleSet? = null, val undo: (suspend () -> Unit)? = null, val sure: Pair<String, suspend () -> Answer>? = null,
)

/** A condition that could mean several things, or nothing that's on the phone. */
class Unclear(message: String, val picks: List<Pair<String, String>> = emptyList(), val trait: Trait? = null) : Exception(message)

val PROMPTS = listOf("What should I watch tonight?", "Show my highest-rated movies", "Which directors do I follow?", "Which series haven't I finished?", "What are my favourite genres?", "Which films have I watched more than once?", "Show me unwatched Nolan films", "What did I watch last month?")

private val GENRES = listOf(
    "thrillers?" to "Thriller", "science fiction|scifi|sci fi" to "Science Fiction|Sci-Fi & Fantasy", "comedy|comedies" to "Comedy", "dramas?" to "Drama", "horrors?" to "Horror", "romances?|romantic" to "Romance", "action" to "Action|Action & Adventure",
    "adventures?" to "Adventure|Action & Adventure", "animations?|animated|cartoons?" to "Animation", "crime" to "Crime", "mystery|mysteries" to "Mystery", "fantasy|fantasies" to "Fantasy|Sci-Fi & Fantasy", "documentary|documentaries" to "Documentary",
    "war" to "War|War & Politics", "westerns?" to "Western", "family" to "Family", "kids" to "Kids|Family", "history|historical" to "History", "musicals?" to "Music",
)
/** Other names people use for a universe, by its built-in id. */
private val ALSO = mapOf(
    "marvel" to "marvel|mcu|avengers", "dceu" to "dceu", "dcu" to "dcu", "wizarding-world" to "harry potter|fantastic beasts", "middle-earth" to "lord of the rings|lotr|hobbit|rings of power", "jurassic-park" to "jurassic world|jurassic", "pirates" to "pirates of the carribean|pirates of the caribean|pirates", "fast-furious" to "fast and furious|fast furious",
    "spider-man" to "spiderman|spider man", "x-men" to "xmen", "dark-knight" to "dark knight|nolan s batman", "game-of-thrones" to "got", "conjuring" to "conjuring", "rocky" to "rocky|creed", "narnia" to "narnia", "despicable-me" to "despicable me|minions", "monsters-inc" to "monsters inc", "lokesh" to "lcu", "yrf-spy" to "spy universe", "sonic" to "sonic", "james-bond" to "bond",
)
/** These are ordinary words too, so they need "films" or something like it behind them. */
private val COMMON = setOf("saw", "hit", "cars", "frozen", "alien", "scream", "avatar", "got", "bond", "creed", "pirates", "sonic", "predator", "rambo")
private const val SORTS_OF_FILM = "cinematic universe|universe|films|film|movies|movie|franchise|series|shows|saga|trilogy|collection|titles"
private val NUMBERS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
private const val N = "\\d{1,3}(?:\\.\\d+)?|one|two|three|four|five|six|seven|eight|nine|ten|twelve|an|half an"
private fun value(s: String) = when (s) { "an" -> 1.0; "half an" -> .5; else -> s.toDoubleOrNull() ?: NUMBERS.indexOf(s).toDouble() }
private val SMALL = ("a an the me my mine i ive im you your show list all any every everything of which what whats who is are was were am be to do did does have has had in on at it its this that these those them there for from with and or but so by give tell find see want would like please can could some something " +
    "films film movies movie series shows show tv title titles ones one still yet ever right now currently watch watched watching seen rated rate rating score scored scores library personal many much about also just only then too how s featuring starring directed director directors actor actors composer composers writer writers get up out not if match matches fit fits appear appears").split(' ').toSet()

/** What was understood, and the words that weren't. */
class Heard(val step: Step?, val missed: List<String>)

/** Reads a question without any help from outside. [last] is what was asked before, for "only the films" and "this universe". */
fun Lib.understand(text: String, last: Step?, today: LocalDate): Heard {
    val low = text.lowercase(Locale.ENGLISH).replace('\u2019', '\'').replace(Regex("\\b(have|has|did|do|is|was)n'?t\\b"), "$1 not").replace("sci-fi", "scifi")
    act(low.replace(Regex("[?!.]+$"), "").trim(), text.trim().trimEnd('?', '!', '.'), today)?.let { return Heard(it, emptyList()) }
    if (Regex("\\b(imdb|rotten|metacritic|critics|tmdb'?s? (score|rating)|public (score|rating))").containsMatchIn(low)) return Heard(Step(Do.Say, text = "I only go by your own scores here, never by public ratings. A title's page shows what TMDB's visitors give it."), emptyList())

    var q = " " + low.replace(Regex("(?<=\\d)\\.(?=\\d)"), "\u0001").replace(Regex("[^\\p{L}\\p{N}\\u0001]+"), " ").replace('\u0001', '.').trim() + " "
    fun take(r: String): MatchResult? = Regex(" (?:$r)(?= )").find(q)?.also { q = q.replaceRange(it.range, " ") }
    fun has(r: String) = Regex(" (?:$r) ").containsMatchIn(q)
    val rules = ArrayList<Cond>(); var limit: Int? = null; var sort: Sort? = null; var worst = false; var from: LocalDate? = null; var to: LocalDate? = null; var minutes: Int? = null; var feel: Feel? = null
    fun add(t: Trait, op: Op, n: Double) { rules += Cond(t, op, number = n) }
    fun pick(t: Trait, vararg v: String, op: Op = Op.Is) { rules += Cond(t, op, v.toList()) }
    val make = take("(?:create|make|build|save|start)(?: me)?(?: a| an)?(?: new)?(?: smart)? collection(?: of| with| for)?") != null
    val follow = Regex("^ (and|only|just|now|but|what about|how about|which of|of those|of these|the ones|those) ").containsMatchIn(q)

    // Kind, before the universes take the word "films" with them.
    val series = has("series|shows|tv|(?:a|any|which|what|this|that|next) show") && !has("film series"); val films = has("films?|movies?")
    // Names first, longest first, so that no other rule eats a part of one.
    var world: Universe? = null
    val named = universes.values.flatMap { u -> (listOf(plain(u.name).removeSuffix(" universe").removeSuffix(" cinematic").removeSuffix(" films").removeSuffix(" trilogy")) + ALSO[u.id].orEmpty().split('|')).filter { it.length > 2 }.map { it to u } }.sortedByDescending { it.first.length }
    for ((n, u) in named) if (take("(?:the )?${Regex.escape(n)}" + (if (n in COMMON) " (?:$SORTS_OF_FILM)" else "(?: (?:$SORTS_OF_FILM))*")) != null) { world = u; break }
    if (world == null && take("(?:this|that|the same) (?:universe|film series|franchise)") != null) world = last?.values(Trait.World)?.firstOrNull()?.let(::universeCalled) ?: universes.values.filter { it.opened != null }.maxByOrNull { it.opened!! }
    world?.let { pick(Trait.World, it.id) }
    val people = whoIn(q); people.forEach { a -> q = q.replaceFirst(" ${plain(a.name)} ", " ") }

    // Your score. "Rated above 8" is one; "above 8" by itself isn't about anything else either.
    val words = mapOf(Op.Above to "above|over|more than|higher than|greater than|better than", Op.Below to "below|under|less than|lower than|worse than", Op.AtLeast to "at least|minimum", Op.AtMost to "at most|up to")
    // Time, before scores: "under two hours" isn't a score.
    val span = "($N)(?: and a (half))? ?(hours?|hrs?|h|minutes?|mins?|min)"
    fun time(m: MatchResult, i: Int) = ((value(m.groupValues[i]) + if (m.groupValues[i + 1].isEmpty()) 0.0 else .5) * if (m.groupValues[i + 2].startsWith("h")) 60 else 1)
    take("(?:shorter than|within|${words[Op.Below]}|${words[Op.AtMost]}) $span(?: long)?")?.let { add(Trait.Length, Op.AtMost, time(it, 1)) }
    take("(?:longer than|${words[Op.Above]}|${words[Op.AtLeast]}) $span(?: long)?")?.let { add(Trait.Length, Op.AtLeast, time(it, 1)) }
    take("(?:i have |i ve got |got |in )?$span")?.let { minutes = time(it, 1).toInt() }
    // Years a title came out in, or the days you watched it.
    val history = has("did i|i watched|have i watched|watched in|watched last|watched this|watched since") && !has("released|came out")
    val y = "(18[7-9]\\d|19\\d\\d|20\\d\\d)"
    take("(?:from |between )$y (?:and|to) $y")?.let { m -> if (history) { from = LocalDate.of(m.groupValues[1].toInt(), 1, 1); to = LocalDate.of(m.groupValues[2].toInt(), 12, 31) } else { add(Trait.Year, Op.AtLeast, m.groupValues[1].toDouble()); add(Trait.Year, Op.AtMost, m.groupValues[2].toDouble()) } }
    take("(?:from |in |of )?(?:the )?(19|20)?(\\d0)s")?.let { m -> val d = (m.groupValues[1].ifEmpty { if (m.groupValues[2].toInt() > 20) "19" else "20" } + m.groupValues[2]).toDouble(); add(Trait.Year, Op.AtLeast, d); add(Trait.Year, Op.AtMost, d + 9) }
    val months = Month.entries.joinToString("|") { it.name.lowercase() }
    take("(?:in |during |from )?($months)(?: $y)?")?.let { m ->
        val month = Month.valueOf(m.groupValues[1].uppercase()); val year = m.groupValues[2].toIntOrNull() ?: if (month > today.month) today.year - 1 else today.year
        from = LocalDate.of(year, month, 1); to = from!!.plusMonths(1).minusDays(1)
    }
    take("(?:released )?(after|since|before) $y")?.let { m -> val n = m.groupValues[2].toInt(); val before = m.groupValues[1] == "before"; if (history) { if (before) to = LocalDate.of(n - 1, 12, 31) else from = LocalDate.of(if (m.groupValues[1] == "since") n else n + 1, 1, 1) } else add(Trait.Year, if (before) Op.Below else if (m.groupValues[1] == "since") Op.AtLeast else Op.Above, n.toDouble()) }
    take("(?:released |came out )?(?:in |from |of )?$y")?.let { m -> val n = m.groupValues[1].toInt(); if (history) { from = LocalDate.of(n, 1, 1); to = LocalDate.of(n, 12, 31) } else add(Trait.Year, Op.Equal, n.toDouble()) }
    val monday = today.minusDays(today.dayOfWeek.value - 1L); val first = today.withDayOfMonth(1)
    listOf(
        "yesterday" to (today.minusDays(1) to today.minusDays(1)), "today" to (today to today), "last week" to (monday.minusDays(7) to monday.minusDays(1)), "this week" to (monday to today), "last month" to (first.minusMonths(1) to first.minusDays(1)), "this month" to (first to today),
        "last year" to (LocalDate.of(today.year - 1, 1, 1) to LocalDate.of(today.year - 1, 12, 31)), "this year" to (LocalDate.of(today.year, 1, 1) to today),
    ).forEach { (w, d) -> if (take(w) != null) { from = d.first; to = d.second } }
    take("(?:in |during |over )?(?:the )?(?:last|past) (\\d{1,3}) (days?|weeks?|months?)")?.let { m -> val n = m.groupValues[1].toLong(); to = today; from = when (m.groupValues[2][0]) { 'd' -> today.minusDays(n - 1); 'w' -> today.minusWeeks(n); else -> today.minusMonths(n) } }

    val scored = "(?:that )?(?:i )?(?:have )?(?:rated |scored |gave |rate |with a score |with a rating |score |rating )?(?:it |them )?(?:a |of )?"
    val unit = "(?: out of 10| 10| stars?| or)?"
    words.forEach { (op, w) -> take("$scored(?:$w) (?:a |an )?($N)$unit")?.let { add(Trait.Score, op, value(it.groupValues[1])) } }
    take("$scored($N) (?:or (?:more|higher|above|better)|and (?:above|up|higher))")?.let { add(Trait.Score, Op.AtLeast, value(it.groupValues[1])) }
    take("(?:rated|scored|gave) (?:it |them )?(?:a |an )?($N)$unit")?.let { add(Trait.Score, Op.Equal, value(it.groupValues[1])) }

    // Genres.
    GENRES.forEach { (w, g) ->
        if (take("(?:not|no|without|except|excluding|but not) (?:a |any )?(?:$w)") != null) pick(Trait.Genre, *g.split('|').toTypedArray(), op = Op.IsNot)
        else if (!has("(?:$w) (?:score|genre)") && take(w) != null) pick(Trait.Genre, *g.split('|').toTypedArray())
    }
    if (take("anime") != null) { pick(Trait.Genre, "Animation"); pick(Trait.Language, "ja") }
    LANGUAGES.forEach { (name, code) -> if (take("(?:in )?${Regex.escape(name)}") != null) pick(Trait.Language, code) }

    // How far you are with it.
    val rewatched = take("(?:watched |seen )?(?:more than once|twice|several times|again)|rewatched|rewatches") != null; if (rewatched) add(Trait.Rewatches, Op.AtLeast, 1.0)
    val unfinished = take("(?:have )?(?:i )?(?:have )?not (?:i )?(?:yet )?(?:finished|completed)|unfinished|incomplete|not finished") != null
    val unseen = take("(?:that )?(?:i )?have not (?:i )?(?:yet )?(?:watched|seen)(?: yet)?|(?:i )?have (?:i )?not (?:yet )?(?:watched|seen)(?: yet)?|did not (?:i )?(?:watch|see)|unwatched|unseen|not (?:watched|seen)(?: yet)?|never (?:watched|seen)|left to watch") != null
    val going = take("currently watching|(?:am i|i am|im|i m) (?:currently |still )?watching|in progress|on the go") != null
    if (take("(?:have i |i have |i )?paused|on hold") != null) pick(Trait.State, "paused")
    if (take("(?:have i |i have |i )?dropped|gave up on|abandoned") != null) pick(Trait.State, "dropped")
    if (take("(?:on|in|from) (?:my )?(?:watch ?list|to watch(?: list)?|list)|(?:have )?i saved|my watch ?list") != null) pick(Trait.State, "listed")
    if (unfinished) { pick(Trait.State, "watching", "paused") }
    if (unseen) pick(Trait.State, "unseen"); if (going) pick(Trait.State, "watching")
    if (take("on (?:my|one of my) (?:streaming )?services") != null) pick(Trait.Streaming, "mine")

    if (rules.none { it.trait == Trait.Length }) { if (take("short|shorter|quick") != null) add(Trait.Length, Op.AtMost, 100.0) else if (take("long") != null) add(Trait.Length, Op.AtLeast, 150.0) }
    val favourite = "favou?rites?"
    val aboutGenre = take("(?:$favourite|most watched|main|top) genres?|which genres?|what genres?|genres? do i|genres") != null
    val rare = take("(?:rarely|hardly ever|seldom|least) (?:watch|watched)|(?:kinds?|types?|sorts?) of (?:films?|movies?|series) (?:do i )?(?:rarely|hardly)(?: watch)?|rarely") != null
    val shift = take("(?:how (?:has|have|did) )?(?:my )?(?:viewing )?tastes? (?:changed?|evolved?|moved?|different)|taste evolution") != null
    val followed = has("follow(?:ed|ing)?")
    val job = take("(?:which|what|who|show|list)?(?: are| is)?(?: my)?(?: followed| $favourite| top| best)* ?(directors?|actors?|actresses|composers?|writers?|cinematographers?)")?.groupValues?.get(1)?.let { w -> Role.entries.firstOrNull { w.startsWith(it.label.lowercase()) } ?: Role.Actor }
    take("(?:do )?(?:i )?follow(?:ed|ing)?")
    listOf(Sort.Best to "(?:my )?(?:highest|best|top)(?: rated| scored)?|(?:my )?$favourite|most loved|top", Sort.Long to "longest", Sort.Short to "shortest", Sort.Newest to "newest|latest|most recent|recent", Sort.Oldest to "oldest", Sort.Added to "recently added").forEach { (s, w) ->
        if (sort == null) { take("(?:my |the )?(?:top |first )?(\\d{1,3}|${NUMBERS.drop(1).joinToString("|")}) (?:$w)|(?:my |the )?(?:$w)(?: (\\d{1,2}|${NUMBERS.drop(1).joinToString("|")})(?= ))?")?.let { m -> sort = s; limit = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let { value(it).toInt() } } }
    }
    if (sort == null && take("(?:my )?(?:lowest|worst)(?: rated| scored)?|least $favourite") != null) { sort = Sort.Best; worst = true }
    if (sort == Sort.Best && rules.none { it.trait == Trait.Score }) add(Trait.Score, Op.AtLeast, 0.0)
    take("(\\d{1,3}|${NUMBERS.drop(1).joinToString("|")}) (?=films?|movies?|series|shows?|titles?)")?.let { limit = value(it.groupValues[1]).toInt() }

    val role = when { take("directed by|by director|films by|movies by|by") != null -> Role.Director; take("featuring|starring|with|acted by") != null -> Role.Actor; take("music by|composed by|scored by") != null -> Role.Composer; take("written by") != null -> Role.Writer; else -> job }
    people.forEach { a -> pick((role ?: mainRole(a) ?: Role.Actor).trait, "${a.id}:${a.name}") }
    if (films && !series) pick(Trait.Kind, "film") else if (series && !films) pick(Trait.Kind, "series")

    val tonight = take("(?:what (?:should|can|could) i watch(?: tonight| next| now)?|recommend(?: me)?|suggest(?: me)?|surprise me|pick (?:me |something |one )?|(?:for )?tonight|(?:that )?(?:matches|suits|fits) (?:my|me)(?: taste)?|(?:i m |im |i am )?in the mood(?: for)?|for (?:the|this) (?:evening|weekend))") != null
    if (tonight) { q = q.replace(Regex(" (?:for tonight|tonight|matches my taste|my taste|taste) "), " "); Feel.entries.drop(1).firstOrNull { take(it.label.lowercase().replace('-', ' ')) != null }?.let { feel = it }; if (take("funny") != null) feel = Feel.Funny }
    val other = take("(?:something )?(?:outside|different from|unlike) (?:of )?(?:my )?(?:usual|normal|comfort)?(?: genres?| zone| taste)?|(?:something|anything) (?:new|different|unusual)") != null
    val done = take("(?:have i )?(?:completed|complete|finished)|progress|how far|seen all|watched all") != null; take("through")
    val next = take("(?:the )?next|coming up") != null; val episodes = take("episodes?") != null; val count = take("how many|how much|number of|count") != null
    val collections = take("(?:smart )?collections?") != null

    val left = q.trim().split(' ').filter { it.isNotEmpty() && it !in SMALL }
    // A surname only counts once nothing else explains the word.
    val missed = ArrayList<String>(); var asked: Step? = null
    if (!collections || make) left.forEach { w ->
        val who = surname(w, role ?: Role.Director)
        when { who.size == 1 -> pick((role ?: mainRole(who[0]) ?: Role.Director).trait, "${who[0].id}:${who[0].name}"); who.size > 1 -> pick((role ?: Role.Director).trait, w); else -> missed += w }
    }

    val plainFind = rules.any { it.trait != Trait.Kind } || sort != null
    val act = when {
        make -> Do.MakeCollection
        shift -> Do.Taste
        rare -> Do.Rare
        other -> Do.Unusual
        tonight -> Do.Tonight
        aboutGenre -> Do.Genres
        followed && (job != null || people.isEmpty()) -> Do.Follows
        job != null && people.isEmpty() && rules.none { it.trait.shape == Shape.Person } -> Do.People
        collections -> { if (left.isNotEmpty()) asked = Step(Do.Collections, listOf(Called(left.joinToString(" ")))); missed.clear(); Do.Collections }
        next && !unfinished -> Do.Next
        world != null && done && !unseen -> Do.Universe
        from != null || to != null -> Do.History
        world != null && !plainFind.and(rules.any { it.trait != Trait.World && it.trait != Trait.Kind } || sort != null) && !films && !series -> Do.Universe
        plainFind && !episodes -> Do.Find
        count || episodes || has("watch|watched|seen") && (films || series) -> Do.History
        else -> null
    }
    if (act == Do.Next) rules.removeAll { it.trait == Trait.State }
    if (act == Do.Find && has("(?:have i|i have|i ve|did i|i) (?:watched|seen|watch|see)|(?:watched|seen)") && rules.none { it.trait == Trait.State || it.trait == Trait.Score || it.trait == Trait.Rewatches }) pick(Trait.State, "seen", "watching")
    // An order of best first has nothing to do with people or genres, only with titles.
    if (act == Do.People || act == Do.Genres || act == Do.Tonight) rules.removeAll { it.trait == Trait.Score && it.number == 0.0 }
    var step = asked ?: act?.let { Step(it, rules = rules, sort = sort, low = worst, limit = limit, from = from?.toString(), to = to?.toString(), minutes = minutes, feel = feel, role = job ?: role) }
    if (follow && last != null && (step == null || step.act == Do.Find || step.act == Do.Universe) && last.act in setOf(Do.Find, Do.History, Do.Tonight, Do.Next, Do.Universe) && (rules.isNotEmpty() || sort != null || from != null)) {
        val new = rules.map { it.trait }.toSet()
        step = last.copy(act = if (last.act == Do.Universe && rules.any { it.trait != Trait.World }) Do.Find else last.act, rules = last.rules.filter { it.trait !in new } + rules, sort = sort ?: last.sort, low = if (sort == null) last.low else worst, limit = limit ?: last.limit, from = from?.toString() ?: last.from, to = to?.toString() ?: last.to)
    }
    return Heard(step, missed)
}

val Role.trait get() = Trait.entries.firstOrNull { it.role == this } ?: Trait.Director
private val LANGUAGES = listOf("Hindi" to "hi", "Telugu" to "te", "Tamil" to "ta", "Malayalam" to "ml", "Kannada" to "kn", "Bengali" to "bn", "Marathi" to "mr", "Punjabi" to "pa", "English" to "en", "Korean" to "ko", "Japanese" to "ja", "Chinese" to "zh", "French" to "fr", "Spanish" to "es", "German" to "de", "Italian" to "it", "Portuguese" to "pt", "Russian" to "ru", "Turkish" to "tr", "Swedish" to "sv", "Danish" to "da", "Norwegian" to "no", "Arabic" to "ar", "Persian" to "fa", "Thai" to "th").map { it.first.lowercase() to it.second }

/** Things to do, such as "rate Dune 9". The name keeps the way you typed it. */
private fun act(low: String, typed: String, today: LocalDate): Step? {
    fun m(r: String) = Regex("^(?:please |can you |could you )?(?:$r)$").find(low)
    fun MatchResult.name(i: Int) = groups[i]!!.value.trim().let { n -> typed.lowercase(Locale.ENGLISH).indexOf(n).let { at -> if (at >= 0) typed.substring(at, at + n.length) else n } }.let { n ->
        Regex("^(.*\\S) \\(?((?:19|20)\\d\\d)\\)?$").find(n)?.let { Called(it.groupValues[1], it.groupValues[2].toInt()) } ?: Called(n) }
    val list = "(?:my )?(?:watch ?list|to watch(?: list)?|list)"
    m("(?:mark|log|set) (.+?) season (\\d+) episode (\\d+) as (?:watched|seen|finished)")?.let { return Step(Do.Watch, listOf(it.name(1)), season = it.groupValues[2].toInt(), episode = it.groupValues[3].toInt()) }
    m("(?:mark|log|set) (.+?) season (\\d+) as (?:watched|seen|finished)")?.let { return Step(Do.Watch, listOf(it.name(1)), season = it.groupValues[2].toInt()) }
    m("(?:mark|log|set) (.+?) as (?:watched|seen|finished|completed)|i(?: have| ve|'ve)? (?:just )?(?:watched|finished|saw) (.+?)(?: (yesterday|last night|today|tonight))?")?.let { return Step(Do.Watch, listOf(it.name(if (it.groups[1] != null) 1 else 2)), from = if (it.groupValues[3].let { d -> d == "yesterday" || d == "last night" }) today.minusDays(1).toString() else null) }
    m("(?:mark|set) (.+?) as (?:not watched|unwatched|unseen|not seen)")?.let { return Step(Do.Unwatch, listOf(it.name(1))) }
    m("(?:mark|set) (.+?) as (paused|dropped|watching)|(pause|drop|resume) (.+)")?.let { val w = it.groupValues[2] + it.groupValues[3]; return Step(if (w.startsWith("p")) Do.Pause else if (w.startsWith("d")) Do.Drop else Do.Resume, listOf(it.name(if (it.groups[1] != null) 1 else 4))) }
    m("(?:rate|score|give) (.+?)(?: as| with| at)?(?: an?)? (\\d{1,2}(?:\\.\\d)?)(?: ?/ ?10| out of (?:10|ten)| stars?)?")?.let { return Step(Do.Score, listOf(it.name(1)), number = it.groupValues[2].toDouble()) }
    m("(?:add|put|save) (.+?) (?:to|on|in|for) $list|save (.+)")?.let { if (it.groups[1] != null || "collection" !in low) return Step(Do.List, listOf(it.name(if (it.groups[1] != null) 1 else 2))) }
    m("(?:remove|take|delete) (.+?) (?:from|off|out of) $list")?.let { return Step(Do.Unlist, listOf(it.name(1))) }
    m("(?:remove|delete|hide) (?:the )?(.+?) (?:universe|film series|franchise)")?.let { return Step(Do.RemoveUniverse, listOf(it.name(1))) }
    m("(?:add|bring|find|look for|search for) (?:the |a )?(.+?) (?:universe|film series|franchise)")?.let { return Step(Do.AddUniverse, listOf(it.name(1))) }
    m("(?:add|put) (.+?) (?:to|in|on) (?:my |the )?(.+?) collection")?.let { return Step(Do.AddToShelf, listOf(it.name(1)), text = it.name(2).name) }
    m("(unfollow|follow) (?:the )?(.+?)(?: (universe|film series|franchise))?")?.let { val un = it.groupValues[1] == "unfollow"; val u = it.groupValues[3].isNotEmpty(); return Step(if (u) if (un) Do.UnfollowUniverse else Do.FollowUniverse else if (un) Do.UnfollowPerson else Do.FollowPerson, listOf(it.name(2))) }
    m("(?:(?:find|show|recommend|suggest)(?: me)? )?(?:something|anything|films?|movies?|series|shows?|titles?)? ?(?:similar to|like) (.+)")?.let { return Step(Do.Similar, if (Regex("(?:one of )?(?:my )?(?:favou?rites?|best|top)\\b.*|what i (?:like|love)").matches(it.groupValues[1])) emptyList() else listOf(it.name(1)), rules = listOfNotNull(if (Regex("\\b(films?|movies?) (similar|like)").containsMatchIn(low)) Cond(Trait.Kind, values = listOf("film")) else if (Regex("\\b(series|shows?) (similar|like)").containsMatchIn(low)) Cond(Trait.Kind, values = listOf("series")) else null)) }
    m("open (?:the )?(.+?)(?: page)?")?.let { return Step(Do.Open, listOf(it.name(1))) }
    return null
}

/** People whose full name is in the question. */
private fun Lib.whoIn(q: String): List<Artist> {
    val words = q.trim().split(' '); val runs = HashSet<String>()
    for (i in words.indices) for (n in 2..4) if (i + n <= words.size) runs += words.subList(i, i + n).joinToString(" ")
    if (runs.isEmpty()) return emptyList()
    return everyone.filterKeys { it in runs }.values.map { it.maxBy { a -> creditsOf[a.id].orEmpty().size } }
}

/** Everyone with this surname who counts here: people you follow, else those doing [role] work, else known actors. */
private fun Lib.surname(w: String, role: Role): List<Artist> {
    if (w.length < 3) return emptyList()
    val all = everyone.filterKeys { it.endsWith(" $w") }.values.flatten()
    fun List<Artist>.top() = sortedByDescending { creditsOf[it.id].orEmpty().size }.take(4)
    return all.filter { it.id in fans }.ifEmpty { all.filter { a -> a.id == 0 || creditsOf[a.id].orEmpty().any { it.role == role } } }.ifEmpty { all.filter { a -> creditsOf[a.id].orEmpty().any { it.role == Role.Actor && it.place < 6 } } }.top()
}

fun Lib.universeCalled(name: String): Universe? {
    universes[name]?.let { return it }
    val n = plain(name).replace(Regex(" (?:$SORTS_OF_FILM)$"), "")
    return universes.values.firstOrNull { plain(it.name) == plain(name) } ?: universes.values.firstOrNull { u -> plain(u.name).replace(Regex("( (?:$SORTS_OF_FILM|cinematic))+$"), "") == n || n in ALSO[u.id].orEmpty().split('|') }
}

/** Names become the ids the rules work with. What isn't on the phone says so, and never quietly matches everything or nothing. */
fun Lib.resolve(c: Cond, services: Set<String>): Rule {
    if (c.trait.shape == Shape.Number && c.op == Op.Is) return resolve(c.copy(op = Op.Equal), services)
    if (c.trait.shape == Shape.Number || c.trait.shape == Shape.Days) return Rule(c.trait, c.op, number = c.number).also { if (!it.valid) throw Unclear("I can't use that number for ${c.trait.label.lowercase()}.") }
    val picks = c.values.map { v ->
        when (c.trait.shape) {
            Shape.World -> if (v == "followed") Choose(v, "Any you follow") else universeCalled(v)?.let { Choose(it.id, it.name) } ?: throw Unclear("There's no universe called $v in the app. Try \"add the $v universe\".", trait = c.trait)
            Shape.Person -> {
                val id = v.substringBefore(':').toIntOrNull()
                if (id != null) Choose("$id", v.substringAfter(':')) else {
                    val all = everyone[plain(v)] ?: surname(plain(v), c.trait.role!!)
                    if (all.isEmpty()) throw Unclear("I don't know $v yet. Search for them first, so their films are on the phone.", trait = c.trait)
                    if (all.size > 1) throw Unclear("Which one do you mean?", all.map { it.name to "${it.id}:${it.name}" }, c.trait)
                    Choose("${all[0].id}", all[0].name)
                }
            }
            else -> choices(c.trait, services).firstOrNull { it.id.equals(v, true) || it.name.equals(v, true) } ?: when (c.trait) {
                Trait.Genre -> Choose(v, v)
                Trait.Language, Trait.Country -> if (v.length == 2) Choose(v, if (c.trait == Trait.Language) languageName(v) else countryName(v)) else throw Unclear("I don't know ${c.trait.label.lowercase()} $v.")
                else -> throw Unclear("I can't look for ${c.trait.label.lowercase()} $v.")
            }
        }
    }
    return Rule(c.trait, c.op, picks).also { if (!it.valid) throw Unclear("I can't look for that.") }
}

/** With a person or universe, and for what you haven't seen, this also looks beyond your own library. */
fun Lib.ruleSet(s: Step, services: Set<String>): RuleSet = s.rules.map { resolve(it, services) }.let { r ->
    val far = r.any { it.trait.shape == Shape.World || it.trait.shape == Shape.Person } && s.rules.any { it.trait == Trait.State && it.values == listOf("unseen") }
    rules(*r.toTypedArray(), wide = far)
}

private val DAY_NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
private fun n(n: Int, one: String) = "$n " + if (one == "series" || n == 1) one else "${one}s"
private fun Lib.whole(r: RuleSet, services: Set<String>, today: LocalDate) = find(r, services, today).let { m -> if (r.parts.isEmpty()) Matches(library, 0) else m }

/** Reads the answer from the library. Null for steps that change something or need TMDB. */
fun Lib.answer(s: Step, services: Set<String>, today: LocalDate, zone: ZoneId, evening: Int = 120): Answer? = try { read(s, services, today, zone, evening) } catch (e: Unclear) {
    Answer(e.message!!, picks = e.picks.map { (label, v) -> label to s.copy(rules = s.rules.map { if (it.trait == e.trait) it.copy(values = listOf(v)) else it }) }, links = if (e.trait?.shape == Shape.World) listOf("Universes" to "universes") else if (e.trait?.shape == Shape.Person && e.picks.isEmpty()) listOf("Search" to "search") else emptyList())
}

private fun Lib.read(s: Step, services: Set<String>, today: LocalDate, zone: ZoneId, evening: Int): Answer? {
    val kind = s.values(Trait.Kind).singleOrNull(); val thing = when (kind) { "film" -> "film"; "series" -> "series"; else -> "title" }
    val world = s.values(Trait.World).firstOrNull()?.let { universeCalled(it) ?: throw Unclear("There's no universe called $it in the app. Try \"add the $it universe\".", trait = Trait.World) }
    fun ordered(t: List<Title>, by: Sort) = sorted(t, by).let { if (s.low) it.reversed() else it }.take(s.limit?.coerceIn(1, 200) ?: 200)
    val among by lazy { if (s.rules.isEmpty()) titles.values else find(ruleSet(s, services).copy(wide = true), services, today).titles }
    fun List<Title>.show(why: (Title) -> String = { "" }) = map { Shown(it, why(it)) }
    return when (s.act) {
        Do.Find -> {
            val r = ruleSet(s, services); val m = whole(r, services, today)
            val (soon, out) = if (r.wide) m.titles.partition { it.due(today) != Due.Out } else emptyList<Title>() to m.titles
            val list = ordered(out, s.sort ?: if (r.wide) Sort.Newest else Sort.Added)
            val head = when { list.isEmpty() -> "Nothing in your library fits that."; s.limit != null && out.size > list.size -> "${n(list.size, thing)} of the ${out.size} that fit."; else -> "${n(list.size, thing)}." }
            Answer(listOfNotNull(head, soon.size.takeIf { it > 0 }?.let { "${n(it, "more")} ${if (it == 1) "isn't" else "aren't"} out yet.".replace("mores", "more") }, m.unsure.takeIf { it > 0 && s.rules.none { r -> r.trait == Trait.Score } }?.let { "I left out ${n(it, "title")} because something you asked about isn't known for ${if (it == 1) "it" else "them"}." }).joinToString(" "),
                RuleSet(r.parts.filter { p -> p.rules.none { it.trait == Trait.Score && it.number == 0.0 } }).say(), list.show(), rules = r.takeIf { it.valid }, more = if (list.size > 5) listOfNotNull("Only the ones under 2 hours", "Only films".takeIf { kind == null }) else emptyList())
        }
        Do.History -> {
            val a = s.from?.let(::date) ?: LocalDate.of(1900, 1, 1); val b = (s.to?.let(::date) ?: today).coerceAtMost(today)
            val judge = s.rules.takeIf { it.isNotEmpty() }?.let { ruleSet(s, services).copy(wide = true) }?.let { r -> find(r, services, today).titles.mapTo(HashSet()) { it.key } }
            val p = period(a, b, zone).let { p -> if (judge == null) p else Period(this, p.views.filter { it.title in judge }) }
            val span = if (s.from == null && s.to == null) "So far" else if (a == b) "On ${a.format(DAY_NAME)}" else if (s.from == null) "Up to ${b.format(DAY_NAME)}" else "From ${a.format(DAY_NAME)} to ${b.format(DAY_NAME)}"
            val list = p.views.sortedByDescending { it.at }.map { it.title }.distinct().mapNotNull(titles::get).let { t -> if (s.sort == null) t.take(s.limit ?: 200) else ordered(if (s.sort == Sort.Best) t.filter { score(it.key) != null } else t, s.sort) }
            if (p.views.isEmpty()) Answer("$span you didn't log anything that fits.") else
                Answer("$span you watched ${listOfNotNull(p.films.takeIf { it > 0 }?.let { n(it, "film") }, p.episodes.takeIf { it > 0 }?.let { n(it, "episode") }).joinToString(" and ")}, ${clock(p.minutes)} in all.", shown = list.show { score(it.key)?.let { x -> "You gave it ${oneDecimal(x)}" } ?: "" }.map { Shown(it.t) },
                    facts = listOfNotNull("Films" to "${p.films}", "Episodes" to "${p.episodes}", "Time" to clock(p.minutes), p.average?.let { "Average score" to oneDecimal(it) }), links = listOf("Timeline" to "timeline"))
        }
        Do.Tonight, Do.Unusual -> {
            val far = s.rules.filter { it.trait != Trait.Kind && it.trait != Trait.Length }; val longest = s.rules.firstOrNull { it.trait == Trait.Length && (it.op == Op.AtMost || it.op == Op.Below) }?.number?.toInt()
            val time = (s.minutes ?: longest ?: if (s.act == Do.Unusual) 240 else evening).coerceIn(10, 600)
            val picks = tonight(Night(time, s.feel ?: Feel.Any, when (kind) { "film" -> 1; "series" -> 2; else -> 0 }), today)
            val ok = far.takeIf { it.isNotEmpty() }?.let { r -> find(ruleSet(s.copy(rules = r), services).copy(wide = true), services, today).titles.mapTo(HashSet()) { it.key } }
            val some = (if (s.act == Do.Unusual) picks.different else picks.best.map { it to (why(it.t) ?: if (it.t.listedAt != null) "It's on To watch and fits ${clock(time)}." else "It fits ${clock(time)}.") }).filter { ok == null || it.first.t.key in ok }.take(s.limit?.coerceIn(1, 20) ?: 5)
            if (some.isEmpty()) Answer(if (s.act == Do.Unusual && seen.size < 3) "Watch a few titles first, then I can tell what's unusual for you." else "Nothing saved on the phone fits ${clock(time)} and what you asked for.", links = listOf("Tonight" to "night", "Search" to "search"))
            else Answer(if (s.act == Do.Unusual) "These would be new for you." else "For ${clock(time)}, best match first.", shown = some.map { (f, w) -> Shown(f.t, w) }, links = listOf("Tonight" to "night"), more = listOf("Something outside my usual genres", "What should I watch in 45 minutes?"))
        }
        Do.Similar -> {
            val like = (if (s.names.isEmpty()) titles.values.filter { (score(it.key) ?: 0.0) >= 8 }.sortedByDescending { score(it.key) }.take(3) else s.names.mapNotNull { it.key?.let(titles::get) })
            if (like.isEmpty()) return if (s.names.isEmpty()) Answer("Score a few titles 8 or more first, then I know your favourites.") else null
            val list = titles.values.asSequence().filter { t -> t !in like && t.key !in seen && status(t.key) != Status.Dropped && t.due(today) == Due.Out && t.genres.isNotEmpty() && (kind == null || t.isFilm == (kind == "film")) }.mapNotNull { t ->
                val best = like.maxBy { o -> o.genreList.count { it in t.genreList } }; val shared = best.genreList.filter { it in t.genreList }; val by = like.firstOrNull { it.director.isNotEmpty() && it.director == t.director }
                val points = shared.size * 2.0 / maxOf(best.genreList.size, t.genreList.size, 1) + (if (by != null) 1.0 else 0.0) + (taste.match(t) ?: 60) / 100.0
                if (shared.size < 2 && by == null) null else Triple(t, points, if (by != null) "Also by ${t.director}, like ${by.name}." else "${shared.joinToString(" and ")}, like ${best.name}.")
            }.sortedByDescending { it.second }.take(s.limit?.coerceIn(1, 20) ?: 6).toList()
            if (list.isEmpty()) Answer("Nothing you haven't seen on the phone is close to ${like.joinToString(" or ") { it.name }}.") else Answer("Close to ${like.joinToString(", ") { it.name }}, from what's saved on the phone.", shown = list.map { Shown(it.first, it.third) })
        }
        Do.Genres -> {
            val g = if (s.rules.isEmpty()) map.genres else groups(seen, among, ::score) { it.genreList }; val best = map.favourites(g); val most = map.mostWatched(g)
            if (most.isEmpty() && best.isEmpty()) Answer("Watch and score a few titles first.") else
                Answer(if (best.isNotEmpty()) "You score ${best[0].name.lowercase()} highest" + (if (most.isNotEmpty()) ", and watch ${most[0].name.lowercase()} most." else ".") else "You watch ${most[0].name.lowercase()} most. No genre has $ENOUGH scores yet, so I can't say which you like best.",
                    facts = (if (best.isNotEmpty()) best.take(5).map { it.name to "${oneDecimal(it.average!!)} from ${it.scored}" } else most.take(5).map { it.name to clock(it.minutes) }), links = listOf("Taste map" to "taste"))
        }
        Do.Rare -> map.genres.filter { it.titles > 0 }.sortedBy { it.titles }.let { g -> if (seen.size < 10 || g.isEmpty()) Answer("I can tell once you've watched 10 titles. You're at ${seen.size}.") else Answer("You rarely watch ${g.take(3).joinToString(", ") { it.name.lowercase() }}.", facts = g.take(5).map { it.name to n(it.titles, "title") }, links = listOf("Taste map" to "taste"), more = listOf("Something outside my usual genres")) }
        Do.Taste -> shifts(yearOf(today.year - 1, zone), yearOf(today.year, zone), "${today.year - 1}", "${today.year}").let { x -> if (x.isEmpty()) Answer("There isn't enough history in both ${today.year - 1} and ${today.year} to compare. It takes 5 titles in each.") else Answer(x.joinToString("\n") { "${it.what}: ${it.said}" }, links = listOf("Taste evolution" to "change")) }
        Do.People -> {
            val role = s.role ?: Role.Director
            val g = groups(seen, among, ::score) { t -> if (role == Role.Director) listOf(t.director).takeIf { t.isFilm }.orEmpty() else if (role == Role.Actor) t.cast.split('|') else creditsOn[t.key].orEmpty().filter { it.role == role }.mapNotNull { artists[it.person]?.name } }.filter { it.scored > 0 }
            // With fewer than two scored titles an average would just be that title.
            val best = map.favourites(g, 2).ifEmpty { map.favourites(g, 1) }.let { if (s.low) it.reversed() else it }.take(s.limit?.coerceIn(1, 20) ?: 5)
            if (best.isEmpty()) Answer("None of the titles you scored has a ${role.label.lowercase()} on record yet. Opening a title's page loads its people.") else
                Answer("${best[0].name} has your ${if (s.low) "lowest" else "highest"} average, ${oneDecimal(best[0].average!!)} from ${n(best[0].scored, "title")}.", facts = best.map { it.name to "${oneDecimal(it.average!!)} from ${it.scored}" }, shown = best[0].best.take(12).show(),
                    links = best.take(3).mapNotNull { b -> everyone[plain(b.name)]?.singleOrNull()?.takeIf { it.id > 0 }?.let { it.name to "person/${it.id}" } })
        }
        Do.Follows -> fans.keys.mapNotNull(artists::get).filter { a -> s.role == null || mainRole(a) == s.role }.sortedBy { it.name }.let { f -> val w = s.role?.many?.lowercase() ?: "people"
            if (f.isEmpty()) Answer("You don't follow any $w yet. Open someone's page and tap Follow.", links = listOf("Search" to "search")) else Answer("You follow ${f.size} ${if (f.size == 1) s.role?.label?.lowercase() ?: "person" else w}.", links = f.take(30).map { it.name to "person/${it.id}" }) }
        Do.Next -> {
            if (world != null) { val all = members(world.id).filter { kind == null || it.t.isFilm == (kind == "film") }; val left = inOrder(all, Order.Next, today).first.filter { it.t.due(today) == Due.Out }
                if (left.isEmpty()) Answer("You've seen everything that's out in ${world.name}.", links = listOf(world.name to "universe/${world.id}")) else Answer("Next in ${world.name} is ${left[0].t.name}.", shown = left.take(6).map { Shown(it.t) }, links = listOf(world.name to "universe/${world.id}")) }
            else { val rows = library.filter { !it.isFilm && status(it.key) == Status.Watching }.sortedByDescending { touched(it.key) }.mapNotNull { t -> nextEpisode(episodes[t.key].orEmpty(), seen[t.key].orEmpty(), today)?.let { t to it } }
                if (rows.isEmpty()) Answer("You have no series with an episode waiting.") else Answer(rows[0].let { (t, e) -> "Next is ${t.name}, season ${e.season} episode ${e.number}." }, shown = rows.take(8).map { (t, e) -> Shown(t, "Season ${e.season} episode ${e.number}" + if (e.name.isEmpty()) "" else ", ${e.name}") }) }
        }
        Do.Universe -> {
            if (world == null) { val u = universes.values.map { it to progress(members(it.id), today) }.filter { it.first.followed != null || it.second.seen > 0 }.sortedByDescending { it.second.percent }.take(8)
                return if (u.isEmpty()) Answer("You haven't started any universe yet.", links = listOf("Universes" to "universes")) else Answer("The universes you're in.", facts = u.map { (w, p) -> w.name to "${p.seen} of ${p.total}" }, links = listOf("Universes" to "universes")) }
            val all = members(world.id).filter { kind == null || it.t.isFilm == (kind == "film") }; val p = progress(all, today); val left = inOrder(all, Order.Next, today).first.filter { it.t.due(today) == Due.Out }; val what = if (kind == "film") "films" else if (kind == "series") "series" else "titles"
            Answer(if (p.total == 0) "Nothing in ${world.name} is out yet." else if (p.left == 0) "Yes, you've seen all ${p.total} $what in ${world.name} that are out." else "Not yet. You've seen ${p.seen} of ${p.total} $what in ${world.name}, ${p.left} to go.",
                facts = listOfNotNull("Seen" to "${p.percent}%", "Films" to "${p.filmsSeen} of ${p.films}".takeIf { p.films > 0 }.orEmpty(), "Series" to "${p.seriesSeen} of ${p.series}".takeIf { p.series > 0 }.orEmpty()).filter { it.second.isNotEmpty() },
                shown = left.take(30).map { Shown(it.t) }, links = listOf(world.name to "universe/${world.id}"), more = listOf("What's the next unwatched film in this universe?"))
        }
        Do.Collections -> {
            val name = s.names.firstOrNull()?.name?.let(::plain)
            val x = if (name == null) null else smarts.filter { c -> plain(c.name).let { p -> p == name || name.split(' ').all { w -> w in p } } }
            if (name == null) return if (smarts.isEmpty()) Answer("You have no smart collections yet. Try \"create a collection of thrillers rated above 8\".") else Answer("You have ${n(smarts.size, "smart collection")}.", links = smarts.take(30).map { it.name to "smart/${it.id}" })
            if (x!!.isEmpty()) return Answer("You have no smart collection called ${s.names[0].name}.", links = smarts.take(30).map { it.name to "smart/${it.id}" })
            if (x.size > 1) return Answer("Which one do you mean?", links = x.map { it.name to "smart/${it.id}" })
            val r = x[0].read() ?: return Answer("A newer version of the app made ${x[0].name}, so I can't read its rules.")
            sorted(find(r, services, today).titles, x[0].sort).let { t -> Answer("${n(t.size, "title")} in ${x[0].name}.", r.say(), t.show(), links = listOf(x[0].name to "smart/${x[0].id}")) }
        }
        Do.Say -> Answer(s.text.take(600).ifBlank { "I'm not sure what you mean." })
        else -> null
    }
}

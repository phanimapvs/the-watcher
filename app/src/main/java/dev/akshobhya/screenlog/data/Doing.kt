package dev.akshobhya.screenlog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// Carries out what was asked: reads answers from the library, and does what you tell it with an Undo. It asks first before anything is deleted or many things change.

/** One question with its answers. [step] is what the next question can build on. */
class Turn(val asked: String, val answers: List<Answer>, val step: Step? = null, val byAi: Boolean = false)
private class NotFound(message: String) : Exception(message)
private class Which(val picks: List<Pair<String, Step>>, message: String = "Which one do you mean?") : Exception(message)
/** More than this many changes at once are asked about first. */
private const val MANY = 3; private const val MANY_EPISODES = 10

class Asker(private val repo: Repo, private val settings: Settings, private val ai: Ai) {
    private val today get() = LocalDate.now()

    /** The phone tries by itself first. The AI only gets what the phone can't read, or what you send it with [byAi]. */
    suspend fun ask(text: String, last: Step?, earlier: List<String>, byAi: Boolean = false): Turn {
        val l = repo.lib.filterNotNull().first(); val on = settings.ai.value.on
        val h = withContext(Dispatchers.Default) { l.understand(text, last, today) }
        if (!(byAi && on)) {
            if (h.step != null && h.missed.isEmpty()) { val a = run(h.step, quiet = on); if (a != null) return Turn(text, listOf(a), h.step) }
            if (!on) return if (h.step != null) Turn(text, listOf(run(h.step)!!, Answer("I didn't understand ${h.missed.joinToString(", ") { "\"$it\"" }}, so that part isn't in the answer.")), h.step)
            else Turn(text, listOf(Answer("I didn't get that. Without an AI I understand questions like these, or you can add your own AI key in Settings.", links = listOf("Set up the AI" to "ai"), more = PROMPTS.shuffled().take(3))), last)
        }
        return try {
            val p = ai.plan(text, earlier, today)
            Turn(text, listOfNotNull(p.say.takeIf { it.isNotEmpty() }?.let { Answer(it) }) + all(p.steps), p.steps.lastOrNull { !it.act.changes } ?: last, true)
        } catch (e: AiProblem) { Turn(text, listOfNotNull(Answer(e.message!!, links = listOf("AI settings" to "ai")), h.step?.takeIf { !it.act.changes }?.let { run(it) }), h.step ?: last) }
    }

    private suspend fun all(steps: List<Step>): List<Answer> {
        val change = steps.filter { it.act.changes }; val n = change.sumOf { s -> if (s.act == Do.AddUniverse) 1 else s.names.size.coerceAtLeast(1) }
        if (n <= MANY) return steps.mapNotNull { run(it) }
        val what = change.joinToString("\n") { s -> "${s.act.said}: ${s.names.joinToString(", ") { it.name }}" + (s.number?.let { ", ${oneDecimal(it)}" } ?: "") }
        return steps.filter { !it.act.changes }.mapNotNull { run(it) } + Answer("That's $n changes. Do them all?\n$what", sure = "Do it" to { together(change.mapNotNull { run(it) }) })
    }

    /** Runs one step. When [quiet], a name nobody knows gives null, so that the AI can have a try. */
    suspend fun run(s: Step, quiet: Boolean = false): Answer? = try {
        val l = repo.lib.filterNotNull().first()
        when {
            s.act == Do.Similar && s.names.any { it.key == null } -> { val t = title(l, s, 0); load(t.key); run(s.copy(names = listOf(s.names[0].copy(key = t.key)))) }
            s.act == Do.Suggest -> suggest(l, s)
            s.act == Do.Open -> open(l, s)
            s.act == Do.MakeCollection -> collect(l, s)
            s.act.changes -> if (s.names.size > 1 && s.act != Do.AddUniverse) together(each(l, s).map { change(l, it) }) else change(l, s)
            else -> withContext(Dispatchers.Default) { l.answer(s, settings.services.value, today, ZoneId.systemDefault(), settings.evening.value) } ?: Answer("I don't know that title well enough yet. Open its page once and ask again.")
        }
    } catch (e: Which) { Answer(e.message!!, picks = e.picks) } catch (e: NotFound) { if (quiet) null else Answer(e.message!!) } catch (e: Unclear) { Answer(e.message!!) } catch (e: TmdbProblem) { Answer(e.message!!) }

    /** One step for every name. All names are found first, so an unclear one stops it before anything has changed. */
    private suspend fun each(l: Lib, s: Step): List<Step> {
        if (s.act !in TITLES) return s.names.map { s.copy(names = listOf(it)) }
        return s.names.indices.map { i -> s.copy(names = listOf(s.names[i].copy(key = title(l, s, i).key))) }
    }
    /** Offline, what's on the phone has to do. A series without its episodes can't. */
    private suspend fun load(key: String) { try { repo.refresh(key) } catch (e: TmdbProblem) { if (key[0] == 't' && repo.episodesOf(key).isEmpty()) throw e } }
    private fun together(a: List<Answer>) = Answer(a.joinToString("\n") { it.text }, shown = a.flatMap { it.shown }, links = a.flatMap { it.links }.distinct().take(6), picks = a.flatMap { it.picks }, undo = a.mapNotNull { it.undo }.takeIf { it.isNotEmpty() }?.let { u -> { u.asReversed().forEach { it() } } }, sure = a.firstNotNullOfOrNull { it.sure })

    private fun fits(t: Title, c: Called, near: Int = 1) = plain(t.name) == plain(c.name) && (c.kind == null || t.isFilm == (c.kind == "film")) && (c.year == null || t.year?.toIntOrNull()?.let { it in c.year - near..c.year + near } == true)
    /** The title that name number [i] stands for: yours first, then TMDB's. It is saved, so its page can open. */
    private suspend fun title(l: Lib, s: Step, i: Int): Title {
        val c = s.names.getOrNull(i) ?: throw NotFound("Which title do you mean? Say its name.")
        fun pick(t: List<Title>) = Which(t.take(5).map { x -> "${x.name}, ${listOfNotNull(if (x.isFilm) "film" else "series", x.year).joinToString(" ")}" to s.copy(names = s.names.mapIndexed { n, o -> if (n == i) o.copy(key = x.key) else o }) })
        c.key?.let { k -> return repo.saved(k) ?: throw NotFound("I can't find ${c.name} any more.") }
        val mine = l.library.filter { fits(it, c) }
        if (mine.size == 1) return mine[0]; if (mine.size > 1) throw pick(mine)
        val got = try { repo.search(c.name).found.titles } catch (e: TmdbProblem) { l.titles.values.filter { fits(it, c) }.ifEmpty { throw e } }
        got.take(10).forEach { repo.remember(it) }
        // Several films can share a name. Without a year, only one that is far better known than the rest is taken for granted.
        val exact = got.filter { fits(it, c) }
        return when { exact.size == 1 || exact.isNotEmpty() && c.year != null -> exact[0]; exact.size > 1 -> throw pick(exact); got.isEmpty() -> throw NotFound("I can't find anything called ${c.name}."); else -> throw if (plain(got[0].name).let { n -> plain(c.name).let { n in it || it in n } }) pick(got) else NotFound("I can't find anything called ${c.name}.") }
    }
    private suspend fun person(l: Lib, c: Called): Artist {
        l.everyone[plain(c.name)]?.filter { it.id > 0 }?.singleOrNull()?.let { return it }
        val p = repo.search(c.name).found.people.let { all -> all.firstOrNull { plain(it.name) == plain(c.name) } ?: all.firstOrNull() } ?: throw NotFound("I can't find anyone called ${c.name}.")
        repo.meet(p); return Artist(p.id, p.name, p.photo, p.dept)
    }

    private suspend fun change(l: Lib, s: Step): Answer {
        val c = s.names.firstOrNull() ?: throw NotFound("Say the name too, and I'll do it.")
        if (s.act in TITLES) { val t = title(l, s, 0); return onTitle(l, s, t) }
        return when (s.act) {
            Do.FollowPerson, Do.UnfollowPerson -> {
                if (s.act == Do.FollowPerson) l.universeCalled(c.name)?.let { return change(l, s.copy(act = Do.FollowUniverse)) }
                val a = person(l, c); val fan = l.fans[a.id]; val page = listOf(a.name to "person/${a.id}")
                if (s.act == Do.UnfollowPerson) { if (fan == null) Answer("You don't follow ${a.name}.", links = page) else { repo.unfollowPerson(a.id); Answer("You no longer follow ${a.name}.", links = page, undo = { repo.saveFan(fan) }) } }
                else if (fan != null) Answer("You already follow ${a.name}.", links = page) else { repo.followPerson(a.id); Answer("You follow ${a.name} now.", links = page, undo = { repo.unfollowPerson(a.id) }) }
            }
            Do.FollowUniverse, Do.UnfollowUniverse -> {
                val u = l.universeCalled(c.name) ?: throw NotFound("There's no universe called ${c.name} in the app. Try \"add the ${c.name} universe\"."); val on = s.act == Do.FollowUniverse
                repo.saveUniverse(u.copy(followed = if (on) System.currentTimeMillis() else null)); Answer(if (on) "${u.name} is in your interests now." else "${u.name} is out of your interests.", links = listOf(u.name to "universe/${u.id}"), undo = { repo.saveUniverse(u) })
            }
            Do.RemoveUniverse -> {
                val u = l.universeCalled(c.name) ?: throw NotFound("There's no universe called ${c.name} in the app.")
                val go: suspend () -> Answer = { val back = repo.deleteUniverse(u); Answer("${u.name} removed. Your titles and scores stay.", links = listOf("Universes" to "universes"), undo = back) }
                // A built-in one can always be put back; one you made is gone.
                if (u.source == From.Wikidata) go() else Answer("Delete ${u.name}? Your titles and scores stay.", sure = "Delete it" to go)
            }
            Do.AddUniverse -> addUniverse(l, s, c)
            else -> throw NotFound("I can't do that yet.")
        }
    }

    private suspend fun onTitle(l: Lib, s: Step, t: Title): Answer {
        val card = listOf(Shown(t))
        val views = repo.viewingsOf(t.key)
        return when (s.act) {
            Do.List -> if (repo.saved(t.key)?.listedAt != null) Answer("${t.name} is already on To watch.", shown = card) else { repo.remember(t); repo.list(t.key, true); Answer("${t.name} is on To watch.", shown = card, undo = { repo.relist(t.key, null) }) }
            Do.Unlist -> { val at = repo.saved(t.key)?.listedAt; if (at == null) Answer("${t.name} isn't on To watch.", shown = card) else { repo.list(t.key, false); Answer("${t.name} is off To watch.", shown = card, undo = { repo.relist(t.key, at) }) } }
            Do.Pause, Do.Drop, Do.Resume -> { val to = when (s.act) { Do.Pause -> Status.Paused; Do.Drop -> Status.Dropped; else -> Status.Watching }; val back = repo.track(t, to); Answer("${t.name}: ${to.label.lowercase()}.", shown = card, undo = back) }
            Do.Unwatch -> if (views.isEmpty()) Answer("${t.name} isn't marked as watched.", shown = card) else Answer("Take ${if (views.size == 1) "your viewing" else "all ${views.size} viewings"} of ${t.name} out of your history, with ${if (views.size == 1) "its score and notes" else "their scores and notes"}?", shown = card, sure = "Take out" to { repo.remove(views.map { it.id }); Answer("${t.name} is marked as not watched.", undo = { repo.restore(views) }) })
            Do.AddToShelf -> {
                val shelf = l.shelves.firstOrNull { plain(it.name) == plain(s.text) }
                if (s.text.isBlank()) Answer("Which collection should ${t.name} go in?", shown = card)
                else if (shelf != null) { repo.putOn(shelf.id, t, true); Answer("${t.name} is in ${shelf.name}.", shown = card, links = listOf(shelf.name to "shelf/${shelf.id}"), undo = { repo.putOn(shelf.id, t, false) }) }
                else Answer("You have no collection called ${s.text}. Make it with ${t.name} in it?", shown = card, sure = "Make it" to { val made = Shelf(name = s.text.take(60), at = System.currentTimeMillis()).let { it.copy(id = repo.saveShelf(it)) }; repo.putOn(made.id, t, true); Answer("${t.name} is in your new collection ${made.name}.", links = listOf(made.name to "shelf/${made.id}"), undo = { repo.deleteShelf(made, listOf(t.key)) }) })
            }
            Do.Watch -> watch(s, t, views, card)
            else -> score(s, t, views, card)
        }
    }

    private suspend fun watch(s: Step, t: Title, views: List<Viewing>, card: List<Shown>): Answer {
        load(t.key); val now = repo.saved(t.key) ?: t
        val day = s.from?.let(::date)?.takeIf { it < today }; val at = day?.atTime(20, 0)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: System.currentTimeMillis(); val on = if (day == null) "" else " on ${day.dayOfMonth} ${day.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${day.year}"
        if (now.due(today) != Due.Out) return Answer("${t.name} isn't out yet.", shown = card)
        if (t.isFilm) {
            val go: suspend () -> Answer = { val w = repo.log(Viewing(title = t.key, at = at, minutes = now.minutes ?: 0)); Answer("${t.name} is marked as watched$on.", shown = card, links = w?.let { listOf("Score it" to "viewing/${it.ids[0]}") }.orEmpty(), undo = w?.let { { repo.unwatch(it) } }) }
            return if (views.isEmpty()) go() else Answer("You've already watched ${t.name}. Add another viewing?", shown = card, sure = "Add it" to go)
        }
        val aired = airedEpisodes(repo.episodesOf(t.key), today); val which = if (s.episode != null) aired.filter { it.season == (s.season ?: 1) && it.number == s.episode } else unseen(aired, views, today).filter { s.season == null || it.season == s.season }
        if (which.isEmpty()) return Answer(if (s.episode != null) "${t.name} has no season ${s.season ?: 1} episode ${s.episode} that's out." else "There's nothing left to mark in ${t.name}${s.season?.let { ", season $it" } ?: ""}.", shown = card)
        val what = if (s.episode != null) "season ${s.season ?: 1} episode ${s.episode}" else if (which.size == 1) "1 episode" else "${which.size} episodes"
        val go: suspend () -> Answer = { val w = repo.watchEpisodes(which, at = at); Answer(if (w == null) "That was marked already." else "${t.name}: $what marked as watched$on.", shown = card, undo = w?.let { { repo.unwatch(it) } }) }
        return if (which.size > MANY_EPISODES) Answer("Mark $what of ${t.name} as watched?", shown = card, sure = "Mark them" to go) else go()
    }

    private suspend fun score(s: Step, t: Title, views: List<Viewing>, card: List<Shown>): Answer {
        val n = s.number?.takeIf { it in 0.0..10.0 } ?: return Answer("Give a score from 0 to 10, such as \"rate ${t.name} 8\".", shown = card)
        val v = views.filter { t.isFilm || s.episode != null && it.season == (s.season ?: 1) && it.episode == s.episode }.maxByOrNull { it.at }; val told = "You gave ${t.name}${if (s.episode != null && !t.isFilm) ", season ${s.season ?: 1} episode ${s.episode}," else ""} ${oneDecimal(n)}."
        if (v != null) { repo.edit(v.copy(score = n)); return Answer(told, shown = card, undo = { repo.edit(v) }) }
        if (t.isFilm) return Answer("${t.name} isn't marked as watched. Mark it, and score it ${oneDecimal(n)}?", shown = card, sure = "Yes" to {
            load(t.key); val w = repo.log(Viewing(title = t.key, at = System.currentTimeMillis(), minutes = repo.saved(t.key)?.minutes ?: 0, score = n)); Answer("$told It's marked as watched too.", shown = card, undo = w?.let { { repo.unwatch(it) } }) })
        if (s.episode != null) return Answer("Mark that episode as watched first, then you can score it.", shown = card)
        repo.remember(t); val old = repo.ratingOf(t.key); repo.rate((old ?: Rating(t.key)).copy(score = n)); return Answer(told, shown = card, undo = { repo.rate(old ?: Rating(t.key)) })
    }

    private suspend fun addUniverse(l: Lib, s: Step, c: Called): Answer {
        // Typed: the name itself. From the AI: the name in [text] and the titles in [names].
        val name = s.text.ifEmpty { c.name }; val titles = if (s.text.isEmpty()) emptyList() else s.names
        fun page(id: String) = listOf(name to "universe/$id")
        c.key?.let { k -> val u = Universe(k, c.name, "Film series", source = From.Tmdb); repo.saveUniverse(u); return Answer("${c.name} is in your universes.", links = page(k), undo = { repo.deleteUniverse(u) }) }
        l.universeCalled(name)?.let { return Answer("${it.name} is already in the app.", links = listOf(it.name to "universe/${it.id}")) }
        l.removed.firstOrNull { plain(it.name) == plain(name) || plain(name) in plain(it.name) }?.let { u -> repo.saveUniverse(u.copy(hidden = false)); return Answer("${u.name} is back.", links = listOf(u.name to "universe/${u.id}"), undo = { repo.saveUniverse(u) }) }
        val series = repo.findUniverses(name).filter { it.id !in l.universes }.take(5).map { it.name to Step(Do.AddUniverse, listOf(Called(it.name, key = it.id))) }
        val (found, lost) = look(titles)
        if (found.size > 1) return Answer("$name has ${found.size} titles on TMDB. Add it to your universes?" + (if (lost > 0) " I left out $lost that TMDB doesn't have under that name." else ""), "The list of titles comes from the AI, so check it. You can take titles out or add more on its page.", found.map { Shown(it.first) }, picks = series, sure = "Add it" to {
            val u = Universe("u${System.currentTimeMillis()}", name.take(80), "Mine", source = From.Mine); repo.saveUniverse(u); found.forEach { repo.putIn(u.id, it.first, true) }; Answer("$name is in your universes, with ${found.size} titles.", links = page(u.id), undo = { repo.deleteUniverse(u) }) })
        return if (series.isEmpty()) throw NotFound("TMDB has no film series called $name.") else Answer("TMDB has ${if (series.size == 1) "this one" else "these"}. Tap to add.", picks = series)
    }

    /** Looks titles up on TMDB, a few at a time. Only one with the same name, and the right year, counts. */
    private suspend fun look(names: List<Called>): Pair<List<Pair<Title, String>>, Int> {
        val got = names.distinctBy { plain(it.name) to it.year }.chunked(6).flatMap { some -> coroutineScope { some.map { c -> async { try { repo.lookUp(c.name).let { r -> r.firstOrNull { fits(it, c) } ?: r.firstOrNull { c.year != null && it.year == "${c.year}" && plain(it.name).let { n -> plain(c.name).let { n.startsWith(it) || it.startsWith(n) } } } } } catch (_: TmdbProblem.Server) { null }?.let { it to c.why } } }.awaitAll() } }
        val ok = got.filterNotNull().distinctBy { it.first.key }; ok.forEach { repo.remember(it.first) }
        return ok to got.count { it == null }
    }
    private suspend fun suggest(l: Lib, s: Step): Answer {
        val (found, lost) = look(s.names); if (found.isEmpty()) return Answer("The AI's ideas aren't on TMDB, so I have nothing to show. Try asking differently.")
        val (seen, new) = found.partition { it.first.key in l.seen }; val show = new.ifEmpty { seen }
        return Answer(if (new.isEmpty()) "You've seen ${if (seen.size == 1) "it" else "all of these"} already." else if (new.size == 1) "This may be it." else "Ideas from the AI, looked up on TMDB.", listOfNotNull(seen.takeIf { new.isNotEmpty() && it.isNotEmpty() }?.let { x -> "Left out because you've seen ${if (x.size == 1) "it" else "them"}: ${x.joinToString(", ") { it.first.name }}." }, lost.takeIf { it > 0 }?.let { "$it more ${if (it == 1) "wasn't" else "weren't"} on TMDB." }).joinToString(" "), show.map { Shown(it.first, it.second) })
    }
    private suspend fun open(l: Lib, s: Step): Answer {
        val c = s.names.firstOrNull() ?: throw NotFound("What should I open?")
        l.universeCalled(c.name)?.let { return Answer("Here it is.", links = listOf(it.name to "universe/${it.id}")) }
        l.everyone[plain(c.name)]?.singleOrNull { it.id > 0 }?.let { return Answer("Here they are.", links = listOf(it.name to "person/${it.id}")) }
        return title(l, s, 0).let { Answer("Here it is.", shown = listOf(Shown(it))) }
    }

    private suspend fun collect(l: Lib, s: Step): Answer {
        if (s.rules.isEmpty()) return Answer("Say what belongs in it, such as \"create a collection of thrillers rated above 8\".")
        val r = l.ruleSet(s, settings.services.value); val m = withContext(Dispatchers.Default) { l.find(r, settings.services.value, today) }
        val name = s.text.ifBlank { r.parts.flatMap { it.rules }.sortedBy { it.picks.isEmpty() }.joinToString(", ") { x -> if (x.picks.isEmpty()) x.say().lowercase(Locale.ENGLISH) else (if (x.op == Op.IsNot) "not " else "") + x.picks.joinToString(" or ") { it.name } } }.take(60).replaceFirstChar { it.uppercase() }
        return Answer("Make a smart collection called $name? It has ${m.titles.size} ${if (m.titles.size == 1) "title" else "titles"} now and keeps itself up to date.", r.say(), l.sorted(m.titles, s.sort ?: Sort.Added).map { Shown(it) }, rules = r, sure = "Create it" to {
            val at = System.currentTimeMillis(); val made = Smart(name = name, rules = r.toJson(), sort = s.sort ?: Sort.Added, at = at, changed = at).let { it.copy(id = repo.saveSmart(it)) }
            Answer("$name is made.", shown = l.sorted(m.titles, made.sort).map { Shown(it) }, links = listOf(name to "smart/${made.id}"), undo = { repo.deleteSmart(made) }) })
    }

    companion object { private val TITLES = setOf(Do.Watch, Do.Unwatch, Do.Score, Do.List, Do.Unlist, Do.Pause, Do.Drop, Do.Resume, Do.AddToShelf) }
}
private val Do.said get() = when (this) { Do.Watch -> "Mark as watched"; Do.Unwatch -> "Mark as not watched"; Do.Score -> "Score"; Do.List -> "Add to To watch"; Do.Unlist -> "Take off To watch"; Do.Pause -> "Pause"; Do.Drop -> "Drop"; Do.Resume -> "Resume"
    Do.FollowPerson, Do.FollowUniverse -> "Follow"; Do.UnfollowPerson, Do.UnfollowUniverse -> "Stop following"; Do.AddUniverse -> "Add the universe"; Do.RemoveUniverse -> "Remove the universe"; Do.AddToShelf -> "Add to a collection"; else -> name }

package dev.akshobhya.screenlog.ui

import android.os.SystemClock
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Something you're in the middle of: a series and its [next] episode, or a film stopped at [place]. */
private class OnTheGo(val t: Title, val next: Episode?, val left: Int, val seen: Int, val minutes: Int?, val place: Int?)

/** "ends 22:16" if you started now. */
fun endsAt(minutes: Int): String = LocalTime.now().plusMinutes(minutes.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))

private var lastMark = 0L

fun Ui.markEpisode(show: Title, e: Episode, rewatch: Boolean = false) = scope.launch {
    // The button moves on to the next episode at once, so a double tap would mark that one too.
    val now = SystemClock.uptimeMillis()
    if (now - lastMark < 700) return@launch
    lastMark = now
    val w = repo.watchEpisodes(listOf(e), rewatch) ?: return@launch
    undo("${show.name} S${e.season} E${e.number} watched") { repo.unwatch(w) }
}

// How long you've got, what to continue, your week, what's saved, and ideas from TMDB.
@Composable
fun HomeScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now()
    val going = remember(l, today) {
        l.library.filter { l.status(it.key) == Status.Watching }.sortedByDescending { l.touched(it.key) }.mapNotNull { t ->
            if (t.isFilm) return@mapNotNull OnTheGo(t, null, 0, 0, l.sitting(t, today), l.place(t.key))
            val eps = l.episodes[t.key].orEmpty(); val seen = l.seen[t.key].orEmpty(); val left = unseen(eps, seen, today).size
            nextEpisode(eps, seen, today)?.let { OnTheGo(t, it, left, airedEpisodes(eps, today).size - left, it.minutes, null) }
        }
    }
    val films = remember(l) { l.listed.filter { it.isFilm && l.status(it.key) == Status.Planned } }
    val like = remember(l) { likedLately(l) }
    var ideas by remember { mutableStateOf(ui.repo.ideas) }
    var problem by remember { mutableStateOf<TmdbProblem?>(null) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(like?.key, again) { try { ideas = ui.repo.loadIdeas(like); problem = null } catch (e: TmdbProblem) { problem = e } }
    val evening by ui.settings.evening.collectAsStateWithLifecycle(); var time by remember { mutableIntStateOf(evening) }
    // The count follows the finger. The two cards are chosen again only when you let go.
    val sizes = remember(l, today) { l.library.filter { val s = l.status(it.key); s != Status.Completed && s != Status.Dropped && !it.upcoming(today) }.mapNotNull { l.sitting(it, today) } }
    val fits = remember(l, evening, today) { l.tonight(Night(evening), today).best.filter { it.t.key != going.firstOrNull()?.t?.key && l.status(it.t.key) != null }.take(2) }
    val ahead = remember(l, today) { l.ahead(today, 7) }
    val fresh = remember(l, ideas) { ideas?.newTo(l) }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = DockSpace), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Spacer(Modifier.height(6.dp)) }
        val stuck = problem
        if (stuck is TmdbProblem.NoKey || stuck is TmdbProblem.BadKey) item(key = "key") {
            Nothing(if (stuck is TmdbProblem.NoKey) "Add your TMDB key" else "Your TMDB key stopped working", "It's free, and it fills this page with films and series to watch.", "Open Settings", Modifier.padding(vertical = 40.dp)) { ui.go("settings") }
        } else if (going.isEmpty() && films.isEmpty()) item(key = "start") {
            Nothing("What have you watched?", "Mark what you've seen to make this page yours.", "Find something", Modifier.padding(vertical = 20.dp)) { ui.go("search") }
        }
        if (sizes.isNotEmpty()) item(key = "time") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) { Txt("How long have you got?", 15, color = p.text); Txt(clock(time), 50, weight = Heavy, tight = true, lines = 1) }
                    val n = sizes.count { it <= time }; Txt(if (n == 1) "1 title fits" else "$n titles fit", 15, Modifier.padding(bottom = 10.dp), color = p.accent)
                }
                TimeSlider(time, Modifier.padding(top = 4.dp), { time = it }) { ui.settings.setEvening(it) }
            }
        }
        going.firstOrNull()?.let { g ->
            item(key = "next") {
                val shape = RoundedCornerShape(30.dp)
                Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(230.dp).tap("Open ${g.t.name}", shape) { ui.go("title/next/${g.t.key}") }.border(1.dp, p.edge, shape)) {
                    Art(g.t, "w780", Modifier.fillMaxSize().clip(shape).fadeUp(.15f, p.bg), wide = true, shared = "next")
                    Row(Modifier.align(Alignment.BottomStart).padding(18.dp, 14.dp, 14.dp, 14.dp), verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Txt((if (g.next != null) "Your next episode" else "Carry on") + (g.minutes?.let { ", ends ${endsAt(it)}" } ?: ""), 14, color = p.accent)
                            Txt(g.t.name, 26, Modifier.padding(top = 4.dp), Heavy, lines = 2)
                            Txt(if (g.next != null) "S${g.next.season} E${g.next.number}" + (g.minutes?.let { ", $it min" } ?: "") else g.place?.let { "From ${clock(it)}" + (g.minutes?.let { m -> ", ${clock(m)} left" } ?: "") } ?: "Started", 14, Modifier.padding(top = 5.dp), color = p.text)
                        }
                        IconBtn(Ico.Check, if (g.next != null) "Mark ${g.t.name} episode ${g.next.number} watched" else "Finished ${g.t.name}", bg = p.accent, color = p.ink, size = 52.dp) {
                            if (g.next != null) ui.markEpisode(g.t, g.next) else ui.finishFilm(g.t, l.seen[g.t.key] != null)
                        }
                    }
                }
            }
        }
        if (fits.isNotEmpty()) item(key = "fits") {
            Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp)) {
                fits.forEach { f ->
                    val shape = RoundedCornerShape(26.dp); val e = f.episodes; val said = (if (e.isEmpty()) "Film" else if (e.size == 1) "S${e[0].season} E${e[0].number}" else "${e.size} episodes") + ", ${clock(f.minutes)}"
                    Box(Modifier.weight(1f).height(136.dp).tap("${f.t.name}, $said, ends ${endsAt(f.minutes)}", shape) { ui.go("title/fit/${f.t.key}") }.border(1.dp, p.line, shape)) {
                        Art(f.t, "w500", Modifier.fillMaxSize().clip(shape).fadeUp(.1f, p.bg), wide = true, shared = "fit")
                        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) { Txt(f.t.name, 16, weight = Heavy, lines = 2); Txt(said, 13, Modifier.padding(top = 3.dp), Medium, p.text, 1); Txt("Ends ${endsAt(f.minutes)}", 13, Modifier.padding(top = 3.dp), color = p.accent) }
                    }
                }
                if (fits.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (l.library.isNotEmpty()) item(key = "night") { Box(Modifier.padding(14.dp, 2.dp)) { Line(Ico.Moon, "Cinema night", "Plan an evening") { ui.go("night") } } }
        if (going.size > 1) item(key = "go") {
            Heading("Also on the go", Modifier.padding(20.dp, 10.dp, 20.dp, 12.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(going.drop(1), key = { it.t.key }) { g ->
                    val left = if (g.next != null) "${g.left} left" else if (g.place != null && g.minutes != null) "${clock(g.minutes)} left" else "started"
                    Column(Modifier.width(88.dp).tap("${g.t.name}, $left", RoundedCornerShape(20.dp)) { ui.go("title/none/${g.t.key}") }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Round(g.t, 76.dp, if (g.next != null) g.seen / (g.seen + g.left).toFloat() else (g.place ?: 0) / (g.t.minutes ?: 120).toFloat(), steps = g.seen + g.left)
                        Txt(g.t.name, 13, Modifier.padding(top = 8.dp), lines = 1, align = TextAlign.Center)
                        Txt(left, 13, Modifier.padding(top = 2.dp), Medium, p.dim, 1)
                    }
                }
            }
        }
        if (l.library.isNotEmpty()) item(key = "week") {
            Row(Modifier.padding(20.dp, 6.dp, 14.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) { Heading("Your week", Modifier.weight(1f)); Box(Modifier.tap("Open your week") { ui.go("week") }.heightIn(min = 44.dp).padding(horizontal = 12.dp), Alignment.Center) { Txt("Open", 15, color = p.accent) } }
            WeekStrip(l, ahead, today) { ui.go("week") }
        }
        item(key = "radar") { val n = ahead.values.flatten().count { it is Opens }; Box(Modifier.padding(14.dp, 6.dp, 14.dp, 0.dp)) { Line(Ico.Bell, "Release radar", if (n == 0) "What's coming out" else if (n == 1) "1 of yours this week" else "$n of yours this week") { ui.go("radar") } } }
        if (l.library.isNotEmpty()) item(key = "pick") { Box(Modifier.padding(14.dp, 6.dp)) { Line(Ico.Dice, "Pick for me", "Can't decide?") { ui.go("pick") } } }
        if (films.isNotEmpty()) item(key = "list") {
            Heading("From your list", Modifier.padding(20.dp, 10.dp, 20.dp, 12.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(films, key = { it.key }) { Poster(it, "home", Modifier.size(112.dp, 164.dp), lengthLabel(it)) }
            }
        }
        if (fresh != null) {
            ideaRow("Because you watched ${fresh.because?.name}", fresh.similar)
            ideaRow("Films people watch this week", fresh.films)
            ideaRow("Series people watch this week", fresh.series)
        } else if (stuck is TmdbProblem.Offline || stuck is TmdbProblem.Server) item(key = "offline") {
            Nothing("No suggestions right now", stuck.message!!, "Try again", Modifier.padding(vertical = 20.dp)) { again++ }
        }
    }
}

private fun LazyListScope.ideaRow(name: String, titles: List<Title>) {
    if (titles.isNotEmpty()) item(key = name) {
        Heading(name, Modifier.padding(20.dp, 10.dp, 20.dp, 12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(titles, key = { it.key }) { Poster(it, "home", Modifier.size(112.dp, 164.dp), it.year) }
        }
    }
}

/** How long it is, or when it comes out if it isn't out yet. */
fun lengthLabel(t: Title): String? {
    val out = t.released?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return if (out != null && out > LocalDate.now()) "Out " + out.format(DateTimeFormatter.ofPattern(if (out.year > LocalDate.now().year + 1) "yyyy" else "d MMM")) else t.minutes?.let(::clock)
}

/** A poster card with its name inside; opens the title's page. */
@Composable
fun Poster(t: Title, from: String, modifier: Modifier, sub: String?, badge: String? = null) {
    val ui = LocalUi.current; val p = pal; val shape = RoundedCornerShape(20.dp)
    Box(modifier.tap(listOfNotNull(t.name, sub, badge?.let { "your score $it" }).joinToString(", "), shape) { ui.scope.launch { ui.repo.remember(t); ui.go("title/$from/${t.key}") } }.border(1.dp, p.line, shape)) {
        Art(t, "w342", Modifier.fillMaxSize().clip(shape).fadeUp(.4f, p.bg), shared = from)
        Column(Modifier.align(Alignment.BottomStart).padding(11.dp)) {
            Txt(t.name, 14, lines = 2); if (sub != null) Txt(sub, 13, Modifier.padding(top = 3.dp), color = p.accent)
        }
        if (badge != null) Box(Modifier.padding(8.dp).clip(RoundedCornerShape(12.dp)).then(Modifier.room(p)).padding(9.dp, 4.dp)) { Txt(badge, 13, weight = Heavy, color = p.accent) }
    }
}

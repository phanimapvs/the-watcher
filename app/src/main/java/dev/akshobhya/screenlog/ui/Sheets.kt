package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Marks a film finished and opens that viewing, ready to score. */
fun Ui.finishFilm(t: Title, rewatch: Boolean) = scope.launch {
    val w = repo.watchFilm(t, rewatch) ?: return@launch
    go("viewing/${w.ids[0]}"); undo(if (rewatch) "Another viewing added" else "${t.name} watched") { repo.unwatch(w) }
}

fun Ui.markEpisodes(list: List<Episode>) = scope.launch { repo.watchEpisodes(list)?.let { w -> undo("${w.ids.size} ${if (w.ids.size == 1) "episode" else "episodes"} watched") { repo.unwatch(w) } } }

/** Moves a title to another status without touching what you've watched. */
fun Ui.setStatus(l: Lib, t: Title, to: Status) {
    val views = l.seen[t.key].orEmpty(); val eps = l.episodes[t.key].orEmpty(); val today = LocalDate.now()
    // Where it would stand without your pause or drop.
    val under = statusOf(t, null, l.place(t.key) != null, views, eps, today)
    if (to == Status.Completed && under != to) {
        if (t.isFilm) finishFilm(t, views.isNotEmpty()) else markEpisodes(unseen(eps, views, today))
        return
    }
    scope.launch {
        val back = repo.track(t, if (under == to || to == Status.Planned) null else to)
        if (to == Status.Planned && t.listedAt == null) repo.list(t.key, true)
        undo("${t.name}: ${to.label.lowercase()}", back)
    }
}

@Composable
fun StatusSheet(l: Lib, t: Title, close: () -> Unit) {
    val ui = LocalUi.current; val now = l.status(t.key); val today = LocalDate.now()
    val under = remember(l, t) { statusOf(t, null, l.place(t.key) != null, l.seen[t.key].orEmpty(), l.episodes[t.key].orEmpty(), today) }
    val started = l.place(t.key) != null || !t.isFilm && l.seen[t.key] != null
    val left = remember(l, t) { unseen(l.episodes[t.key].orEmpty(), l.seen[t.key].orEmpty(), today).size }
    Sheet("Your status", close) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Status.entries.forEach { s ->
                val hint = when (s) {
                    Status.Planned -> "On your To watch list"
                    Status.Watching -> if (t.isFilm) "Started, not finished" else "Shows up on Home with its next episode"
                    Status.Paused -> "Off Home until you resume. Nothing is lost"
                    Status.Completed -> if (t.isFilm) "Adds a viewing you can score" else if (left > 0) if (left == 1) "Marks the last episode as watched" else "Marks the $left episodes left as watched" else "Every episode seen"
                    Status.Dropped -> "Off Home and your list. What you watched stays"
                }
                val fits = when (s) { Status.Planned -> !started; Status.Completed -> t.isFilm || left > 0 || under == s; else -> true }
                if (fits) Choice(s.label, hint, s == now) { if (s != now) ui.setStatus(l, t, s); close() }
            }
            if (l.tracks[t.key] != null && !started && l.seen[t.key] == null) Choice("No status", "Not started after all", false) { ui.scope.launch { ui.undo("${t.name}: no status", ui.repo.track(t, null)) }; close() }
        }
    }
}

/** Where you stopped a film, and the times you stopped before. */
@Composable
fun PlaceSheet(l: Lib, t: Title, close: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val max = (t.minutes ?: 240).coerceAtLeast(2)
    val open = l.sittings[t.key].orEmpty().filter { it.viewing == null }
    var at by remember { mutableIntStateOf((open.firstOrNull()?.minute ?: (max / 2)).coerceIn(1, max)) }
    Sheet("Where did you stop?", close) {
        Txt(clock(at), 46, weight = Heavy, color = p.accent, tight = true)
        Txt(if (t.minutes != null) "${clock(max - at)} left" else "The film's length isn't known yet", 15, Modifier.padding(top = 4.dp, bottom = 14.dp), color = p.dim)
        MinuteBar(at, max) { at = it }
        BigBtn("Save my place", Ico.Check, Modifier.padding(top = 18.dp).fillMaxWidth()) { ui.scope.launch { val back = ui.repo.stopAt(t, at); ui.undo("Saved at ${clock(at)}", back) }; close() }
        if (open.isNotEmpty()) {
            Heading("Your sittings", Modifier.padding(top = 20.dp, bottom = 4.dp), 16)
            Column(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState())) {
                open.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Txt("Stopped at ${clock(s.minute)}", 15, Modifier.weight(1f)); Txt(Instant.ofEpochMilli(s.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, HH:mm")), 14, weight = Medium, color = p.dim)
                        IconBtn(Ico.Close, "Remove this sitting", color = p.dim) { ui.scope.launch { ui.undo("Sitting removed", ui.repo.removeSitting(s)) } }
                    }
                }
            }
        }
    }
}

/** Which of your collections a title is in. */
@Composable
fun ShelvesSheet(l: Lib, t: Title, close: () -> Unit) {
    val ui = LocalUi.current; var making by remember { mutableStateOf(false) }
    if (making) ShelfEditor(l, null, t, close) else Sheet("Collections", close) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (l.shelves.isEmpty()) Txt("Group films and series any way you like. A title can be in as many collections as you want.", 15, Modifier.padding(bottom = 14.dp), Medium, pal.dim)
            l.shelves.forEach { s ->
                val on = t.key in l.onShelf[s.id].orEmpty()
                Choice(s.name, titles(l.onShelf[s.id]?.size ?: 0), on) { ui.scope.launch { ui.repo.putOn(s.id, t, !on) } }
            }
        }
        BigBtn("New collection", Ico.Plus, Modifier.padding(top = 12.dp).fillMaxWidth(), solid = l.shelves.isEmpty()) { making = true }
    }
}

fun titles(n: Int) = when (n) { 0 -> "Nothing yet"; 1 -> "1 title"; else -> "$n titles" }

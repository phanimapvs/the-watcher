package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Log something you watched, from anywhere: pick it, change the day or score if you like, save. */
@Composable
fun LogScreen(l: Lib, given: String) {
    var key by rememberSaveable { mutableStateOf(given.takeIf { it != "-" }) }
    val t = key?.let(l.titles::get)
    if (t == null) Choose(l) { key = it } else key(t.key) { Entry(l, t) { key = null } }
}

@Composable
private fun Choose(l: Lib, pick: (String) -> Unit) {
    val ui = LocalUi.current; val p = pal
    var text by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf(emptyList<Title>()) }; var problem by remember { mutableStateOf<TmdbProblem?>(null) }
    val q = text.trim()
    LaunchedEffect(q) {
        problem = null; found = emptyList()
        if (q.length < 2) return@LaunchedEffect
        delay(350) // waits for you to stop typing
        try { found = ui.repo.search(q).found.titles } catch (e: TmdbProblem) { problem = e }
    }
    val mine = remember(l, q) {
        if (q.isEmpty()) l.library.filter { l.status(it.key) == Status.Watching }.sortedByDescending { l.touched(it.key) } + l.listed.filter { l.status(it.key) != Status.Watching }
        else l.library.filter { it.name.contains(q, ignoreCase = true) }.sortedByDescending { l.touched(it.key) }
    }.take(20)
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(bottom = 30.dp)) {
        item(key = "top") {
            Row(Modifier.padding(6.dp, 6.dp, 20.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn(Ico.Close, "Close") { ui.back() }; Heading("What did you watch?") }
            Field(text, "Search a film or series", "Search a film or series", Modifier.padding(horizontal = 14.dp)) { text = it.take(100) }
            Spacer(Modifier.height(10.dp))
        }
        if (q.isEmpty() && mine.isEmpty()) item { Nothing("Nothing saved yet", "Type the name of anything you've watched.") }
        items(mine, key = { it.key }) { Found(it, l, pick) }
        items(found.filter { f -> mine.none { it.key == f.key } }, key = { it.key }) { f -> Found(f, l) { k -> ui.scope.launch { ui.repo.remember(f); pick(k) } } }
        problem?.let { item(key = "problem") { Txt("Only showing titles saved on this phone. " + it.message, 14, Modifier.padding(20.dp, 14.dp), Medium, p.dim, height = 20.sp) } }
    }
}

@Composable
private fun Found(t: Title, l: Lib, pick: (String) -> Unit) = Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().tap(shape = RoundedCornerShape(18.dp)) { pick(t.key) }.heightIn(min = 78.dp).padding(6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Art(t, "w185", Modifier.size(46.dp, 64.dp).clip(RoundedCornerShape(13.dp)))
    Column(Modifier.weight(1f)) {
        Txt(t.name, 16, lines = 2)
        val next = if (t.isFilm) null else nextEpisode(l.episodes[t.key].orEmpty(), l.seen[t.key].orEmpty(), LocalDate.now())
        Txt(listOfNotNull(t.year, if (t.isFilm) null else "series", next?.let { "next S${it.season} E${it.number}" }, l.status(t.key)?.label?.lowercase()).joinToString(", ").replaceFirstChar { it.uppercase() }, 14, Modifier.padding(top = 4.dp), Medium, pal.dim, 1)
    }
}

@Composable
private fun Entry(l: Lib, t: Title, change: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now()
    var problem by remember { mutableStateOf<TmdbProblem?>(null) }; var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(again) { problem = null; try { ui.repo.refresh(t.key) } catch (e: TmdbProblem) { problem = e } }
    val out = remember(l, t) { airedEpisodes(l.episodes[t.key].orEmpty(), today) }
    val seasons = remember(out) { out.groupBy { it.season } }
    var chosen by rememberSaveable { mutableIntStateOf(0) } // season * 10,000 + episode
    val e = if (t.isFilm) null else out.firstOrNull { it.season * 10_000 + it.number == chosen } ?: nextEpisode(out, l.seen[t.key].orEmpty(), today) ?: out.lastOrNull()
    val earlier = l.seen[t.key].orEmpty().count { it.season == (e?.season ?: 0) && it.episode == (e?.number ?: 0) }
    var at by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var score by rememberSaveable { mutableStateOf<Double?>(null) }; var mood by rememberSaveable { mutableStateOf("") }; var note by rememberSaveable { mutableStateOf("") }
    var spoiler by rememberSaveable { mutableStateOf(false) }; var before by rememberSaveable { mutableStateOf(false) }; var saved by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(bottom = 100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.padding(6.dp, 6.dp, 14.dp, 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                IconBtn(Ico.Close, "Close without saving") { ui.back() }
                Art(t, "w185", Modifier.size(40.dp, 56.dp).clip(RoundedCornerShape(11.dp)))
                Heading(t.name, Modifier.weight(1f).padding(horizontal = 10.dp)); Chip("Change", false, onClick = change)
            }
            if (e != null) {
                val number = rememberLazyListState((seasons[e.season].orEmpty().indexOf(e) - 2).coerceAtLeast(0))
                LaunchedEffect(e.season) { number.scrollToItem((seasons[e.season].orEmpty().indexOf(e) - 2).coerceAtLeast(0)) }
                if (seasons.size > 1) LazyRow(Modifier.fillMaxWidth().padding(top = 6.dp), rememberLazyListState((seasons.keys.indexOf(e.season) - 1).coerceAtLeast(0)), PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons.keys.toList()) { s -> Chip("Season $s", s == e.season) { chosen = s * 10_000 + seasons.getValue(s)[0].number } }
                }
                LazyRow(Modifier.fillMaxWidth().padding(top = 8.dp), number, PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(seasons[e.season].orEmpty(), key = { it.number }) { x -> Chip("Episode ${x.number}", x == e) { chosen = x.season * 10_000 + x.number } }
                }
                Txt(e.name, 15, Modifier.padding(20.dp, 10.dp, 20.dp, 0.dp).fillMaxWidth(), color = p.text)
            } else if (!t.isFilm) problem.let { x -> if (x == null) Txt("Loading the episodes…", 15, Modifier.padding(20.dp), color = p.dim) else Nothing("The episodes aren't on this phone yet", x.message!!, "Try again") { again++ } }
            if (t.isFilm || e != null) {
                val day = dayOf(at, ZoneId.systemDefault()); val calendar = dayPicker(at) { at = it }; val now = remember { System.currentTimeMillis() }
                Row(Modifier.fillMaxWidth().padding(14.dp, 14.dp, 14.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
                    Chip("Today", day == today) { at = now }; Chip("Yesterday", day == today.minusDays(1)) { at = now - 86_400_000 }
                    Chip(if (day < today.minusDays(1)) dayName(day) else "Other day", day < today.minusDays(1), onClick = calendar)
                }
                Dial(score, Modifier.padding(top = 26.dp)) { score = it }
                Txt(if (score == null) "Slide around the ring, or leave it empty" else " ", 15, color = p.dim)
                Moods(mood) { mood = it }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) { if (earlier > 0) Txt("A rewatch: this will be viewing ${earlier + 1}", 15, Modifier.padding(horizontal = 6.dp), color = p.accent) else Chip("A rewatch: I'd seen it before", before) { before = !before } }
                Note(note, spoiler, { note = it }) { spoiler = it }
            }
        }
        if (t.isFilm || e != null) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().floor(p.bg).navigationBarsPadding().padding(14.dp, 18.dp, 14.dp, 14.dp)) {
            BigBtn("Log it", Ico.Check, Modifier.weight(1f)) {
                if (saved) return@BigBtn
                saved = true; val n = note.trim()
                val v = Viewing(title = t.key, season = e?.season ?: 0, episode = e?.number ?: 0, at = at, minutes = (if (e != null) e.minutes else t.minutes) ?: 0, score = score, mood = mood, note = n, spoiler = spoiler && n.isNotEmpty(), before = before && earlier == 0)
                ui.scope.launch { ui.repo.log(v)?.let { w -> ui.undo("${t.name}${e?.let { " S${it.season} E${it.number}" } ?: ""} logged") { ui.repo.unwatch(w) } } }
                ui.back()
            }
        }
    }
}

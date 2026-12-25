package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.akshobhya.screenlog.BuildConfig
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Outlives the tab, so your results are still there when you come back. */
@Stable
class SearchState {
    var text by mutableStateOf("")
    var kind by mutableIntStateOf(0)
    var answer by mutableStateOf<SearchAnswer?>(null)
    var problem by mutableStateOf<TmdbProblem?>(null)
    var busy by mutableStateOf(false)
    var job by mutableStateOf<String?>(null)
    var done = ""
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(l: Lib, s: SearchState) {
    val ui = LocalUi.current; val p = pal; val focus = LocalFocusManager.current
    var again by remember { mutableIntStateOf(0) }

    LaunchedEffect(s.text, again) {
        val q = s.text.trim()
        if (q == s.done && s.problem == null) return@LaunchedEffect
        s.job = null
        if (q.length < 2) { s.answer = null; s.problem = null; s.busy = false; s.done = q; return@LaunchedEffect }
        delay(350) // waits for you to stop typing
        s.busy = true
        try { s.answer = ui.repo.search(q); s.problem = null; s.done = q } catch (e: TmdbProblem) { s.problem = e } finally { s.busy = false }
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(bottom = DockSpace)) {
        item(key = "field") {
            Row(Modifier.padding(14.dp, 6.dp).fillMaxWidth().background(p.surf, CircleShape).border(1.dp, p.accent, CircleShape).heightIn(min = 48.dp).padding(start = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Icon(Ico.Search, p.accent)
                BasicTextField(
                    s.text, { s.text = it.take(100) }, Modifier.weight(1f).semantics { contentDescription = "Search films, series and people" }, singleLine = true,
                    textStyle = TextStyle(Color.White, 17.sp, Bold, fontFamily = Figtree), cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    decorationBox = { field -> if (s.text.isEmpty()) Txt("Films, series and people", 17, weight = Medium, color = p.dim, lines = 1); field() },
                )
                if (s.text.isNotEmpty()) IconBtn(Ico.Close, "Clear") { s.text = "" }
            }
        }
        val a = s.answer
        val problem = s.problem
        when {
            problem != null -> item {
                val fix = problem is TmdbProblem.NoKey || problem is TmdbProblem.BadKey
                Nothing(if (fix) "One thing missing" else "No luck", problem.message!!, if (fix) "Open Settings" else "Try again", Modifier.padding(top = 60.dp)) { if (fix) ui.go("settings") else again++ }
            }
            a == null -> {
                item(key = "more") {
                    Column(Modifier.padding(14.dp, 10.dp), Arrangement.spacedBy(10.dp)) {
                        Line(Ico.Spark, "Ask your cinema", "") { ui.go("ask") }; Line(Ico.Orbit, "Universes and film series", "") { ui.go("universes") }; Line(Ico.User, "People you follow", if (l.fans.isEmpty()) "" else "${l.fans.size}") { ui.go("people") }
                    }
                }
                if (l.recents.isNotEmpty()) item(key = "recents") {
                    Row(Modifier.fillMaxWidth().padding(20.dp, 16.dp, 8.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Heading("Your last searches", Modifier.weight(1f))
                        Box(Modifier.tap("Clear your last searches") { ui.scope.launch { ui.repo.clearRecents() } }.heightIn(min = 44.dp).padding(horizontal = 12.dp), Alignment.Center) { Txt("Clear", 14, color = p.accent) }
                    }
                    FlowRow(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { l.recents.forEach { t -> Chip(t.name, false) { ui.go("title/none/${t.key}") } } }
                } else if (!s.busy) item { Nothing("Find anything", "Typos are fine. Type a film, a series or an actor.", modifier = Modifier.padding(top = 60.dp)) }
            }
            else -> {
                item(key = "kinds") {
                    LazyRow(Modifier.padding(top = 6.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("Everything", "Movies", "Series", "People").withIndex().toList()) { (i, t) -> Chip(t, s.kind == i) { s.kind = i; s.job = null } }
                    }
                }
                a.correctedTo?.let { to -> item(key = "for") { Row(Modifier.padding(20.dp, 14.dp, 20.dp, 12.dp), Arrangement.spacedBy(5.dp)) { Txt("Showing results for", 15, color = p.dim); Txt(to, 15, weight = Heavy, lines = 1) } } }
                val jobs = a.found.people.map { it.dept }.filter { it.isNotEmpty() }.distinct()
                if (s.kind == 3 && jobs.size > 1) item(key = "jobs") { Rail { items(jobs) { j -> Chip(roleOf(j)?.label ?: j, s.job == j) { s.job = if (s.job == j) null else j } } } }
                val titles = a.found.titles.filter { when (s.kind) { 1 -> it.isFilm; 2 -> !it.isFilm; 3 -> false; else -> true } }
                val people = if (s.kind == 0 || s.kind == 3) a.found.people.filter { s.job == null || it.dept == s.job }.take(if (s.kind == 0) 2 else 20) else emptyList()
                if (titles.isEmpty() && people.isEmpty()) item { Nothing("Nothing found", "Check the spelling, or try a shorter part of the title.", modifier = Modifier.padding(top = 40.dp)) }
                items(titles, key = { it.key }) { Result(it, l) }
                items(people, key = { "p${it.id}" }) { who ->
                    PersonRow(who) {
                        focus.clearFocus()
                        ui.scope.launch { ui.repo.meet(who); ui.go("person/${who.id}") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Result(found: Title, l: Lib) {
    val ui = LocalUi.current; val p = pal; val focus = LocalFocusManager.current
    val t = l.titles[found.key]?.let { if (it.fetchedAt == 0L && it.poster == null) found.copy(listedAt = it.listedAt) else it } ?: found
    val seen = l.seen[t.key] != null; val listed = t.listedAt != null
    val score = l.score(t.key); val match = remember(l, t) { l.taste.match(t) }
    Column(Modifier.padding(horizontal = 20.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(
            Modifier.tap(shape = RoundedCornerShape(24.dp)) { focus.clearFocus(); ui.scope.launch { ui.repo.remember(found); ui.repo.opened(t.key); ui.go("title/none/${t.key}") } }.fillMaxWidth().padding(vertical = 14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Round(t, 80.dp, ((score ?: (match ?: 0) / 10.0) / 10).toFloat(), score?.let(::oneDecimal) ?: match?.let { "$it%" })
            Column(Modifier.weight(1f)) {
                Txt(t.name, 17, lines = 2)
                Txt(listOfNotNull(t.year, if (t.isFilm) null else "series", t.genreList.firstOrNull()?.lowercase(), if (seen) "watched" else null).joinToString(", ").replaceFirstChar { it.uppercase() }, 14, Modifier.padding(top = 5.dp), Medium, p.dim)
            }
            when {
                seen -> Box(Modifier.size(48.dp).clip(CircleShape).background(p.accent).semantics { contentDescription = "Watched" }, Alignment.Center) { Icon(Ico.Seen, p.ink) }
                else -> MarkBtn(if (listed) Ico.Mark else Ico.Plus, if (listed) "Take ${t.name} off your list" else "Put ${t.name} on your list", listed) { ui.toggleList(found, t.listedAt) }
            }
        }
    }
}

/** Adds to or removes from To watch, with undo. Loads the full details so its length is known. */
fun Ui.toggleList(t: Title, listedAt: Long?) = scope.launch {
    repo.remember(t)
    repo.list(t.key, listedAt == null)
    undo(if (listedAt == null) "${t.name} is on To watch" else "${t.name} is off To watch") { repo.relist(t.key, listedAt) }
    try { repo.refresh(t.key) } catch (_: TmdbProblem) { /* the length fills in the next time its page opens */ }
}

@Composable
private fun PersonRow(who: Person, open: () -> Unit) {
    val p = pal
    Row(Modifier.padding(horizontal = 20.dp).tap(shape = RoundedCornerShape(24.dp), onClick = open).fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(80.dp).padding(8.dp).clip(CircleShape).background(p.deep), Alignment.Center) {
            if (who.photo == null) Icon(Ico.User, p.accent) else AsyncImage(BuildConfig.IMG + "w185" + who.photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f)) { Txt(who.name, 17); if (who.dept.isNotEmpty()) Txt(roleOf(who.dept)?.label ?: who.dept, 14, Modifier.padding(top = 4.dp), color = p.accent); if (who.knownFor.isNotEmpty()) Txt("Known for ${who.knownFor}", 14, Modifier.padding(top = 5.dp), Medium, p.dim, 2) }
        Icon(Ico.Go, p.dim)
    }
}

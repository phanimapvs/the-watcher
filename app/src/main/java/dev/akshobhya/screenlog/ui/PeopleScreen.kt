package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.akshobhya.screenlog.BuildConfig
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun Face(photo: String?, size: Dp, modifier: Modifier = Modifier, wide: String = "w185") = Box(modifier.size(size).clip(CircleShape).background(pal.deep), Alignment.Center) {
    if (photo == null) Icon(Ico.User, pal.accent, size / 3) else AsyncImage(BuildConfig.IMG + wide + photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

fun Ui.toggleFan(a: Artist, was: Fan?) = scope.launch {
    if (was == null) { repo.followPerson(a.id); undo("Following ${a.name}") { repo.unfollowPerson(a.id) } } else { repo.unfollowPerson(a.id); undo("No longer following ${a.name}") { repo.saveFan(was) } }
}

/** Shown instead of a page that can't load, or above one that can't be renewed. */
@Composable
fun Stuck(problem: TmdbProblem, modifier: Modifier = Modifier, retry: () -> Unit) {
    val ui = LocalUi.current; val fix = problem is TmdbProblem.NoKey || problem is TmdbProblem.BadKey
    Card(modifier.padding(14.dp, 4.dp)) {
        Txt(problem.message!! + ". What you see here is what's saved on this phone.", 15, weight = Medium, height = 21.sp)
        Chip(if (fix) "Open Settings" else "Try again", true, Modifier.padding(top = 12.dp)) { if (fix) ui.go("settings") else retry() }
    }
}

/** The people on a title's page. */
@Composable
fun Crew(l: Lib, t: Title) {
    val ui = LocalUi.current; val people = remember(l, t) { l.peopleOf(t.key).take(24) }
    if (people.isEmpty()) return
    Heading("People", Modifier.padding(20.dp, 18.dp, 20.dp, 12.dp), 18)
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(people, key = { it.first.id }) { (a, c) ->
            val said = Work(t, c).said
            Column(Modifier.width(96.dp).tap("${a.name}, $said", RoundedCornerShape(20.dp)) { ui.go("person/${a.id}") }.padding(4.dp, 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Face(a.photo, 68.dp, if (a.id in l.fans) Modifier.border(3.dp, pal.accent, CircleShape) else Modifier)
                Txt(a.name, 13, Modifier.padding(top = 8.dp), lines = 2, align = TextAlign.Center); Txt(said, 12, Modifier.padding(top = 3.dp), Medium, pal.dim, 2, TextAlign.Center)
            }
        }
    }
}

@Composable
fun PersonScreen(l: Lib, id: Int) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val a = l.artists[id]; val fan = l.fans[id]
    var problem by remember { mutableStateOf<TmdbProblem?>(null) }; var again by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(true) }
    LaunchedEffect(id, again) { busy = true; problem = try { ui.repo.loadPerson(id); null } catch (e: TmdbProblem) { e }; busy = false }
    if (a == null) return Column(Modifier.statusBarsPadding()) { Top("Person"); problem?.let { Stuck(it) { again++ } } }
    val works = remember(l, id) { l.worksOf(id) }; val r = remember(works, today) { l.recordOf(works, today) }
    val roles = remember(works) { works.flatMap { w -> w.credits.map { it.role } }.groupingBy { it }.eachCount() }
    var role by rememberSaveable { mutableStateOf<Role?>(null) }; var kind by rememberSaveable { mutableIntStateOf(0) }; var seen by rememberSaveable { mutableIntStateOf(0) }; var decade by rememberSaveable { mutableStateOf<String?>(null) }
    var more by rememberSaveable { mutableStateOf(false) }; var off by remember { mutableStateOf(false) }; val ask = remindAsk { off = !it }
    val shown = remember(works, role, kind, seen, decade) {
        works.filter { w -> val t = w.t; (role == null || w.credits.any { it.role == role }) && (kind == 0 || t.isFilm == (kind == 1)) && (decade == null || t.year?.take(3) == decade) && when (seen) { 1 -> t.key in l.seen; 2 -> t.key !in l.seen; 3 -> t.listedAt != null; else -> true } }
    }
    val (out, soon) = shown.partition { it.t.due(today) == Due.Out }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 110.dp)) {
        item(key = "top") {
            Top("") { if (busy && a.fetchedAt == 0L) Txt("Loading", 14, color = p.dim) }
            Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                Face(a.photo, 124.dp, wide = "w342")
                Column(Modifier.weight(1f)) {
                    Heading(a.name, size = 28); l.mainRole(a)?.let { Txt(it.label, 15, Modifier.padding(top = 6.dp), color = p.accent) }
                    if (works.isNotEmpty()) Txt("${titles(works.size)} on TMDB", 14, Modifier.padding(top = 4.dp), Medium, p.dim)
                }
            }
            Row(Modifier.padding(14.dp, 16.dp, 14.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
                BigBtn(if (fan != null) "Following" else "Follow", if (fan != null) Ico.Check else Ico.Plus, Modifier.weight(1f), solid = fan == null) { ui.toggleFan(a, fan); if (fan == null) ask() }
                if (fan != null) MarkBtn(Ico.Bell, if (fan.notify) "Turn off news about ${a.name}" else "Turn on news about ${a.name}", fan.notify, size = 60.dp) { ui.scope.launch { ui.repo.saveFan(fan.copy(notify = !fan.notify)) }; if (!fan.notify) ask() }
            }
            if (off && fan != null) Txt("Notifications are off for The Watcher in Android's settings, so new projects only show up here.", 14, Modifier.padding(20.dp, 10.dp, 20.dp, 0.dp), Medium, p.dim, height = 20.sp)
            if (a.about.isNotEmpty()) Column(Modifier.padding(14.dp, 12.dp, 14.dp, 0.dp).tap(shape = RoundedCornerShape(16.dp)) { more = !more }.padding(6.dp)) {
                Txt(a.about, 15, weight = Medium, color = p.text, lines = if (more) Int.MAX_VALUE else 4, height = 22.sp); if (a.about.length > 200) Txt(if (more) "Show less" else "Read more", 14, Modifier.padding(top = 6.dp), color = p.accent)
            }
        }
        problem?.let { item(key = "problem") { Stuck(it, Modifier.padding(top = 10.dp)) { again++ } } }
        if (r.seen.isNotEmpty() || r.scored.isNotEmpty()) item(key = "yours") {
            Card(Modifier.padding(14.dp, 16.dp, 14.dp, 0.dp)) {
                Heading("You and their work", size = 18)
                Row(Modifier.padding(top = 14.dp)) {
                    listOf("${r.seen.size}" to "watched", "${r.left.size}" to "to go", "${r.viewings}" to if (r.viewings == 1) "viewing" else "viewings", clock(r.minutes) to "of your time").forEach { (n, s) -> Column(Modifier.weight(1f)) { Txt(n, 22, weight = Heavy, lines = 1); Txt(s, 13, Modifier.padding(top = 4.dp), Medium, p.dim, 1) } }
                }
                if (r.average != null) {
                    Txt("Your scores for these titles average ${oneDecimal(r.average)}, from ${r.scored.size}." + if (r.scored.size < ENOUGH) " That's too few to say much." else "", 15, Modifier.padding(top = 14.dp), Medium, p.text, height = 21.sp)
                    if (r.scored.size > 1) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(16.dp)) {
                        listOf(r.scored.first() to "Highest", r.scored.last() to "Lowest").forEach { (x, s) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Small(x.first, oneDecimal(x.second)); Txt(s, 13, color = p.dim) } }
                    }
                }
            }
        }
        if (works.isNotEmpty()) item(key = "filters") {
            // Only for people you follow: the app forgets the filmographies of others after a while.
            if (fan != null) Box(Modifier.padding(14.dp, 16.dp, 14.dp, 0.dp)) {
                Line(Ico.Mark, "Make a smart collection", "Not watched yet") { (l.mainRole(a) ?: roles.keys.first()).let { m -> Trait.entries.firstOrNull { it.role == m } ?: Trait.Director }.let { x -> ui.buildSmart("${a.name}, not watched yet".take(60), rules(Rule(x, Op.Is, listOf(Choose("$id", a.name))), Rule(Trait.State, Op.Is, STATES.take(1)), wide = true)) } }
            }
            Heading("Filmography", Modifier.padding(20.dp, 22.dp, 20.dp, 8.dp))
            Rail { if (roles.size > 1) { item { Chip("Every role", role == null) { role = null } }; items(Role.entries.filter { it in roles }) { r -> Chip("${r.label} ${roles[r]}", role == r) { role = if (role == r) null else r } } } }
            Rail { items(listOf("Films" to 1, "Series" to 2)) { (n, i) -> Chip(n, kind == i) { kind = if (kind == i) 0 else i } }; items(listOf("Watched" to 1, "Unwatched" to 2, "To watch" to 3)) { (n, i) -> Chip(n, seen == i) { seen = if (seen == i) 0 else i } } }
            val decades = works.mapNotNull { it.t.year?.take(3) }.distinct()
            if (decades.size > 1) Rail { items(decades) { d -> Chip("${d}0s", decade == d) { decade = if (decade == d) null else d } } }
        }
        if (soon.isNotEmpty()) {
            item(key = "soon") { Heading("Not out yet", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), 17) }
            items(soon, key = { it.t.key }) { w -> WorkRow(l, w.t, if (w.t.due(today) == Due.Dated) "Listed for ${date(w.t.released)!!.format(DAY_MONTH_YEAR)}" else "No release date", w.said) }
            if (out.isNotEmpty()) item(key = "out") { Heading("Released", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), 17) }
        }
        items(out, key = { it.t.key }) { w -> WorkRow(l, w.t, listOfNotNull(w.t.year, if (w.t.isFilm) null else "series").joinToString(", "), w.said) }
        if (works.isNotEmpty() && shown.isEmpty()) item(key = "none") { Nothing("Nothing matches", "Take off a filter to see more.") }
    }
}

@Composable
fun Rail(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = LazyRow(Modifier.padding(vertical = 4.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** A title in a list, with your score or a way to save it. */
@Composable
fun WorkRow(l: Lib, t: Title, first: String, second: String, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) {
    val ui = LocalUi.current; val p = pal; val score = l.score(t.key); val seen = t.key in l.seen
    Row(modifier.padding(horizontal = 14.dp).tap(shape = RoundedCornerShape(20.dp)) { ui.go("title/none/${t.key}") }.fillMaxWidth().padding(6.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Art(t, "w185", Modifier.size(50.dp, 72.dp).clip(RoundedCornerShape(13.dp)))
        Column(Modifier.weight(1f)) {
            Txt(t.name, 16, lines = 2); Txt(first, 14, Modifier.padding(top = 3.dp), Medium, p.dim, 1)
            if (second.isNotEmpty()) Txt(second, 14, Modifier.padding(top = 2.dp), Medium, p.text, 2)
        }
        if (score != null) Txt(oneDecimal(score), 18, weight = Heavy, color = p.accent)
        if (end != null) end() else if (seen) Icon(Ico.Seen, p.accent) else MarkBtn(if (t.listedAt != null) Ico.Mark else Ico.Plus, if (t.listedAt != null) "Take ${t.name} off To watch" else "Put ${t.name} on To watch", t.listedAt != null, size = 44.dp) { ui.toggleList(t, t.listedAt) }
    }
}

/** Everyone you follow. */
@Composable
fun PeopleScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val news by ui.settings.news.collectAsStateWithLifecycle(); var show by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { try { ui.repo.meetFans(l.fans.values) } catch (_: TmdbProblem) { /* the daily check tries again */ } }
    val groups = listOf("Everyone", "Actors", "Directors", "Composers", "Others")
    fun group(a: Artist) = when (l.mainRole(a)) { Role.Actor -> 1; Role.Director -> 2; Role.Composer -> 3; else -> 4 }
    val all = remember(l) { l.fans.values.sortedByDescending { it.at }.mapNotNull { f -> l.artists[f.person]?.let { it to f } } }
    val shown = all.filter { show == 0 || group(it.first) == show }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "top") {
            Top("People you follow")
            if (all.isNotEmpty()) Rail { items(groups.indices.filter { g -> g == 0 || all.any { group(it.first) == g } }) { g -> Chip(groups[g], show == g) { show = g } } }
        }
        if (all.isEmpty()) item(key = "none") { Nothing("Nobody yet", "Open a director, actor or composer from Search or from any film's page, and tap Follow.", "Find someone", Modifier.padding(top = 50.dp)) { ui.go("search") } }
        else item(key = "news") { Card(Modifier.padding(horizontal = 14.dp)) { Toggle("New project news", "Tells you once when TMDB lists something new for them. It checks each person about every three days. You can also turn off one person with the bell.", news) { ui.settings.setNews(it) } } }
        items(shown, key = { it.first.id }) { (a, f) ->
            val works = remember(l, a.id) { l.worksOf(a.id) }; val r = remember(works, today) { l.recordOf(works, today) }; val shape = RoundedCornerShape(26.dp)
            Row(Modifier.animateItem().padding(horizontal = 14.dp).tap(shape = shape) { ui.go("person/${a.id}") }.fillMaxWidth().background(p.surf).border(1.dp, p.line, shape).padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Face(a.photo, 72.dp)
                Column(Modifier.weight(1f)) {
                    Txt(a.name, 17, weight = Heavy, lines = 2); l.mainRole(a)?.let { Txt(it.label, 14, Modifier.padding(top = 3.dp), color = p.accent) }
                    Txt(if (f.checked == 0L && works.size < 2) "Loads when you're online" else "${r.seen.size} watched, ${r.left.size} to go", 14, Modifier.padding(top = 3.dp), Medium, p.dim)
                    val next = works.filter { it.t.due(today) != Due.Out }.minByOrNull { it.t.released ?: "9999" } ?: works.firstOrNull()
                    if (next != null) Txt((if (next.t.due(today) == Due.Out) "Latest: " else "Coming: ") + next.t.name, 14, Modifier.padding(top = 3.dp), Medium, p.text, 1)
                }
                MarkBtn(Ico.Bell, if (f.notify) "Turn off news about ${a.name}" else "Turn on news about ${a.name}", f.notify, size = 44.dp) { ui.scope.launch { ui.repo.saveFan(f.copy(notify = !f.notify)) } }
            }
        }
    }
}

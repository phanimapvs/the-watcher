package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun amount(films: Int, series: Int) = listOfNotNull(if (films == 1) "1 film" else if (films > 0) "$films films" else null, if (series > 0) "$series series" else null).joinToString(", ").ifEmpty { "No titles yet" }

private const val REMOVED = "Removed"

/** A universe with how far you are, ready to draw. */
private class World(val u: Universe, val all: List<Member>, val p: Progress)

@Composable
private fun WorldCard(w: World, modifier: Modifier = Modifier) {
    val ui = LocalUi.current; val p = pal; val shape = RoundedCornerShape(26.dp); val films = w.all.count { it.t.isFilm }
    // The latest titles that are out make the picture, until its page has loaded them all.
    LaunchedEffect(w.u.id) { if (w.all.none { it.t.poster != null }) ui.repo.peek(w.all.map { it.t }.filter { it.due(LocalDate.now()) == Due.Out }.takeLast(4)) }
    Column(modifier.padding(horizontal = 14.dp).tap(shape = shape) { ui.go("universe/${w.u.id}") }.fillMaxWidth().background(p.surf).border(1.dp, p.line, shape)) {
        val art = w.all.map { it.t }.filter { it.poster != null }.take(5)
        if (art.isNotEmpty()) Row(Modifier.fillMaxWidth().height(112.dp).background(p.deep), Arrangement.spacedBy(2.dp)) { art.forEach { Art(it, "w185", Modifier.weight(1f).fillMaxHeight()) } }
        Column(Modifier.padding(16.dp, 12.dp)) {
            Txt(w.u.name, 18, weight = Heavy, lines = 2); Txt(amount(films, w.all.size - films), 14, Modifier.padding(top = 4.dp), Medium, p.dim)
            if (w.p.total > 0) Meter(if (w.p.left == 0) "All seen" else "${w.p.left} to go", "${w.p.percent}%", "${w.p.seen} of ${w.p.total}", w.p.part, Modifier.padding(top = 4.dp))
        }
    }
}

/** All universes, the ones you're in the middle of first. */
@Composable
fun UniversesScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); var text by rememberSaveable { mutableStateOf("") }; var kind by rememberSaveable { mutableStateOf<String?>(null) }; var make by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Universe>?>(null) }; var problem by remember { mutableStateOf<TmdbProblem?>(null) }; var busy by remember { mutableStateOf(false) }
    val worlds = remember(l, today) { l.universes.values.map { u -> val m = l.members(u.id); World(u, m, l.progress(m, today)) } }
    fun look() { busy = true; ui.scope.launch { try { found = ui.repo.findUniverses(text.trim()); problem = null } catch (e: TmdbProblem) { problem = e }; busy = false } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "top") {
            Top("Universes") { Chip("New", false) { make = true } }
            Field(text, "Search universes and film series", "Search universes and film series", Modifier.padding(14.dp, 4.dp)) { text = it.take(60); found = null; problem = null }
            val kinds = worlds.map { it.u.category }.filter { it.isNotEmpty() }.distinct().sorted()
            Rail { if (l.removed.isNotEmpty()) item { Chip("Removed ${l.removed.size}", kind == REMOVED) { kind = if (kind == REMOVED) null else REMOVED } }; items(kinds) { k -> Chip(k, kind == k) { kind = if (kind == k) null else k } } }
        }
        val q = text.trim(); val left = worlds.filter { (kind == null || it.u.category == kind) && (q.isEmpty() || it.u.name.contains(q, true) || it.all.any { m -> m.t.name.contains(q, true) }) }.sortedBy { it.u.name }.toMutableList()
        fun part(name: String, some: List<World>) { if (some.isEmpty()) return; left.removeAll(some); head(name); items(some, key = { it.u.id }) { WorldCard(it, Modifier.animateItem()) } }
        if (q.isNotEmpty()) {
            part("Found", left.toList())
            item(key = "look") { val f = found; if (f == null) Box(Modifier.padding(14.dp, 6.dp)) { if (q.length > 1) Chip(if (busy) "Looking" else "Look for \"$q\" among TMDB's film series", true) { if (!busy) look() } } else Heading(if (f.isEmpty()) "TMDB has no film series with that name" else "Film series on TMDB", Modifier.padding(20.dp, 14.dp, 20.dp, 2.dp), 18) }
            problem?.let { item(key = "problem") { Stuck(it) { look() } } }
            found?.let { f -> items(f.filter { it.id !in l.universes }, key = { "f${it.id}" }) { u -> Series(u.name, u.about, Title(u.id, u.name, poster = u.poster, backdrop = u.backdrop)) { ui.scope.launch { ui.repo.saveUniverse(u); ui.go("universe/${u.id}") } } } }
        } else {
            part("Keep going", left.filter { it.p.seen > 0 && it.p.left > 0 }.sortedByDescending { it.p.part })
            part("Your interests", left.filter { it.u.followed != null })
            part("In your library", left.filter { w -> w.p.left > 0 && w.all.any { it.t.listedAt != null } })
            val more = if (kind == null || kind == "Film series") l.unopened() else emptyList()
            if (more.isNotEmpty()) { head("Film series you have titles from"); items(more, key = { "c${it.first}" }) { (n, name, t) -> Series(name, "You have ${t.joinToString(", ") { it.name }}", t[0]) { ui.scope.launch { ui.repo.saveUniverse(Universe("c$n", name, "Film series", source = From.Tmdb)); ui.go("universe/c$n") } } } }
            // Only from your own scores, and only for titles whose genres or director are known.
            part("Might suit you", left.filter { w -> w.p.seen == 0 && w.all.mapNotNull { l.taste.match(it.t) }.let { it.size >= 2 && it.average() >= 75 } })
            part("Recently opened", left.filter { it.u.opened != null && it.p.left > 0 }.sortedByDescending { it.u.opened }.take(5))
            part("Completed", left.filter { it.p.total > 0 && it.p.left == 0 })
            part("Explore", left.toList())
        }
        if (kind == REMOVED) {
            head("Put back"); item(key = "removed") { Chips { l.removed.forEach { u -> Chip(u.name, false) { if (l.removed.size == 1) kind = null; ui.scope.launch { ui.repo.saveUniverse(u.copy(hidden = false)) } } } } }
        }
        item(key = "credit") { Txt("Built-in universes come from Wikidata, film series from TMDB. Neither always lists everything, so you can add titles yourself.", 13, Modifier.padding(20.dp, 10.dp), Medium, p.dim, height = 18.sp) }
    }
    if (make) UniverseEditor(null) { make = false }
}

private fun LazyListScope.head(name: String) = item(key = "h$name") { Heading(name, Modifier.padding(20.dp, 14.dp, 20.dp, 2.dp), 18) }

@Composable
private fun Series(name: String, about: String, art: Title, open: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(24.dp)
    Row(Modifier.padding(horizontal = 14.dp).tap(shape = shape, onClick = open).fillMaxWidth().background(p.surf).border(1.dp, p.line, shape).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Art(art, "w185", Modifier.size(50.dp, 72.dp).clip(RoundedCornerShape(13.dp))); Column(Modifier.weight(1f)) { Txt(name, 16, lines = 2); if (about.isNotEmpty()) Txt(about, 14, Modifier.padding(top = 3.dp), Medium, p.dim, 2) }; Icon(Ico.Go, p.dim)
    }
}

@Composable
private fun UniverseEditor(old: Universe?, close: () -> Unit) {
    val ui = LocalUi.current; var name by remember { mutableStateOf(old?.name.orEmpty()) }; var about by remember { mutableStateOf(old?.about.orEmpty()) }
    Sheet(if (old == null) "New universe" else "Edit universe", close) {
        Field(name, "Name", "Name") { name = it.take(60) }; Field(about, "Description", "Description, if you like", Modifier.padding(top = 12.dp), 2) { about = it.take(300) }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
            if (old != null) BigBtn("Delete", null, solid = false) { close(); ui.back(); ui.scope.launch { ui.undo("${old.name} deleted", ui.repo.deleteUniverse(old)) } }
            if (name.isNotBlank()) BigBtn(if (old == null) "Create" else "Save", Ico.Check, Modifier.weight(1f)) {
                close(); val now = System.currentTimeMillis(); val u = (old ?: Universe("u$now", "", "Mine", opened = now)).copy(name = name.trim(), about = about.trim())
                ui.scope.launch { ui.repo.saveUniverse(u); if (old == null) ui.go("universe/${u.id}") }
            }
        }
    }
}

@Composable
fun UniverseScreen(l: Lib, id: String) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val u = l.universes[id]
    var problem by remember { mutableStateOf<TmdbProblem?>(null) }; var again by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(true) }
    LaunchedEffect(id, again) { busy = true; problem = try { ui.repo.loadUniverse(id); null } catch (e: TmdbProblem) { e }; busy = false }
    if (u == null) return Column(Modifier.statusBarsPadding()) { Top("Universe"); Nothing("This universe is gone", "", "Back", Modifier.padding(top = 60.dp)) { ui.back() } }
    val all = remember(l, id) { l.members(id) }; val g = remember(all, today) { l.progress(all, today) }; val figures = remember(l, id) { l.figures(all).take(20) }
    var by by rememberSaveable { mutableStateOf(Order.Release) }; var arrange by rememberSaveable { mutableStateOf(false) }; var sheet by rememberSaveable { mutableIntStateOf(0) }; var figure by remember { mutableStateOf<Figure?>(null) }; var relate by remember { mutableStateOf<Member?>(null) }
    val (sure, rest) = remember(all, by, today) { l.inOrder(all, by, today) }
    var order by remember(all) { mutableStateOf(l.inOrder(all, Order.Mine, today).first) }
    val drag = remember { Drag() }; val list = rememberLazyListState(); val row = 86.dp; val step = with(LocalDensity.current) { row.toPx() }; val moving = by == Order.Mine && arrange
    fun move(key: String, n: Int): Boolean {
        val i = order.indexOfFirst { it.t.key == key }; val j = i + n
        if (i < 0 || j !in order.indices) return false
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset); order = order.toMutableList().apply { add(j, removeAt(i)) }; return true
    }
    fun save() { val now = order.mapIndexed { i, m -> m.item.copy(place = i) }; ui.scope.launch { ui.repo.saveUniverseItems(now) } }
    val next = remember(all, today) { l.inOrder(all, Order.Next, today).first.firstOrNull { it.t.due(today) == Due.Out } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 130.dp)) {
            item(key = "top") {
                val art = all.map { it.t }.filter { it.backdrop != null }.let { a -> a.firstOrNull { it.key == next?.t?.key } ?: a.firstOrNull() }
                Box(Modifier.fillMaxWidth().height(if (u.backdrop != null || art != null) 270.dp else 150.dp)) {
                    if (u.backdrop != null || art != null) Art(if (u.backdrop != null) Title("m0", u.name, backdrop = u.backdrop) else art!!, "w780", Modifier.fillMaxSize().melt(p.bg), wide = true)
                    Column(Modifier.align(Alignment.BottomStart).padding(20.dp, 0.dp)) {
                        Heading(u.name, size = if (u.name.length > 22) 28 else 34)
                        val years = all.mapNotNull { it.t.year }; val films = all.count { it.t.isFilm }
                        Txt(listOfNotNull(amount(films, all.size - films), years.minOrNull()?.let { a -> if (a == years.max()) a else "$a to ${years.max()}" }).joinToString(", "), 15, Modifier.padding(top = 8.dp), color = p.text)
                    }
                }
                if (u.about.isNotEmpty()) Txt(u.about, 15, Modifier.padding(20.dp, 14.dp, 20.dp, 0.dp), Medium, p.text, height = 22.sp)
                Chips {
                    Chip(if (u.followed != null) "In your interests" else "Add to my interests", u.followed != null) { val now = u.copy(followed = if (u.followed == null) System.currentTimeMillis() else null); ui.scope.launch { ui.repo.saveUniverse(now) } }
                    Chip("Add titles", false) { sheet = 1 }; if (u.source == From.Mine) Chip("Edit", false) { sheet = 2 } else Chip("Remove", false) { ui.back(); ui.scope.launch { ui.undo("${u.name} removed", ui.repo.deleteUniverse(u)) } }
                }
            }
            problem?.let { item(key = "problem") { Stuck(it) { again++ } } }
            if (g.total > 0) item(key = "progress") {
                Card(Modifier.padding(14.dp, 8.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp).ring(g.part, 9.dp, g.total.takeIf { it <= 24 } ?: 0), Alignment.Center) { Txt("${g.percent}%", 22, weight = Heavy) }
                        Column(Modifier.weight(1f)) {
                            Txt(if (g.left == 0) "All ${g.total} seen" else "${g.seen} seen, ${g.left} to go", 18, weight = Heavy)
                            if (g.films > 0) Txt("Films: ${g.filmsSeen} of ${g.films}", 15, Modifier.padding(top = 6.dp), Medium, p.text)
                            if (g.series > 0) Txt("Series: ${g.seriesSeen} of ${g.series}", 15, Modifier.padding(top = 3.dp), Medium, p.text)
                            if (g.soon > 0) Txt("${g.soon} not out yet", 14, Modifier.padding(top = 3.dp), Medium, p.dim)
                        }
                    }
                }
            }
            if (figures.isNotEmpty()) item(key = "figures") {
                Heading("Characters", Modifier.padding(20.dp, 14.dp, 20.dp, 10.dp), 18)
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(figures, key = { it.name }) { f -> val shape = RoundedCornerShape(22.dp)
                        Row(Modifier.tap(shape = shape) { figure = f }.background(p.surf).border(1.dp, p.line, shape).padding(10.dp).widthIn(max = 230.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Face(f.actors.firstOrNull()?.photo, 48.dp); Column { Txt(f.name, 15, lines = 1); Txt("In ${titles(f.titles.size)}", 13, Modifier.padding(top = 3.dp), Medium, p.dim, 1) } }
                    }
                }
            }
            if (all.isEmpty()) item(key = "none") { if (busy) Txt("Loading", 15, Modifier.padding(20.dp), color = p.dim) else Nothing("No titles yet", "Add films and series from your library.", "Add titles") { sheet = 1 } }
            else item(key = "orders") {
                Heading("Timeline", Modifier.padding(20.dp, 18.dp, 20.dp, 6.dp), 18)
                Rail { items(Order.entries) { o -> Chip(o.label, by == o) { by = o; arrange = false } } }
                val hint = if (by != Order.Story) by.hint else if (u.storyBy.isEmpty()) "Nobody we can cite has confirmed a story order here" else "By when it happens, as published by ${u.storyBy}"; val of = if (u.source == From.Mine) "" else ". Titles according to ${u.source.label}."
                Row(Modifier.fillMaxWidth().padding(20.dp, 6.dp, 14.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Txt(hint + of, 14, Modifier.weight(1f), Medium, p.dim, height = 19.sp); if (by == Order.Mine) Chip(if (arrange) "Done" else "Arrange", arrange) { arrange = !arrange } }
            }
            if (moving) items(order, key = { it.t.key }) { m ->
                val me = drag.held == m.t.key
                Row((if (me) Modifier.zIndex(1f).graphicsLayer { translationY = drag.dy } else Modifier.animateItem()).fillMaxWidth().height(row).background(if (me) p.soft else p.bg.copy(alpha = 0f)).padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Grip(drag, m.t.key, m.t.name, step, { move(m.t.key, it) }) { save() }
                    Art(m.t, "w185", Modifier.size(46.dp, 66.dp).clip(RoundedCornerShape(12.dp))); Column(Modifier.weight(1f)) { Txt(m.t.name, 16, lines = 2); Txt(m.t.year ?: "No date", 14, Modifier.padding(top = 3.dp), Medium, p.dim) }
                    // Only what you added yourself is yours to change or take out.
                    if (m.item.source == From.Mine) { Chip(m.item.relation.label, false) { relate = m }; IconBtn(Ico.Close, "Take ${m.t.name} out", color = p.dim, size = 44.dp) { ui.scope.launch { ui.repo.putIn(id, m.t, false); ui.undo("${m.t.name} taken out") { ui.repo.saveUniverseItems(listOf(m.item)) } } } }
                }
            } else {
                if (by == Order.Next && sure.isEmpty()) item(key = "done") { Nothing("You've seen it all", "Nothing is left that has come out or been listed.") }
                items(sure, key = { it.t.key }) { m -> Stop(l, m, today) }
                if (rest.isNotEmpty()) { item(key = "unsure") { Heading("Place in the story not verified", Modifier.padding(20.dp, 18.dp, 20.dp, 4.dp), 16) }; items(rest, key = { it.t.key }) { m -> Stop(l, m, today) } }
            }
        }
        IconBtn(Ico.Back, "Back", Modifier.statusBarsPadding().padding(14.dp, 6.dp), p.surf) { ui.back() }
        if (next != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().floor(p.bg).navigationBarsPadding().padding(14.dp, 18.dp, 14.dp, 14.dp)) { BigBtn((if (g.seen > 0) "Continue with " else "Start with ") + next.t.name, Ico.Go, Modifier.fillMaxWidth()) { ui.go("title/none/${next.t.key}") } }
    }
    figure?.let { f -> Sheet(f.name, { figure = null }) { LazyColumn(Modifier.weight(1f, fill = false)) {
        items(f.actors, key = { it.id }) { a -> Row(Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(20.dp)) { figure = null; ui.go("person/${a.id}") }.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Face(a.photo, 52.dp); Column(Modifier.weight(1f)) { Txt(a.name, 16); Txt("Plays this character", 14, Modifier.padding(top = 3.dp), Medium, p.dim) }; Icon(Ico.Go, p.dim) } }
        items(f.titles.sortedBy { it.released ?: "9999" }, key = { it.key }) { t -> Choice(t.name, listOfNotNull(t.year, if (t.isFilm) null else "series").joinToString(", "), false) { figure = null; ui.go("title/none/${t.key}") } }
        item { Txt("From TMDB's cast lists. Only characters that someone plays in two of these titles or more are shown.", 13, Modifier.padding(8.dp, 12.dp), Medium, p.dim, height = 18.sp) }
    } } }
    relate?.let { m -> Sheet("How it belongs here", { relate = null }) { LazyColumn(Modifier.weight(1f, fill = false)) { items(Relation.entries) { r -> Choice(r.label, null, m.item.relation == r) { relate = null; ui.scope.launch { ui.repo.saveUniverseItems(listOf(m.item.copy(relation = r))) } } } } } }
    if (sheet == 1) AddToUniverse(l, u) { sheet = 0 }
    if (sheet == 2) UniverseEditor(u) { sheet = 0 }
}

/** One stop on the timeline: the line runs through every row, with a dot that fills once you've seen it. */
@Composable
private fun Stop(l: Lib, m: Member, today: LocalDate) {
    val ui = LocalUi.current; val p = pal; val t = m.t; val done = l.finished(t, today); val views = l.seen[t.key].orEmpty()
    val day = when (t.due(today)) { Due.Out -> t.year ?: "No date"; Due.Dated -> "Listed for ${date(t.released)!!.format(DAY_MONTH_YEAR)}"; Due.Undated -> t.year?.let { "Expected in $it" } ?: "No release date" }
    val state = if (done) "seen" else if (views.isNotEmpty()) "started" else null
    // Where the others come from is said once, above the timeline.
    val how = listOfNotNull(m.item.relation.label.takeIf { m.item.relation != Relation.Shared && m.item.relation != Relation.Other }, "added by you".takeIf { m.item.source == From.Mine }).joinToString(", ")
    Row(Modifier.fillMaxWidth().drawBehind { val x = 27.dp.toPx(); drawLine(p.edge, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx()); drawCircle(p.bg, 9.dp.toPx(), Offset(x, size.height / 2)); drawCircle(if (done) p.accent else if (views.isNotEmpty()) p.mid else p.edge, 6.dp.toPx(), Offset(x, size.height / 2)) }) {
        WorkRow(l, t, listOfNotNull(day, if (t.isFilm) null else "series", state).joinToString(", "), how.replaceFirstChar { it.uppercase() }, Modifier.padding(start = 26.dp)) {
            // A tap only takes back a bare tick. Viewings with a score or a note are changed on the title's own page.
            val bare = views.singleOrNull()?.takeIf { t.isFilm && it.score == null && !it.isMemory && it.mood.isEmpty() }
            if (t.isFilm && t.due(today) == Due.Out && (views.isEmpty() || bare != null)) MarkBtn(Ico.Check, if (done) "Mark ${t.name} as not watched" else "Mark ${t.name} as watched", done, size = 44.dp) {
                ui.scope.launch {
                    if (bare != null) { ui.repo.remove(listOf(bare.id)); ui.undo("${t.name} marked as not watched") { ui.repo.restore(listOf(bare)) } }
                    else ui.repo.watchFilm(t, false)?.let { w -> ui.undo("${t.name} watched") { ui.repo.unwatch(w) }; try { ui.repo.refresh(t.key) } catch (_: TmdbProblem) { /* its length fills in when its page opens */ } }
                }
            }
            if (views.isEmpty()) MarkBtn(if (t.listedAt != null) Ico.Mark else Ico.Plus, if (t.listedAt != null) "Take ${t.name} off To watch" else "Put ${t.name} on To watch", t.listedAt != null, size = 44.dp) { ui.toggleList(t, t.listedAt) }
        }
    }
}

@Composable
private fun AddToUniverse(l: Lib, u: Universe, close: () -> Unit) {
    val ui = LocalUi.current; var text by remember { mutableStateOf("") }; val on = l.inUniverse[u.id].orEmpty().associateBy { it.title }
    val all = remember(l.library) { l.library.sortedByDescending { l.added(it) } }
    Sheet("Add to ${u.name}", close) {
        Field(text, "Filter your library", "Filter your library", Modifier.padding(bottom = 8.dp)) { text = it }
        val shown = all.filter { it.name.contains(text.trim(), ignoreCase = true) && on[it.key].let { i -> i == null || i.source == From.Mine } }
        if (shown.isEmpty()) Txt("Nothing in your library matches. Find a title with Search and save it first.", 15, Modifier.padding(vertical = 18.dp), Medium, pal.dim)
        LazyColumn(Modifier.weight(1f, fill = false)) { items(shown, key = { it.key }) { t -> Choice(t.name, listOfNotNull(t.year, if (t.isFilm) null else "series").joinToString(", "), t.key in on) { ui.scope.launch { ui.repo.putIn(u.id, t, t.key !in on) } } } }
    }
}

/** On a title's page: the universes and the film series it's part of. */
@Composable
fun PartOf(l: Lib, t: Title) {
    val ui = LocalUi.current; val today = LocalDate.now(); val mine = l.universesOf[t.key].orEmpty().mapNotNull(l.universes::get).sortedBy { it.name }; val c = t.collection?.takeIf { "c$it" !in l.universes }
    if (mine.isEmpty() && c == null) return
    Column(Modifier.padding(14.dp, 14.dp, 14.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
        mine.forEach { u -> val g = remember(l, u) { l.progress(l.members(u.id), today) }; Line(Ico.Orbit, u.name, "${g.seen} of ${g.total} seen") { ui.go("universe/${u.id}") } }
        if (c != null) Line(Ico.Orbit, t.collectionName, "") { ui.scope.launch { ui.repo.saveUniverse(Universe("c$c", t.collectionName, "Film series", source = From.Tmdb)); ui.go("universe/c$c") } }
    }
}

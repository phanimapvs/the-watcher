package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch

private val NAMES = listOf("All-time favourites", "Mind-bending films", "Weekend watchlist", "Films to rewatch", "Favourite directors", "Psychological thrillers", "Underrated gems", "Best television series")

private fun Lib.on(s: Shelf) = onShelf[s.id].orEmpty().mapNotNull(titles::get)

/** To watch's third page: your collections, then the ones that fill themselves. */
fun LazyListScope.shelves(l: Lib, services: Set<String>, make: () -> Unit, go: (String) -> Unit) {
    item(key = "yours") {
        Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp, 14.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Heading("Your collections", Modifier.weight(1f)); Chip("New collection", true, onClick = make) }
        if (l.shelves.isEmpty()) Txt("Favourites, a weekend list, films to rewatch: make as many as you like.", 15, Modifier.padding(20.dp, 0.dp, 20.dp, 8.dp), Medium, pal.dim)
    }
    items(l.shelves.chunked(2), key = { "s${it[0].id}" }) { two ->
        Two { two.forEach { s -> Cover(s.name, l.on(s).size, s.cover?.let(l.titles::get)?.let(::listOf) ?: l.on(s).take(4), Modifier.weight(1f)) { go("shelf/${s.id}") } }; if (two.size == 1) Spacer(Modifier.weight(1f)) }
    }
    item(key = "auto") { Heading("Fill themselves", Modifier.padding(20.dp, 20.dp, 20.dp, 10.dp)) }
    items(Auto.entries.chunked(2), key = { it[0].name }) { two ->
        Two { two.forEach { a -> val list = remember(l, services) { l.auto(a, services) }; Cover(a.label, list.size, list.take(4), Modifier.weight(1f)) { go("auto/${a.name}") } } }
    }
}

@Composable
private fun Two(content: @Composable RowScope.() -> Unit) = Row(Modifier.padding(14.dp, 5.dp), Arrangement.spacedBy(10.dp), content = content)

/** One poster, or up to four side by side. */
@Composable
private fun Cover(name: String, count: Int, posters: List<Title>, modifier: Modifier, open: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(24.dp)
    Column(modifier.tap("$name, ${titles(count)}", shape, onClick = open).background(p.surf).border(1.dp, p.line, shape)) {
        Row(Modifier.fillMaxWidth().height(118.dp).background(if (posters.isEmpty()) p.bg else p.deep), Arrangement.spacedBy(2.dp)) { posters.forEach { Art(it, "w342", Modifier.weight(1f).fillMaxHeight(), wide = posters.size == 1) } }
        Column(Modifier.padding(14.dp, 10.dp)) { Txt(name, 15, lines = 2); Txt(titles(count), 13, Modifier.padding(top = 3.dp), Medium, p.dim) }
    }
}

@Composable
private fun Top(name: String, about: String, titles: List<Title>, l: Lib) {
    val ui = LocalUi.current
    Column(Modifier.statusBarsPadding()) {
        IconBtn(Ico.Back, "Back", Modifier.padding(6.dp)) { ui.back() }
        Heading(name, Modifier.padding(horizontal = 20.dp), 30)
        if (about.isNotEmpty()) Txt(about, 15, Modifier.padding(20.dp, 8.dp, 20.dp, 0.dp), Medium, pal.text)
        val time = remember(titles) { titles.filter { it.isFilm }.sumOf { it.minutes ?: 0 } }
        Txt(titles(titles.size) + if (time > 0) ", ${clock(time)} of films" else "", 14, Modifier.padding(20.dp, 8.dp, 20.dp, 12.dp), color = pal.accent)
    }
}

@Composable
fun AutoScreen(l: Lib, a: Auto) {
    val ui = LocalUi.current; val services by ui.settings.services.collectAsStateWithLifecycle()
    val list = remember(l, services) { l.auto(a, services) }
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Top(a.label, a.hint, list, l) }
        if (list.isEmpty()) item {
            if (a == Auto.MyServices && services.isEmpty()) Nothing("Which services do you have?", "Choose them in Settings and this fills up by itself.", "Open Settings", Modifier.padding(top = 30.dp)) { ui.go("settings") }
            else Nothing("Nothing here yet", "It fills up by itself as you use the app.", modifier = Modifier.padding(top = 30.dp))
        }
        items(list.chunked(3), key = { it[0].key }) { three ->
            Row(Modifier.padding(14.dp, 5.dp), Arrangement.spacedBy(10.dp)) {
                three.forEach { t -> Poster(t, "auto", Modifier.weight(1f).height(172.dp), l.status(t.key)?.label, l.score(t.key)?.let(::oneDecimal)) }
                repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ShelfScreen(l: Lib, id: Long) {
    val ui = LocalUi.current; val p = pal; val s = l.shelves.firstOrNull { it.id == id }
    // Gone after a delete; undo brings the collection back, and it opens again from the list.
    if (s == null) return Nothing("This collection is gone", "", "Back", Modifier.statusBarsPadding().padding(top = 120.dp)) { ui.back() }
    val saved = l.onShelf[id].orEmpty()
    var order by remember(saved) { mutableStateOf(saved.filter { it in l.titles }) }
    val drag = remember { Drag() }
    var sheet by remember { mutableIntStateOf(0) }
    val list = rememberLazyListState(); val row = 84.dp; val step = with(LocalDensity.current) { row.toPx() }
    fun move(key: String, by: Int): Boolean {
        val i = order.indexOf(key); val j = i + by
        if (i < 0 || j !in order.indices) return false
        // Without this the list would follow its first row as that row moves.
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        order = order.toMutableList().apply { add(j, removeAt(i)) }
        return true
    }
    fun save() { if (order != saved) { val now = order; ui.scope.launch { ui.repo.arrange(id, now) } } }

    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), list, PaddingValues(bottom = 24.dp)) {
        item(key = "top") {
            Top(s.name, s.about, order.mapNotNull(l.titles::get), l)
            Row(Modifier.padding(14.dp, 0.dp, 14.dp, 12.dp), Arrangement.spacedBy(8.dp)) { Chip("Add titles", true) { sheet = 2 }; Chip("Edit", false) { sheet = 1 } }
        }
        if (order.isEmpty()) item(key = "none") { Nothing("An empty shelf", "Add titles from your library here, or tap Collections on any film or series.", modifier = Modifier.padding(top = 30.dp)) }
        items(order, key = { it }) { k ->
            val t = l.titles[k] ?: return@items; val me = drag.held == k
            Row(
                (if (me) Modifier.zIndex(1f).graphicsLayer { translationY = drag.dy } else Modifier.animateItem()).fillMaxWidth().height(row).background(if (me) p.soft else p.bg.copy(alpha = 0f)).padding(horizontal = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Grip(drag, k, t.name, step, { move(k, it) }) { save() }
                Row(Modifier.weight(1f).tap(shape = RoundedCornerShape(16.dp)) { ui.go("title/none/$k") }.fillMaxHeight(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Art(t, "w185", Modifier.size(48.dp, 66.dp).clip(RoundedCornerShape(13.dp)))
                    Column(Modifier.weight(1f)) { Txt(t.name, 16, lines = 2); Txt(listOfNotNull(t.year, if (t.isFilm) t.minutes?.let(::clock) else "series", l.status(k)?.label?.lowercase()).joinToString(", "), 14, Modifier.padding(top = 3.dp), Medium, p.dim, 1) }
                    l.score(k)?.let { Txt(oneDecimal(it), 18, weight = Heavy, color = p.accent) }
                }
                IconBtn(Ico.Close, "Take ${t.name} out of ${s.name}", color = p.dim, size = 44.dp) { val was = saved; ui.scope.launch { ui.repo.arrange(id, was - k); ui.undo("${t.name} taken out") { ui.repo.arrange(id, was) } } }
            }
        }
    }
    if (sheet == 1) ShelfEditor(l, s, null) { sheet = 0 }
    if (sheet == 2) AddTitles(l, s) { sheet = 0 }
}

@Composable
private fun AddTitles(l: Lib, s: Shelf, close: () -> Unit) {
    val ui = LocalUi.current; var text by remember { mutableStateOf("") }; val on = l.onShelf[s.id].orEmpty()
    val all = remember(l.library) { l.library.sortedByDescending { l.added(it) } }
    Sheet("Add to ${s.name}", close) {
        Field(text, "Filter your library", "Filter your library", Modifier.padding(bottom = 8.dp)) { text = it }
        val shown = all.filter { it.name.contains(text.trim(), ignoreCase = true) }
        if (shown.isEmpty()) Txt(if (all.isEmpty()) "Your library is empty. Find a film with Search first." else "Nothing in your library matches. Find it with Search, then tap Collections on its page.", 15, Modifier.padding(vertical = 18.dp), Medium, pal.dim)
        LazyColumn(Modifier.weight(1f, fill = false)) { items(shown, key = { it.key }) { t -> Choice(t.name, listOfNotNull(t.year, if (t.isFilm) null else "series").joinToString(", "), t.key in on) { ui.scope.launch { ui.repo.putOn(s.id, t, t.key !in on) } } } }
    }
}

/** Makes a collection, or changes [old]. [first] goes straight into a new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShelfEditor(l: Lib, old: Shelf?, first: Title?, close: () -> Unit) {
    val ui = LocalUi.current; val p = pal
    var name by remember { mutableStateOf(old?.name.orEmpty()) }; var about by remember { mutableStateOf(old?.about.orEmpty()) }; var cover by remember { mutableStateOf(old?.cover) }
    var busy by remember { mutableStateOf(false) }
    Sheet(if (old == null) "New collection" else "Edit collection", close) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Field(name, "Name", "Name") { name = it.take(60) }
            if (old == null && name.isEmpty()) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { NAMES.filter { n -> l.shelves.none { it.name == n } }.forEach { n -> Chip(n, false) { name = n } } }
            Field(about, "Description", "Description, if you like", Modifier.padding(top = 12.dp), 2) { about = it.take(300) }
            val inside = old?.let(l::on).orEmpty()
            if (inside.isNotEmpty()) {
                Heading("Cover", Modifier.padding(top = 18.dp, bottom = 10.dp), 16)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Chip("Collage", cover == null, Modifier.height(96.dp)) { cover = null } }
                    items(inside, key = { it.key }) { t ->
                        val shape = RoundedCornerShape(14.dp); val on = cover == t.key
                        Art(t, "w185", Modifier.size(66.dp, 96.dp).tap(t.name, shape) { cover = t.key }.border(if (on) 3.dp else 1.dp, if (on) p.accent else p.line, shape).semantics { selected = on })
                    }
                }
            }
        }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
            if (old != null) BigBtn("Delete", null, solid = false) { val was = l.onShelf[old.id].orEmpty(); close(); ui.back(); ui.scope.launch { ui.undo("${old.name} deleted", ui.repo.deleteShelf(old, was)) } }
            if (name.isNotBlank()) BigBtn(if (old == null) "Create" else "Save", Ico.Check, Modifier.weight(1f)) {
                if (busy) return@BigBtn
                busy = true
                ui.scope.launch {
                    val id = ui.repo.saveShelf((old ?: Shelf(name = "", at = System.currentTimeMillis())).copy(name = name.trim(), about = about.trim(), cover = cover))
                    if (first != null) ui.repo.putOn(id, first, true)
                    close(); if (old == null && first == null) ui.go("shelf/$id")
                }
            }
        }
    }
}

package dev.akshobhya.screenlog.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val NOTHING = Matches(emptyList(), 0)

/** What fits the rules now, worked out away from the screen's own thread. Null until it's known for the first time. */
@Composable
fun found(l: Lib, r: RuleSet?, services: Set<String>): Matches? {
    val today = LocalDate.now()
    return produceState(l.known(r, services, today), l, r, services, today) { value = l.known(r, services, today) ?: withContext(Dispatchers.Default) { l.find(r!!, services, today) } }.value
}
private fun Lib.known(r: RuleSet?, services: Set<String>, today: LocalDate) = if (r == null) NOTHING else found[Triple(r, services, today)]

/** Opens the builder with these rules filled in, for you to change and save. */
fun Ui.buildSmart(name: String, r: RuleSet?) = go("build/0/${Uri.encode(name.ifEmpty { "-" })}/${Uri.encode(r?.toJson() ?: "-")}")

/** The part of To watch's collections page for the ones that follow rules. */
fun LazyListScope.smarts(l: Lib, services: Set<String>, order: () -> Unit, make: () -> Unit, go: (String) -> Unit) {
    item(key = "smart") {
        Row(Modifier.fillMaxWidth().padding(20.dp, 20.dp, 14.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Heading("Smart collections", Modifier.weight(1f)); if (l.smarts.size > 1) Chip("Order", false, onClick = order) }
        if (l.smarts.isEmpty()) Txt("Set the rules once, such as unseen thrillers under two hours, and the collection keeps itself up to date.", 15, Modifier.padding(20.dp, 0.dp, 20.dp, 8.dp), Medium, pal.dim, height = 22.sp)
        Box(Modifier.padding(14.dp, 2.dp, 14.dp, 6.dp)) { BigBtn("Create smart collection", Ico.Plus, Modifier.fillMaxWidth(), onClick = make) }
    }
    items(l.smarts.chunked(2), key = { "r${it[0].id}" }) { two ->
        Two {
            two.forEach { s ->
                val m = found(l, remember(s.rules) { s.read() }, services); val list = m?.titles.orEmpty()
                Cover(s.name, (if (s.pinned) "Pinned, " else "") + if (m == null) "looking" else titles(list.size), "Changed ${dayOf(s.changed, ZoneId.systemDefault()).format(DAY_MONTH_YEAR)}", s.cover?.let(l.titles::get)?.let(::listOf) ?: remember(m, s.sort) { l.sorted(list, s.sort).take(4) }, Modifier.weight(1f)) { go("smart/${s.id}") }
            }
            if (two.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Puts them in the order you like. Pinned ones stay on top. */
@Composable
fun SmartOrder(l: Lib, close: () -> Unit) {
    val ui = LocalUi.current; var order by remember(l.smarts) { mutableStateOf(l.smarts) }; val drag = remember { Drag() }; val step = with(LocalDensity.current) { 64.dp.toPx() }
    fun move(id: Long, by: Int): Boolean { val i = order.indexOfFirst { it.id == id }; val j = i + by; if (i < 0 || j !in order.indices || order[i].pinned != order[j].pinned) return false; order = order.toMutableList().apply { add(j, removeAt(i)) }; return true }
    Sheet("Order", close) {
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(order, key = { it.id }) { s ->
                val me = drag.held == "${s.id}"
                Row((if (me) Modifier.zIndex(1f).graphicsLayer { translationY = drag.dy } else Modifier.animateItem()).fillMaxWidth().height(64.dp).background(if (me) pal.soft else pal.surf), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Grip(drag, "${s.id}", s.name, step, { move(s.id, it) }) { val now = order.map { it.id }; ui.scope.launch { ui.repo.arrangeSmarts(now) } }
                    Txt(s.name, 16, Modifier.weight(1f), lines = 2); if (s.pinned) Txt("Pinned", 14, color = pal.accent)
                }
            }
        }
    }
}

@Composable
fun SmartScreen(l: Lib, id: Long) {
    val ui = LocalUi.current; val p = pal; val s = l.smarts.firstOrNull { it.id == id }; val services by ui.settings.services.collectAsStateWithLifecycle()
    if (s == null) return Nothing("This collection is gone", "", "Back", Modifier.statusBarsPadding().padding(top = 120.dp)) { ui.back() }
    val r = remember(s.rules) { s.read() }; val m = found(l, r, services); val list = remember(m, s.sort) { l.sorted(m?.titles.orEmpty(), s.sort) }
    fun save(now: Smart) = ui.scope.launch { ui.repo.saveSmart(now) }
    LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "top") {
            Top(s.name, s.about, list, l)
            Txt(r?.say() ?: "A newer version of the app made these rules, so this version can't read them.", 15, Modifier.padding(20.dp, 0.dp, 20.dp, 6.dp), Medium, p.text, height = 22.sp)
            if (m != null && m.unsure > 0) Txt("${if (m.unsure == 1) "1 more title is" else "${m.unsure} more titles are"} left out because something these rules ask about isn't known.", 14, Modifier.padding(20.dp, 0.dp, 20.dp, 6.dp), Medium, p.dim, height = 20.sp)
            if (r != null && r.parts.any { x -> x.rules.any { it.trait == Trait.Streaming } }) Txt("Where a title streams counts as unknown when it was last checked more than $STREAMING_DAYS days ago. Opening its page checks again.", 14, Modifier.padding(20.dp, 0.dp, 20.dp, 6.dp), Medium, p.dim, height = 20.sp)
            Rail {
                item { Chip("Edit", true) { ui.go("build/${s.id}/-/-") } }
                item { Chip(if (s.pinned) "Pinned" else "Pin", s.pinned) { save(s.copy(pinned = !s.pinned)) } }
                item { Chip("Duplicate", false) { val now = System.currentTimeMillis(); ui.scope.launch { ui.go("smart/${ui.repo.saveSmart(s.copy(id = 0, name = "${s.name} copy".take(60), pinned = false, at = now, changed = now))}") } } }
                item { Chip("Delete", false) { ui.back(); ui.scope.launch { ui.undo("${s.name} deleted", ui.repo.deleteSmart(s)) } } }
            }
            Rail { items(Sort.entries) { x -> Chip(x.label, s.sort == x) { save(s.copy(sort = x)) } } }
        }
        if (m != null && list.isEmpty()) item(key = "none") { Nothing("Nothing fits right now", "Titles show up here by themselves as soon as they do.", modifier = Modifier.padding(top = 20.dp)) }
        items(list.chunked(3), key = { it[0].key }) { Three(l, it) }
    }
}

@Composable
fun Three(l: Lib, three: List<Title>) = Row(Modifier.padding(14.dp, 5.dp), Arrangement.spacedBy(10.dp)) {
    three.forEach { t -> Poster(t, "auto", Modifier.weight(1f).height(172.dp), l.status(t.key)?.label ?: t.year, l.score(t.key)?.let(::oneDecimal)) }
    repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
}

private val DRAFT = Saver<RuleSet, String>({ Json.encodeToString(it) }, { Json.decodeFromString<RuleSet>(it) })
/** Which condition is being chosen: a place that doesn't exist yet adds one. */
private data class Spot(val part: Int, val rule: Int, val more: Boolean = false)

@Composable
fun BuildScreen(l: Lib, id: Long, startName: String, startRules: String) {
    val ui = LocalUi.current; val p = pal; val services by ui.settings.services.collectAsStateWithLifecycle(); val old = remember { l.smarts.firstOrNull { it.id == id } }
    var name by rememberSaveable { mutableStateOf(old?.name ?: startName.takeIf { it != "-" }.orEmpty()) }; var about by rememberSaveable { mutableStateOf(old?.about.orEmpty()) }; var cover by rememberSaveable { mutableStateOf(old?.cover) }
    var r by rememberSaveable(stateSaver = DRAFT) { mutableStateOf(old?.read() ?: readRules(startRules) ?: RuleSet(emptyList())) }
    var spot by remember { mutableStateOf<Spot?>(null) }; var busy by remember { mutableStateOf(false) }; val drag = remember { Drag() }
    val m = found(l, r.takeIf { it.valid }, services); val list = remember(m) { l.sorted(m?.titles.orEmpty(), old?.sort ?: Sort.Added) }
    fun put(at: Spot, rule: Rule?) {
        val parts = r.parts.toMutableList(); val rules = parts.getOrNull(at.part)?.rules.orEmpty().toMutableList()
        if (rule == null) rules.removeAt(at.rule) else if (at.rule < rules.size) rules[at.rule] = rule else rules += rule
        if (at.part >= parts.size) parts += Part(rules) else if (rules.isEmpty()) parts.removeAt(at.part) else parts[at.part] = parts[at.part].copy(rules = rules)
        r = r.copy(parts = parts)
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "top") {
            Top(if (old == null) "New smart collection" else "Edit smart collection")
            Column(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp)) { Field(name, "Name", "Name") { name = it.take(60) }; Field(about, "Description", "Description, if you like") { about = it.take(300) } }
            if (r.parts.isEmpty()) {
                Heading("Start from an idea", Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp), 17)
                Chips { STARTERS.forEach { (n, x) -> Chip(n, false) { if (name.isBlank()) name = n; r = x } } }
            }
            Heading("Rules", Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp), 17)
            if (r.parts.size > 1) Switch(listOf("All must be true", "One is enough"), if (r.all) 0 else 1, Modifier.horizontalScroll(rememberScrollState()).padding(14.dp, 0.dp, 14.dp, 6.dp)) { r = r.copy(all = it == 0) }
        }
        items(r.parts.size, key = { "p$it" }) { i ->
            val x = r.parts[i]; val key = "$i"; val me = drag.held == key; val step = with(LocalDensity.current) { 84.dp.toPx() }
            val shape = RoundedCornerShape(24.dp)
            Row(Modifier.padding(14.dp, 5.dp).then(if (me) Modifier.zIndex(1f) else Modifier).fillMaxWidth().background(if (me) p.soft else p.surf, shape).border(1.dp, p.line, shape).padding(4.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (r.parts.size > 1) Grip(drag, key, "rule ${i + 1}", step, { by ->
                    // The finger stays on the row it started on, so the rule being moved is wherever it got to.
                    val from = drag.held?.toInt() ?: i; val j = from + by
                    if (j !in r.parts.indices) false else { r = r.copy(parts = r.parts.toMutableList().apply { add(j, removeAt(from)) }); if (drag.held != null) drag.held = "$j"; true }
                }) else Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    x.rules.forEachIndexed { n, rule ->
                        if (n > 0) Box(Modifier.padding(start = 6.dp)) { Chip(if (x.all) "and" else "or", true) { r = r.copy(parts = r.parts.toMutableList().also { it[i] = x.copy(all = !x.all) }) } }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).tap("Change: ${rule.say()}", RoundedCornerShape(16.dp)) { spot = Spot(i, n) }.heightIn(min = 52.dp).padding(8.dp, 6.dp), Alignment.CenterStart) { Txt(rule.say(), 16) }
                            IconBtn(Ico.Close, "Remove: ${rule.say()}", color = p.dim, size = 44.dp) { put(Spot(i, n), null) }
                        }
                    }
                    if (x.rules.size > 1 && x.rules.size < 10) Box(Modifier.padding(6.dp, 4.dp)) { Chip("Add to this group", false) { spot = Spot(i, x.rules.size) } }
                }
            }
        }
        item(key = "more") {
            if (r.parts.size < 15) Chips { Chip("Add a condition", r.parts.isEmpty()) { spot = Spot(r.parts.size, 0) }; Chip("Add a group", false) { spot = Spot(r.parts.size, 0, more = true) } }
            if (r.parts.any { it.rules.size > 1 }) Txt("Tap the word between two conditions to change it.", 14, Modifier.padding(20.dp, 4.dp), Medium, p.dim)
            Column(Modifier.padding(20.dp, 16.dp)) { Toggle("Beyond my library", "Also looks at universes, and at the work of people you follow", r.wide) { r = r.copy(wide = it) } }
            Heading(if (r.parts.isEmpty()) "Add a condition to see what fits" else if (m == null) "Looking" else if (list.isEmpty()) "Nothing fits right now" else "${titles(list.size)} fit".replace("1 title fit", "1 title fits"), Modifier.padding(20.dp, 10.dp, 20.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, 18)
            if (m != null && m.unsure > 0) Txt("${if (m.unsure == 1) "1 more is" else "${m.unsure} more are"} left out because something isn't known.", 14, Modifier.padding(20.dp, 0.dp, 20.dp, 8.dp), Medium, p.dim)
            if (list.isNotEmpty()) {
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list.take(30), key = { it.key }) { t ->
                        val shape = RoundedCornerShape(16.dp); val on = cover == t.key
                        Art(t, "w185", Modifier.size(80.dp, 118.dp).tap(if (on) "${t.name}, the cover" else "Use ${t.name} as the cover", shape) { cover = if (on) null else t.key }.border(if (on) 3.dp else 1.dp, if (on) p.accent else p.line, shape).semantics { selected = on })
                    }
                }
                Txt(if (cover == null) "Tap one to make it the cover." else "Tap the cover again for a collage.", 14, Modifier.padding(20.dp, 8.dp), Medium, p.dim)
            }
            if (r.valid && name.isNotBlank()) BigBtn(if (old == null) "Create" else "Save", Ico.Check, Modifier.padding(14.dp, 14.dp).fillMaxWidth()) {
                if (busy) return@BigBtn
                busy = true; val now = System.currentTimeMillis(); val rules = r.toJson()
                ui.scope.launch {
                    // As it is now, so a pin or an order changed meanwhile stays.
                    val was = old?.let { o -> l.smarts.firstOrNull { it.id == o.id } ?: o }
                    val to = ui.repo.saveSmart((was ?: Smart(name = "", rules = "", at = now)).copy(name = name.trim(), about = about.trim(), cover = cover, rules = rules, changed = if (was?.rules == rules) was.changed else now))
                    ui.back(); if (old == null) ui.go("smart/$to")
                }
            } else if (r.valid) Txt("Give it a name to save it.", 15, Modifier.padding(20.dp, 10.dp), color = p.accent)
        }
    }
    spot?.let { at -> key(at) { RuleSheet(l, services, r.parts.getOrNull(at.part)?.rules?.getOrNull(at.rule), at.more, { spot = null }) { put(at, it); spot = if (at.more) Spot(at.part, 1) else null } } }
}

private fun quick(t: Trait): List<Double> = when (t) {
    Trait.Year -> listOf(1980, 1990, 2000, 2010, 2020); Trait.Length -> listOf(30, 60, 90, 100, 120, 150); Trait.Score -> listOf(6, 7, 8, 9)
    Trait.Rewatches -> listOf(1, 2, 3); Trait.PastYear -> listOf(1, 2, 5); else -> listOf(7, 30, 90, 180, 365, 730)
}.map { it.toDouble() }

/** Chooses one condition: what it's about, then how, then the value. */
@Composable
private fun RuleSheet(l: Lib, services: Set<String>, old: Rule?, group: Boolean, close: () -> Unit, done: (Rule) -> Unit) {
    var trait by remember { mutableStateOf(old?.trait) }; val t = trait
    var op by remember { mutableStateOf(old?.op) }; var picks by remember { mutableStateOf(old?.picks.orEmpty()) }; var text by remember { mutableStateOf(old?.number?.toString()?.removeSuffix(".0").orEmpty()) }; var find by remember { mutableStateOf("") }
    Sheet(t?.label ?: if (group) "First in the group" else "What about?", close) {
        if (t == null) return@Sheet Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Trait.entries.groupBy { it.group }.forEach { (g, list) -> Heading(g, Modifier.padding(0.dp, 12.dp, 0.dp, 8.dp), 16); FlowChips { list.forEach { x -> Chip(x.label, false) { trait = x; op = if (x.shape == Shape.Number && x != Trait.Length) Op.AtLeast else if (x == Trait.Length) Op.AtMost else x.ops[0] } } } }
        }
        val how = op ?: t.ops[0]; val number = t.shape == Shape.Number || t.shape == Shape.Days
        FlowChips(Modifier.padding(bottom = 12.dp)) { t.ops.forEach { o -> Chip(o.label, o == how) { op = o } } }
        if (number) {
            val unit = when (t) { Trait.Length -> "Minutes"; Trait.Year -> "Year"; Trait.Score -> "Score, 0 to 10"; Trait.Watched, Trait.Added -> "Days"; else -> "How many" }
            Field(text, unit, unit, digits = true) { text = it.take(6) }
            FlowChips(Modifier.padding(top = 12.dp)) { quick(t).forEach { n -> val s = n.toString().removeSuffix(".0"); Chip(if (t.shape == Shape.Days) days(n.toInt()) else if (t == Trait.Length) clock(n.toInt()) else s, text == s) { text = s } } }
        } else {
            val all = remember(l, t, services) { (old?.picks.orEmpty().takeIf { old?.trait == t }.orEmpty() + l.choices(t, services)).distinctBy { it.id } }
            fun flip(c: Choose) { picks = if (picks.any { it.id == c.id }) picks.filter { it.id != c.id } else picks + c }
            if (all.size > 24) Field(find, "Find", "Find", Modifier.padding(bottom = 8.dp)) { find = it }
            val shown = remember(all, find) { all.filter { it.name.contains(find.trim(), true) } }
            if (shown.isEmpty()) Txt(if (all.isEmpty()) "None of your titles say yet. Open a few of their pages first." else "Nothing here by that name.", 15, Modifier.padding(vertical = 14.dp), Medium, pal.dim)
            if (all.size > 24) LazyColumn(Modifier.weight(1f, fill = false)) { items(shown, key = { it.id }) { c -> Choice(c.name, null, picks.any { it.id == c.id }) { flip(c) } } }
            else FlowChips(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { shown.forEach { c -> Chip(c.name, picks.any { it.id == c.id }) { flip(c) } } }
        }
        val rule = Rule(t, how, if (number) emptyList() else picks, if (number) text.replace(',', '.').toDoubleOrNull() else null)
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) {
            BigBtn("Change what", null, solid = false) { trait = null; picks = emptyList(); text = ""; find = "" }
            if (rule.valid) BigBtn("Done", Ico.Check, Modifier.weight(1f)) { done(rule) }
        }
    }
}

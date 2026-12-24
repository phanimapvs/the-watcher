package dev.akshobhya.screenlog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import java.time.LocalDate

private val LIMITS = listOf(null to "Any length", 45 to "45m", 90 to "1h 30m", 120 to "2h", 180 to "3h")

/** Starts a title, unless you're already in the middle of it, and opens its page. */
fun Ui.watchNow(l: Lib, t: Title) { if (l.status(t.key) != Status.Watching) setStatus(l, t, Status.Watching); go("title/none/${t.key}") }

@Composable
fun PickScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val mine by ui.settings.services.collectAsStateWithLifecycle()
    var f by remember { mutableStateOf(PickFilter()) }
    var key by rememberSaveable { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf(emptySet<String>()) }
    val from = remember(l, f, today) { l.pickFrom(f, today) }
    val genres = remember(l) { l.library.flatMap { it.genreList }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(14) }
    val services = remember(l, mine) { mine.ifEmpty { l.library.flatMap { it.watchOn.split('|') }.filter { it.isNotEmpty() }.toSet() }.sorted().take(12) }
    val curtain = remember { Animatable(if (key == null) 0f else 1f) }
    var next by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(next) {
        val n = next ?: return@LaunchedEffect
        if (key != null) curtain.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
        key = n
        curtain.animateTo(1f, tween(850, 120, FastOutSlowInEasing))
        next = null
    }
    fun pick() {
        if (next != null || from.isEmpty()) return
        // Everything gets its turn before anything comes up twice.
        val rest = from.filter { it.key !in shown }.ifEmpty { shown = emptySet(); from.filter { it.key != key }.ifEmpty { from } }
        next = rest.random().key.also { shown = shown + it }
    }
    val t = key?.let(l.titles::get)

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 28.dp)) {
        Row(Modifier.padding(6.dp, 6.dp, 20.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn(Ico.Back, "Back") { ui.back() }; Heading("Pick for me") }
        if (l.library.isEmpty()) return@Column Nothing("Nothing to pick from yet", "Save or mark a few films and series, and this chooses one for you, even offline.", "Find something", Modifier.padding(top = 60.dp)) { ui.go("search") }
        if (t != null || next != null) {
            val shape = RoundedCornerShape(30.dp)
            Box(Modifier.align(Alignment.CenterHorizontally).size(236.dp, 346.dp).clip(shape).border(1.dp, p.edge, shape)) {
                if (t != null) Art(t, "w342", Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().drawWithCache {
                    val folds = Brush.horizontalGradient(listOf(p.deep, p.bg, p.deep), 0f, 26.dp.toPx(), TileMode.Mirror); val w = size.width / 2; val seam = 2.dp.toPx()
                    onDrawBehind {
                        val gone = w * curtain.value
                        if (gone < w) {
                            drawRect(folds, Offset.Zero, Size(w - gone, size.height)); drawRect(folds, Offset(w + gone, 0f), Size(w - gone, size.height))
                            drawRect(p.accent, Offset(w - gone - seam, 0f), Size(seam, size.height)); drawRect(p.accent, Offset(w + gone, 0f), Size(seam, size.height))
                        }
                    }
                })
            }
        }
        if (t != null) {
            val minutes = l.sitting(t, today)
            Txt(t.name, 26, Modifier.padding(20.dp, 18.dp, 20.dp, 0.dp).fillMaxWidth().semantics { heading(); liveRegion = LiveRegionMode.Polite }, Heavy, align = TextAlign.Center)
            Txt(listOfNotNull(t.year, if (t.isFilm) t.minutes?.let(::clock) else minutes?.let { clock(it) + " an episode" }, t.genreList.take(2).joinToString(" and ") { it.lowercase() }.ifEmpty { null }).joinToString(", "), 15, Modifier.padding(20.dp, 8.dp).fillMaxWidth(), color = p.text, align = TextAlign.Center)
            Txt(listOfNotNull(minutes?.let { "Ends ${endsAt(it)} if you start now" }, l.score(t.key)?.let { "your score ${oneDecimal(it)}" }).joinToString(", "), 15, Modifier.padding(horizontal = 20.dp).fillMaxWidth(), color = p.accent, align = TextAlign.Center)
            Row(Modifier.padding(14.dp, 18.dp, 14.dp, 10.dp), Arrangement.spacedBy(10.dp)) {
                BigBtn("Watch now", Ico.Check, Modifier.weight(1f)) { ui.watchNow(l, t) }
                BigBtn("Pick again", Ico.Dice, Modifier.weight(1f), solid = false) { pick() }
            }
            Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) {
                Chip(if (t.listedAt != null) "On your list" else "Add to To watch", t.listedAt != null) { ui.toggleList(t, t.listedAt) }
                Chip("View details", false) { ui.go("title/none/${t.key}") }
            }
        }
        Title("Choose from")
        Chips { Chip("My whole library", !f.listOnly) { f = f.copy(listOnly = false) }; Chip("Only To watch", f.listOnly) { f = f.copy(listOnly = true) } }
        Chips { listOf("Both", "Movies", "Series").forEachIndexed { i, n -> Chip(n, f.kind == i) { f = f.copy(kind = i) } } }
        Title("How long at most")
        Chips { LIMITS.forEach { (m, n) -> Chip(n, f.minutes == m) { f = f.copy(minutes = m) } } }
        if (genres.isNotEmpty()) { Title("Genres"); Chips { genres.forEach { g -> Chip(g, g in f.genres) { f = f.copy(genres = f.genres.flip(g)) } } } }
        if (services.isNotEmpty()) { Title(if (mine.isEmpty()) "Streaming on" else "On my services"); Chips { services.forEach { s -> Chip(s, s in f.services) { f = f.copy(services = f.services.flip(s)) } } } }
        Column(Modifier.padding(20.dp, 22.dp, 20.dp, 6.dp)) { Toggle("Allow rewatches", "Also picks things you've finished", f.rewatches) { f = f.copy(rewatches = it) } }
        BigBtn(if (from.isEmpty()) "Nothing fits these filters" else "Pick from ${titles(from.size)}", if (from.isEmpty()) null else Ico.Dice, Modifier.padding(14.dp, 16.dp).fillMaxWidth(), solid = from.isNotEmpty() && t == null) { pick() }
    }
}

fun Set<String>.flip(x: String) = if (x in this) this - x else this + x

@Composable private fun Title(text: String) = Heading(text, Modifier.padding(20.dp, 22.dp, 20.dp, 10.dp), 17)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(content: @Composable FlowRowScope.() -> Unit) = FlowChips(Modifier.padding(14.dp, 4.dp), content)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowChips(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) = FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), content = content)

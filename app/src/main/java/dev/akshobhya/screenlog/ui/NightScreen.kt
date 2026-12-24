package dev.akshobhya.screenlog.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlin.random.Random

private const val LEAST = 15
private const val MOST = 180

/** Drag along the ticks, five minutes apart. [done] is called when you let go. */
@Composable
fun TimeSlider(minutes: Int, modifier: Modifier = Modifier, set: (Int) -> Unit, done: (Int) -> Unit) {
    val p = pal; val save by rememberUpdatedState(done); val move by rememberUpdatedState(set)
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(64.dp).semantics(mergeDescendants = true) {
                contentDescription = "Time you have"; stateDescription = clock(minutes); progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), LEAST.toFloat()..MOST.toFloat(), (MOST - LEAST) / 5 - 1)
                setProgress { v -> val m = (v / 5).roundToInt() * 5; move(m); save(m); true }
            }.pointerInput(Unit) {
                fun at(x: Float) = ((LEAST + x / size.width * (MOST - LEAST)) / 5).roundToInt().times(5).coerceIn(LEAST, MOST)
                detectTapGestures { val m = at(it.x); move(m); save(m) }
            }.pointerInput(Unit) {
                var last = -1
                fun at(x: Float) = ((LEAST + x / size.width * (MOST - LEAST)) / 5).roundToInt().times(5).coerceIn(LEAST, MOST)
                detectHorizontalDragGestures({ last = at(it.x); move(last) }, { if (last > 0) save(last) }, { if (last > 0) save(last) }) { c, _ -> c.consume(); last = at(c.position.x); move(last) }
            }.drawBehind {
                val steps = (MOST - LEAST) / 5; val w = 20.dp.toPx(); val edge = 5.dp.toPx(); val x = size.width * (minutes.coerceIn(LEAST, MOST) - LEAST) / (MOST - LEAST)
                for (i in 0..steps) {
                    val m = LEAST + i * 5; val h = size.height * if (m % 30 == 0) .66f else .4f; val at = size.width * i / steps
                    drawLine(if (m <= minutes) p.accent else p.track, Offset(at, (size.height - h) / 2), Offset(at, (size.height + h) / 2), 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                }
                val left = (x - w / 2).coerceIn(0f, size.width - w)
                drawRoundRect(p.accent, Offset(left, 0f), Size(w, size.height), CornerRadius(w / 2)); drawRoundRect(Color.White, Offset(left + edge, edge), Size(w - 2 * edge, size.height - 2 * edge), CornerRadius(w / 2 - edge))
            },
        )
        BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            listOf(30 to "30m", 60 to "1h", 120 to "2h", 180 to "3h").forEach { (m, n) ->
                Box(Modifier.offset(x = (maxWidth * ((m - LEAST) / (MOST - LEAST).toFloat()) - 24.dp).coerceIn(0.dp, maxWidth - 48.dp)).width(48.dp), if (m == MOST) Alignment.CenterEnd else Alignment.Center) { Txt(n, 13, color = p.dim, lines = 1) }
            }
        }
    }
}

/** Kept while the app is open, so a look at a title's page doesn't lose tonight's picks. */
class NightState(minutes: Int) {
    var n by mutableStateOf(Night(minutes))
    var open by mutableStateOf(false)
    var custom by mutableStateOf(minutes !in TIMES)
    var seed by mutableIntStateOf(1)
    /** How often you asked for another one, for each of the three. */
    val turns = mutableStateListOf(0, 0, 0)
}

private val TIMES = listOf(30, 60, 90, 120, 180)

@Composable
fun NightScreen(l: Lib, s: NightState) {
    val ui = LocalUi.current; val mine by ui.settings.services.collectAsStateWithLifecycle(); val n = s.n; val scroll = rememberScrollState()
    fun set(x: Night) { s.n = x; s.turns.indices.forEach { s.turns[it] = 0 } }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll).navigationBarsPadding().padding(bottom = 28.dp)) {
        Top("Cinema night")
        if (l.titles.isEmpty()) return@Column Nothing("Nothing to choose from yet", "Save or mark a few films and series, and this plans your evening, even offline.", "Find something", Modifier.padding(top = 60.dp)) { ui.go("search") }
        if (s.open) return@Column Results(l, s) { s.open = false }
        Part("How long have you got?")
        Chips { TIMES.forEach { m -> Chip(clock(m), !s.custom && n.minutes == m) { s.custom = false; set(n.copy(minutes = m)) } }; Chip(if (s.custom) clock(n.minutes) else "Custom", s.custom) { s.custom = true } }
        if (s.custom) MinuteBar(n.minutes, 360, Modifier.padding(14.dp, 8.dp), "Time you have") { set(n.copy(minutes = it)) }
        Part("What are you in the mood for?")
        Chips { Feel.entries.drop(1).plus(Feel.Any).forEach { f -> Chip(f.label, n.feel == f) { set(n.copy(feel = f)) } } }
        Part("Films or series?")
        Chips { listOf("Both", "Movies", "Series").forEachIndexed { i, x -> Chip(x, n.kind == i) { set(n.copy(kind = i)) } } }
        if (mine.isNotEmpty()) { Part("Streaming on"); Chips { mine.sorted().forEach { x -> Chip(x, x in n.services) { set(n.copy(services = n.services.flip(x))) } } } }
        Part("And also")
        Chips { Chip("Shorter first", n.shorter) { set(n.copy(shorter = !n.shorter)) }; Chip("Highly rated first", n.rated) { set(n.copy(rated = !n.rated)) }; Chip("Allow rewatches", n.rewatches) { set(n.copy(rewatches = !n.rewatches)) } }
        BigBtn("Plan my evening", Ico.Moon, Modifier.padding(14.dp, 26.dp).fillMaxWidth()) { s.seed = Random.nextInt(); s.turns.indices.forEach { s.turns[it] = 0 }; s.open = true }
    }
    LaunchedEffect(s.open) { scroll.scrollTo(0) }
}

@Composable
private fun Part(text: String) = Heading(text, Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp), 17)

@Composable
private fun Results(l: Lib, s: NightState, change: () -> Unit) {
    val p = pal; val today = LocalDate.now(); val n = s.n
    androidx.activity.compose.BackHandler(onBack = change)
    val picks = remember(l, n, s.seed, today) { l.tonight(n, today, s.seed) }
    Row(Modifier.padding(20.dp, 0.dp, 14.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Txt(listOfNotNull(clock(n.minutes), if (n.feel != Feel.Any) n.feel.label.lowercase() else null, when (n.kind) { 1 -> "movies"; 2 -> "series"; else -> null }, if (n.services.isNotEmpty()) n.services.joinToString(" or ") else null).joinToString(", "), 15, Modifier.weight(1f), color = p.text)
        Chip("Change", false, onClick = change)
    }
    // Each of the three moves on by itself, and none repeats what another one shows.
    val used = HashSet<String>()
    fun <T> List<T>.turn(i: Int, key: (T) -> String): T? { val left = filter { key(it) !in used }; return left.getOrNull(if (left.isEmpty()) 0 else s.turns[i] % left.size)?.also { used += key(it) } }
    val best = picks.best.turn(0) { it.t.key }
    if (best == null) return Nothing("Nothing fits this evening", "Try more time, another mood, or allow rewatches. It picks from everything you saved or opened on this phone.", "Change it", Modifier.padding(top = 40.dp), change)
    val other = picks.different.turn(1) { it.first.t.key }; val wild = picks.surprise.turn(2) { it.t.key }
    Pick(l, "Perfect fit", best, l.why(best.t) ?: if (best.t.listedAt != null) "It's on your list and fills ${clock(best.minutes)} of your ${clock(n.minutes)}." else "It fills ${clock(best.minutes)} of your ${clock(n.minutes)}.", picks.best.size > 1) { s.turns[0]++ }
    if (other != null) Pick(l, "Something different", other.first, other.second + ".", picks.different.size > 1) { s.turns[1]++ }
    if (wild != null) Pick(l, "Surprise me", wild, null, picks.surprise.size > 1) { s.turns[2]++ }
    if (listOfNotNull(best, other?.first, wild).any { it.t.watchOn.isNotEmpty() }) Txt("Streaming information from JustWatch", 12, Modifier.padding(20.dp, 10.dp), Medium, p.dim)
}

@Composable
private fun Pick(l: Lib, name: String, f: Fit, why: String?, more: Boolean, another: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val t = f.t; var planning by remember { mutableStateOf(false) }
    val match = remember(l, t) { if (l.score(t.key) == null) l.taste.match(t) else null }
    Card(Modifier.padding(14.dp, 6.dp), edge = if (name == "Perfect fit") p.accent else p.line) {
        Heading(name, Modifier.padding(bottom = 12.dp), 18)
        val turn = remember { Animatable(1f) }; LaunchedEffect(t.key) { turn.snapTo(0f); turn.animateTo(1f, tween(260)) }
        Row(Modifier.tap("Open ${t.name}", RoundedCornerShape(20.dp)) { ui.go("title/none/${t.key}") }.graphicsLayer { alpha = turn.value }, Arrangement.spacedBy(16.dp)) {
            Art(t, "w342", Modifier.size(104.dp, 154.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, p.line, RoundedCornerShape(20.dp)))
            Column(Modifier.weight(1f)) {
                Txt(t.name, 21, weight = Heavy, lines = 3)
                val e = f.episodes
                Txt(listOfNotNull(t.year, clock(f.minutes), t.genreList.take(2).joinToString(" and ") { it.lowercase() }.ifEmpty { null }).joinToString(", "), 14, Modifier.padding(top = 6.dp), Medium, p.text)
                if (e.isNotEmpty()) Txt(if (e.size == 1) "S${e[0].season} E${e[0].number}" else "${e.size} episodes, from S${e[0].season} E${e[0].number}", 14, Modifier.padding(top = 5.dp), Medium, p.text)
                Txt("Ends ${endsAt(f.minutes)}", 15, Modifier.padding(top = 7.dp), Heavy, p.accent)
                if (match != null) Txt("$match% match", 15, Modifier.padding(top = 5.dp), Heavy, p.accent)
                if (t.watchOn.isNotEmpty()) Txt("On " + t.watchOn.split('|').take(2).joinToString(", "), 14, Modifier.padding(top = 5.dp), Medium, p.dim, 2)
            }
        }
        if (why != null) Txt(why, 14, Modifier.padding(top = 12.dp), Medium, p.text, height = 20.sp)
        FlowChips(Modifier.padding(top = 14.dp)) {
            Chip("Watch now", true) { ui.watchNow(l, t) }
            if (more) Chip("Pick another", false, onClick = another)
            Chip("Plan for later", false) { planning = true }
            Chip(if (t.listedAt != null) "On your list" else "Add to To watch", t.listedAt != null) { ui.toggleList(t, t.listedAt) }
        }
    }
    if (planning) PlanSheet(l, f.items(), null) { planning = false }
}

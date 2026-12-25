package dev.akshobhya.screenlog.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin


/** One viewing's own page. It closes by itself if that viewing is undone. */
@Composable
fun ViewingScreen(l: Lib, id: Long) {
    val ui = LocalUi.current; val v = l.viewings.firstOrNull { it.id == id }
    var had by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(v == null) { if (v != null) had = true else if (had) ui.back() }
    if (v != null) ScoreScreen(l, v.title, v.season, v.episode, v)
}

/** Scores one viewing, or a whole series when there is no [view]. */
@Composable
fun ScoreScreen(l: Lib, key: String, season: Int, episode: Int, view: Viewing? = l.seen[key].orEmpty().firstOrNull { it.season == season && it.episode == episode }) {
    val ui = LocalUi.current; val p = pal; val t = l.titles[key] ?: return
    val old = l.rated[key].orEmpty().firstOrNull { it.season == season && it.episode == episode }
    var score by rememberSaveable { mutableStateOf(if (view != null) view.score else old?.score) }
    var mood by rememberSaveable { mutableStateOf(if (view != null) view.mood else old?.mood.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(if (view != null) view.note else old?.note.orEmpty()) }
    var spoiler by rememberSaveable { mutableStateOf(if (view != null) view.spoiler else old?.spoiler == true) }
    var at by rememberSaveable { mutableLongStateOf(view?.at ?: 0) }
    var kept by rememberSaveable(stateSaver = Saver<Viewing?, String>({ Json.encodeToString(it) }, { Json.decodeFromString<Viewing?>(it) })) { mutableStateOf(view) }; var picture by rememberSaveable { mutableStateOf<android.net.Uri?>(null) }; var saving by remember { mutableStateOf(false) }
    val earlier = remember(l, view) { l.seen[key].orEmpty().firstOrNull { it.season == season && it.episode == episode && it.id != view?.id && it.at <= (view?.at ?: 0) && it.score != null }?.score }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(330.dp)) { Art(t, "w780", Modifier.fillMaxSize().melt(p.bg), wide = true) }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.statusBarsPadding().height(130.dp))
            Heading("How was ${if (episode > 0) "episode $episode" else t.name}?", Modifier.padding(horizontal = 24.dp), 28)
            Dial(score, Modifier.padding(top = 26.dp)) { score = it }
            // The place it would take among everything of the same kind you've scored.
            val rank = remember(l, score) {
                val s = score ?: return@remember null
                val rest = if (episode > 0) l.rated[key].orEmpty().filter { it.season > 0 && (it.season != season || it.episode != episode) }.mapNotNull { it.score }
                else l.titles.values.filter { it.isFilm == t.isFilm && it.key != key }.mapNotNull { l.score(it.key) }
                if (rest.size < 3) null else rest.count { it > s } + 1 to rest.size + 1
            }
            Txt(listOfNotNull(rank?.let { (r, n) -> if (r == 1) "Your new favourite of $n" else "Number $r of $n you've scored" }, earlier?.let { "last time ${oneDecimal(it)}" }).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { if (score == null) "Slide around the ring" else " " }, 15, color = p.dim)
            Moods(mood) { mood = it }
            if (view != null) {
                val pick = dayPicker(at) { at = it }
                Fact("Watched", dayName(dayOf(at, ZoneId.systemDefault())), Modifier.padding(horizontal = 14.dp).fillMaxWidth(), pick)
            }
            Note(note, spoiler, { note = it }) { spoiler = it }
            kept?.let { k -> Memory(k, picture ?: k.photo?.let(ui.photos::file), { kept = it }) { picture = it; kept = k.copy(photo = if (it == null) null else k.photo) } }
        }
        }
        IconBtn(Ico.Close, "Close without saving", Modifier.statusBarsPadding().padding(14.dp, 6.dp), p.surf) { ui.back() }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().floor(p.bg).navigationBarsPadding().padding(14.dp, 18.dp, 14.dp, 14.dp)) {
            BigBtn("Save", Ico.Check, Modifier.weight(1f)) {
                if (saving) return@BigBtn
                saving = true; val n = note.trim(); val k = kept; val hush = spoiler && (n + k?.stood + k?.keep).isNotBlank(); val new = picture
                ui.scope.launch { if (view != null && k != null) ui.repo.edit(k.copy(at = at, score = score, mood = mood, note = n, spoiler = hush, stood = k.stood.trim(), keep = k.keep.trim(), photo = new?.let { ui.photos.keep(it) } ?: k.photo)) else ui.repo.rate(Rating(key, season, episode, score, mood, n, hush)) }
                ui.back()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Moods(mood: String, set: (String) -> Unit) = FlowRow(Modifier.padding(20.dp, 22.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
    val on = mood.split('|').filter { it.isNotEmpty() }
    MOODS.forEach { m -> Chip(m, m in on) { set((if (m in on) on - m else on + m).joinToString("|")) } }
}

@Composable
fun Note(note: String, spoiler: Boolean, set: (String) -> Unit, hush: (Boolean) -> Unit) = Column(Modifier.padding(14.dp, 10.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    Field(note, "Note", "What did you think of it?", lines = 2) { set(it.take(2000)) }
    if (note.isNotBlank() || spoiler) Chip("Has spoilers", spoiler) { hush(!spoiler) }
}

fun dayName(d: LocalDate): String = when (d) { LocalDate.now() -> "Today"; LocalDate.now().minusDays(1) -> "Yesterday"; else -> d.format(DateTimeFormatter.ofPattern("d MMMM yyyy")) }

/** Opens Android's calendar. The time of day stays as it was. */
@Composable
fun dayPicker(at: Long, set: (Long) -> Unit): () -> Unit {
    val ctx = LocalContext.current; val zone = ZoneId.systemDefault(); val day = dayOf(at, zone)
    return {
        DatePickerDialog(ctx, { _, y, m, d -> set(Instant.ofEpochMilli(at).atZone(zone).with(LocalDate.of(y, m + 1, d)).toInstant().toEpochMilli().coerceAtMost(System.currentTimeMillis())) }, day.year, day.monthValue - 1, day.dayOfMonth)
            .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }
}

private const val START = 170f // degrees, just below the left end
private const val SWEEP = 200f

/** Drag or tap around the arc. Half points, with a tick under the finger at each one. */
@Composable
fun Dial(score: Double?, modifier: Modifier, set: (Double) -> Unit) {
    val p = pal; val feel = LocalHapticFeedback.current; val now by rememberUpdatedState(score)
    Box(
        modifier.size(300.dp, 210.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Your score"; stateDescription = score?.let { "${oneDecimal(it)} out of 10" } ?: "not scored"
                progressBarRangeInfo = ProgressBarRangeInfo((score ?: 0.0).toFloat(), 0f..10f, 19)
                setProgress { v -> set((v * 2).roundToInt() / 2.0); true }
            }
            .pointerInput(Unit) {
                val c = Offset(size.width / 2f, 150.dp.toPx())
                fun put(o: Offset) {
                    val a = ((atan2(o.y - c.y, o.x - c.x) * 180 / PI).toFloat() + 360f) % 360f
                    // Below the arc, stay at whichever end is nearer.
                    val along = ((a - START + 360f) % 360f).let { if (it > SWEEP) (if (it > (SWEEP + 360f) / 2) 0f else SWEEP) else it }
                    val v = (along / SWEEP * 20).roundToInt() / 2.0
                    if (v != now) { feel.performHapticFeedback(HapticFeedbackType.SegmentTick); set(v) }
                }
                awaitEachGesture {
                    val d = awaitFirstDown()
                    // Only the ring itself takes the finger, so the page still scrolls from the middle.
                    if ((d.position - c).getDistance() !in 95.dp.toPx()..165.dp.toPx()) return@awaitEachGesture
                    d.consume(); put(d.position); drag(d.id) { it.consume(); put(it.position) }
                }
            }
            .drawBehind {
                val w = 17.dp.toPx(); val r = 130.dp.toPx(); val c = Offset(size.width / 2, 150.dp.toPx())
                val at = Offset(c.x - r, c.y - r); val box = Size(2 * r, 2 * r); val line = Stroke(w, cap = StrokeCap.Round); val part = ((score ?: 0.0) / 10).toFloat()
                drawArc(p.track, START, SWEEP, false, at, box, style = line)
                if (score != null) drawArc(p.accent, START, SWEEP * part, false, at, box, style = line)
                val a = (START + SWEEP * part) * PI / 180; val k = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
                drawCircle(p.accent, 20.dp.toPx(), k); drawCircle(Color.White, 14.dp.toPx(), k)
            },
        Alignment.TopCenter,
    ) { Txt(score?.let(::oneDecimal) ?: "–", 78, Modifier.padding(top = 78.dp), Heavy, if (score == null) p.dim else Color.White, align = TextAlign.Center, tight = true) }
}

package dev.akshobhya.screenlog.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.akshobhya.screenlog.BuildConfig
import dev.akshobhya.screenlog.data.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Above this many episodes a bar for each one is too long to swipe through. */
const val LONG_RUN = 50

fun count(n: Int): String = "%,d".format(n)

/** A whole series on one line, a block per season. Drag or tap to land on any episode; nothing is marked by moving. */
@Composable
fun RunSlider(t: Title, eps: List<Episode>, seen: Set<Pair<Int, Int>>, at: Int, next: Int, share: Int, minutesLeft: Int, pick: (Int) -> Unit) {
    val p = pal; val parts = remember(eps, seen) { stretches(eps, seen) }; val choose by rememberUpdatedState(pick)
    // Follows the finger. The episodes below only change when you let go, so dragging loads nothing.
    var held by remember(eps) { mutableIntStateOf(-1) }; var asking by remember { mutableStateOf(false) }
    val now = if (held >= 0) held else at; val e = eps[now]
    val thumb = animateFloatAsState((now + .5f) / eps.size, if (held >= 0) snap() else tween(350), label = "thumb")
    val part = parts.indexOfLast { it.from <= now }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).tap("Episode ${now + 1} of ${eps.size}. Go to another number", RoundedCornerShape(20.dp)) { asking = true }.padding(6.dp, 4.dp)) {
                Txt(if (now == next) "You're at episode" else "Episode", 15, color = p.text)
                Txt(count(now + 1), 58, weight = Heavy, tight = true)
            }
            Column(Modifier.padding(6.dp, 14.dp), horizontalAlignment = Alignment.End) {
                Txt("$share% seen", 17, weight = Heavy, color = p.accent)
                if (minutesLeft > 0) Txt("${clock(minutesLeft)} left", 14, Modifier.padding(top = 3.dp), color = p.dim)
            }
        }
        Box(
            Modifier.padding(20.dp, 6.dp).fillMaxWidth().height(70.dp).semantics(mergeDescendants = true) {
                contentDescription = "Episode"; stateDescription = "${now + 1} of ${eps.size}, season ${e.season} episode ${e.number}"; progressBarRangeInfo = ProgressBarRangeInfo(now + 1f, 1f..eps.size.toFloat())
                setProgress { choose(it.roundToInt().coerceIn(1, eps.size) - 1); true }
            }.pointerInput(eps) { detectTapGestures { choose((it.x / size.width * eps.size).toInt().coerceIn(eps.indices)) } }.pointerInput(eps) {
                fun put(x: Float) { held = (x / size.width * eps.size).toInt().coerceIn(eps.indices) }
                detectHorizontalDragGestures({ put(it.x) }, { if (held >= 0) choose(held); held = -1 }, { held = -1 }) { c, _ -> c.consume(); put(c.position.x) }
            }.drawWithCache {
                val gap = 2.dp.toPx(); val thin = 1.5.dp.toPx(); val top = 12.dp.toPx(); val h = size.height - 2 * top; val one = size.width / eps.size
                fun round(w: Float) = CornerRadius(minOf(5.dp.toPx(), w / 2))
                val w = 20.dp.toPx(); val edge = 5.dp.toPx()
                onDrawBehind {
                    parts.forEachIndexed { i, s ->
                        val x = s.from * one; val full = (s.count * one - gap).coerceAtLeast(thin)
                        drawRoundRect(p.track, Offset(x, top), Size(full, h), round(full))
                        if (s.seen > 0) { val done = (full * s.seen / s.count).coerceAtLeast(thin); drawRoundRect(if (i == part) p.accent else p.mid, Offset(x, top), Size(done, h), round(done)) }
                    }
                    val x = (size.width * thumb.value - w / 2).coerceIn(0f, size.width - w)
                    drawRoundRect(p.accent, Offset(x, 0f), Size(w, size.height), CornerRadius(w / 2)); drawRoundRect(Color.White, Offset(x + edge, edge), Size(w - 2 * edge, size.height - 2 * edge), CornerRadius(w / 2 - edge))
                }
            },
        )
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ico.Back, "Previous season", color = if (now > 0) Color.White else p.dim) { choose(if (now > parts[part].from) parts[part].from else parts[(part - 1).coerceAtLeast(0)].from) }
            Txt(if (held >= 0) "Season ${e.season} episode ${e.number}" else t.seasonName(e.season), 15, Modifier.weight(1f), color = p.accent, lines = 2, align = TextAlign.Center)
            IconBtn(Ico.Go, "Next season", color = if (part < parts.lastIndex) Color.White else p.dim) { parts.getOrNull(part + 1)?.let { choose(it.from) } }
        }
    }
    if (asking) Sheet("Go to episode", { asking = false }) {
        var typed by remember { mutableStateOf("") }; val n = typed.toIntOrNull()?.takeIf { it in 1..eps.size }
        Field(typed, "Episode number", "1 to ${count(eps.size)}", digits = true) { typed = it.filter(Char::isDigit).take(5) }
        Txt(n?.let { "Season ${eps[it - 1].season} episode ${eps[it - 1].number}" } ?: "Counted from the very first episode", 15, Modifier.padding(4.dp, 12.dp), color = if (n != null) p.accent else p.dim)
        BigBtn("Go there", Ico.Go, Modifier.fillMaxWidth(), solid = n != null) { if (n != null) { choose(n - 1); asking = false } }
    }
}

/** When you'd be done, watching so many a day. */
@Composable
fun Pace(left: Int) {
    val ui = LocalUi.current; val p = pal; val pace by ui.settings.pace.collectAsStateWithLifecycle()
    Card(Modifier.padding(14.dp, 12.dp, 14.dp, 0.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("At $pace a day, you finish", 16)
                Txt(finishOn(left, pace, LocalDate.now()).format(DateTimeFormatter.ofPattern("d MMMM yyyy")), 17, Modifier.padding(top = 3.dp), Heavy, p.accent)
            }
            IconBtn(Ico.Minus, "Fewer a day", bg = p.soft, color = p.accent) { ui.settings.setPace(pace - 1) }
            IconBtn(Ico.Plus, "More a day", bg = p.soft, color = p.accent) { ui.settings.setPace(pace + 1) }
        }
    }
}

/** An episode's picture. While [hide] is on it's blurred, or swapped for the series' own on phones that can't blur. */
@Composable
fun Still(t: Title, e: Episode, hide: Boolean, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(16.dp))) {
    if (e.still == null || hide && Build.VERSION.SDK_INT < 31) Art(t, "w300", Modifier.fillMaxSize(), wide = true)
    else AsyncImage(BuildConfig.IMG + "w300" + e.still, null, Modifier.fillMaxSize().background(pal.deep).then(if (hide) Modifier.blur(14.dp) else Modifier), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}

/** An episode next to the chosen one: tap to choose it, or tick it off right here. */
@Composable
fun EpisodeLine(t: Title, e: Episode, seen: Boolean, aired: Boolean, careful: Boolean, pick: () -> Unit, mark: () -> Unit) {
    val p = pal
    Row(Modifier.padding(14.dp, 6.dp, 14.dp, 0.dp).fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f).tap(shape = RoundedCornerShape(20.dp), onClick = pick).padding(10.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Still(t, e, careful && !seen, Modifier.size(116.dp, 66.dp))
            Column(Modifier.weight(1f)) {
                Txt("${e.number}. ${e.name}", 15, color = if (seen) p.dim else Color.White, lines = 2)
                Txt(if (aired) e.minutes?.let { "$it min" } ?: "" else e.aired?.let { "Out $it" } ?: "No date yet", 13, Modifier.padding(top = 4.dp), Medium, p.dim)
            }
        }
        if (seen) Box(Modifier.size(48.dp).padding(2.dp).background(p.soft, CircleShape).semantics { contentDescription = "Watched" }, Alignment.Center) { Icon(Ico.Check, p.accent, width = 2.6f) }
        else if (aired) IconBtn(Ico.Check, "Mark episode ${e.number} watched", Modifier.border(1.5.dp, p.edge, CircleShape), color = p.dim, onClick = mark)
    }
}

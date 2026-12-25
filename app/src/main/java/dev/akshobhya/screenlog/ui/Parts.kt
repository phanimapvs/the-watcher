@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.akshobhya.screenlog.ui

import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.akshobhya.screenlog.BuildConfig
import dev.akshobhya.screenlog.data.Ai
import dev.akshobhya.screenlog.data.Photos
import dev.akshobhya.screenlog.data.Repo
import dev.akshobhya.screenlog.data.Settings
import dev.akshobhya.screenlog.data.Title
import dev.akshobhya.screenlog.data.Updates
import dev.akshobhya.screenlog.data.clock
import dev.akshobhya.screenlog.data.oneDecimal
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawBehind
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope

/** What every screen can reach. */
@Stable
class Ui(
    val repo: Repo, val settings: Settings, val photos: Photos, val ai: Ai, val updates: Updates, val scope: CoroutineScope,
    val go: (String) -> Unit, val back: () -> Unit,
    /** Shows a short bar with an Undo button. */
    val undo: (String, suspend () -> Unit) -> Unit,
)
val LocalUi = staticCompositionLocalOf<Ui> { error("no Ui") }
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalPageScope = compositionLocalOf<AnimatedVisibilityScope?> { null }
val pal: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current

val Medium = FontWeight.Medium
val Bold = FontWeight.Bold
val Heavy = FontWeight.ExtraBold

@Composable
fun Txt(
    text: String, size: Int, modifier: Modifier = Modifier, weight: FontWeight = Bold, color: Color = Color.White,
    lines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Start, height: TextUnit = TextUnit.Unspecified, tight: Boolean = false,
) = BasicText(
    text, modifier, maxLines = lines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color = color, fontSize = size.sp, fontWeight = weight, fontFamily = Figtree, textAlign = align,
        lineHeight = if (height == TextUnit.Unspecified) (size * 1.2f).sp else height, letterSpacing = if (tight) (-1).sp else TextUnit.Unspecified),
)

@Composable fun Heading(text: String, modifier: Modifier = Modifier, size: Int = 20) = Txt(text, size, modifier.semantics { heading() }, Heavy)

private const val R = "a8.500 8.500 0 1 0 17 0a8.500 8.500 0 1 0 -17 0"
enum class Ico(path: String) {
    Home("M4 11 12 4l8 7v9h-5v-6H9v6H4z"), Mark("M6 4h12v16l-6-4-6 4z"), Search("M4.500 11a6.500 6.500 0 1 0 13 0a6.500 6.500 0 1 0 -13 0M16 16l5 5"),
    Seen("M3.500 12${R}M8 12.200l2.800 2.800L16 9.600"), User("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M4.500 20c.8-4 3.800-6 7.500-6s6.700 2 7.500 6"),
    Plus("M12 5v14M5 12h14"), Minus("M5 12h14"), Check("m5 12 5 5L20 7"), Back("m14 5-7 7 7 7"), Go("m10 6 6 6-6 6"), Close("m7 7 10 10M17 7 7 17"),
    Again("M5 12a7 7 0 1 0 2.300-5.200M5 4v4h4"), Star("m12 4 2.500 5.200 5.700.8-4.100 4 1 5.700-5.100-2.700-5.100 2.700 1-5.700-4.100-4 5.700-.8z"),
    Gear("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M12 3v3M12 18v3M3 12h3M18 12h3M5.600 5.600l2.100 2.100M16.300 16.300l2.100 2.100M18.400 5.600l-2.100 2.100M7.700 16.300l-2.100 2.100"),
    Moon("M20 14.500A8.500 8.500 0 1 1 9.500 4a7 7 0 0 0 10.500 10.500z"), Week("M5 6h14v14H5zM5 10.500h14M9 3.500V7M15 3.500V7"), Chart("M5 20v-7M10 20V5M15 20v-10M20 20v-4"),
    Book("M12 6.500C10 5 7 4.500 4 5v13.500c3-.5 6 0 8 1.500 2-1.500 5-2 8-1.500V5c-3-.5-6 0-8 1.500zM12 6.500V20"), Photo("M4 6h16v13H4zM4 16l5-5 4 4 2.500-2.500L20 17M15 9.500h.01"), Swap("M4 9h15l-4-4M20 15H5l4 4"),
    Bell("M6 16V10.500a6 6 0 0 1 12 0V16l1.500 2h-15zM10 20.500h4"),
    Dice("M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3zM9 9h.01M15 9h.01M12 12h.01M9 15h.01M15 15h.01"), Grip("M5 9h14M5 15h14"),
    Orbit("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M4.500 16.500C2 13 6 7 12 5.500s10 .5 8 5-8 8.500-13 8.200"),
    Spark("M12 3c1 5.500 3.500 8 9 9-5.500 1-8 3.500-9 9-1-5.500-3.500-8-9-9 5.500-1 8-3.500 9-9z"), Send("M12 19.500V5M5.500 11.500 12 5l6.500 6.500"),
    Eye("M3 12c3-5 6-7 9-7s6 2 9 7c-3 5-6 7-9 7s-6-2-9-7zM9.500 12a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0 -5 0");
    val path by lazy { PathParser().parsePathString(path).toPath() }
}

@Composable
fun Icon(i: Ico, color: Color, size: Dp = 22.dp, width: Float = 2f) = Canvas(Modifier.size(size)) {
    scale(this.size.width / 24f, Offset.Zero) { drawPath(i.path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/** Tappable: shrinks a little under the finger, and shows a ring when reached with a keyboard. */
fun Modifier.tap(label: String? = null, shape: Shape = CircleShape, role: Role = Role.Button, onClick: () -> Unit): Modifier = composed {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val s = animateFloatAsState(if (down) .94f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tap")
    graphicsLayer { scaleX = s.value; scaleY = s.value }
        .then(if (focused) Modifier.border(2.dp, Color.White, shape) else Modifier)
        .clip(shape).clickable(touch, null, role = role, onClickLabel = null, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

@Composable
fun IconBtn(i: Ico, label: String, modifier: Modifier = Modifier, bg: Color = Color.Transparent, color: Color = Color.White, size: Dp = 48.dp, onClick: () -> Unit) =
    Box(modifier.tap(label, onClick = onClick).size(size).background(bg), Alignment.Center) { Icon(i, color) }

/** Round tick or plus that pops once when it turns on. */
@Composable
fun MarkBtn(i: Ico, label: String, on: Boolean, modifier: Modifier = Modifier, size: Dp = 48.dp, onClick: () -> Unit) {
    val p = pal
    val pop = remember { Animatable(1f) }
    var was by remember { mutableStateOf(on) }
    LaunchedEffect(on) { if (on && !was) { pop.snapTo(.7f); pop.animateTo(1f, spring(.38f, Spring.StiffnessMedium)) }; was = on }
    val bg = animateColorAsState(if (on) p.accent else p.soft, label = "mark")
    Box(modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.tap(label, onClick = onClick).size(size).drawWithCache { onDrawBehind { drawRect(bg.value) } }, Alignment.Center) {
        Icon(i, if (on) p.ink else p.accent, width = 2.4f)
    }
}

@Composable
fun BigBtn(text: String, i: Ico?, modifier: Modifier = Modifier, solid: Boolean = true, onClick: () -> Unit) {
    val p = pal; val c = if (solid) p.ink else Color.White
    Row(
        modifier.tap(onClick = onClick).heightIn(min = 60.dp).background(if (solid) p.accent else p.surf)
            .then(if (solid) Modifier else Modifier.border(1.dp, p.edge, CircleShape)).padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) { if (i != null) Icon(i, c, 20.dp, 2.6f); Txt(text, 16, weight = Heavy, color = c, lines = 2, align = TextAlign.Center) }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = pal
    Box(
        modifier.tap(onClick = onClick).heightIn(min = 44.dp).background(if (on) p.soft else p.surf).border(1.dp, if (on) p.accent else p.line, CircleShape)
            .padding(horizontal = 16.dp).semantics { selected = on }, Alignment.Center,
    ) { Txt(text, 14, color = if (on) p.accent else p.text) }
}

/** The slim two- or three-way switch at the top of a screen. */
@Composable
fun Switch(options: List<String>, picked: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val p = pal
    Row(modifier.background(p.surf, CircleShape).border(1.dp, p.line, CircleShape)) {
        options.forEachIndexed { i, t ->
            val bg = animateColorAsState(if (i == picked) p.soft else p.soft.copy(alpha = 0f), label = "switch")
            Box(
                Modifier.tap(role = Role.Tab) { onPick(i) }.heightIn(min = 46.dp).drawWithCache { onDrawBehind { drawRect(bg.value) } }
                    .padding(horizontal = 20.dp).semantics { selected = i == picked }, Alignment.Center,
            ) { Txt(t, 15, color = if (i == picked) p.accent else p.text) }
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, bg: Color = pal.surf, edge: Color = pal.line, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().background(bg, RoundedCornerShape(30.dp)).border(1.dp, edge, RoundedCornerShape(30.dp)).padding(18.dp), content = content)

@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val p = pal; val shape = RoundedCornerShape(24.dp)
    Column(modifier.then(if (onClick != null) Modifier.tap(shape = shape, onClick = onClick) else Modifier).background(p.surf, shape).border(1.dp, p.line, shape).padding(16.dp, 11.dp)) {
        Txt(label, 13, weight = Medium, color = p.dim); Txt(value, 17, Modifier.padding(top = 3.dp), Heavy, lines = 2)
    }
}

/** A ring that fills once when it first appears, then follows its value. */
@Composable
fun Modifier.ring(part: Float, width: Dp, steps: Int = 0): Modifier {
    val p = pal
    val grow = remember { Animatable(0f) }
    LaunchedEffect(part) { grow.animateTo(part, tween(700, easing = FastOutSlowInEasing)) }
    return drawWithCache {
        val w = width.toPx(); val box = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
        onDrawBehind {
            if (steps in 2..24) {
                val slice = 360f / steps; val gap = if (steps > 12) 5f else 8f; val filled = grow.value * steps
                repeat(steps) { i -> drawArc(if (i < filled - .01f) p.accent else p.track, -90 + i * slice + gap / 2, slice - gap, false, at, box, style = Stroke(w)) }
            } else {
                drawArc(p.track, 0f, 360f, false, at, box, style = Stroke(w))
                if (grow.value > 0f) drawArc(p.accent, -90f, 360 * grow.value, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
            }
        }
    }
}

/** Round picture in a ring, with an optional number under it. */
@Composable
fun Round(t: Title, size: Dp, part: Float, badge: String? = null, steps: Int = 0, width: Dp = 6.dp, modifier: Modifier = Modifier) = Box(modifier.size(size)) {
    Box(Modifier.fillMaxSize().ring(part, width, steps).padding(width + 4.dp)) { Art(t, "w185", Modifier.fillMaxSize().clip(CircleShape)) }
    if (badge != null) Box(Modifier.align(Alignment.BottomCenter).offset(y = 5.dp).background(pal.accent, CircleShape).padding(9.dp, 3.dp)) { Txt(badge, 13, weight = Heavy, color = pal.ink) }
}

/** Poster or wide picture. Without one, the title's name on a tinted card. */
@Composable
fun Art(t: Title, size: String, modifier: Modifier = Modifier, wide: Boolean = false, shared: String? = null) {
    val p = pal; val path = if (wide) t.backdrop ?: t.poster else t.poster ?: t.backdrop
    val scope = LocalShared.current; val page = LocalPageScope.current
    val m = if (shared != null && scope != null && page != null) with(scope) { Modifier.sharedBounds(rememberSharedContentState("$shared-${t.key}"), page).then(modifier) } else modifier
    Box(m.background(Brush.linearGradient(listOf(p.deep, p.surf))), Alignment.Center) {
        if (path == null) Txt(t.name.take(1), 26, color = p.accent, weight = Heavy)
        else AsyncImage(BuildConfig.IMG + size + path, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

fun Modifier.fadeUp(from: Float, color: Color) = drawWithCache {
    val b = Brush.verticalGradient(0f to color.copy(alpha = 0f), 1f to color, startY = size.height * from, endY = size.height)
    onDrawWithContent { drawContent(); drawRect(b) }
}

/** Darkens a big picture for text, and melts its lower edge into the room behind it. */
fun Modifier.melt(color: Color) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
    val shade = Brush.verticalGradient(.2f to color.copy(alpha = 0f), .8f to color.copy(alpha = .7f))
    val mask = Brush.verticalGradient(.5f to Color.Black, 1f to Color.Transparent)
    onDrawWithContent { drawContent(); drawRect(shade); drawRect(mask, blendMode = BlendMode.DstIn) }
}

/** The same fade, but behind the content: for buttons floating over a scrolling page. */
fun Modifier.floor(color: Color) = drawWithCache {
    val b = Brush.verticalGradient(0f to color.copy(alpha = 0f), .55f to color)
    onDrawBehind { drawRect(b) }
}

/** The dark room behind every screen. Drawn once, never animated. */
fun Modifier.room(p: Palette) = drawWithCache {
    val w = size.width; val h = size.height
    fun glow(c: Color, x: Float, y: Float, r: Float) = Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), Offset(x, y), r)
    val lights = listOf(glow(p.glowA, 0f, h * .18f, w * .77f), glow(p.glowB, w * 1.05f, h * .52f, w * .87f), glow(p.glowA, w * .1f, h * .96f, w * .67f))
    onDrawBehind { drawRect(SolidColor(p.bg)); lights.forEach { drawRect(it) } }
}

@Composable
fun Nothing(title: String, body: String, action: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(28.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Txt(title, 22, weight = Heavy, align = TextAlign.Center); Txt(body, 15, weight = Medium, color = pal.dim, align = TextAlign.Center, height = 22.sp)
        if (action != null) BigBtn(action, null, Modifier.padding(top = 8.dp), onClick = onClick)
    }

@Composable
fun Line(i: Ico, name: String, value: String, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(26.dp)
    Row(Modifier.fillMaxWidth().tap(shape = shape, onClick = onClick).background(p.surf).border(1.dp, p.line, shape).heightIn(min = 62.dp).padding(18.dp, 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Icon(i, p.accent); Txt(name, 16, Modifier.weight(1f)); if (value.isNotEmpty()) Txt(value, 14, Modifier.widthIn(max = 110.dp), color = p.dim); Icon(Ico.Go, p.dim, 20.dp)
    }
}

/** The top of a page you came to from another one. */
@Composable
fun Top(title: String, end: @Composable () -> Unit = {}) {
    val ui = LocalUi.current
    Row(Modifier.padding(6.dp, 6.dp, 14.dp, 6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) { IconBtn(Ico.Back, "Back") { ui.back() }; Heading(title, Modifier.weight(1f)); end() }
}

/** A name, a number and a bar that grows once. */
@Composable
fun Meter(name: String, value: String, hint: String, part: Float, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val p = pal; val grow = remember { Animatable(0f) }
    LaunchedEffect(part) { grow.animateTo(part.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing)) }
    Column((if (onClick != null) modifier.tap(shape = RoundedCornerShape(14.dp), onClick = onClick) else modifier).fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.Bottom) { Txt(name, 16, Modifier.weight(1f), lines = 1); Txt(hint, 13, Modifier.padding(end = 10.dp), Medium, p.dim); Txt(value, 17, weight = Heavy, color = p.accent) }
        Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(8.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(p.track, cornerRadius = r); if (part > 0) drawRoundRect(p.accent, size = Size((size.width * grow.value).coerceAtLeast(size.height), size.height), cornerRadius = r) })
    }
}

/** Upright bars with a label under each, and with [say] what they stand for above. The tallest is bright. With [open], a bar that isn't empty can be tapped. */
@Composable
fun Columns(bars: List<Triple<String, Float, String>>, modifier: Modifier = Modifier, height: Dp = 96.dp, say: Boolean = false, open: ((Int) -> Unit)? = null) {
    val p = pal; val top = bars.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1f; val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(if (bars.size > 8) 4.dp else 10.dp)) {
        bars.forEachIndexed { i, (name, v, said) ->
            Column(Modifier.weight(1f).then(if (open != null && v > 0) Modifier.tap(shape = RoundedCornerShape(8.dp)) { open(i) } else Modifier).semantics(mergeDescendants = true) { contentDescription = "$name, $said" }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (say) Txt(said, 13, Modifier.padding(bottom = 5.dp).clearAndSetSemantics {}, lines = 1)
                Box(Modifier.fillMaxWidth().height(height).drawBehind {
                    val w = size.width.coerceAtMost(34.dp.toPx()); val h = (size.height * v / top * grow.value).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(if (v <= 0) p.track else if (v == top) p.accent else p.mid, Offset((size.width - w) / 2, size.height - h), Size(w, h), CornerRadius(minOf(7.dp.toPx(), h / 2)))
                })
                Txt(name, 12, Modifier.padding(top = 6.dp).clearAndSetSemantics {}, Medium, p.dim, 1)
            }
        }
    }
}

/** Your scores for one film, viewing by viewing. */
@Composable
fun ScoreLine(scores: List<Pair<Long, Double>>, modifier: Modifier = Modifier) {
    val p = pal; val lo = scores.minOf { it.second } - .5; val span = (scores.maxOf { it.second } + .5 - lo).toFloat()
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "Your scores over time: " + scores.joinToString(", ") { oneDecimal(it.second) } }) {
        Box(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 14.dp).drawBehind {
            val at = scores.mapIndexed { i, s -> Offset(size.width * i / (scores.size - 1).coerceAtLeast(1), size.height * (1 - ((s.second - lo) / span).toFloat())) }
            at.zipWithNext { a, b -> drawLine(p.mid, a, b, 3.dp.toPx(), StrokeCap.Round) }
            at.forEachIndexed { i, o -> drawCircle(if (i == at.lastIndex) p.accent else p.mid, 6.dp.toPx(), o) }
        })
        Row(Modifier.padding(top = 6.dp).fillMaxWidth().clearAndSetSemantics {}, Arrangement.SpaceBetween) {
            (if (scores.size > 5) listOf(scores.first(), scores.last()) else scores).forEach { (at, s) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt(oneDecimal(s), 14, weight = Heavy); Txt(monthName(at), 12, weight = Medium, color = p.dim) } }
        }
    }
}

fun monthName(at: Long): String = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy"))

/** Space the floating dock covers at the end of a list. */
val DockSpace = 164.dp

/** A panel that slides up over the page. Back, or a tap outside it, closes it. */
@Composable
fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val p = pal; val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    val up = remember { Animatable(0f) }
    LaunchedEffect(Unit) { up.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.statusBarsPadding().padding(top = 40.dp), Alignment.BottomCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().graphicsLayer { translationY = (1 - up.value) * size.height }.pointerInput(Unit) { detectTapGestures { } }
                .background(p.surf, shape).border(1.dp, p.edge, shape).imePadding().navigationBarsPadding().padding(20.dp, 10.dp, 20.dp, 18.dp),
        ) {
            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Heading(title, Modifier.weight(1f)); IconBtn(Ico.Close, "Close", onClick = close) }
            content()
        }
    }
}

/** The row being dragged in a list you can put in order, and how far. */
class Drag { var held by mutableStateOf<String?>(null); var dy by mutableFloatStateOf(0f) }

/** The part of a row you drag it by. [move] shifts the row one place and says whether it could; [done] is called when you let go. */
@Composable
fun Grip(d: Drag, key: String, name: String, step: Float, move: (Int) -> Boolean, done: () -> Unit = {}) {
    val by by rememberUpdatedState(move); val end by rememberUpdatedState(done)
    Box(
        Modifier.size(44.dp, 60.dp).semantics {
            contentDescription = "Move $name"
            customActions = listOf(CustomAccessibilityAction("Move up") { by(-1).also { end() } }, CustomAccessibilityAction("Move down") { by(1).also { end() } })
        }.pointerInput(key) {
            // shortcut: the list doesn't scroll while you drag; add that if lists get longer than a few screens.
            detectVerticalDragGestures({ d.held = key; d.dy = 0f }, { d.held = null; end() }, { d.held = null; end() }) { c, y ->
                c.consume(); d.dy += y
                if (d.dy > step / 2) { if (by(1)) d.dy -= step } else if (d.dy < -step / 2) { if (by(-1)) d.dy += step }
            }
        }, Alignment.Center,
    ) { Icon(Ico.Grip, pal.dim) }
}

/** Asks Android for notifications when they're needed for the first time. [done] gets whether they can be shown. */
@Composable
fun remindAsk(done: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current; val then by rememberUpdatedState(done)
    fun on() = ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then(on()) }
    return { if (android.os.Build.VERSION.SDK_INT >= 33 && !on()) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) else then(on()) }
}

/** One choice in a sheet. */
@Composable
fun Choice(name: String, hint: String?, on: Boolean, onClick: () -> Unit) {
    val p = pal
    Row(Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(20.dp), onClick = onClick).background(if (on) p.soft else Color.Transparent).heightIn(min = 60.dp).padding(16.dp, 9.dp).semantics { selected = on }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(name, 16, color = if (on) p.accent else Color.White, lines = 2); if (!hint.isNullOrEmpty()) Txt(hint, 14, Modifier.padding(top = 3.dp), Medium, p.dim, 2) }
        if (on) Icon(Ico.Check, p.accent, width = 2.6f)
    }
}

@Composable
fun Field(value: String, label: String, hint: String, modifier: Modifier = Modifier, lines: Int = 1, digits: Boolean = false, set: (String) -> Unit) {
    val p = pal; val shape = RoundedCornerShape(24.dp)
    BasicTextField(
        value, set, modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = lines == 1, minLines = lines, keyboardOptions = if (digits) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default, cursorBrush = SolidColor(p.accent),
        textStyle = TextStyle(Color.White, 16.sp, Medium, fontFamily = Figtree, lineHeight = 23.sp),
        decorationBox = { f -> Box(Modifier.background(p.bg, shape).border(1.dp, p.edge, shape).heightIn(min = 50.dp).padding(16.dp, 13.dp), Alignment.CenterStart) { if (value.isEmpty()) Txt(hint, 16, weight = Medium, color = p.dim); f() } },
    )
}

@Composable
fun Toggle(name: String, hint: String, on: Boolean, set: (Boolean) -> Unit) {
    val p = pal; val x = animateFloatAsState(if (on) 1f else 0f, label = "toggle")
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = set), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(name, 18, weight = Heavy); Txt(hint, 14, Modifier.padding(top = 6.dp), Medium, p.dim, height = 20.sp) }
        Canvas(Modifier.size(52.dp, 32.dp)) {
            drawRoundRect(if (on) p.accent else p.track, cornerRadius = CornerRadius(size.height / 2))
            drawCircle(if (on) p.ink else p.text, 11.dp.toPx(), Offset(16.dp.toPx() + x.value * 20.dp.toPx(), size.height / 2))
        }
    }
}

/** Drag along the bar to a minute, or step one at a time. */
@Composable
fun MinuteBar(minute: Int, max: Int, modifier: Modifier = Modifier, what: String = "Where you stopped", set: (Int) -> Unit) {
    val p = pal
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        IconBtn(Ico.Back, "One minute less", bg = p.soft) { set((minute - 1).coerceAtLeast(1)) }
        Box(
            Modifier.weight(1f).height(48.dp).semantics(mergeDescendants = true) {
                contentDescription = what; stateDescription = clock(minute); progressBarRangeInfo = ProgressBarRangeInfo(minute.toFloat(), 1f..max.toFloat())
                setProgress { set(it.roundToInt().coerceIn(1, max)); true }
            }.pointerInput(max) {
                fun put(x: Float) = set((x / size.width * max).roundToInt().coerceIn(1, max))
                awaitEachGesture { val d = awaitFirstDown(); d.consume(); put(d.position.x); drag(d.id) { it.consume(); put(it.position.x) } }
            }.drawWithCache {
                val r = CornerRadius(12.dp.toPx()); val h = 30.dp.toPx(); val y = (size.height - h) / 2
                onDrawBehind {
                    val w = size.width * minute / max
                    drawRoundRect(p.track, Offset(0f, y), Size(size.width, h), r); drawRoundRect(p.accent, Offset(0f, y), Size(w.coerceAtLeast(r.x), h), r)
                    drawRoundRect(Color.White, Offset((w - 3.dp.toPx()).coerceIn(0f, size.width - 6.dp.toPx()), 0f), Size(6.dp.toPx(), size.height), CornerRadius(3.dp.toPx()))
                }
            },
        )
        IconBtn(Ico.Go, "One minute more", bg = p.soft) { set((minute + 1).coerceAtMost(max)) }
    }
}

/** Text that may give something away stays covered until you ask for it. */
@Composable
fun Covered(text: String, hide: Boolean, what: String, modifier: Modifier = Modifier, size: Int = 16, lines: Int = Int.MAX_VALUE) {
    val p = pal; var open by rememberSaveable(text) { mutableStateOf(false) }
    if (!hide || open) Txt(text, size, modifier, Medium, if (size < 16) p.text else Color.White, lines, height = (size * 1.42f).sp)
    else Row(modifier.tap(shape = RoundedCornerShape(16.dp)) { open = true }.heightIn(min = 44.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Icon(Ico.Eye, p.accent, 20.dp); Txt("$what hidden. Tap to read it", size, color = p.accent) }
}

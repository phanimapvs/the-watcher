package dev.akshobhya.screenlog.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun Fit.items(): List<PlanItem> = if (episodes.isEmpty()) listOf(PlanItem(0, 0, t.key)) else episodes.mapIndexed { i, e -> PlanItem(0, i, t.key, e.season, e.number) }
fun shortDay(d: LocalDate): String = when (d) { LocalDate.now() -> "Today"; LocalDate.now().plusDays(1) -> "Tomorrow"; else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM")) }

/** In the middle of a sentence: "tonight", "tomorrow", "Fri 2 Jan". */
fun onDay(d: LocalDate): String = if (d == LocalDate.now()) "tonight" else shortDay(d).let { if (it == "Tomorrow") "tomorrow" else it }

/** Seven days as small cards, each with the first thing on it. */
@Composable
fun WeekStrip(l: Lib, ahead: Map<LocalDate, List<Coming>>, picked: LocalDate?, modifier: Modifier = Modifier, pick: (LocalDate) -> Unit) {
    val p = pal; val today = LocalDate.now(); val shape = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.spacedBy(6.dp)) {
        (0L..6L).map(today::plusDays).forEach { d ->
            val on = ahead[d].orEmpty(); val me = d == picked
            Column(Modifier.weight(1f).tap(d.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) + if (on.isEmpty()) ", free" else ", ${on.joinToString { it.t.name }}", shape) { pick(d) }
                .background(if (me) p.soft else p.surf).border(1.dp, if (me) p.accent else p.line, shape).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(d.format(DateTimeFormatter.ofPattern("EEE")), 13, weight = Medium, color = if (me) p.accent else p.text, lines = 1); Txt("${d.dayOfMonth}", 17, Modifier.padding(top = 2.dp), Heavy)
                Box(Modifier.padding(top = 7.dp).size(28.dp)) { on.firstOrNull()?.let { Art(it.t, "w185", Modifier.fillMaxSize().clip(CircleShape)) } }
            }
        }
    }
}

@Composable
fun WeekScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now()
    val ahead = remember(l, today) { l.ahead(today, 120) }; val scroll = rememberScrollState()
    var adding by rememberSaveable { mutableStateOf<Long?>(null) }; var picked by remember { mutableStateOf<List<PlanItem>?>(null) }
    var day by rememberSaveable { mutableStateOf(today.toString()) }
    val week = (0L..6L).map(today::plusDays); val total = week.sumOf { d -> ahead[d].orEmpty().filterIsInstance<Screening>().sumOf { s -> l.span(s.plan, s.items) } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Top("Your week") { if (total > 0) Txt("${clock(total)} planned", 14, color = p.dim) }
        WeekStrip(l, ahead, LocalDate.parse(day), Modifier.padding(bottom = 10.dp)) { day = it.toString() }
        Row(Modifier.padding(14.dp, 0.dp, 14.dp, 8.dp), Arrangement.spacedBy(8.dp)) { Chip("Plan a marathon", false) { ui.go("marathon/0") }; Chip("Release radar", false) { ui.go("radar") } }
        val from = LocalDate.parse(day)
        Column(Modifier.weight(1f).verticalScroll(scroll).navigationBarsPadding().padding(14.dp, 6.dp, 14.dp, 28.dp), Arrangement.spacedBy(10.dp)) {
            week.filter { it >= from }.forEach { d ->
                val on = ahead[d].orEmpty()
                on.forEachIndexed { i, c -> Row(verticalAlignment = Alignment.Top) { DayLabel(if (i == 0) d else null, c); ComingCard(l, c, Modifier.weight(1f)) } }
                if (on.none { it is Screening }) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (on.isEmpty()) DayLabel(d, null) else Spacer(Modifier.width(LABEL)); val shape = RoundedCornerShape(24.dp)
                    Row(Modifier.weight(1f).tap("Plan something for ${shortDay(d)}", shape) { adding = d.toEpochDay() }.drawBehind { drawRoundRect(p.edge, cornerRadius = CornerRadius(24.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))) }.heightIn(min = 56.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Icon(Ico.Plus, p.accent, 20.dp); Txt("Plan something", 15, color = p.text) }
                }
            }
            val later = ahead.filterKeys { it > week.last() }
            if (later.isNotEmpty()) { Heading("Later", Modifier.padding(6.dp, 14.dp, 0.dp, 2.dp), 18); later.forEach { (d, on) -> on.forEachIndexed { i, c -> Row { DayLabel(if (i == 0) d else null, c); ComingCard(l, c, Modifier.weight(1f)) } } } }
            if (week.any { ahead[it].orEmpty().any { c -> c !is Screening } } || later.isNotEmpty()) Txt("Air and release dates come from TMDB and can change.", 13, Modifier.padding(6.dp, 6.dp), Medium, p.dim)
        }
    }
    adding?.let { d -> if (picked == null) TitleSheet(l, "What do you want to watch?", { adding = null }) { t -> picked = (l.fit(t, 90, today) ?: l.fit(t, 9999, today, true)?.let { if (t.isFilm) it else it.copy(episodes = it.episodes.take(1)) })?.items() ?: listOf(PlanItem(0, 0, t.key)) } else PlanSheet(l, picked!!, LocalDate.ofEpochDay(d)) { picked = null; adding = null } }
}

/** Grows with the text size, so "Tonight" always fits. */
private val LABEL @Composable get() = 78.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

@Composable
private fun DayLabel(d: LocalDate?, c: Coming?) {
    val p = pal; val today = LocalDate.now()
    Column(Modifier.width(LABEL).padding(start = 6.dp, top = 12.dp, end = 6.dp)) {
        if (d != null) Txt(if (d == today) "Tonight" else d.format(DateTimeFormatter.ofPattern(if (d < today.plusDays(7)) "EEE" else "d MMM")), 15, weight = Heavy, lines = 1)
        val at = (c as? Screening)?.plan?.minute
        Txt(when { c == null -> "Free"; at != null -> hhmm(at); c is Screening -> "Any time"; else -> "Out" }, 14, Modifier.padding(top = 3.dp), Medium, if (at != null) p.accent else p.dim)
    }
}

fun Lib.said(items: List<PlanItem>): String {
    val first = items[0]; val one = items.all { it.title == first.title }
    return when {
        one && first.episode > 0 -> if (items.size == 1) "S${first.season} E${first.episode}" else "${items.size} episodes, from S${first.season} E${first.episode}"
        items.size == 1 -> "Film"
        else -> "with " + items.drop(1).mapNotNull { titles[it.title]?.name }.distinct().filter { it != titles[first.title]?.name }.let { if (it.size > 2) it.take(1) + "${it.size - 1} more" else it }.joinToString(" and ")
    }
}

@Composable
private fun ComingCard(l: Lib, c: Coming, modifier: Modifier) {
    val ui = LocalUi.current; val p = pal; val shape = RoundedCornerShape(24.dp); val t = c.t
    val done = c is Screening && c.items.all { l.watched(it, LocalDate.ofEpochDay(c.plan.day), ZoneId.systemDefault()) }
    val said = when (c) {
        is Screening -> l.said(c.items) + l.span(c.plan, c.items).let { if (it > 0) ", ${clock(it)}" else "" } + if (done) ". Watched" else ""
        is Airs -> "Season ${c.e.season} episode ${c.e.number}" + if (c.more > 0) " and ${c.more} more" else " airs"
        is Opens -> if (c.f == null) "From your list, comes out" else if (c.t.isFilm) c.f.how.label + if (c.f.sure) "" else ", estimated date" else "First episode"
    }
    Row(modifier.tap(shape = shape) { ui.go(if (c is Screening) "marathon/${c.plan.id}" else "title/none/${t.key}") }.background(p.surf).border(1.dp, if (c is Screening && !done) p.edge else p.line, shape).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Art(t, "w185", Modifier.size(50.dp, 66.dp).clip(RoundedCornerShape(15.dp)))
        Column(Modifier.weight(1f)) { Txt((c as? Screening)?.plan?.name?.ifEmpty { null } ?: t.name, 16, weight = Heavy, lines = 2); Txt(said, 14, Modifier.padding(top = 4.dp), Medium, p.dim, 2) }
        if (c is Screening) IconBtn(Ico.Close, "Remove the plan for ${t.name}", color = p.dim, size = 44.dp) { ui.scope.launch { ui.undo("Plan removed", ui.repo.deletePlan(c.plan, c.items)) } }
    }
}

/** Your own titles to choose from: started ones first, then your list, then the rest. */
@Composable
fun TitleSheet(l: Lib, title: String, close: () -> Unit, only: (Title) -> Boolean = { true }, pick: (Title) -> Unit) = Sheet(title, close) {
    val today = LocalDate.now(); var typed by remember { mutableStateOf("") }
    val all = remember(l) { l.library.filter { only(it) && !it.upcoming(today) }.sortedWith(compareBy<Title> { when { l.status(it.key) == Status.Watching -> 0; it.listedAt != null -> 1; else -> 2 } }.thenByDescending { l.added(it) }) }
    val shown = all.filter { it.name.contains(typed.trim(), true) }.take(40)
    if (all.size > 8) Field(typed, "Find in your library", "Find in your library", Modifier.padding(bottom = 8.dp)) { typed = it }
    if (shown.isEmpty()) Txt(if (all.isEmpty()) "Save a film or series first, then plan it here." else "Nothing in your library by that name.", 15, Modifier.padding(vertical = 18.dp), Medium, pal.dim)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        shown.forEach { t ->
            Row(Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(18.dp)) { pick(t) }.padding(4.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Art(t, "w185", Modifier.size(44.dp, 58.dp).clip(RoundedCornerShape(13.dp)))
                Column(Modifier.weight(1f)) { Txt(t.name, 16, lines = 2); Txt(listOfNotNull(l.status(t.key)?.label, l.sitting(t, today)?.let(::clock)).joinToString(", "), 14, Modifier.padding(top = 3.dp), Medium, pal.dim) }
            }
        }
    }
}

/** Puts something on a day, and at a time if you like. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanSheet(l: Lib, items: List<PlanItem>, on: LocalDate?, close: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val t = l.titles[items[0].title] ?: return
    var day by remember { mutableStateOf(on ?: today) }; var minute by remember { mutableStateOf<Int?>(null) }
    var remind by remember { mutableStateOf(false) }; var refused by remember { mutableStateOf(false) }; val ask = remindAsk { ok -> remind = ok; refused = !ok }
    val length = l.span(Plan(day = 0), items)
    Sheet("Plan ${t.name}", close) {
        Txt(l.said(items) + if (length > 0) ", ${clock(length)}" else "", 15, color = p.dim)
        Heading("Which day?", Modifier.padding(top = 16.dp, bottom = 10.dp), 17); DayChips(day) { day = it }
        Heading("What time?", Modifier.padding(top = 18.dp, bottom = 10.dp), 17); TimeChips(minute, day) { minute = it }
        Txt(minute?.let { if (length > 0) "Ends at ${hhmm(it + length)}" else "" } ?: " ", 15, Modifier.padding(top = 12.dp), color = p.accent, align = TextAlign.Start)
        Toggle("Remind me", if (refused) "Notifications are off for The Watcher in Android's settings." else if (minute == null) "At 18:00 on the day" else "30 minutes before", remind) { if (it) ask() else remind = false }
        BigBtn("Plan for ${onDay(day)}", Ico.Check, Modifier.padding(top = 18.dp).fillMaxWidth()) {
            ui.scope.launch {
                ui.repo.remember(t); val plan = Plan(day = day.toEpochDay(), minute = minute, remind = remind); val id = ui.repo.savePlan(plan, items)
                ui.undo("${t.name} planned for ${onDay(day)}") { ui.repo.deletePlan(plan.copy(id = id), items) }
            }
            close()
        }
    }
}

@Composable
fun DayChips(day: LocalDate, set: (LocalDate) -> Unit) = FlowChips {
    val ctx = LocalContext.current; val today = LocalDate.now(); val near = (0L..6L).map(today::plusDays)
    near.forEach { d -> Chip(if (d == today) "Tonight" else if (d == today.plusDays(1)) "Tomorrow" else d.format(DateTimeFormatter.ofPattern("EEE")), d == day) { set(d) } }
    Chip(if (day in near) "Pick a day" else shortDay(day), day !in near) { DatePickerDialog(ctx, { _, y, m, d -> set(LocalDate.of(y, m + 1, d)) }, day.year, day.monthValue - 1, day.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show() }
}

/** With a [day], tonight only offers times still to come. */
@Composable
fun TimeChips(minute: Int?, day: LocalDate?, times: List<Int> = listOf(18 * 60, 20 * 60, 21 * 60, 22 * 60), none: String = "Any time", set: (Int?) -> Unit) = FlowChips {
    val ctx = LocalContext.current; val own = minute != null && minute !in times
    Chip(none, minute == null) { set(null) }
    times.filter { day == null || day > LocalDate.now() || it > LocalTime.now().toSecondOfDay() / 60 }.forEach { m -> Chip(hhmm(m), minute == m) { set(m) } }
    Chip(if (own) hhmm(minute!!) else "Pick a time", own) { val n = minute ?: (LocalTime.now().hour * 60 + 60).coerceAtMost(1439); TimePickerDialog(ctx, { _, h, m -> set(h * 60 + m) }, n / 60, n % 60, true).show() }
}

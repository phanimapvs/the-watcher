package dev.akshobhya.screenlog.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.akshobhya.screenlog.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun WatchedScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val zone = ZoneId.systemDefault(); val today = LocalDate.now()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var dayText by rememberSaveable { mutableStateOf<String?>(null) }
    val month = YearMonth.parse(monthText); val day = dayText?.let(LocalDate::parse)
    val films = remember(l) { l.viewings.filter { it.title[0] == 'm' } }
    val shows = remember(l) { l.viewings.filter { it.title[0] != 'm' } }
    val days = remember(l, tab) { viewingsByDay(if (tab == 0) films else shows, zone) }
    val inMonth = remember(days, month) { days.filterKeys { YearMonth.from(it) == month } }
    val shown = (if (day != null) days[day].orEmpty() else inMonth.entries.sortedByDescending { it.key }.flatMap { it.value }).take(100)

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = DockSpace)) {
        item {
            Row(Modifier.padding(14.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Switch(listOf("Movies ${films.distinctBy { it.title }.size}", "Series ${shows.distinctBy { it.title }.size}"), tab) { tab = it; dayText = null }
                Spacer(Modifier.weight(1f)); Chip("Timeline", false) { ui.go("timeline") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(6.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ico.Back, "Previous month") { monthText = month.minusMonths(1).toString(); dayText = null }
                Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.Bottom) {
                    Heading(month.format(DateTimeFormatter.ofPattern(if (month.year == today.year) "MMMM" else "MMMM yyyy")))
                    val m = inMonth.values.sumOf { v -> v.sumOf { it.minutes } }
                    if (m > 0) Txt(clock(m), 15, color = p.accent)
                }
                val last = month >= YearMonth.now()
                Box(Modifier.size(48.dp)) { if (!last) IconBtn(Ico.Go, "Next month") { monthText = month.plusMonths(1).toString(); dayText = null } }
            }
            Row(Modifier.padding(horizontal = 14.dp).clearAndSetSemantics {}) { java.time.DayOfWeek.entries.forEach { Txt(it.getDisplayName(TextStyle.SHORT, Locale.getDefault()), 13, Modifier.weight(1f), color = p.dim, align = TextAlign.Center, lines = 1) } }
            AnimatedContent(month, transitionSpec = {
                val d = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 4 * d } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 * d } + fadeOut())
            }, label = "month") { m ->
                val byDay = days
                Column(Modifier.padding(14.dp, 8.dp), Arrangement.spacedBy(5.dp)) {
                    val lead = m.atDay(1).dayOfWeek.value - 1
                    (0 until (lead + m.lengthOfMonth() + 6) / 7).forEach { w ->
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            repeat(7) { c ->
                                val n = w * 7 + c - lead + 1
                                if (n !in 1..m.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                                    val d = m.atDay(n); val v = byDay[d]
                                    Day(d, v?.firstNotNullOfOrNull { l.titles[it.title] }, v?.size ?: 0, d == today, d == day, Modifier.weight(1f)) { dayText = if (day == d) null else d.toString() }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (shown.isEmpty()) item { Nothing("Nothing this month", "Films and episodes you mark as watched appear on their day.") }
        else {
            item { Heading(day?.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) ?: "Latest", Modifier.padding(20.dp, 12.dp, 20.dp, 8.dp), 18) }
            items(shown, key = { it.id }) { ViewingRow(l, it, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun Day(d: LocalDate, t: Title?, count: Int, today: Boolean, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(14.dp)
    val label = d.format(DateTimeFormatter.ofPattern("d MMMM")) + if (count == 0) ", nothing watched" else ", $count watched"
    Box((if (count > 0) modifier.tap(label, shape, onClick = onClick) else modifier.clip(shape)).height(60.dp).background(p.surf).border(if (today || picked) 2.dp else 1.dp, if (picked) p.text else if (today) p.accent else p.line, shape)) {
        if (t != null) { Art(t, "w185", Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = .38f))) }
        Txt("${d.dayOfMonth}", 13, Modifier.padding(7.dp, 5.dp), color = if (t != null || today) p.text else p.dim)
        if (count > 1) Txt("$count", 12, Modifier.align(Alignment.BottomEnd).padding(6.dp, 4.dp), Heavy, p.accent)
    }
}

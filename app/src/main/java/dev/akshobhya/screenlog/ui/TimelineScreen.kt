package dev.akshobhya.screenlog.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One viewing in a list, with a way to take it out of your history. */
@Composable
fun ViewingRow(l: Lib, v: Viewing, modifier: Modifier = Modifier) {
    val ui = LocalUi.current; val p = pal; val t = l.titles[v.title] ?: return
    Column(modifier.padding(horizontal = 20.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.tap(shape = RoundedCornerShape(16.dp)) { ui.go("title/none/${t.key}") }.fillMaxWidth().heightIn(min = 70.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Art(t, "w185", Modifier.size(46.dp, 54.dp).clip(RoundedCornerShape(13.dp)))
            Column(Modifier.weight(1f)) {
                Txt(t.name + if (t.isFilm) "" else ", S${v.season} E${v.episode}", 16, lines = 1)
                Txt(Instant.ofEpochMilli(v.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")), 14, Modifier.padding(top = 3.dp), Medium, p.dim)
            }
            if (v.score != null) Txt(oneDecimal(v.score), 20, weight = Heavy, color = p.accent)
            IconBtn(Ico.Close, "Remove this viewing of ${t.name}", color = p.dim, size = 44.dp) { ui.scope.launch { ui.repo.remove(listOf(v.id)); ui.undo("Removed from your history") { ui.repo.restore(listOf(v)) } } }
        }
    }
}

@Composable
fun DayScreen(l: Lib, d: LocalDate) = LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp)) {
    val views = l.viewings.filter { dayOf(it.at, ZoneId.systemDefault()) == d }
    item { Top(d.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy"))) { if (views.isNotEmpty()) Txt(clock(views.sumOf { it.minutes }), 15, color = pal.accent) } }
    if (views.isEmpty()) item { Nothing("Nothing on this day", "Films and episodes you mark as watched appear on their day.") }
    items(views, key = { it.id }) { ViewingRow(l, it, Modifier.animateItem()) }
}

@Composable
fun TimelineScreen(l: Lib) {
    val p = pal; val months = remember(l) { l.months(ZoneId.systemDefault()) }; val list = rememberLazyListState(); val scope = rememberCoroutineScope()
    val years = remember(months) { months.groupBy { it.at.year } }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Top("Timeline")
        if (months.isEmpty()) return@Column Nothing("Your timeline starts with one film", "Every month you watch something gets its own page here.", modifier = Modifier.padding(top = 60.dp))
        if (years.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(14.dp, 2.dp, 14.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
            // Each year's heading comes before its months.
            val starts = remember(years) { var i = 0; years.mapValues { (_, m) -> i.also { i += m.size + 1 } } }
            val now by remember(starts) { derivedStateOf { starts.entries.lastOrNull { it.value <= list.firstVisibleItemIndex }?.key } }
            years.keys.forEach { y -> Chip("$y", y == now) { scope.launch { list.scrollToItem(starts.getValue(y)) } } }
        }
        LazyColumn(Modifier.weight(1f), list, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            years.forEach { (y, some) ->
                item(key = y) {
                    Row(Modifier.padding(20.dp, 8.dp), verticalAlignment = Alignment.Bottom) { Heading("$y", Modifier.weight(1f), 34); Txt(clock(some.sumOf { it.p.minutes }), 16, Modifier.padding(bottom = 5.dp), color = p.accent) }
                }
                items(some, key = { it.at.toString() }) { MonthCard(it) }
            }
        }
    }
}

@Composable
private fun MonthCard(m: Month) {
    val ui = LocalUi.current; val p = pal; val best = m.p.scored.firstOrNull()
    // Best first, so the pictures you see are the ones you liked.
    val show = remember(m) { (m.p.scored.map { it.first } + m.p.titles).distinct().take(6) }
    Card(Modifier.padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) { Heading(m.at.format(DateTimeFormatter.ofPattern("MMMM")), Modifier.weight(1f), 22); Txt(clock(m.p.minutes), 17, weight = Heavy, color = p.accent) }
        Txt(listOfNotNull(if (m.p.films > 0) if (m.p.films == 1) "1 film" else "${m.p.films} films" else null, if (m.p.episodes > 0) if (m.p.episodes == 1) "1 episode" else "${m.p.episodes} episodes" else null).joinToString(", "), 14, Modifier.padding(top = 4.dp), Medium, p.dim)
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(if (show.size > 3) 118.dp else 150.dp), Arrangement.spacedBy(6.dp)) {
            show.forEachIndexed { i, t ->
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.weight(if (i == 0) 1.5f else 1f).fillMaxHeight().tap("Open ${t.name}", shape) { ui.go("title/none/${t.key}") }) { Art(t, "w342", Modifier.fillMaxSize()) }
            }
            // One picture on its own would be stretched across the card.
            if (show.size < 3) Spacer(Modifier.weight(3f - show.size))
        }
        val lines = listOfNotNull(best?.let { (t, s) -> if (m.p.scored.size > 1) "Best: ${t.name}, ${oneDecimal(s)}" else "You gave ${t.name} ${oneDecimal(s)}" }, m.p.genres.firstOrNull()?.let { "Mostly ${it.name.lowercase()}" })
        if (lines.isNotEmpty()) Txt(lines.joinToString("\n"), 15, Modifier.padding(top = 12.dp), Medium, p.text, height = 22.sp)
        LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(m.days, key = { it.first.toEpochDay() }) { (d, n) -> Chip(d.format(DateTimeFormatter.ofPattern("EEE d")) + if (n > 1) ", $n" else "", false) { ui.go("day/${d.toEpochDay()}") } }
        }
    }
}

// Taste evolution: two stretches of time side by side.

private data class Span(val name: String, val from: LocalDate, val to: LocalDate)
private fun year(y: Int) = Span("$y", LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))
private fun half(y: Int, n: Int) = if (n == 1) Span("early $y", LocalDate.of(y, 1, 1), LocalDate.of(y, 6, 30)) else Span("late $y", LocalDate.of(y, 7, 1), LocalDate.of(y, 12, 31))

/** Two stretches of time with everything counted from them. */
private class Sides(val a: Period, val b: Period, val names: Pair<String, String>, val weeks: Pair<Double, Double>, val said: List<Shift>)

/** The last part of Cinema DNA. */
@Composable
fun Evolution(l: Lib) {
    val p = pal; val zone = ZoneId.systemDefault(); val now = LocalDate.now()
    val years = remember(l) { l.viewings.map { dayOf(it.at, zone).year }.distinct().sorted() }
    var mode by rememberSaveable { mutableIntStateOf(0) }; var ya by rememberSaveable { mutableIntStateOf(years.getOrElse(years.size - 2) { now.year - 1 }) }; var yb by rememberSaveable { mutableIntStateOf(years.lastOrNull() ?: now.year) }
    var look by rememberSaveable { mutableIntStateOf(0) }
    val own = rememberSaveable { mutableStateOf(listOf(now.minusMonths(12), now.minusMonths(6).minusDays(1), now.minusMonths(6), now).map { it.toEpochDay() }) }
    fun d(i: Int) = LocalDate.ofEpochDay(own.value[i])
    val (a, b) = when (mode) { 0 -> year(ya) to year(yb); 1 -> half(yb, 1) to half(yb, 2); else -> Span("the first dates", d(0), d(1)) to Span("the second dates", d(2), d(3)) }
    // Time that hasn't happened yet doesn't count against how often you watched.
    fun weeks(s: Span) = ((minOf(s.to, now).toEpochDay() - s.from.toEpochDay() + 1) / 7.0).coerceAtLeast(1.0)
    val sides = produceState<Sides?>(null, l, a, b) {
        value = withContext(Dispatchers.Default) {
            val pa = l.period(a.from, a.to, zone); val pb = l.period(b.from, b.to, zone)
            Sides(pa, pb, if (mode == 2) "First" to "Second" else a.name.replaceFirstChar { it.uppercase() } to b.name.replaceFirstChar { it.uppercase() }, weeks(a) to weeks(b), l.shifts(pa, pb, a.name, b.name))
        }
    }.value
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Chips { listOf("Two years", "Halves of a year", "My own dates").forEachIndexed { i, n -> Chip(n, mode == i) { mode = i } } }
        val all = (years + now.year).distinct()
        if (mode == 0) { YearRow("From", all, ya) { ya = it }; YearRow("To", all, yb) { yb = it } }
        if (mode == 1) YearRow("Year", all, yb) { yb = it }
        if (mode == 2) listOf(0 to "First", 2 to "Second").forEach { (i, n) ->
            Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Txt(n, 15, Modifier.width(62.dp).padding(start = 6.dp), color = p.dim)
                listOf(i, i + 1).forEach { k -> DateChip(d(k)) { x -> own.value = own.value.toMutableList().also { o -> o[k] = x.toEpochDay(); if (o[i] > o[i + 1]) o[if (k == i) i + 1 else i] = x.toEpochDay() } } }
            }
        }
        val s = sides ?: return@Column; val pa = s.a; val pb = s.b; val names = s.names
        if (!pa.enough || !pb.enough) return@Column Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("Not enough to compare yet", size = 18)
            Txt("Each side needs at least 5 titles. ${names.first} has ${pa.by.size} and ${names.second.lowercase()} has ${pb.by.size}, so any change shown here would be a guess.", 15, Modifier.padding(top = 8.dp), Medium, p.text, height = 21.sp)
        }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth()) { Txt("", 14, Modifier.weight(1.1f)); Txt(names.first, 15, Modifier.weight(1f), Heavy, p.dim); Txt(names.second, 15, Modifier.weight(1f), Heavy, p.accent) }
            listOf(Triple("Films", "${pa.films}", "${pb.films}"), Triple("Series", "${pa.by.size - pa.films}", "${pb.by.size - pb.films}"), Triple("Episodes", "${pa.episodes}", "${pb.episodes}"), Triple("Time", clock(pa.minutes / 60 * 60), clock(pb.minutes / 60 * 60)), Triple("A week", clock((pa.minutes / s.weeks.first).toInt()), clock((pb.minutes / s.weeks.second).toInt())), Triple("Average", pa.average?.let(::oneDecimal) ?: "–", pb.average?.let(::oneDecimal) ?: "–"), Triple("On films", "${pa.share(pa.filmMinutes)}%", "${pb.share(pb.filmMinutes)}%")).forEach { (n, x, y) ->
                Row(Modifier.fillMaxWidth().padding(top = 12.dp)) { Txt(n, 15, Modifier.weight(1.1f), Medium, p.text); Txt(x, 17, Modifier.weight(1f), Heavy); Txt(y, 17, Modifier.weight(1f), Heavy) }
            }
            Txt("The average counts every score you gave in that time, on the day you watched.", 13, Modifier.padding(top = 12.dp), Medium, p.dim, height = 18.sp)
        }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("Genres", size = 18)
            Switch(listOf("Time", "Titles", "Scores"), look, Modifier.padding(top = 12.dp, bottom = 10.dp)) { look = it }
            Txt(when (look) { 0 -> "The share of your time"; 1 -> "The share of your titles"; else -> "Your average, for genres with $ENOUGH scored titles each time" } + ", ${names.first.lowercase()} above and ${names.second.lowercase()} below. A title counts for each of its genres.", 14, Modifier.padding(bottom = 6.dp), Medium, p.dim, height = 19.sp)
            fun of(x: Period, g: String): Double? { val k = x.genres.firstOrNull { it.name == g }; return when (look) { 0 -> x.share(k?.minutes ?: 0).toDouble(); 1 -> x.part(g).toDouble(); else -> k?.takeIf { it.scored >= ENOUGH }?.average } }
            val genres = (pa.genres + pb.genres).map { it.name }.distinct().filter { of(pa, it) != null && of(pb, it) != null }.sortedByDescending { of(pb, it)!! + of(pa, it)!! / 100 }.take(7)
            if (genres.isEmpty()) Txt("No genre has that many scores both times.", 15, Modifier.padding(vertical = 8.dp), Medium, p.text)
            genres.forEach { g ->
                val x = of(pa, g)!!; val y = of(pb, g)!!; val full = if (look == 2) 10.0 else 100.0
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Txt(g, 15, Modifier.weight(1f), lines = 1); Txt(if (look == 2) "${oneDecimal(x)} to ${oneDecimal(y)}" else "${x.toInt()}% to ${y.toInt()}%", 14, color = p.accent) }
                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(16.dp).drawBehind {
                    val h = 7.dp.toPx(); val r = CornerRadius(h / 2)
                    listOf(x to p.track, y to p.accent).forEachIndexed { i, (v, c) -> if (v > 0) drawRoundRect(c, Offset(0f, i * (h + 2.dp.toPx())), Size((size.width * v / full).toFloat().coerceAtLeast(h), h), r) }
                })
            }
        }
        s.said.forEach { x -> Card(Modifier.padding(horizontal = 14.dp)) { Txt(x.what, 14, color = p.accent); Txt(x.said, 16, Modifier.padding(top = 6.dp), Medium, height = 23.sp) } }
    }
}

@Composable
private fun YearRow(name: String, years: List<Int>, on: Int, set: (Int) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Txt(name, 15, Modifier.width(48.dp).padding(start = 6.dp), color = pal.dim); years.sortedDescending().forEach { y -> Chip("$y", y == on) { set(y) } }
}

@Composable
fun DateChip(d: LocalDate, set: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    Chip(d.format(DateTimeFormatter.ofPattern("d MMM yyyy")), false) { DatePickerDialog(ctx, { _, y, m, x -> set(LocalDate.of(y, m + 1, x)) }, d.year, d.monthValue - 1, d.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show() }
}

// The yearbook: one fact to a page, swiped sideways.

@Composable
fun YearbookScreen(l: Lib, first: Int) {
    val ui = LocalUi.current; val p = pal; val zone = ZoneId.systemDefault(); var year by rememberSaveable { mutableIntStateOf(first) }
    val years = remember(l) { l.viewings.map { dayOf(it.at, zone).year }.distinct().sortedDescending() }
    val leaves = remember(l, year) { l.yearbook(year, zone) }
    Box(Modifier.fillMaxSize()) {
        key(year) {
            val pages = rememberPagerState { leaves.size }
            if (leaves.isEmpty()) Nothing("$year has too little for a yearbook", "It needs at least 5 titles. You've watched ${remember(l, year) { l.yearOf(year, zone).by.size }}.", modifier = Modifier.align(Alignment.Center))
            else HorizontalPager(pages, Modifier.fillMaxSize()) { i -> Page(l, leaves[i], i == 0) }
            if (leaves.isNotEmpty()) Row(Modifier.statusBarsPadding().padding(20.dp, 66.dp, 20.dp, 0.dp).clearAndSetSemantics {}, Arrangement.spacedBy(5.dp)) { leaves.indices.forEach { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i <= pages.currentPage) p.accent else p.track, CircleShape)) } }
            if (leaves.isNotEmpty()) Txt("${pages.currentPage + 1} of ${leaves.size}", 14, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp), color = p.dim)
        }
        Row(Modifier.statusBarsPadding().padding(6.dp, 6.dp, 14.dp, 6.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { IconBtn(Ico.Close, "Close the yearbook") { ui.back() }; years.forEach { y -> Chip("$y", y == year) { year = y } } }
    }
}

@Composable
private fun Page(l: Lib, f: Leaf, cover: Boolean) {
    val ui = LocalUi.current; val p = pal; val t = f.t
    Box(Modifier.fillMaxSize()) {
        val back = Modifier.fillMaxWidth().fillMaxHeight(.72f).melt(p.bg)
        if (f.photo != null) AsyncImage(ui.photos.file(f.photo), null, back, contentScale = ContentScale.Crop) else if (t != null) Art(t, "w780", back)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(24.dp, 130.dp, 24.dp, 80.dp), if (t != null || f.photo != null) Arrangement.Bottom else Arrangement.Center) {
            Txt(f.kicker, 17, color = p.accent)
            Txt(f.big, when { cover -> 96; f.big.length <= 6 -> 88; f.big.length <= 14 -> 48; else -> 38 }, Modifier.padding(top = 8.dp), Heavy, tight = true)
            if (f.said.isNotEmpty()) Txt(f.said, 20, Modifier.padding(top = 12.dp), Medium, p.text, height = 28.sp)
            if (f.bars.isNotEmpty()) Columns(f.bars, Modifier.padding(top = 34.dp), 170.dp)
            f.notes.forEach { s -> Txt(s.what, 15, Modifier.padding(top = 22.dp), color = p.accent); Txt(s.said, 17, Modifier.padding(top = 5.dp), Medium, height = 24.sp) }
        }
    }
}

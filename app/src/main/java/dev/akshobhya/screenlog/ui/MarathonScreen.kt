package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

private val PlanItem.key get() = "$title/$season/$episode"
private fun unkey(k: String) = k.split('/').let { (t, s, e) -> PlanItem(0, 0, t, s.toInt(), e.toInt()) }

/** A time on the evening's own clock; past midnight it says which day. */
private fun late(minute: Int) = hhmm(minute) + when (minute / 1440) { 0 -> ""; 1 -> " the next day"; else -> ", ${minute / 1440} days later" }

/** Several films, episodes or a whole season one after the other. [id] is the plan to change, or 0 for a new one. */
@Composable
fun MarathonScreen(l: Lib, id: Long) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val was = l.plans.firstOrNull { it.id == id }; val old = l.planned[id].orEmpty()
    if (id != 0L && was == null) return Nothing("This plan is gone", "", "Back", Modifier.statusBarsPadding().padding(top = 120.dp)) { ui.back() }
    // Kept as text, so turning the phone doesn't lose what you've put together.
    var saved by rememberSaveable { mutableStateOf(ArrayList(old.map { it.key })) }; val items = remember(saved) { saved.map(::unkey).filter { it.title in l.titles } }
    var day by rememberSaveable { mutableLongStateOf(maxOf(was?.day ?: 0, today.toEpochDay())) }; var minute by rememberSaveable { mutableStateOf(if (was != null) was.minute else soonest()) }
    var gap by rememberSaveable { mutableIntStateOf(was?.gap ?: 10) }; var until by rememberSaveable { mutableStateOf(was?.until) }; var name by rememberSaveable { mutableStateOf(was?.name.orEmpty()) }; var remind by rememberSaveable { mutableStateOf(was?.remind ?: false) }
    var sheet by rememberSaveable { mutableIntStateOf(0) }; var series by rememberSaveable { mutableStateOf<String?>(null) }; var refused by remember { mutableStateOf(false) }
    val ask = remindAsk { ok -> remind = ok; refused = !ok }
    val plan = Plan(id, day, minute, name.trim(), gap, remind, until); val slots = remember(l, items, plan) { l.schedule(plan, items) }; val length = l.span(plan, items); val over = l.over(plan, items)
    val date = LocalDate.ofEpochDay(day); val unknown = slots.count { !it.known }
    val list = rememberLazyListState(); val row = 92.dp; val step = with(LocalDensity.current) { row.toPx() }; val drag = remember { Drag() }
    fun move(key: String, by: Int): Boolean {
        val i = saved.indexOf(key); val j = i + by; if (i < 0 || j !in saved.indices) return false
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset); saved = ArrayList(saved).apply { add(j, removeAt(i)) }; return true
    }
    fun add(more: List<PlanItem>) { saved = ArrayList((saved + more.map { it.key }).distinct()) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Top(if (was == null) "Plan a marathon" else "Your plan")
        LazyColumn(Modifier.weight(1f), list, PaddingValues(bottom = 16.dp)) {
            item(key = "head") {
                Column(Modifier.padding(14.dp, 4.dp, 14.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Fact("Day", if (date == today) "Tonight" else shortDay(date), Modifier.weight(1f)) { sheet = 1 }; Fact("Starts", minute?.let(::hhmm) ?: "Any time", Modifier.weight(1f)) { sheet = 2 } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Fact("Break between", if (gap == 0) "None" else "$gap min", Modifier.weight(1f)) { sheet = 3 }; Fact("Stop by", until?.let(::hhmm) ?: "No limit", Modifier.weight(1f)) { sheet = 4 } }
                    if (items.isNotEmpty()) Card(edge = if ((over ?: 0) > 0) p.accent else p.line) {
                        Txt((if (unknown > 0) "At least " else "") + clock(length), 38, weight = Heavy, tight = true)
                        val start = minute
                        val said = listOfNotNull(if (start != null) "${hhmm(start)} to ${late(start + length)}" else null, if (gap > 0 && items.size > 1) "${clock(gap * (items.size - 1))} of breaks" else null).joinToString(", with ")
                        if (said.isNotEmpty()) Txt(said, 15, Modifier.padding(top = 4.dp), Medium, p.text)
                        if (unknown > 0) Txt(if (unknown == 1) "One title has no length yet, so it counts as 0." else "$unknown titles have no length yet, so they count as 0.", 14, Modifier.padding(top = 6.dp), Medium, p.dim)
                        if (over != null && start != null) Txt(
                            if (over <= 0) "Fits, with ${clock(-over)} to spare" else "Runs ${clock(over)} past ${hhmm(until!!)}. " + (if (start - over >= earliest(date)) "Start by ${hhmm(start - over)} or take something out." else "Take something out."),
                            15, Modifier.padding(top = 8.dp), color = p.accent, height = 21.sp,
                        )
                    }
                }
            }
            if (items.isEmpty()) item(key = "none") { Nothing("What's on the bill?", "Two films make a double feature. You can also add a run of episodes or a whole season.", modifier = Modifier.padding(top = 10.dp)) }
            itemsIndexed(slots, key = { _, s -> s.item.key }) { i, s ->
                val t = l.titles.getValue(s.item.title); val k = s.item.key; val me = drag.held == k
                Row(
                    (if (me) Modifier.zIndex(1f).graphicsLayer { translationY = drag.dy } else Modifier.animateItem()).fillMaxWidth().height(row).background(if (me) p.soft else p.bg.copy(alpha = 0f)).padding(horizontal = 6.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Grip(drag, k, l.name(s.item), step, { move(k, it) })
                    Txt(if (minute != null) hhmm(s.from) else "${i + 1}", 15, Modifier.widthIn(min = 48.dp), Heavy, p.accent, 1, TextAlign.Center)
                    Row(Modifier.weight(1f).tap(shape = RoundedCornerShape(16.dp)) { ui.go("title/none/${t.key}") }.fillMaxHeight(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Art(t, "w185", Modifier.size(46.dp, 62.dp).clip(RoundedCornerShape(13.dp)))
                        Column(Modifier.weight(1f)) {
                            Txt(l.name(s.item), 16, lines = 2)
                            Txt((if (s.known) clock(s.to - s.from) else "Length unknown") + if (gap > 0 && i < slots.lastIndex) ", then a break" else "", 14, Modifier.padding(top = 3.dp), Medium, p.dim, 1)
                        }
                    }
                    IconBtn(Ico.Close, "Take ${l.name(s.item)} out", color = p.dim, size = 44.dp) { saved = ArrayList(saved - k) }
                }
            }
            item(key = "foot") {
                Column(Modifier.padding(14.dp, 10.dp), Arrangement.spacedBy(10.dp)) {
                    BigBtn("Add a film or series", Ico.Plus, Modifier.fillMaxWidth(), solid = items.isEmpty()) { sheet = 5 }
                    if (items.isNotEmpty()) {
                        Field(name, "Name of this plan", "Name it, if you like") { name = it.take(60) }
                        Card { Toggle("Remind me", if (refused) "Notifications are off for The Watcher in Android's settings." else if (minute == null) "At 18:00 on the day" else "30 minutes before it starts", remind) { if (it) ask() else remind = false } }
                    }
                }
            }
        }
        if (items.isNotEmpty()) BigBtn(if (was == null) "Save for ${onDay(date)}" else "Save", Ico.Check, Modifier.padding(14.dp, 8.dp).navigationBarsPadding().fillMaxWidth()) {
            ui.scope.launch {
                val new = ui.repo.savePlan(plan, items)
                ui.undo(if (was == null) "Planned for ${onDay(date)}" else "Plan saved") { if (was == null) ui.repo.deletePlan(plan.copy(id = new), items) else ui.repo.savePlan(was, old) }
            }
            ui.back()
        }
    }
    val close = { sheet = 0 }
    when (sheet) {
        1 -> Sheet("Which day?", close) { DayChips(date) { day = it.toEpochDay(); close() } }
        2 -> Sheet("When does it start?", close) { TimeChips(minute, date) { minute = it; close() } }
        3 -> Sheet("A break between titles?", close) { FlowChips { listOf(0, 5, 10, 15, 20, 30, 45, 60).forEach { m -> Chip(if (m == 0) "None" else "$m min", gap == m) { gap = m; close() } } } }
        4 -> Sheet("When do you have to stop?", close) { TimeChips(until, null, listOf(22 * 60, 23 * 60, 0, 60), "No limit") { until = it; close() } }
        5 -> TitleSheet(l, "Add to the plan", close) { t -> close(); if (t.isFilm) add(listOf(PlanItem(0, 0, t.key))) else series = t.key }
    }
    series?.let { k -> l.titles[k]?.let { t -> MuchSheet(l, t, { series = null }) { add(it); series = null } } }
}

/** Eight in the evening, or the next half hour once that has passed. */
private fun soonest(): Int? = (LocalTime.now().toSecondOfDay() / 60).let { if (it < 20 * 60) 20 * 60 else (it / 30 + 1) * 30 }.takeIf { it < 1440 }
private fun earliest(d: LocalDate) = if (d == LocalDate.now()) LocalTime.now().toSecondOfDay() / 60 else 0

private fun Lib.name(i: PlanItem) = titles[i.title]?.name.orEmpty() + if (i.episode > 0) ", S${i.season} E${i.episode}" else ""

/** How much of a series: what's next for you, or one of its seasons. */
@Composable
private fun MuchSheet(l: Lib, t: Title, close: () -> Unit, pick: (List<PlanItem>) -> Unit) = Sheet("How much of ${t.name}?", close) {
    val ui = LocalUi.current; val today = LocalDate.now(); var problem by remember { mutableStateOf<String?>(null) }
    val eps = airedEpisodes(l.episodes[t.key].orEmpty(), today); val left = unseen(eps, l.seen[t.key].orEmpty(), today)
    LaunchedEffect(eps.isEmpty()) { if (eps.isEmpty()) try { ui.repo.refresh(t.key); problem = "No episodes are out yet." } catch (e: TmdbProblem) { problem = e.message } }
    fun hint(list: List<Episode>) = list.sumOf { it.minutes ?: t.minutes ?: 0 }.let { if (it > 0) clock(it) else null }
    fun take(list: List<Episode>) = pick(list.map { PlanItem(0, 0, t.key, it.season, it.number) })
    if (eps.isEmpty()) Txt(problem ?: "Loading the episodes", 15, Modifier.padding(vertical = 18.dp), Medium, pal.dim)
    LazyColumn(Modifier.weight(1f, fill = false)) {
        val runs = listOf(1, 2, 3, 5).filter { it <= left.size }.map { n -> (if (n == 1) "Next episode, S${left[0].season} E${left[0].number}" else "Next $n episodes") to left.take(n) } +
            eps.groupBy { it.season }.map { (s, list) -> t.seasonName(s) + ", " + (if (list.size == 1) "1 episode" else "${list.size} episodes") to list }
        itemsIndexed(runs) { _, (name, list) -> Choice(name, hint(list), false) { take(list) } }
    }
}

package dev.akshobhya.screenlog.ui

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

fun Ui.toggleFollow(t: Title, was: Follow?, r: Release?) = scope.launch {
    if (was == null) { undo("Following ${t.name}") { repo.unfollow(t.key) }; repo.follow(t, r) } else { repo.unfollow(t.key); undo("No longer following ${t.name}") { repo.followAgain(was) } }
}

/** What's coming out: this week, in the next four months and in the last one. */
@Composable
fun RadarScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val ctx = LocalContext.current
    val radar by ui.repo.radar.collectAsStateWithLifecycle(); var show by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }; var problem by remember { mutableStateOf<TmdbProblem?>(null) }; var asked by remember { mutableIntStateOf(0) }; var off by remember { mutableStateOf(false) }
    LaunchedEffect(asked) { busy = true; try { ui.repo.loadRadar(asked > 0); problem = null } catch (e: TmdbProblem) { problem = e }; busy = false }
    val ask = remindAsk { off = !it }
    val parts = remember(radar, show, today) { soon(radar?.list.orEmpty().filter { show == 0 || it.t.isFilm == (show == 1) }, today) }
    val mine = remember(l, today) { l.follows.values.mapNotNull { f -> l.titles[f.title]?.let { Triple(it, f, l.comesOut(f, today)) } }.sortedBy { (_, _, d) -> if (d == null) Long.MAX_VALUE else if (d >= today) d.toEpochDay() else 1_000_000 - d.toEpochDay() } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "top") {
            Top("Release radar") { if (busy) Txt("Checking", 14, color = p.dim) else if (radar != null) IconBtn(Ico.Again, "Check again", color = p.dim) { asked++ } }
            Chips { listOf("Everything", "Films", "Series", if (mine.isEmpty()) "Following" else "Following ${mine.size}").forEachIndexed { i, n -> Chip(n, show == i) { show = i } } }
        }
        if (off) item(key = "off") {
            Card(Modifier.padding(horizontal = 14.dp)) {
                Txt("You're following it, but notifications are off for The Watcher, so it can't remind you.", 15, weight = Medium, height = 21.sp)
                Chip("Open Android's settings", true, Modifier.padding(top = 12.dp)) { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
            }
        }
        if (show == 3) {
            if (mine.isEmpty()) item(key = "nobody") { Nothing("You don't follow anything yet", "Tap the bell on something that's coming out. You'll get a reminder at 9:00 on the day.", modifier = Modifier.padding(top = 40.dp)) }
            items(mine, key = { it.first.key }) { (t, f, d) ->
                val said = listOfNotNull(if (!t.isFilm) if (d != null && d < today) "Last episode" else "Next episode" else f.how.label, if (!t.isFilm) "original air date" else if (f.sure) "confirmed here" else "estimated").joinToString(", ")
                ReleaseRow(l, t, d, today, said, null, Modifier.animateItem()) {}
            }
        } else {
            val stuck = problem
            if (stuck != null) item(key = "problem") {
                val key = stuck is TmdbProblem.NoKey || stuck is TmdbProblem.BadKey
                if (radar == null) Nothing("Nothing to show yet", stuck.message!!, if (key) "Open Settings" else "Try again", Modifier.padding(top = 30.dp)) { if (key) ui.go("settings") else asked++ }
                else Txt("${stuck.message}. This is the list from ${shortDay(dayOf(radar!!.at, java.time.ZoneId.systemDefault())).lowercase()}.", 14, Modifier.padding(20.dp, 4.dp), Medium, p.dim, height = 20.sp)
            }
            val place = Locale("", radar?.region ?: "").displayCountry
            parts.forEach { (s, list) ->
                item(key = s.name) { Heading(s.label, Modifier.padding(20.dp, 12.dp, 20.dp, 2.dp)) }
                items(list, key = { "${it.t.key}${it.how}" }) { r ->
                    ReleaseRow(l, r.t, date(r.day), today, r.how.label + if (r.how == How.Series) ", original air date" else if (r.sure) ", confirmed for $place" else ", estimated date", r, Modifier.animateItem()) { ask() }
                }
            }
            if (parts.isEmpty() && radar != null) item(key = "quiet") { Nothing("Nothing here right now", "TMDB has no dates for this yet.", modifier = Modifier.padding(top = 30.dp)) }
        }
        if (radar != null) item(key = "credit") { Txt("Dates come from TMDB and can change. An estimated date is the worldwide one, because TMDB has none for your country. Streaming information from JustWatch.", 13, Modifier.padding(20.dp, 10.dp), Medium, p.dim, height = 18.sp) }
    }
}

@Composable
private fun ReleaseRow(l: Lib, t: Title, day: LocalDate?, today: LocalDate, said: String, r: Release?, modifier: Modifier, followed: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val shape = RoundedCornerShape(24.dp); val f = l.follows[t.key]; val listed = l.titles[t.key]?.listedAt
    Row(modifier.padding(horizontal = 14.dp).tap(shape = shape) { ui.scope.launch { ui.repo.remember(t); ui.go("title/none/${t.key}") } }.background(p.surf).border(1.dp, p.line, shape).padding(10.dp, 10.dp, 4.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Art(t, "w185", Modifier.size(58.dp, 82.dp).clip(RoundedCornerShape(15.dp)))
        Column(Modifier.weight(1f)) {
            Txt(day?.let { if (it == today.minusDays(1)) "Yesterday" else if (it.year != today.year) it.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")) else shortDay(it) } ?: "No date yet", 14, weight = Heavy, color = if (day != null && day >= today) p.accent else p.text)
            Txt(t.name, 16, Modifier.padding(top = 3.dp), Heavy, lines = 2)
            Txt(said, 13, Modifier.padding(top = 3.dp), Medium, p.dim, 2)
            val on = t.watchOn.split('|').filter { it.isNotEmpty() }
            if (on.isNotEmpty()) Txt("On " + on.take(2).joinToString(" and "), 13, Modifier.padding(top = 3.dp), color = p.text, lines = 1)
        }
        // Following is for what's still to come, and for series with more episodes.
        if (f != null || !t.isFilm || day == null || day >= today) MarkBtn(Ico.Bell, if (f != null) "Stop following ${t.name}" else "Follow ${t.name}", f != null, size = 44.dp) { ui.toggleFollow(t, f, r); if (f == null) followed() }
        MarkBtn(Ico.Mark, if (listed != null) "Take ${t.name} off To watch" else "Put ${t.name} on To watch", listed != null, size = 44.dp) { ui.toggleList(t, listed) }
    }
}

package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.akshobhya.screenlog.data.*
import java.time.ZoneId

/** Your best-scored genres as rings. */
@Composable
fun TopGenres(best: List<Group>, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) {
    best.take(4).forEach { g ->
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(74.dp).ring((g.average!! / 10).toFloat(), 6.dp), Alignment.Center) { Txt(oneDecimal(g.average), 20, weight = Heavy) }
            Txt(g.name, 14, Modifier.padding(top = 9.dp), lines = 2, align = TextAlign.Center); Txt("${g.scored} scored", 12, Modifier.padding(top = 3.dp), Medium, pal.dim)
        }
    }
    repeat(4 - best.size.coerceAtMost(4)) { Spacer(Modifier.weight(1f)) }
}

@Composable
fun TasteScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val m = l.map; val now = remember { System.currentTimeMillis() }
    var often by rememberSaveable { mutableStateOf(false) }; var actors by rememberSaveable { mutableStateOf(false) }
    val loved = remember(m) { m.favourites(m.genres) }; val watched = remember(m) { m.mostWatched(m.genres) }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Top("Taste map") }
        if (l.viewings.isEmpty()) return@LazyColumn item { Nothing("Your map starts with one film", "Mark what you've seen and score it. Everything here comes from your own history.", "Find something", Modifier.padding(top = 60.dp)) { ui.go("search") } }
        item {
            Card(Modifier.padding(horizontal = 14.dp)) {
                Row {
                    m.average?.let { (a, n) -> Column(Modifier.weight(1f)) { Txt(oneDecimal(a), 34, weight = Heavy, color = p.accent); Txt("average of $n ${if (n == 1) "score" else "scores"}", 14, Modifier.padding(top = 3.dp), Medium, p.dim) } }
                    val all = (m.films + m.series).coerceAtLeast(1); val more = if (m.films >= m.series) "films" to m.films else "series" to m.series
                    Column(Modifier.weight(1f)) { Txt("${more.second * 100L / all}%", 34, weight = Heavy, color = p.accent); Txt("of your time goes to ${more.first}", 14, Modifier.padding(top = 3.dp), Medium, p.dim) }
                }
                // Liking and watching a lot are different things: say so only when both are known.
                val a = loved.firstOrNull(); val b = watched.firstOrNull()
                if (a != null && b != null) Txt(if (a.name == b.name) "${a.name} is both what you score highest and what you watch most." else "You score ${a.name.lowercase()} highest, but spend the most time on ${b.name.lowercase()}.", 15, Modifier.padding(top = 14.dp), Medium, p.text, height = 21.sp)
            }
        }
        item {
            Card(Modifier.padding(horizontal = 14.dp)) {
                Heading("Genres", size = 18)
                Switch(listOf("Scored highest", "Watched most"), if (often) 1 else 0, Modifier.padding(top = 12.dp, bottom = 8.dp)) { often = it == 1 }
                if (often) watched.take(8).forEach { Meter(it.name, clock(it.minutes), titles(it.titles), it.minutes / watched[0].minutes.coerceAtLeast(1).toFloat()) }
                else if (loved.isEmpty()) Few("Score $ENOUGH titles of the same genre and it shows up here.") else loved.take(8).forEach { Meter(it.name, oneDecimal(it.average!!), "${it.scored} scored", (it.average / 10).toFloat()) }
            }
        }
        val fresh = m.fresh(now); val rare = m.rare(l.seen.size)
        if (fresh.isNotEmpty() || rare.isNotEmpty()) item {
            Card(Modifier.padding(horizontal = 14.dp)) {
                if (fresh.isNotEmpty()) { Heading("New to you in the last 3 months", size = 17); Txt(fresh.joinToString(", ") { it.name }, 15, Modifier.padding(top = 8.dp), Medium, p.text, height = 21.sp) }
                if (rare.isNotEmpty()) { Heading("Only once so far", Modifier.padding(top = if (fresh.isEmpty()) 0.dp else 16.dp), 17); Txt(rare.joinToString(", ") { it.name }, 15, Modifier.padding(top = 8.dp), Medium, p.text, height = 21.sp) }
            }
        }
        item {
            Card(Modifier.padding(horizontal = 14.dp)) {
                Heading("People", size = 18)
                Switch(listOf("Directors", "Actors"), if (actors) 1 else 0, Modifier.padding(top = 12.dp, bottom = 8.dp)) { actors = it == 1 }
                if (actors) {
                    val top = remember(m) { m.actors.filter { it.titles >= 2 }.sortedWith(compareByDescending<Group> { it.titles }.thenByDescending { it.average ?: 0.0 }).take(8) }
                    if (top.isEmpty()) Few("Actors you see in two titles or more show up here.") else top.forEach { Meter(it.name, "${it.titles}", if (it.scored > 0) "scored ${oneDecimal(it.average!!)}" else "titles", it.titles / top[0].titles.toFloat()) }
                } else {
                    val top = remember(m) { m.favourites(m.directors, 2).take(6) }
                    if (top.isEmpty()) Few("Score two films by the same director and they show up here.")
                    top.forEach { g ->
                        Meter(g.name, oneDecimal(g.average!!), "${g.scored} films scored", (g.average / 10).toFloat())
                        Row(Modifier.padding(top = 2.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp)) { g.best.take(4).forEach { t -> Small(t, l.score(t.key)?.let(::oneDecimal)) } }
                    }
                }
            }
        }
        if (m.decades.count { it.titles > 0 } > 1) item {
            Card(Modifier.padding(horizontal = 14.dp)) {
                val d = m.decades.filter { it.titles > 0 }.takeLast(8); val best = m.favourites(d).firstOrNull()
                Heading("Release decades", size = 18)
                Columns(d.map { Triple(it.name.takeLast(3), it.titles.toFloat(), titles(it.titles)) }, Modifier.padding(top = 14.dp))
                if (best != null) Txt("You score the ${best.name} highest: ${oneDecimal(best.average!!)} from ${best.scored} titles.", 15, Modifier.padding(top = 12.dp), Medium, p.text, height = 21.sp)
            }
        }
        val top = l.titles.values.filter { it.isFilm }.mapNotNull { t -> l.score(t.key)?.let { t to it } }.sortedByDescending { it.second }.take(10)
        if (top.isNotEmpty()) item {
            Heading("Your highest-rated films", Modifier.padding(20.dp, 10.dp, 20.dp, 12.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(top, key = { it.first.key }) { (t, s) -> Poster(t, "none", Modifier.size(112.dp, 164.dp), t.year, oneDecimal(s)) } }
        }
    }
}

@Composable private fun Few(text: String) = Txt(text, 15, Modifier.padding(vertical = 10.dp), Medium, pal.dim, height = 21.sp)

@Composable
fun Small(t: Title, sub: String?) {
    val ui = LocalUi.current; val shape = RoundedCornerShape(14.dp)
    Column(Modifier.width(62.dp).tap(listOfNotNull(t.name, sub).joinToString(", "), shape) { ui.go("title/none/${t.key}") }, horizontalAlignment = Alignment.CenterHorizontally) {
        Art(t, "w185", Modifier.size(62.dp, 84.dp).clip(shape).border(1.dp, pal.line, shape)); if (sub != null) Txt(sub, 13, Modifier.padding(top = 5.dp), color = pal.accent, lines = 1)
    }
}

@Composable
fun RewatchScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val now = remember { System.currentTimeMillis() }; var by by rememberSaveable { mutableIntStateOf(0) }
    val all = remember(l) { l.rewatched() }; val due = remember(l) { l.dueAgain(now) }
    val shown = when (by) { 1 -> all.sortedByDescending { it.times }; 2 -> all.filter { it.scores.isNotEmpty() }.sortedByDescending { it.scores.last().second }; else -> all }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Top("Rewatches") { if (all.isNotEmpty()) Txt(titles(all.size), 14, color = p.dim) } }
        if (all.isEmpty() && due.isEmpty()) item { Nothing("No rewatches yet", "When you watch something again, each viewing keeps its own date, score, mood and note, and you see here how your scores changed.", modifier = Modifier.padding(top = 60.dp)) }
        if (due.isNotEmpty()) item {
            Heading("Due for another viewing", Modifier.padding(20.dp, 6.dp, 20.dp, 4.dp), 18); Txt("You scored these 8 or more, and it's been over a year", 14, Modifier.padding(20.dp, 0.dp, 20.dp, 12.dp), Medium, p.dim)
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(due.take(20), key = { it.first.key }) { (t, at) -> Poster(t, "none", Modifier.size(112.dp, 164.dp), monthName(at), l.score(t.key)?.let(::oneDecimal)) } }
        }
        if (all.isNotEmpty()) item { Chips { listOf("Latest", "Most often", "Scored highest").forEachIndexed { i, n -> Chip(n, by == i) { by = i } } } }
        items(shown, key = { it.t.key }) { a ->
            Card(Modifier.padding(horizontal = 14.dp).animateItem()) {
                Row(Modifier.tap("Open ${a.t.name}", RoundedCornerShape(18.dp)) { ui.go("title/none/${a.t.key}") }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Art(a.t, "w185", Modifier.size(56.dp, 74.dp).clip(RoundedCornerShape(16.dp)))
                    Column(Modifier.weight(1f)) {
                        Txt(a.t.name, 17, weight = Heavy, lines = 2)
                        Txt(if (a.t.isFilm) "Watched ${a.times} times" else if (a.times == 1) "1 episode again" else "${a.times} episodes again", 14, Modifier.padding(top = 4.dp), color = p.accent)
                        Txt("Last again " + dayName(dayOf(a.last, ZoneId.systemDefault())).replaceFirstChar { if (it == 'T' || it == 'Y') it.lowercase() else it.toString() }, 14, Modifier.padding(top = 3.dp), Medium, p.dim)
                    }
                    a.scores.lastOrNull()?.let { Txt(oneDecimal(it.second), 24, weight = Heavy, color = p.accent) }
                }
                if (a.scores.size > 1) ScoreLine(a.scores, Modifier.padding(top = 14.dp))
            }
        }
    }
}

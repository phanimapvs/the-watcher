package dev.akshobhya.screenlog.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** Your best-scored genres as rings. */
@Composable
fun TopGenres(best: List<Group>, modifier: Modifier = Modifier, open: ((Group) -> Unit)? = null) = Row(modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) {
    best.take(4).forEach { g ->
        Column(Modifier.weight(1f).then(if (open != null) Modifier.tap(shape = RoundedCornerShape(16.dp)) { open(g) } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.widthIn(max = 74.dp).fillMaxWidth().aspectRatio(1f).ring((g.average!! / 10).toFloat(), 6.dp), Alignment.Center) { Txt(oneDecimal(g.average), 20, weight = Heavy) }
            Txt(g.name, 14, Modifier.padding(top = 9.dp), lines = 2, align = TextAlign.Center); Txt("${g.scored} scored", 12, Modifier.padding(top = 3.dp), Medium, pal.dim)
        }
    }
    repeat(4 - best.size.coerceAtMost(4)) { Spacer(Modifier.weight(1f)) }
}

/** Cinema DNA for these viewings, worked out away from the screen's own thread. Null until it's known for the first time. */
@Composable
private fun dna(l: Lib, f: Filter): TasteMap? = produceState(l.maps[f], l, f) { value = withContext(Dispatchers.Default) { l.dna(f).ready() } }.value

/** The titles behind a number. */
private fun Ui.facts(m: TasteMap, name: String, titles: List<Title>) { if (titles.isNotEmpty()) go("facts/${m.f}/${Uri.encode(name)}/${titles.joinToString(",") { it.key }}") }
private fun Ui.person(m: TasteMap, g: Group) = if (g.id.isNotEmpty()) go("person/${g.id}") else facts(m, g.name, g.all)

private val PARTS = listOf("Overview", "Genres and people", "Your scores", "Discover", "Evolution")

@Composable
fun TasteScreen(l: Lib, start: Int = 0) {
    val ui = LocalUi.current; var part by rememberSaveable { mutableIntStateOf(start) }; var said by rememberSaveable { mutableStateOf("${Filter()}") }; val f = Filter.of(said); var dates by remember { mutableStateOf(false) }
    val m = dna(l, if (part < 3) f else Filter()); val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), list, contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "top") {
            Top("Cinema DNA")
            if (l.viewings.isEmpty() && l.map.scored.isEmpty()) return@item Nothing("Your DNA starts with one film", "Mark what you've seen and score it. Everything here comes from your own history.", "Find something", Modifier.padding(top = 60.dp)) { ui.go("search") }
            val bar = rememberScrollState(); LaunchedEffect(part, bar.maxValue) { if (bar.maxValue in 1 until Int.MAX_VALUE) bar.animateScrollTo(bar.maxValue * part / PARTS.lastIndex) }
            Switch(PARTS, part, Modifier.horizontalScroll(bar).padding(horizontal = 14.dp)) { part = it; list.requestScrollToItem(0) }
            if (part < 3) Row(Modifier.horizontalScroll(rememberScrollState()).padding(14.dp, 12.dp, 14.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
                listOf("Everything", "Films", "Series").forEachIndexed { i, n -> Chip(n, f.kind == i) { said = "${f.copy(kind = i)}" } }
                Chip(if (f.from == null) "Any date" else "${short(f.from)} to ${short(f.to!!)}", f.from != null) { dates = true }
            }
        }
        if (l.viewings.isEmpty() && l.map.scored.isEmpty() || m == null) return@LazyColumn
        if (part < 3 && m.watched.isEmpty() && m.scored.isEmpty()) return@LazyColumn item(key = "none") { Nothing("Nothing watched here", "No viewing on record fits these filters.") }
        when (part) { 0 -> overview(l, m, ui); 1 -> genresAndPeople(l, m, ui); 2 -> scores(m, ui); 3 -> discover(l, m, ui); else -> item(key = "evolution") { Evolution(l) } }
    }
    if (dates) Dates(f, { dates = false }) { said = "$it" }
}
private fun short(day: Long) = LocalDate.ofEpochDay(day).format(DAY_MONTH_YEAR)

@Composable
private fun Dates(f: Filter, close: () -> Unit, set: (Filter) -> Unit) = Sheet("Which dates", close) {
    val now = LocalDate.now(); val y = now.year
    listOf("Any date" to null, "Last 12 months" to (now.minusYears(1).plusDays(1) to now), "$y" to (LocalDate.of(y, 1, 1) to LocalDate.of(y, 12, 31)), "${y - 1}" to (LocalDate.of(y - 1, 1, 1) to LocalDate.of(y - 1, 12, 31))).forEach { (n, d) ->
        val x = f.copy(from = d?.first?.toEpochDay(), to = d?.second?.toEpochDay()); Choice(n, null, x == f) { set(x); close() }
    }
    val a = LocalDate.ofEpochDay(f.from ?: now.minusMonths(6).toEpochDay()); val b = LocalDate.ofEpochDay(f.to ?: now.toEpochDay())
    fun own(from: LocalDate, to: LocalDate) = set(f.copy(from = minOf(from, to).toEpochDay(), to = maxOf(from, to).toEpochDay()))
    Row(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { DateChip(a) { own(it, b) }; Txt("to", 15, color = pal.dim); DateChip(b) { own(a, it) } }
}

private fun LazyListScope.card(key: String, content: @Composable ColumnScope.() -> Unit) = item(key = key) { Card(Modifier.padding(horizontal = 14.dp), content = content) }
@Composable private fun Say(text: String, modifier: Modifier = Modifier) = Txt(text, 14, modifier.padding(top = 6.dp), Medium, pal.dim, height = 20.sp)

private fun LazyListScope.overview(l: Lib, m: TasteMap, ui: Ui) {
    val loved = m.favourites(m.genres); val most = m.often(m.genres).firstOrNull()
    card("summary") {
        val p = pal
        m.summary().forEach { Txt(it, 19, Modifier.padding(bottom = 10.dp), Medium, height = 27.sp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i -> Box(Modifier.padding(end = 4.dp).size(22.dp, 7.dp).background(if (i <= m.sure.ordinal) p.accent else p.track, CircleShape)) }
            Txt(m.sure.label, 15, Modifier.padding(start = 6.dp), color = p.accent)
        }
        Say(when (m.sure) { Sure.Limited -> "From ${m.scored.size} scored titles. At 10 the picture starts to form."; Sure.Emerging -> "From ${m.scored.size} scored titles. It counts as established from 25, with 10 in one genre."; else -> "From ${m.scored.size} scored titles. Each genre and person below has its own label." })
    }
    item(key = "facts") {
        Column(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) {
            val (films, series) = m.scored.map { it.first }.partition { it.isFilm }
            @Composable fun RowScope.f(n: String, v: String, t: List<Title>, page: String = n) = Fact(n, v, Modifier.weight(1f), if (t.isEmpty()) null else ({ ui.facts(m, page, t) }))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { f("Titles scored", "${m.scored.size}", films + series); f("Average", m.mean?.let(::oneDecimal) ?: "–", films + series) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { f("Films scored", "${films.size}", films); f("Series scored", "${series.size}", series) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { f("Most watched", most?.name ?: "–", most?.seen.orEmpty(), most?.name.orEmpty()); f("Rated highest", loved.firstOrNull()?.name ?: "Not yet known", loved.firstOrNull()?.all.orEmpty(), loved.firstOrNull()?.name.orEmpty()) }
        }
    }
    if (loved.isNotEmpty()) item(key = "loved") { Heading("Genres you rate highest", Modifier.padding(20.dp, 10.dp, 20.dp, 14.dp)); TopGenres(loved) { ui.facts(m, it.name, it.all) } }
    val people = listOf(Role.Director, Role.Actor, Role.Composer).associateWith { m.favourites(m.people(it), 2).take(3) }.filterValues { it.isNotEmpty() }
    if (people.isNotEmpty()) card("people") {
        Heading("People whose work you rate highest", size = 18); Say("Your scores for their titles, not a judgement of the person. The order also weighs how many titles are behind it.", Modifier.padding(bottom = 4.dp))
        people.forEach { (role, g) -> Txt(role.many, 14, Modifier.padding(top = 12.dp), color = pal.accent); g.forEach { Meter(it.name, oneDecimal(it.average!!), "${it.scored} scored, ${it.sure.label.lowercase()}", (it.average / 10).toFloat()) { ui.person(m, it) } } }
    }
    if (m.minutes > 0) card("time") {
        val films = m.filmMinutes * 100L / m.minutes
        Heading("Where your time goes", size = 18); Meter("Films", "$films%", clock(m.filmMinutes), films / 100f); Meter("Series", "${100 - films}%", clock(m.minutes - m.filmMinutes), (100 - films) / 100f)
    }
    val top = m.scored.filter { it.first.isFilm }.take(10)
    if (top.isNotEmpty()) item(key = "best") {
        Heading("Your highest-rated films", Modifier.padding(20.dp, 10.dp, 20.dp, 12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(top, key = { it.first.key }) { (t, s) -> Poster(t, "none", Modifier.size(112.dp, 164.dp), t.year, oneDecimal(s)) } }
    }
}

private fun LazyListScope.genresAndPeople(l: Lib, m: TasteMap, ui: Ui) {
    card("genres") {
        var often by rememberSaveable { mutableStateOf(false) }; val loved = remember(m) { m.favourites(m.genres) }; val watched = remember(m) { m.often(m.genres) }
        Heading("Genres", size = 18)
        Switch(listOf("Rated highest", "Watched most"), if (often) 1 else 0, Modifier.padding(top = 12.dp)) { often = it == 1 }
        Say(if (often) "The share of your ${titles(m.watched.size)} with each genre. A title counts for each of its genres, so these add up to more than 100%." else "Shown with your plain average. The order also weighs how many titles are behind it, so three tens don't beat twenty nines.", Modifier.padding(bottom = 6.dp))
        if (often) watched.take(10).forEach { Meter(it.name, "${m.share(it.titles)}%", "${titles(it.titles)}, ${clock(it.minutes)}", it.titles / m.watched.size.toFloat()) { ui.facts(m, it.name, it.seen) } }
        else if (loved.isEmpty()) Few("Score $ENOUGH titles of the same genre and it shows up here.") else loved.take(10).forEach { Meter(it.name, oneDecimal(it.average!!), "${it.scored} scored, ${it.sure.label.lowercase()}", (it.average / 10).toFloat()) { ui.facts(m, it.name, it.all) } }
    }
    val fresh = m.fresh(System.currentTimeMillis()); val rare = m.rare()
    if (fresh.isNotEmpty() || rare.isNotEmpty()) card("new") {
        if (fresh.isNotEmpty()) { Heading("New to you in the last 3 months", size = 17); Txt(fresh.joinToString(", ") { it.name }, 15, Modifier.padding(top = 8.dp), Medium, pal.text, height = 21.sp) }
        if (rare.isNotEmpty()) { Heading("Only once so far", Modifier.padding(top = if (fresh.isEmpty()) 0.dp else 16.dp), 17); Txt(rare.joinToString(", ") { it.name }, 15, Modifier.padding(top = 8.dp), Medium, pal.text, height = 21.sp) }
    }
    card("people") {
        var role by rememberSaveable { mutableStateOf(Role.Director) }; var by by rememberSaveable { mutableIntStateOf(0) }; val roles = listOf(Role.Director, Role.Actor, Role.Composer); val today = LocalDate.now()
        val g = m.people(role); val films = when (role) { Role.Director -> "films they directed"; Role.Actor -> "films and series they're in"; else -> "films and series they wrote the music for" }
        val left = remember(m, role) { if (role != Role.Director) emptyMap() else g.associate { it.name to l.unseenBy(it.id, role, today) }.filterValues { it.isNotEmpty() } }
        val views = listOf("Rated highest", "Watched most", "New to you") + if (role == Role.Director) listOf("Films left to see") else emptyList(); val on = by.coerceAtMost(views.lastIndex)
        Heading("People", size = 18)
        Switch(roles.map { it.many }, roles.indexOf(role), Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState())) { role = roles[it]; by = 0 }
        Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { views.forEachIndexed { i, n -> Chip(n, on == i) { by = i } } }
        Say("These are your scores for $films. Tap a name for their page.", Modifier.padding(bottom = 4.dp))
        val shown = remember(m, role, on) { when (on) { 0 -> m.favourites(g, 2); 1 -> m.often(g).filter { it.titles >= 2 }; 2 -> m.fresh(System.currentTimeMillis(), g); else -> g.filter { it.name in left }.sortedByDescending { it.adjusted ?: 0.0 } }.take(8) }
        if (shown.isEmpty()) Few(if (role == Role.Composer && g.isEmpty()) "No composer is on record for what you've watched yet. Opening a title's page loads its people." else when (on) { 0 -> "Score two titles by the same person and they show up here."; 1 -> "People you see in two titles or more show up here."; 2 -> "Nobody new in the last 3 months."; else -> "No unseen films by directors you know are on the phone. Opening a director's page loads all their films." })
        shown.forEach { x ->
            val score = x.average?.let(::oneDecimal); val n = left[x.name].orEmpty()
            if (on == 1) Meter(x.name, "${x.titles}", if (score == null) "titles watched" else "scored $score", x.titles / shown[0].titles.toFloat()) { ui.person(m, x) }
            else Meter(x.name, score ?: "–", if (on == 3) "${n.size} left to see" else if (x.scored == 0) "${titles(x.titles)} watched" else "${x.scored} scored, ${x.sure.label.lowercase()}", ((x.average ?: 0.0) / 10).toFloat()) { ui.person(m, x) }
            Row(Modifier.padding(top = 2.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp)) { (if (on == 3) n else x.all).take(4).forEach { t -> Small(t, m.score(t.key)?.let(::oneDecimal) ?: t.year) } }
        }
    }
    val known = m.watched.count { it.keywords != null }
    card("themes") {
        Heading("Stories you come back to", size = 18); Say("From TMDB's keywords, known for $known of your ${titles(m.watched.size)}.", Modifier.padding(bottom = 4.dp))
        if (m.themes.isEmpty()) Few("A subject shows up here once $ENOUGH of your titles share it." + if (known < m.watched.size) " Keywords for older titles load a few at a time while you're online." else "")
        m.themes.take(8).forEach { Meter(it.name.replaceFirstChar { c -> c.uppercase() }, "${it.titles}", if (it.scored < ENOUGH) "titles" else "scored ${oneDecimal(it.average!!)}", it.titles / m.themes[0].titles.toFloat()) { ui.facts(m, it.name, it.all) } }
    }
}

private fun LazyListScope.scores(m: TasteMap, ui: Ui) {
    if (m.scored.isEmpty()) return item(key = "none") { Nothing("No scores yet", "Score something you've watched and your habits show up here. A title without a score is never counted as zero.") }
    item(key = "numbers") {
        val all = m.scored.map { it.first }
        Column(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Fact("Average", oneDecimal(m.mean!!), Modifier.weight(1f)) { ui.facts(m, "Average", all) }; Fact("Median", oneDecimal(m.median!!), Modifier.weight(1f)) { ui.facts(m, "Median", all) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val usual = m.usual; Fact("Most used", when { usual.isEmpty() -> "No repeats yet"; usual.size > 2 -> "Several"; else -> usual.joinToString(" and ") }, Modifier.weight(1f), if (usual.isEmpty()) null else ({ ui.facts(m, "Most used", m.scored.filter { oneDecimal(it.second) in usual }.map { it.first }) }))
                Fact("Scores given", "${m.given} in all", Modifier.weight(1f))
            }
            Say("The first three use one current score for each of your ${m.scored.size} scored titles. For a series that is your own score for it, or else its episodes' average.", Modifier.padding(horizontal = 6.dp))
        }
    }
    card("spread") {
        val s = remember(m) { m.spread() }
        Heading("How your scores spread", size = 18); Say("Rounded to whole numbers. Tap a bar for its titles.")
        Columns(s.mapIndexed { i, t -> Triple("$i", t.size.toFloat(), if (t.isEmpty()) "" else "${t.size}") }, Modifier.padding(top = 14.dp), say = true) { ui.facts(m, "Scored about $it", s[it]) }
    }
    if (m.f.kind == 0) card("kinds") {
        Heading("Films and series", size = 18)
        listOf("Films" to true, "Series" to false).forEach { (n, film) ->
            val x = m.scored.filter { it.first.isFilm == film }; val a = if (x.isEmpty()) null else x.map { it.second }.average()
            Meter(n, a?.let(::oneDecimal) ?: "–", if (x.isEmpty()) "none scored" else "${x.size} scored, ${sureOf(x.size).label.lowercase()}", ((a ?: 0.0) / 10).toFloat(), onClick = if (x.isEmpty()) null else ({ ui.facts(m, n, x.map { it.first }) }))
        }
    }
    card("trend") {
        Heading("Over time", size = 18); Say("Your average for what you watched then, with the score you gave at the time, also if you scored it again later.")
        if (m.trend.size < 2) Few("This needs scores from two different months.") else Columns(m.trend.map { Triple(it.name, it.average.toFloat(), oneDecimal(it.average)) }, Modifier.padding(top = 14.dp), say = true) { ui.facts(m, "Watched in ${m.trend[it].name}", m.trend[it].titles) }
    }
}

private fun LazyListScope.discover(l: Lib, m: TasteMap, ui: Ui) {
    if (m.watched.size < 5) return item(key = "none") { Nothing("A little early", "With ${titles(m.watched.size).lowercase()} watched, nearly everything is still new to you. This opens at 5.") }
    item(key = "note") { Say("What your own history has little or nothing of. It only knows what you've recorded here, and little recorded doesn't mean you dislike it.", Modifier.padding(horizontal = 20.dp)) }
    @Composable fun Zones(a: Area) {
        val z = remember(l) { l.zones(a, LocalDate.now()) }; var all by rememberSaveable { mutableStateOf(false) }
        if (z.isEmpty()) Few("You've been everywhere on this list.")
        (if (all) z else z.take(4)).forEach { x -> Go(x.name, x.said) { ui.go("zone/${x.area}/${Uri.encode(x.id)}") } }
        if (z.size > 4) Chip(if (all) "Show fewer" else "Show all ${z.size}", false, Modifier.padding(top = 6.dp)) { all = !all }
    }
    card("genres") { Heading("Genres", size = 18); Zones(Area.Genre) }
    card("directors") {
        val once = remember(m) { m.directors.filter { it.titles == 1 && (it.average ?: 0.0) >= (m.mean ?: 10.0) }.sortedByDescending { it.average }.take(4) }; val new = remember(l) { l.newDirectors(LocalDate.now()).take(4) }
        Heading("Directors", size = 18)
        if (once.isEmpty() && new.isEmpty()) Few("Directors you've met once and liked show up here, and new ones with films on the phone in genres you like.")
        if (once.isNotEmpty()) { Txt("Met once, and scored at least your average", 14, Modifier.padding(top = 10.dp), color = pal.accent); once.forEach { x -> Go(x.name, "${x.all[0].name}, ${oneDecimal(x.average!!)}") { ui.person(m, x) } } }
        if (new.isNotEmpty()) { Txt("New to you, in genres you like", 14, Modifier.padding(top = 10.dp), color = pal.accent); new.forEach { (d, t) -> Go(d.name, t.take(2).joinToString(", ") { it.name }) { ui.go("person/${d.id}") } } }
    }
    card("decades") {
        val d = m.decades.filter { it.titles > 0 }.takeLast(8); val best = m.favourites(d).firstOrNull()
        Heading("Release decades", size = 18)
        Columns(d.map { Triple(it.name.takeLast(3), it.titles.toFloat(), "${it.titles}") }, Modifier.padding(top = 14.dp, bottom = 6.dp), say = true) { ui.facts(m, d[it].name, d[it].all) }
        if (best != null) Txt("You rate the ${best.name} highest: ${oneDecimal(best.average!!)} from ${best.scored} titles.", 15, Modifier.padding(vertical = 8.dp), Medium, pal.text, height = 21.sp)
        Zones(Area.Decade)
    }
    card("languages") {
        val unknown = m.watched.count { it.language.isNullOrEmpty() }; val top = m.often(m.languages).take(4)
        Heading("Original languages", size = 18)
        top.forEach { Meter(it.name, "${m.share(it.titles)}%", titles(it.titles), it.titles / m.watched.size.toFloat()) { ui.facts(m, it.name, it.all) } }
        if (unknown > 0) Say("Not known yet for ${titles(unknown)}, so they aren't counted below.")
        Zones(Area.Language)
    }
}

@Composable
private fun Go(name: String, hint: String, open: () -> Unit) = Row(Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(16.dp), onClick = open).heightIn(min = 58.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Txt(name, 16, lines = 1); Txt(hint, 14, Modifier.padding(top = 3.dp), Medium, pal.dim, 1) }; Icon(Ico.Go, pal.dim, 20.dp)
}

/** What's behind a number: the titles, and the same figures for just these. */
@Composable
fun FactsScreen(l: Lib, f: Filter, name: String, keys: List<String>) {
    val p = pal; val m = dna(l, f); val g = remember(m, keys) { m?.of(keys.toSet(), name) }
    val left = remember(l, keys) { keys.mapNotNull(l.titles::get) }.filter { t -> g == null || g.all.none { it.key == t.key } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item(key = "top") { Top(name.replaceFirstChar { it.uppercase() }) }
        if (m == null) return@LazyColumn
        if (g != null) item(key = "card") {
            Card(Modifier.padding(14.dp, 0.dp, 14.dp, 10.dp)) {
                Row { listOfNotNull("${g.titles}" to "watched", "${g.scored}" to "scored", g.average?.let { oneDecimal(it) to "average" }, g.adjusted?.let { oneDecimal(it) to "for ranking" }).forEach { (a, b) -> Column(Modifier.weight(1f)) { Txt(a, 25, weight = Heavy, color = p.accent); Txt(b, 13, Modifier.padding(top = 4.dp), Medium, p.dim, 2) } } }
                if (g.scored > 0) {
                    Columns(m.spread(keys.toSet()).mapIndexed { i, t -> Triple("$i", t.size.toFloat(), if (t.isEmpty()) "" else "${t.size}") }, Modifier.padding(top = 18.dp), 60.dp, true)
                    Say("${g.sure.label}. ${if (g.titles > 0) "${m.share(g.titles)}% of the ${titles(m.watched.size)} you watched. " else ""}The number for ranking mixes in $PRIOR_SAID of your overall average, ${oneDecimal(m.mean!!)}, so a few scores can't outrank many.")
                }
                if (f != Filter()) Say("Only " + listOfNotNull(when (f.kind) { 1 -> "films"; 2 -> "series"; else -> null }, f.from?.let { "viewings from ${short(it)} to ${short(f.to!!)}" }).joinToString(", ") + ".")
            }
        }
        items(g?.all.orEmpty().chunked(3), key = { it[0].key }) { three -> Row(Modifier.padding(14.dp, 5.dp), Arrangement.spacedBy(10.dp)) { three.forEach { t -> Poster(t, "none", Modifier.weight(1f).height(172.dp), t.year, m.score(t.key)?.let(::oneDecimal)) }; repeat(3 - three.size) { Spacer(Modifier.weight(1f)) } } }
        if (left.isNotEmpty()) { item(key = "left") { Heading("Not watched", Modifier.padding(20.dp, 14.dp, 20.dp, 6.dp), 18) }; items(left.chunked(3), key = { it[0].key }) { Three(l, it) } }
        if (g == null && left.isEmpty()) item(key = "none") { Nothing("Nothing left here", "These titles are no longer in your history.") }
    }
}
private val PRIOR_SAID = "${PRIOR.toInt()} scores"

/** Something to start with in a zone. Opening this page is what asks TMDB. */
@Composable
fun ZoneScreen(l: Lib, area: Area, id: String) {
    val ui = LocalUi.current; val z = remember(l) { l.zone(area, id) }; var again by remember { mutableIntStateOf(0) }
    var got by remember { mutableStateOf<List<Pair<Title, String>>?>(null) }; var problem by remember { mutableStateOf<TmdbProblem?>(null) }
    LaunchedEffect(again) { problem = null; try { got = ui.repo.explore(l, z) } catch (e: TmdbProblem) { got = withContext(Dispatchers.Default) { l.suggest(z, l.titles.values, LocalDate.now()) }; problem = e } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "top") { Top(z.name); Say("${z.said}. " + if (got == null) "Looking for somewhere to start." else if (got!!.isEmpty()) "" else "Somewhere to start, from what you like and a little beyond it:", Modifier.padding(horizontal = 20.dp)) }
        problem?.let { e -> item(key = "problem") { Stuck(e) { again++ } } }
        items(got.orEmpty(), key = { it.first.key }) { (t, why) -> Box(Modifier.padding(horizontal = 14.dp)) { Idea(l, Shown(t, why), true) } }
        if (got?.isEmpty() == true) item(key = "none") { Nothing("No suggestions right now", if (problem == null) "TMDB has no well-liked film here that you haven't seen." else "Nothing on the phone fits yet.") }
        if (z.seen.isNotEmpty()) { item(key = "seen") { Heading("What you've watched", Modifier.padding(20.dp, 10.dp, 20.dp, 0.dp), 18) }; items(z.seen.chunked(3), key = { "s" + it[0].key }) { Three(l, it) } }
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

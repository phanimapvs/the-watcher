package dev.akshobhya.screenlog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun TitleScreen(l: Lib, key: String, from: String) {
    val ui = LocalUi.current
    var problem by remember { mutableStateOf<TmdbProblem?>(null) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(key, again) { problem = null; try { ui.repo.refresh(key) } catch (e: TmdbProblem) { problem = e } }
    val t = l.titles[key] ?: return Column(Modifier.statusBarsPadding()) { IconBtn(Ico.Back, "Back", Modifier.padding(6.dp)) { ui.back() }; problem?.let { ProblemCard(it) { again++ } } }
    if (t.isFilm) FilmPage(l, t, from, problem) { again++ } else SeriesPage(l, t, from, problem) { again++ }
}

@Composable
private fun Hero(t: Title, from: String, height: Int, sub: String, score: Double?) {
    val p = pal
    Box(Modifier.fillMaxWidth().height(height.dp)) {
        Art(t, "w780", Modifier.fillMaxSize().melt(p.bg), wide = true, shared = from.takeIf { it != "none" })
        Row(Modifier.align(Alignment.BottomStart).padding(20.dp, 0.dp), Arrangement.spacedBy(14.dp), Alignment.Bottom) {
            Column(Modifier.weight(1f)) { Heading(t.name, size = if (t.name.length > 22) 28 else 36); Txt(sub, 15, Modifier.padding(top = 8.dp), color = p.text) }
            if (score != null) Column(horizontalAlignment = Alignment.End) { Txt(oneDecimal(score), 36, weight = Heavy, color = p.accent); Txt("your score", 14, color = p.text) }
        }
    }
}

@Composable
private fun TopButtons(t: Title, mark: Boolean) {
    val ui = LocalUi.current; val p = pal; val on = t.listedAt != null
    Row(Modifier.statusBarsPadding().padding(14.dp, 6.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
        IconBtn(Ico.Back, "Back", bg = p.surf) { ui.back() }
        if (mark) MarkBtn(Ico.Mark, if (on) "Take off your To watch list" else "Put on your To watch list", on) { ui.toggleList(t, t.listedAt) }
    }
}

/** Status, your place in a film, collections and logging, the same on films and series. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(l: Lib, t: Title) {
    val ui = LocalUi.current; var sheet by rememberSaveable { mutableIntStateOf(0) }
    val status = l.status(t.key); val place = l.place(t.key); val shelves = l.shelves.count { t.key in l.onShelf[it.id].orEmpty() }
    FlowRow(Modifier.padding(14.dp, 0.dp, 14.dp, 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Chip(status?.label ?: "Set status", status != null) { sheet = 1 }
        if (t.isFilm && status != Status.Completed) Chip(place?.let { "At ${clock(it)}" } ?: "Save place", place != null) { sheet = 2 }
        Chip(when (shelves) { 0 -> "Collections"; 1 -> "In 1 collection"; else -> "In $shelves collections" }, shelves > 0) { sheet = 3 }
        Chip("Log", false) { ui.go("log/${t.key}") }
        val fit = remember(l, t) { if (t.isFilm) Fit(t, 0) else l.fit(t, Int.MAX_VALUE, LocalDate.now())?.let { it.copy(episodes = it.episodes.take(1)) } }
        if (fit != null) Chip("Plan", l.planned.values.any { p -> p.any { it.title == t.key && l.seen[t.key].orEmpty().none { v -> v.season == it.season && v.episode == it.episode } } }) { sheet = 4 }
        val follow = l.follows[t.key]; var off by remember { mutableStateOf(false) }; val ask = remindAsk { off = !it }
        if (follow != null || !t.isFilm || t.upcoming(LocalDate.now())) Chip(if (follow != null) "Following" else "Follow", follow != null) { ui.toggleFollow(t, follow, null); if (follow == null) ask() }
        if (off) Txt("Notifications are off for The Watcher in Android's settings, so it can't remind you.", 14, Modifier.padding(4.dp), Medium, pal.dim, height = 19.sp)
        if (sheet == 4 && fit != null) PlanSheet(l, fit.items(), null) { sheet = 0 }
    }
    when (sheet) { 1 -> StatusSheet(l, t) { sheet = 0 }; 2 -> PlaceSheet(l, t) { sheet = 0 }; 3 -> ShelvesSheet(l, t) { sheet = 0 } }
}

/** Every time you watched it, each with its own score, mood and note. */
@Composable
private fun Viewings(views: List<Viewing>, careful: Boolean, modifier: Modifier = Modifier) {
    val ui = LocalUi.current; val p = pal
    Card(modifier) {
        Heading(if (views.size == 1) "Watched once" else "Watched ${views.size} times", size = 17)
        val scores = remember(views) { scoresOver(views) }; if (scores.size > 1) ScoreLine(scores, Modifier.padding(top = 14.dp, bottom = 4.dp))
        views.forEach { v ->
            Row(Modifier.padding(top = 8.dp).fillMaxWidth().tap(shape = RoundedCornerShape(14.dp)) { ui.go("viewing/${v.id}") }.heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(dayName(dayOf(v.at, java.time.ZoneId.systemDefault())) + if (v.before) ", a rewatch" else "", 15)
                    Txt(v.mood.replace("|", ", ").ifEmpty { if (v.score == null && v.note.isEmpty()) "Add a score, mood or note" else "" }.ifEmpty { "Tap to change" }, 14, Modifier.padding(top = 3.dp), Medium, p.dim)
                }
                if (v.score != null) Txt(oneDecimal(v.score), 20, weight = Heavy, color = p.accent) else Icon(Ico.Star, p.dim, 20.dp)
            }
            if (v.isMemory) MemoryText(v, careful, Modifier.padding(top = 2.dp, bottom = 6.dp))
        }
    }
}

/** Why it suits you, from your own scores. */
@Composable
private fun Why(l: Lib, t: Title) = remember(l, t) { l.why(t) }?.let { why ->
    Card(Modifier.padding(14.dp, 0.dp, 14.dp, 12.dp)) { Txt("Why this matches you", 14, color = pal.accent); Txt(why, 15, Modifier.padding(top = 6.dp), Medium, height = 21.sp) }
}

@Composable
private fun ProblemCard(problem: TmdbProblem, retry: () -> Unit) {
    val ui = LocalUi.current; val fix = problem is TmdbProblem.NoKey || problem is TmdbProblem.BadKey
    Card(Modifier.padding(14.dp, 8.dp)) {
        Txt(problem.message!!, 15, weight = Medium, height = 22.sp)
        Chip(if (fix) "Open Settings" else "Try again", true, Modifier.padding(top = 12.dp)) { if (fix) ui.go("settings") else retry() }
    }
}

@Composable
private fun FilmPage(l: Lib, t: Title, from: String, problem: TmdbProblem?, retry: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val careful by ui.settings.careful.collectAsStateWithLifecycle(); val status = l.status(t.key)
    val seen = l.seen[t.key].orEmpty(); val score = l.score(t.key)
    val out = remember(t.released) { t.released?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
    val coming = out != null && out > LocalDate.now()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 100.dp)) {
            Hero(t, from, 330, listOfNotNull(t.year, t.minutes?.let(::clock), t.genreList.firstOrNull()?.lowercase()).joinToString(", "), score)
            Spacer(Modifier.height(18.dp))
            if (problem != null && t.fetchedAt == 0L) ProblemCard(problem, retry)
            Actions(l, t)
            val rest = l.sitting(t, LocalDate.now())
            if (rest != null && !coming) FinishBy(rest, l.place(t.key))
            if (t.overview.isNotEmpty()) Covered(t.overview, careful && seen.isEmpty(), "Plot", Modifier.padding(20.dp, 18.dp))
            Why(l, t)
            Row(Modifier.padding(horizontal = 14.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                val match = remember(l, t) { l.taste.match(t) }
                if (match != null) Fact("Match", "$match%", Modifier.weight(1f).fillMaxHeight())
                Fact("Watch on", t.watchOn.split('|').filter { it.isNotEmpty() }.take(2).joinToString(", ").ifEmpty { if (coming) "Out ${out!!.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}" else "Not streaming here" }, Modifier.weight(1f).fillMaxHeight())
            }
            if (t.watchOn.isNotEmpty()) Txt("Streaming information from JustWatch", 12, Modifier.padding(20.dp, 8.dp), Medium, p.dim)
            Crew(l, t); PartOf(l, t)
            if (seen.isNotEmpty()) Viewings(seen, careful, Modifier.padding(14.dp, 12.dp))
        }
        TopButtons(t, mark = seen.isNotEmpty())
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().floor(p.bg).navigationBarsPadding().padding(14.dp, 18.dp, 14.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
            when {
                status == Status.Paused || status == Status.Dropped -> {
                    BigBtn("Finished it", Ico.Seen, solid = false) { ui.finishFilm(t, seen.isNotEmpty()) }
                    BigBtn("Resume", Ico.Again, Modifier.weight(1f)) { ui.setStatus(l, t, Status.Watching) }
                }
                status == Status.Watching -> BigBtn("Finished it", Ico.Seen, Modifier.weight(1f)) { ui.finishFilm(t, seen.isNotEmpty()) }
                seen.isEmpty() -> {
                    val on = t.listedAt != null
                    BigBtn("Seen it", Ico.Seen, solid = on) { ui.finishFilm(t, false) }
                    BigBtn(if (on) "On your list" else "To watch", if (on) Ico.Check else Ico.Plus, Modifier.weight(1f), solid = !on) { ui.toggleList(t, t.listedAt) }
                }
                else -> {
                    BigBtn("Watch again", Ico.Again, solid = false) { ui.finishFilm(t, true) }
                    BigBtn(if (score == null) "Score it" else "Change score", Ico.Star, Modifier.weight(1f)) { ui.go("viewing/${seen[0].id}") }
                }
            }
        }
    }
}

/** When to start, on a line of the next hours. Moves once a minute. */
@Composable
private fun FinishBy(minutes: Int, place: Int?) {
    val p = pal; val hm = DateTimeFormatter.ofPattern("HH:mm")
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - System.currentTimeMillis() % 60_000); now = LocalDateTime.now() } }
    val end = now.plusMinutes(minutes.toLong()); val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
    val start = now.withMinute(0).withSecond(0).withNano(0)
    val hours = maxOf(4, (java.time.Duration.between(start, end).toMinutes() / 60 + 1).toInt())
    fun at(t: LocalDateTime) = java.time.Duration.between(start, t).toMinutes() / (hours * 60f)
    val latest = midnight.minusMinutes(minutes.toLong())
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    Card(Modifier.padding(horizontal = 14.dp), edge = p.mid) {
        if (place != null) Txt("Pick up at ${clock(place)}, ${clock(minutes)} left", 14, Modifier.padding(bottom = 5.dp), color = p.accent)
        Txt(if (latest >= now) "Start by ${latest.format(hm)} to finish by midnight" else "Start now and finish at ${end.format(hm)}", 18, weight = Heavy)
        Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(36.dp).drawBehind {
            val r = CornerRadius(12.dp.toPx())
            drawRoundRect(p.line, cornerRadius = r)
            drawRoundRect(p.accent, Offset(size.width * at(now), 0f), Size(size.width * (at(end) - at(now)) * grow.value, size.height), r)
            if (at(midnight) in 0f..1f) drawRect(Color.White, Offset(size.width * at(midnight) - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }, Alignment.CenterStart) {
            // The words need about a third of the line: with less time than that left, they go after the bar.
            val inside = at(end) - at(now) > .32f; val a = (if (inside) at(now) else at(end)).coerceIn(.001f, .7f)
            Row(Modifier.fillMaxWidth()) { Spacer(Modifier.weight(a)); Box(Modifier.weight(1f - a)) { Txt("Now to ${end.format(hm)}", 14, Modifier.padding(start = 14.dp), Heavy, if (inside) p.ink else Color.White, 1) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
            val step = if (hours > 5) 2 else 1
            (0..hours step step).forEach { Txt(start.plusHours(it.toLong()).format(hm), 13, color = p.dim) }
        }
    }
}

@Composable
private fun SeriesPage(l: Lib, t: Title, from: String, problem: TmdbProblem?, retry: () -> Unit) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now(); val careful by ui.settings.careful.collectAsStateWithLifecycle(); val status = l.status(t.key)
    val eps = remember(l, t) { l.episodes[t.key].orEmpty().filter { it.season > 0 } }
    val views = l.seen[t.key].orEmpty()
    val seen = remember(views) { views.mapTo(HashSet()) { it.season to it.episode } }
    val aired = remember(eps, today) { airedEpisodes(eps, today).mapTo(HashSet()) { it.season to it.number } }
    val scores = remember(l, t) { l.rated[t.key].orEmpty().filter { it.season > 0 && it.score != null }.associate { (it.season to it.episode) to it.score!! } }
    val left = remember(eps, views, today) { unseen(eps, views, today) }
    val next = remember(eps, views, today) { nextEpisode(eps, views, today) }
    var pickedAt by rememberSaveable { mutableIntStateOf(-1) }
    val picked = eps.getOrNull(pickedAt) ?: next ?: eps.lastOrNull { (it.season to it.number) in aired } ?: eps.firstOrNull()
    val seenOut = aired.size - left.size; val long = eps.size > LONG_RUN; val at = eps.indexOf(picked)
    val line: @Composable (Int) -> Unit = { i -> eps.getOrNull(i)?.let { e -> val id = e.season to e.number; EpisodeLine(t, e, id in seen, id in aired, careful, { pickedAt = i }) { ui.markEpisode(t, e) } } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 130.dp)) {
            item {
                val time = left.sumOf { it.minutes ?: 0 }
                Hero(t, from, if (long) 230 else 290, if (long) "${eps.last().season} seasons, ${count(eps.size)} episodes" else if (eps.isEmpty()) listOfNotNull(t.year, "series", t.genreList.firstOrNull()?.lowercase()).joinToString(", ")
                    else if (left.isEmpty()) "All ${aired.size} seen" else "$seenOut of ${aired.size} seen" + if (time > 0) ", ${clock(time)} left" else "", l.score(t.key))
                Spacer(Modifier.height(18.dp))
                Actions(l, t)
            }
            if (problem != null && t.fetchedAt == 0L) item { ProblemCard(problem, retry) }
            if (long) item(key = "run") {
                RunSlider(t, eps, seen, at, next?.let(eps::indexOf) ?: -1, if (aired.isEmpty()) 0 else seenOut * 100 / aired.size, left.sumOf { it.minutes ?: 0 }) { pickedAt = it }
                if (left.isNotEmpty()) Pace(left.size)
                Spacer(Modifier.height(8.dp)); line(at - 1)
            } else if (eps.isNotEmpty()) item {
                val shape = RoundedCornerShape(30.dp); val start = eps.indexOf(picked ?: eps[0])
                val row = rememberLazyListState((start - 6).coerceAtLeast(0))
                val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) { grow.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
                Column(Modifier.padding(horizontal = 14.dp).fillMaxWidth().background(p.surf, shape).border(1.dp, p.line, shape).padding(vertical = 18.dp)) {
                    Heading("Every episode, your scores", Modifier.padding(horizontal = 18.dp), 17)
                    LazyRow(Modifier.padding(top = 10.dp), row, PaddingValues(horizontal = 12.dp)) {
                        items(eps.size, key = { eps[it].season * 10_000 + eps[it].number }) { i ->
                            val e = eps[i]; val id = e.season to e.number
                            Bar(e, scores[id], id in seen, id in aired, e == next, e == picked, i == 0 || eps[i - 1].season != e.season, { grow.value }) { pickedAt = i }
                        }
                    }
                }
            }
            if (picked != null) item { EpisodeCard(l, t, picked, next, (picked.season to picked.number) in seen, (picked.season to picked.number) in aired, left, careful) { pickedAt = -1 }; if (long) { line(at + 1); line(at + 2) } }
            if (t.overview.isNotEmpty()) item { Covered(t.overview, careful && status != Status.Completed, "Plot", Modifier.padding(20.dp, 18.dp)) }
            item {
                Why(l, t)
                Row(Modifier.padding(horizontal = 14.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                    val match = remember(l, t) { l.taste.match(t) }
                    if (match != null) Fact("Match", "$match%", Modifier.weight(1f).fillMaxHeight())
                    Fact("Watch on", t.watchOn.split('|').filter { it.isNotEmpty() }.take(2).joinToString(", ").ifEmpty { "Not streaming here" }, Modifier.weight(1f).fillMaxHeight())
                    Fact("Whole series", l.rated[t.key].orEmpty().firstOrNull { it.season == 0 }?.score?.let(::oneDecimal) ?: "Score it", Modifier.weight(1f).fillMaxHeight()) { ui.go("score/${t.key}/0/0") }
                }
                if (t.watchOn.isNotEmpty()) Txt("Streaming information from JustWatch", 12, Modifier.padding(20.dp, 8.dp), Medium, p.dim)
                Crew(l, t); PartOf(l, t)
            }
        }
        TopButtons(t, mark = true)
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().floor(p.bg).navigationBarsPadding().padding(14.dp, 18.dp, 14.dp, 14.dp)) {
            when {
                status == Status.Paused || status == Status.Dropped -> BigBtn("Resume" + (next?.let { " from S${it.season} E${it.number}" } ?: ""), Ico.Again, Modifier.weight(1f)) { pickedAt = -1; ui.setStatus(l, t, Status.Watching) }
                next != null -> BigBtn("Mark S${next.season} E${next.number} watched", Ico.Check, Modifier.weight(1f)) { pickedAt = -1; ui.markEpisode(t, next) }
                eps.isNotEmpty() -> BigBtn("You're up to date", Ico.Seen, Modifier.weight(1f), solid = false) {}
            }
        }
    }
}

/** One episode as a bar as tall as your score. */
@Composable
private fun Bar(e: Episode, score: Double?, seen: Boolean, aired: Boolean, next: Boolean, picked: Boolean, first: Boolean, grow: () -> Float, tap: () -> Unit) {
    val p = pal
    val label = "Season ${e.season} episode ${e.number}, " + when { score != null -> "your score ${oneDecimal(score)}"; seen -> "watched"; !aired -> "not out yet"; else -> "not watched" }
    Column(Modifier.padding(start = if (first && e.number >= 1 && e.season > 1) 10.dp else 0.dp).tap(label, RoundedCornerShape(12.dp), onClick = tap).widthIn(min = 32.dp).semantics { selected = picked }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(32.dp, 142.dp).drawWithCache {
            val w = 18.dp.toPx(); val x = (size.width - w) / 2; val r = CornerRadius(7.dp.toPx()); val room = size.height - 22.dp.toPx()
            val h = room * if (score != null) (.16f + .84f * score.toFloat() / 10) else .5f
            val fill = Brush.verticalGradient(listOf(p.accent, p.deep), size.height - h, size.height); val s = 2.dp.toPx()
            val dash = Stroke(s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            onDrawBehind {
                val now = h * grow()
                if (seen) drawRoundRect(if (score != null) fill else Brush.verticalGradient(listOf(p.mid, p.deep), size.height - h, size.height), Offset(x, size.height - now), Size(w, now), r)
                else drawRoundRect(if (next) p.accent else p.edge, Offset(x + s / 2, size.height - h), Size(w - s, h - s), r, style = if (next) Stroke(s) else dash)
            }
        }, Alignment.TopCenter) { if (score != null) Txt(oneDecimal(score).removeSuffix(".0"), 13, Modifier.padding(top = (120 * (.84f - .84f * score.toFloat() / 10)).dp), align = TextAlign.Center) }
        Txt("${e.number}", 13, Modifier.padding(top = 6.dp), color = if (picked || next) p.accent else p.dim)
        Box(Modifier.padding(top = 4.dp).size(18.dp, 3.dp).background(if (picked) p.accent else Color.Transparent, CircleShape))
        Txt(if (first) "S${e.season}" else "", 13, Modifier.padding(top = 3.dp), color = p.dim)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeCard(l: Lib, t: Title, e: Episode, next: Episode?, seen: Boolean, aired: Boolean, left: List<Episode>, careful: Boolean, toNext: () -> Unit) {
    val ui = LocalUi.current; val p = pal
    val views = l.seen[t.key].orEmpty().filter { it.season == e.season && it.episode == e.number }
    val r = l.rated[t.key].orEmpty().firstOrNull { it.season == e.season && it.episode == e.number }
    val before = left.filter { it.season * 10_000 + it.number <= e.season * 10_000 + e.number }
    Card(Modifier.padding(14.dp, 12.dp, 14.dp, 0.dp), p.soft, p.edge) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (e.still != null) Still(t, e, careful && !seen, Modifier.size(124.dp, 70.dp))
            Column(Modifier.weight(1f)) {
                Txt((if (e == next) "Next, season" else "Season") + " ${e.season} episode ${e.number}", 14, color = p.accent)
                Heading(e.name, Modifier.padding(top = 5.dp))
            }
        }
        val facts = listOfNotNull(e.minutes?.let { "$it min" }, if (!aired) e.aired?.let { "out $it" } ?: "no date yet" else null, if (views.size > 1) "watched ${views.size} times" else null).joinToString(", ")
        if (facts.isNotEmpty()) Txt(facts, 15, Modifier.padding(top = 6.dp), Medium, p.text)
        if (e.overview.isNotEmpty()) Covered(e.overview, careful && !seen, "Description", Modifier.padding(top = 6.dp), 15, 6)
        if (!r?.note.isNullOrEmpty()) Covered("Your note: ${r!!.note}", careful && r.spoiler, "Note with spoilers", Modifier.padding(top = 6.dp), 15)
        FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            if (seen) {
                Chip(r?.score?.let { "Your score ${oneDecimal(it)}" } ?: "Score it", r?.score == null) { ui.go("score/${t.key}/${e.season}/${e.number}") }
                Chip("Watch again", false) { ui.markEpisode(t, e, rewatch = true) }
                Chip("Not watched", false) { ui.scope.launch { ui.repo.remove(views.map { it.id }); ui.undo("Marked as not watched") { ui.repo.restore(views) } } }
            } else if (aired) {
                if (e != next) Chip("Watched", true) { ui.markEpisode(t, e) }
                if (before.size > 1) Chip("Seen all ${before.size} up to here", false) { toNext(); ui.markEpisodes(before) }
                if (left.size > before.size) Chip("Seen everything", false) { toNext(); ui.markEpisodes(left) }
            }
        }
    }
}

package dev.akshobhya.screenlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.BuildConfig
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

// This year's totals, what you like, and the ways into your history.
@Composable
fun YouScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val year = LocalDate.now().year
    val t = remember(l, year) {
        val v = l.viewings.filter { dayOf(it.at, ZoneId.systemDefault()).year == year }
        val ids = v.mapTo(HashSet()) { Triple(it.title, it.season, it.episode) }
        Totals.of(v, l.ratings.filter { Triple(it.title, it.season, it.episode) in ids })
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = DockSpace)) {
        Row(Modifier.padding(20.dp, 6.dp, 8.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) { Heading("Your $year", Modifier.weight(1f)); IconBtn(Ico.Gear, "Settings") { ui.go("settings") } }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Txt(clock(t.minutes), 46, weight = Heavy, tight = true); Txt("watched this year", 15, Modifier.padding(top = 4.dp), color = p.dim)
            Row(Modifier.padding(top = 18.dp)) {
                listOf("${t.films}" to "films", "${t.episodes}" to "episodes", "${t.rewatches}" to "rewatches", (t.average?.let(::oneDecimal) ?: "–") to "average").forEach { (a, b) -> Column(Modifier.weight(1f)) { Txt(a, 25, weight = Heavy); Txt(b, 14, Modifier.padding(top = 4.dp), Medium, p.dim, 1) } }
            }
        }
        val best = remember(l) { l.map.favourites(l.map.genres) }
        if (best.isNotEmpty()) { Heading("What you score highest", Modifier.padding(20.dp, 22.dp, 20.dp, 14.dp)); TopGenres(best) }
        Column(Modifier.padding(14.dp, 22.dp), Arrangement.spacedBy(10.dp)) {
            val zone = ZoneId.systemDefault(); val book = remember(l, year) { listOf(year, year - 1).firstOrNull { l.yearOf(it, zone).enough } ?: year }
            Line(Ico.Star, "Your $book yearbook", if (remember(l, book) { l.yearOf(book, zone).enough }) "Ready" else "After 5 titles") { ui.go("year/$book") }
            Line(Ico.Book, "Journal", remember(l) { l.viewings.count { it.isMemory } }.let { if (it == 0) "" else if (it == 1) "1 memory" else "$it memories" }) { ui.go("journal") }
            Line(Ico.Week, "Timeline", "") { ui.go("timeline") }
            Line(Ico.Chart, "Cinema DNA", remember(l) { l.library.count { l.score(it.key) != null } }.let { if (it == 0) "" else "$it scored" }) { ui.go("taste") }
            Line(Ico.Again, "Rewatches", remember(l) { l.rewatched().size }.let { if (it == 0) "" else titles(it) }) { ui.go("again") }
            Line(Ico.Swap, "Taste evolution", "") { ui.go("change") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(l: Lib) {
    val careful by LocalUi.current.settings.careful.collectAsStateWithLifecycle(); val mine by LocalUi.current.settings.services.collectAsStateWithLifecycle()
    val ui = LocalUi.current; val p = pal; val theme by ui.settings.theme.collectAsStateWithLifecycle(); val hasKey by ui.settings.hasKey.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(6.dp, 6.dp, 14.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) { IconBtn(Ico.Back, "Back") { ui.back() }; Heading("Settings") }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("Colour theme", Modifier.padding(bottom = 16.dp), 18)
            ThemeName.entries.chunked(4).forEach { four -> Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) { four.forEach { Swatch(it, it == theme, Modifier.weight(1f)) { ui.settings.setTheme(it) } } } }
        }
        Card(Modifier.padding(horizontal = 14.dp)) { Toggle("Hide spoilers", "Covers plots until you've watched, and notes you marked as spoilers. Tap any of them to read it. Descriptions come from TMDB, so a name or picture can still give something away.", careful) { ui.settings.setCareful(it) } }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("Your streaming services", size = 18)
            val known = remember(l) { l.titles.values.flatMap { it.watchOn.split('|') }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.take(24) }
            val all = (mine.sorted() + known).distinct()
            Txt(if (all.isEmpty()) "They show up here once you've opened a few films or series." else "Used for the On my services collection and Pick for me. The list comes from titles you've opened.", 14, Modifier.padding(top = 8.dp, bottom = 12.dp), Medium, p.dim, height = 20.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { all.forEach { s -> Chip(s, s in mine) { ui.settings.setServices(mine.flip(s)) } } }
        }
        Box(Modifier.padding(horizontal = 14.dp)) { Line(Ico.Swap, "Back up and import", if (ui.settings.copied == 0L) "No copy yet" else "") { ui.go("backup") } }
        KeyCard(hasKey)
        Box(Modifier.padding(horizontal = 14.dp)) { val ai by ui.settings.ai.collectAsStateWithLifecycle(); Line(Ico.Spark, "Your AI", if (ai.on) ai.provider.label else "Off") { ui.go("ai") } }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("About and credits", size = 18); val c = Modifier.padding(top = 10.dp)
            Txt("This application uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.", 14, c, Medium, p.dim, height = 20.sp)
            Txt("Streaming information comes from JustWatch. Built-in universes come from Wikidata, and the Star Wars story order from StarWars.com. The typeface is Figtree, under the SIL Open Font License.", 14, c, Medium, p.dim, height = 20.sp)
            Txt("Version ${BuildConfig.VERSION_NAME}. Everything you save stays on this phone. Once a week the app asks GitHub whether there's a newer version.", 14, c, Medium, p.dim, height = 20.sp)
            CheckNow()
        }
    }
}

@Composable
private fun Swatch(t: ThemeName, on: Boolean, modifier: Modifier, pick: () -> Unit) {
    val c = remember(t) { paletteFor(t) }; val shape = RoundedCornerShape(18.dp); val r = RoundedCornerShape(8.dp)
    Column(modifier.tap("${t.name} theme", shape, onClick = pick).semantics { selected = on }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth().height(92.dp).clip(shape).room(c).border(2.dp, if (on) c.accent else c.line, shape).padding(9.dp), Arrangement.SpaceBetween) {
            Box(Modifier.size(30.dp, 10.dp).background(c.accent, r)); Box(Modifier.fillMaxWidth().height(26.dp).background(c.deep, r))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Box(Modifier.size(24.dp, 20.dp).background(c.mid, r)); Box(Modifier.size(24.dp, 20.dp).background(c.accent, RoundedCornerShape(10.dp)), Alignment.Center) { if (on) Icon(Ico.Check, c.ink, 14.dp, 3.4f) } }
        }
        Txt(t.name, 14, color = if (on) c.accent else pal.text, lines = 1)
    }
}

/** Asks GitHub now instead of waiting for the weekly check. */
@Composable
private fun CheckNow() {
    val ui = LocalUi.current; val scope = rememberCoroutineScope(); var busy by remember { mutableStateOf(false) }; var said by remember { mutableStateOf<String?>(null) }; var found by remember { mutableStateOf<Update?>(null) }
    Chip(if (busy) "Checking…" else "Check for updates", false, Modifier.padding(top = 12.dp)) {
        if (!busy) scope.launch { busy = true; said = null; try { found = ui.updates.check(); if (found == null) said = "You have the newest version." } catch (e: IOException) { said = "GitHub can't be reached. Try again later." }; busy = false }
    }
    said?.let { Txt(it, 14, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = pal.accent) }
    found?.let { UpdateSheet(it) { found = null; ui.settings.setUpdate(null) } }
}

/** A newer version, and its download. Closing it is fine: the next weekly check brings it back. */
@Composable
fun UpdateSheet(u: Update, close: () -> Unit) {
    val p = pal; val links = LocalUriHandler.current
    Sheet("Version ${u.version} is out", close) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            u.news.forEach { Txt("• $it", 15, weight = Medium, color = p.text, height = 21.sp) }
            Txt("Your browser downloads it. Open the file and tap Update. Don't uninstall the app first: that would delete your library.", 14, Modifier.padding(top = 6.dp), Medium, p.dim, height = 20.sp)
        }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) { BigBtn("Later", null, solid = false, onClick = close); BigBtn("Download", null, Modifier.weight(1f)) { links.openUri(u.link); close() } }
    }
}

/** Hides what's typed, and keeps the keyboard from learning it. */
@Composable
fun KeyField(typed: String, label: String, hint: String, set: (String) -> Unit, modifier: Modifier = Modifier, done: () -> Unit) {
    val p = pal; val shape = RoundedCornerShape(20.dp)
    BasicTextField(
        typed, { set(it.trim().take(400)) }, modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }), textStyle = TextStyle(Color.White, 16.sp, Bold, fontFamily = Figtree), cursorBrush = SolidColor(p.accent),
        decorationBox = { f -> Box(Modifier.background(p.bg, shape).border(1.dp, p.edge, shape).heightIn(min = 52.dp).padding(16.dp, 14.dp), Alignment.CenterStart) { if (typed.isEmpty()) Txt(hint, 16, weight = Medium, color = p.dim); f() } },
    )
}

@Composable
private fun KeyCard(hasKey: Boolean) {
    val ui = LocalUi.current; val p = pal; val links = LocalUriHandler.current; val focus = LocalFocusManager.current; val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") } // never kept across restarts of the screen
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // A key is saved unless TMDB says it's wrong, so it also works when you're offline.
    fun save() {
        if (typed.isEmpty() || busy) return
        val key = typed; busy = true; focus.clearFocus()
        scope.launch {
            message = try { ui.repo.check(key); ui.settings.setKey(key); typed = ""; "Connected. You can search now." }
            catch (e: TmdbProblem.BadKey) { "TMDB didn't accept this key. Copy it again." }
            catch (e: TmdbProblem) { ui.settings.setKey(key); typed = ""; "Saved, but TMDB can't be reached right now." }
            busy = false
        }
    }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(typed.isEmpty(), message) { if (typed.isNotEmpty() || message != null) view.bringIntoView() }
    Card(Modifier.padding(horizontal = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Heading("TMDB key", Modifier.weight(1f), 18); Txt(if (hasKey) "Saved" else "Not added yet", 14, color = if (hasKey) p.accent else p.dim) }
        Txt("It lets the app look up films. It's stored locked on this phone and left out of backups.", 14, Modifier.padding(top = 8.dp), Medium, p.dim, height = 20.sp)
        KeyField(typed, "TMDB key", if (hasKey) "Paste a new key to replace it" else "Paste your key here", { typed = it; message = null }, Modifier.padding(top = 14.dp)) { save() }
        message?.let { Txt(it, 14, Modifier.padding(top = 10.dp), color = p.accent) }
        Row(Modifier.padding(top = 12.dp).bringIntoViewRequester(view), Arrangement.spacedBy(8.dp)) {
            if (typed.isNotEmpty()) Chip(if (busy) "Checking…" else "Save key", true) { save() }
            else Chip("Get a free key", !hasKey) { links.openUri("https://www.themoviedb.org/settings/api") }
            if (hasKey && typed.isEmpty()) Chip("Remove", false) { ui.settings.setKey(null) }
        }
    }
}

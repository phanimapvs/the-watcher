package dev.akshobhya.screenlog.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The conversation you're in. It outlives the page, not the app. */
@Stable
class AskState(private val asker: Asker, val talks: Talks) {
    val turns = mutableStateListOf<Turn>()
    var text by mutableStateOf(""); var busy by mutableStateOf<String?>(null)
    private var job: Job? = null
    private val last get() = turns.lastOrNull { it.step != null }?.step

    fun ask(ui: Ui, q: String, byAi: Boolean = false) = work(ui, q) { turns += asker.ask(q, last, turns.filter { it.step != null || it.byAi }.map { t -> t.asked + t.step?.takeIf { t.byAi && it.act == Do.Suggest }?.names?.joinToString(", ", " (you suggested: ", ")") { it.name }.orEmpty() }, byAi) }
    /** You chose one of the things a question could mean. */
    fun pick(ui: Ui, name: String, s: Step) = work(ui, name) { asker.run(s)?.let { turns += Turn(name, listOf(it), s.takeIf { !it.act.changes } ?: last) } }
    /** Your yes, or an undo: the answer it belongs to is replaced by what happened. */
    fun settle(ui: Ui, old: Answer, act: suspend () -> Answer) = work(ui, "") { val new = act(); val i = turns.indexOfFirst { old in it.answers }; if (i >= 0) turns[i] = turns[i].let { t -> Turn(t.asked, t.answers.map { if (it === old) new else it }, t.step, t.byAi) } }
    private fun work(ui: Ui, q: String, act: suspend () -> Unit) {
        if (busy != null) return
        busy = q
        job = ui.scope.launch { try { act() } catch (e: CancellationException) { throw e } catch (e: Exception) { turns += Turn(q, listOf(Answer("Something went wrong with that. Try saying it differently."))) } finally { busy = null } }
    }
    fun stop() { job?.cancel(); busy = null }
}

@Composable
fun AskScreen(l: Lib, s: AskState) {
    val ui = LocalUi.current; val p = pal; val focus = LocalFocusManager.current; val ai by ui.settings.ai.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }; val list = rememberLazyListState()
    fun send(q: String = s.text, byAi: Boolean = false) { if (q.isBlank() || s.busy != null) return; focus.clearFocus(); if (q == s.text) s.text = ""; s.ask(ui, q.trim(), byAi) }
    // A new answer starts at its question, so a long one is read from the top.
    LaunchedEffect(s.turns.size, s.busy) { if (s.turns.isNotEmpty()) list.animateScrollToItem(if (s.busy.isNullOrEmpty()) s.turns.size - 1 else s.turns.size) }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Top("Ask your cinema") { IconBtn(Ico.Book, "Saved conversations and clearing") { menu = true }; IconBtn(Ico.Gear, "AI settings") { ui.go("ai") } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(0.dp, 6.dp, 0.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (s.turns.isEmpty() && s.busy == null) item {
                Column(Modifier.padding(20.dp, 18.dp)) {
                    Icon(Ico.Spark, p.accent, 40.dp); Heading("Ask anything about your cinema.", Modifier.padding(top = 14.dp), 30)
                    Txt("Answers come from your library, on this phone. You can also tell it to do things, like \"rate Inception 9\" or \"add Dune to my watchlist\"." + if (ai.on) " What it can't read by itself goes to your AI: your words, not your library." else "", 15, Modifier.padding(top = 10.dp, bottom = 18.dp), Medium, p.text, height = 22.sp)
                    FlowChips { PROMPTS.forEach { q -> Chip(q, false) { send(q) } } }
                }
            }
            itemsIndexed(s.turns) { i, t -> Exchange(l, s, t, i == s.turns.lastIndex && s.busy == null, ai.on) { q, byAi -> send(q, byAi) } }
            s.busy?.takeIf { it.isNotEmpty() }?.let { q -> item(key = "busy") { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Mine(q); Dots() } } }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(14.dp, 6.dp, 14.dp, 12.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            val shape = RoundedCornerShape(27.dp)
            BasicTextField(
                s.text, { s.text = it.take(500) }, Modifier.weight(1f).semantics { contentDescription = "Your question" }, maxLines = 4, cursorBrush = SolidColor(p.accent), textStyle = TextStyle(Color.White, 16.sp, Medium, fontFamily = Figtree, lineHeight = 22.sp),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
                decorationBox = { f -> Box(Modifier.background(p.surf, shape).border(1.dp, p.edge, shape).heightIn(min = 54.dp).padding(18.dp, 15.dp), Alignment.CenterStart) { if (s.text.isEmpty()) Txt("Ask or tell it something", 16, weight = Medium, color = p.dim); f() } },
            )
            if (s.busy != null) IconBtn(Ico.Close, "Stop", Modifier, p.soft, p.accent, 54.dp) { s.stop() } else IconBtn(Ico.Send, "Send", Modifier, if (s.text.isBlank()) p.surf else p.accent, if (s.text.isBlank()) p.dim else p.ink, 54.dp) { send() }
        }
    }
    if (menu) TalksSheet(l, s) { menu = false }
}

@Composable
private fun Mine(q: String) = Box(Modifier.fillMaxWidth().padding(start = 56.dp, end = 14.dp), Alignment.CenterEnd) { Txt(q, 16, Modifier.background(pal.soft, RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).padding(16.dp, 11.dp), Medium, height = 22.sp) }

@Composable
private fun Dots() {
    val p = pal; val t = rememberInfiniteTransition(label = "dots")
    Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { contentDescription = "Looking"; liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(7.dp)) {
        repeat(3) { i -> val a = t.animateFloat(.25f, 1f, infiniteRepeatable(tween(520, i * 140), RepeatMode.Reverse), label = "dot"); Box(Modifier.size(9.dp).graphicsLayer { alpha = a.value }.background(p.accent, RoundedCornerShape(5.dp))) }
    }
}

@Composable
private fun Exchange(l: Lib, s: AskState, t: Turn, newest: Boolean, ai: Boolean, ask: (String, Boolean) -> Unit) {
    val ui = LocalUi.current; val p = pal
    Column(Modifier.fillMaxWidth().animateContentSize(), Arrangement.spacedBy(10.dp)) {
        Mine(t.asked)
        t.answers.forEach { a -> Reply(l, s, a, newest) }
        val more = if (newest) t.answers.flatMap { it.more }.distinct() else emptyList(); val again = newest && ai && !t.byAi && t.step?.act.let { it != null && !it.changes && it != Do.MakeCollection }
        if (more.isNotEmpty() || again) Chips { more.forEach { q -> Chip(q, false) { ask(q, false) } }; if (again) Chip("Ask the AI instead", false) { ask(t.asked, true) } }
        if (t.byAi) Txt("Read by your AI, looked up by the app", 13, Modifier.padding(horizontal = 24.dp), Medium, p.dim)
    }
}

@Composable
private fun Reply(l: Lib, s: AskState, a: Answer, newest: Boolean) {
    val ui = LocalUi.current; val p = pal
    Column(Modifier.semantics { if (newest) liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 40.dp).background(p.surf, RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp)).border(1.dp, p.line, RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp)).padding(16.dp, 12.dp), Arrangement.spacedBy(6.dp)) {
            Txt(a.text, 16, weight = Medium, height = 23.sp); if (a.how.isNotEmpty()) Txt(a.how, 13, weight = Medium, color = p.dim, height = 18.sp)
            a.facts.forEach { (n, v) -> Row(Modifier.widthIn(min = 200.dp).padding(top = 4.dp), Arrangement.spacedBy(16.dp)) { Txt(n, 15, Modifier.weight(1f, fill = false).widthIn(min = 120.dp), Medium, p.text); Txt(v, 15, weight = Heavy, color = p.accent) } }
        }
        if (a.shown.any { it.why.isNotEmpty() }) Column(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp)) { a.shown.forEach { Idea(l, it) } }
        else if (a.shown.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(a.shown, key = { it.t.key }) { x -> val t = l.titles[x.t.key] ?: x.t; Poster(t, "ask", Modifier.size(124.dp, 184.dp), l.status(t.key)?.label ?: t.year, l.score(t.key)?.let(::oneDecimal)) }
        }
        val sure = a.sure; val undo = a.undo; val rules = a.rules
        if (sure != null || undo != null || a.picks.isNotEmpty() || a.links.isNotEmpty() || rules != null) Chips {
            sure?.let { (yes, act) -> Chip(yes, true) { s.settle(ui, a, act) }; Chip("No", false) { s.settle(ui, a) { Answer("All right, I left it as it was.") } } }
            undo?.let { u -> Chip("Undo", false) { s.settle(ui, a) { u(); Answer("Undone.") } } }
            a.picks.forEach { (n, step) -> Chip(n, false) { s.pick(ui, n, step) } }
            a.links.forEach { (n, to) -> Chip(n, false) { ui.go(to) } }
            rules?.let { r -> Chip(if (sure != null) "Change the rules" else "Save as a smart collection", false) { ui.buildSmart("", r) } }
        }
    }
}

/** One recommendation: what it is, why it's here, and what you can do with it. */
@Composable
fun Idea(l: Lib, x: Shown, where: Boolean = false) {
    val ui = LocalUi.current; val p = pal; val t = l.titles[x.t.key] ?: x.t; val shape = RoundedCornerShape(24.dp); val listed = t.listedAt != null; val match = l.taste.match(t)
    Row(Modifier.fillMaxWidth().tap("Open ${t.name}", shape) { ui.scope.launch { ui.repo.remember(t); ui.go("title/ask/${t.key}") } }.background(p.surf).border(1.dp, p.line, shape).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Art(t, "w185", Modifier.size(70.dp, 104.dp).clip(RoundedCornerShape(16.dp)), shared = "ask")
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Txt(t.name, 17, lines = 2); Txt(listOfNotNull(t.year, t.minutes?.let(::clock), t.genreList.take(2).joinToString(", ").ifEmpty { null }).joinToString(" · "), 13, weight = Medium, color = p.dim, lines = 2)
            Txt(x.why, 14, weight = Medium, color = p.text, height = 19.sp); if (match != null && t.key !in l.seen) Txt("$match% match", 13, color = p.accent)
            if (where) Txt(if (!t.streamingKnown(System.currentTimeMillis())) "Streaming not known" else if (t.watchOn.isEmpty()) "Not streaming in your country" else "On ${t.watchOn.split('|').take(3).joinToString(", ")}", 13, weight = Medium, color = p.dim, lines = 2)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MarkBtn(if (listed) Ico.Check else Ico.Plus, if (listed) "Take ${t.name} off To watch" else "Add ${t.name} to To watch", listed, size = 44.dp) { ui.toggleList(t, t.listedAt) }
            if (t.isFilm && t.key !in l.seen && t.due(LocalDate.now()) == Due.Out) MarkBtn(Ico.Eye, "Mark ${t.name} as watched", false, size = 44.dp) { ui.finishFilm(t, false) }
        }
    }
}

@Composable
private fun TalksSheet(l: Lib, s: AskState, close: () -> Unit) {
    val ui = LocalUi.current; val p = pal; var kept by remember { mutableStateOf<List<Talk>>(emptyList()) }
    LaunchedEffect(Unit) { kept = s.talks.all() }
    fun save(list: List<Talk>) { kept = list; ui.scope.launch { s.talks.save(list) } }
    Sheet("Conversations", close) {
        Txt("Nothing is kept unless you save it. Saved ones stay on this phone.", 14, Modifier.padding(bottom = 12.dp), Medium, p.dim, height = 20.sp)
        if (s.turns.isNotEmpty()) Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { Chip("Save this one", true) { save(listOf(talkOf(s.turns, System.currentTimeMillis())) + kept); close() }; Chip("Clear it", false) { s.stop(); s.turns.clear(); close() } }
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(kept, key = { it.id }) { k -> Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Choice(k.name, dayName(dayOf(k.id, java.time.ZoneId.systemDefault())), false) { s.stop(); s.turns.clear(); s.turns += k.turns(l.titles); close() } }
                IconBtn(Ico.Close, "Delete ${k.name}", color = p.dim) { val was = kept; save(kept - k); ui.undo("Conversation deleted") { s.talks.save(was) } }
            } }
        }
        if (kept.size > 1) Chip("Delete all ${kept.size}", false, Modifier.padding(top = 8.dp)) { val was = kept; save(emptyList()); close(); ui.undo("Saved conversations deleted") { s.talks.save(was) } }
    }
}

/** Your own AI: which one, its key and its model. */
@Composable
fun AiScreen() {
    val ui = LocalUi.current; val p = pal; val c by ui.settings.ai.collectAsStateWithLifecycle(); val links = LocalUriHandler.current; val focus = LocalFocusManager.current; val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }; var message by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; var models by remember { mutableStateOf<List<String>?>(null) }
    var has by remember(c.provider) { mutableStateOf(ui.settings.aiKey(c.provider) != null) }; val sure = c.provider == Provider.Claude
    /** Asks for the list of models, which also shows whether the key works. A key that fails isn't saved. */
    fun connect(key: String?) {
        if (key == null || busy) return
        busy = true; message = null; focus.clearFocus()
        scope.launch {
            try {
                val got = ui.ai.models(c, key); if (typed.isNotEmpty()) ui.settings.setAiKey(c.provider, key); typed = ""; has = true
                if (sure && c.model.isEmpty() && CLAUDE in got) { ui.settings.setAi(c.copy(model = CLAUDE, on = true)); message = "Connected. The AI is on." } else if (got.isEmpty()) message = "Your key works, but there are no models for it." else models = got
            } catch (e: AiProblem) { message = e.message }
            busy = false
        }
    }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(typed.isEmpty(), message) { if (typed.isNotEmpty() || message != null) view.bringIntoView() }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Top("Your AI")
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            Card(Modifier.padding(horizontal = 14.dp)) {
                Toggle("Use an AI", if (has && c.model.isNotEmpty()) "Without it, your library still answers the usual questions by itself." else "Add a key and choose a model below first.", c.on) { on -> if (!on || has && c.model.isNotEmpty()) ui.settings.setAi(c.copy(on = on)) else message = "Add a key and choose a model first." }
                Txt("What is sent: the words you type in Ask your cinema, and what you typed and it suggested earlier in the same conversation. Your library, history, scores, notes and TMDB key are never sent. The AI answers with titles or steps, and the app looks them up and carries them out itself.", 14, Modifier.padding(top = 14.dp), Medium, p.text, height = 20.sp)
                Txt("It uses your own account, so the service may charge you for it and keeps what you type by its own rules.", 14, Modifier.padding(top = 10.dp), Medium, p.dim, height = 20.sp)
            }
            Card(Modifier.padding(horizontal = 14.dp)) {
                Heading("Service", Modifier.padding(bottom = 12.dp), 18)
                FlowChips { Provider.entries.forEach { x -> Chip(x.label, x == c.provider) { if (x != c.provider) { typed = ""; message = null; ui.settings.setAi(AiChoice(provider = x)) } } } }
                if (c.provider == Provider.Other) { Txt("Any service that works with OpenAI's chat format. The address usually ends in /v1. A new address needs its key again, so that no key goes to the wrong place.", 14, Modifier.padding(top = 14.dp, bottom = 10.dp), Medium, p.dim, height = 20.sp); var base by remember { mutableStateOf(c.base) }; Field(base, "Address", "https://…/v1") { base = it; if (has) { ui.settings.setAiKey(c.provider, null); has = false }; ui.settings.setAi(c.copy(base = it.trim().take(200), on = false, model = "")) } }
            }
            Card(Modifier.padding(horizontal = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Heading("${c.provider.label.takeIf { c.provider != Provider.Other } ?: "AI"} key", Modifier.weight(1f), 18); Txt(if (has) "Saved" else "Not added yet", 14, color = if (has) p.accent else p.dim) }
                Txt("Stored locked on this phone and left out of backups.", 14, Modifier.padding(top = 8.dp, bottom = 14.dp), Medium, p.dim, height = 20.sp)
                KeyField(typed, "AI key", if (has) "Paste a new key to replace it" else "Paste your key here", { typed = it; message = null }) { connect(typed.ifEmpty { null }) }
                message?.let { Txt(it, 14, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = p.accent, height = 20.sp) }
                FlowChips(Modifier.padding(top = 12.dp).bringIntoViewRequester(view)) {
                    if (typed.isNotEmpty()) Chip(if (busy) "Checking…" else "Save key", true) { connect(typed) }
                    else { if (c.provider.keys.isNotEmpty()) Chip("Get a key", !has) { links.openUri(c.provider.keys) }; if (has) { Chip(if (busy) "Checking…" else if (c.model.isEmpty()) "Choose a model" else "Change the model", c.model.isEmpty()) { connect(ui.settings.aiKey(c.provider)) }; Chip("Remove the key", false) { ui.settings.setAiKey(c.provider, null); ui.settings.setAi(c.copy(on = false, model = "")); has = false } } }
                }
                if (c.model.isNotEmpty()) Txt("Model: ${c.model}", 14, Modifier.padding(top = 12.dp), Medium, p.text)
                if (c.model == CLAUDE) Txt("Anthropic keeps requests to this model for 30 days.", 13, Modifier.padding(top = 6.dp), Medium, p.dim)
            }
        }
    }
    models?.let { m -> Sheet("Choose a model", { models = null }) { LazyColumn(Modifier.weight(1f, fill = false)) { items(m) { id -> Choice(id, null, id == c.model) { ui.settings.setAi(c.copy(model = id, on = true)); models = null; message = "The AI is on." } } } } }
}

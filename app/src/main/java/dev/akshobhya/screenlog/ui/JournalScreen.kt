package dev.akshobhya.screenlog.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.akshobhya.screenlog.data.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The optional part of scoring. Every question can stay empty. */
@Composable
fun Memory(v: Viewing, picture: Any?, set: (Viewing) -> Unit, pick: (android.net.Uri?) -> Unit) = Card(Modifier.padding(14.dp, 10.dp)) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) pick(it) }
    Heading("Keep a memory", size = 17); Txt("Only if you feel like it. It stays on this phone.", 14, Modifier.padding(top = 5.dp, bottom = 14.dp), Medium, pal.dim)
    Field(v.stood, "What stood out?", "What stood out?") { set(v.copy(stood = it.take(500))) }
    Field(v.keep, "What will you remember about it?", "What will you remember?", Modifier.padding(top = 10.dp)) { set(v.copy(keep = it.take(500))) }
    Txt("Would you recommend it?", 15, Modifier.padding(4.dp, 16.dp, 0.dp, 10.dp), color = pal.text)
    FlowChips { Chip("Yes", v.recommend == true) { set(v.copy(recommend = if (v.recommend == true) null else true)) }; Chip("No", v.recommend == false) { set(v.copy(recommend = if (v.recommend == false) null else false)) } }
    if (picture != null) {
        AsyncImage(picture, "Your picture", Modifier.padding(top = 14.dp).fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
        FlowChips(Modifier.padding(top = 10.dp)) { Chip("Another picture", false) { ask.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }; Chip("Remove it", false) { pick(null) } }
    } else FlowChips(Modifier.padding(top = 14.dp)) { Chip("Add a picture", false) { ask.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
}

/** What you wrote about one viewing. */
@Composable
fun MemoryText(v: Viewing, careful: Boolean, modifier: Modifier = Modifier) {
    val ui = LocalUi.current; val p = pal
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        if (v.photo != null) AsyncImage(ui.photos.file(v.photo), "Your picture", Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, p.line, RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
        val said = listOfNotNull(v.note.ifEmpty { null }, v.stood.ifEmpty { null }?.let { "What stood out: $it" }, v.keep.ifEmpty { null }?.let { "What I'll remember: $it" }).joinToString("\n")
        if (said.isNotEmpty()) Covered(said, careful && v.spoiler, "Note with spoilers", size = 15)
        if (v.recommend != null) Txt(if (v.recommend) "You'd recommend it" else "You wouldn't recommend it", 14, color = p.accent)
    }
}

@Composable
fun JournalScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val zone = ZoneId.systemDefault(); val careful by ui.settings.careful.collectAsStateWithLifecycle()
    val kept = remember(l) { l.viewings.filter { it.isMemory }.groupBy { monthOf(it.at) } }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Top("Journal") { val n = kept.values.sumOf { it.size }; if (n > 0) Txt(if (n == 1) "1 memory" else "$n memories", 14, color = p.dim) } }
        if (kept.isEmpty()) item { Nothing("Your journal is empty", "After you finish something you can write a line about it, or add a picture. It all stays on this phone.", modifier = Modifier.padding(top = 60.dp)) }
        kept.forEach { (month, views) ->
            item(key = month) { Heading(month, Modifier.padding(20.dp, 12.dp, 20.dp, 2.dp), 18) }
            items(views, key = { it.id }) { v ->
                val t = l.titles[v.title] ?: return@items
                Card(Modifier.padding(horizontal = 14.dp).animateItem()) {
                    Row(Modifier.tap("Open your viewing of ${t.name}", RoundedCornerShape(16.dp)) { ui.go("viewing/${v.id}") }.padding(bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Art(t, "w185", Modifier.size(46.dp, 62.dp).clip(RoundedCornerShape(13.dp)))
                        Column(Modifier.weight(1f)) {
                            Txt(t.name + if (t.isFilm) "" else ", S${v.season} E${v.episode}", 16, weight = Heavy, lines = 2)
                            Txt(listOf(dayOf(v.at, zone).format(DateTimeFormatter.ofPattern("EEE d MMM")), v.mood.replace("|", ", ").lowercase()).filter { it.isNotEmpty() }.joinToString(", "), 14, Modifier.padding(top = 3.dp), Medium, p.dim)
                        }
                        if (v.score != null) Txt(oneDecimal(v.score), 22, weight = Heavy, color = p.accent)
                    }
                    MemoryText(v, careful)
                }
            }
        }
    }
}

fun monthOf(at: Long): String = dayOf(at, ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM yyyy"))

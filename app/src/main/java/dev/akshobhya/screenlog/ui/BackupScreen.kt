package dev.akshobhya.screenlog.ui

import android.content.Context
import android.database.SQLException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A file you chose, read and compared with your library, but not added yet. */
private class Ready(val b: Bring, val wrong: List<String>, val choices: Choices?, val pictures: File)

/** A library of 3,000 titles and 20,000 viewings is about 5 MB. Much more doesn't fit in an app's memory. */
private const val MOST = 30L * 1024 * 1024
private const val MOST_PICTURES = 2_000L * 1024 * 1024

/** Reads all of it, or gives up on a file far bigger than any library. */
private fun InputStream.text(): String {
    val out = java.io.ByteArrayOutputStream(); val part = ByteArray(64 * 1024)
    while (true) { val n = read(part); if (n < 0) break; out.write(part, 0, n); if (out.size() > MOST) throw BadFile("This file is too big to be a copy of your library.") }
    return out.toString("UTF-8")
}

private suspend fun save(ctx: Context, ui: Ui, l: Lib, to: Uri, kind: Int) = withContext(Dispatchers.IO) {
    val copy = if (kind < 2) ui.repo.copy(l, ui.settings.choices) else null
    (ctx.contentResolver.openOutputStream(to, "wt") ?: throw IOException()).use { out ->
        when (kind) {
            0 -> ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("library.json")); z.write(copy!!.toJson().toByteArray()); z.closeEntry()
                copy.viewings.mapNotNull { it.photo }.distinct().map(ui.photos::file).filter { it.exists() }.forEach { f -> z.putNextEntry(ZipEntry("photos/${f.name}")); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
            1 -> out.write(copy!!.toJson().toByteArray())
            else -> out.write(l.toCsv(ZoneId.systemDefault()).toByteArray())
        }
    }
    if (kind < 2) ui.settings.copied = System.currentTimeMillis()
}

private suspend fun read(ctx: Context, ui: Ui, l: Lib, from: Uri, busy: (String) -> Unit): Ready = withContext(Dispatchers.IO) {
    val zone = ZoneId.systemDefault(); val pictures = File(ctx.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
    fun open() = ctx.contentResolver.openInputStream(from)?.buffered() ?: throw IOException()
    val zip = open().use { it.read() == 'P'.code && it.read() == 'K'.code }
    val text = if (!zip) open().use { it.text() } else ZipInputStream(open()).use { z ->
        var found: String? = null; var size = 0L
        while (true) {
            val e = z.nextEntry ?: break; val name = e.name.removePrefix("photos/")
            if (e.name == "library.json") found = z.text()
            // Only names this app makes itself; anything else in the file is skipped.
            else if (e.name == "photos/$name" && PHOTO.matches(name)) { File(pictures, name).outputStream().use { size += z.copyTo(it) }; if (size > MOST_PICTURES) throw BadFile("This file is too big to be a copy of your library.") }
        }
        found ?: throw BadFile("This isn't a copy made by The Watcher.")
    }
    if (text.trimStart('\uFEFF', ' ', '\n', '\r').startsWith("{")) { val (c, wrong) = readCopy(text); return@withContext Ready(l.bring(c, zone), wrong, c.choices, pictures) }
    if ('\u0000' in text) throw BadFile("This isn't a copy from The Watcher or a CSV file.")
    val (rows, wrong) = readCsv(text, zone); val unsure = rows.filter { it.key == null }; val names = unsure.groupBy { Triple(it.name.lowercase(), it.year, it.film) }
    val found = HashMap<Row, Title>(); val missing = ArrayList<String>(); var n = 0
    for ((_, same) in names) {
        busy("Looking up ${++n} of ${names.size}")
        val t = ui.repo.find(l, same[0]); if (t != null) same.forEach { found[it] = t } else missing += "Line ${same[0].line}: TMDB has no ${if (same[0].film) "film" else "series"} called \"${same[0].name}\"" + (same[0].year?.let { " from $it" } ?: "")
    }
    Ready(l.bring(l.fromRows(rows, found), zone), wrong + missing, null, pictures)
}

private const val NO_ROOM = "That didn't work, so nothing was added. Check there's room on your phone, and choose the file again."

@Composable
fun BackupScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf<String?>(null) }; var ready by remember { mutableStateOf<Ready?>(null) }; var trouble by remember { mutableStateOf<String?>(null) }; var all by remember { mutableStateOf(false) }
    fun saver(kind: Int, scope: CoroutineScope): (Uri?) -> Unit = { to ->
        // The app's own scope: leaving the page must not cut a file in half.
        if (to != null) scope.launch { said = "Saving"; said = try { save(ctx, ui, l, to, kind); "Saved." } catch (e: IOException) { "That didn't work. Check there's room, and try another folder." } catch (e: SecurityException) { "Android didn't allow saving there. Try another folder." } }
    }
    val zip = rememberLauncherForActivityResult(CreateDocument("application/zip"), saver(0, ui.scope)); val json = rememberLauncherForActivityResult(CreateDocument("application/json"), saver(1, ui.scope)); val csv = rememberLauncherForActivityResult(CreateDocument("text/csv"), saver(2, ui.scope))
    val open = rememberLauncherForActivityResult(OpenDocument()) { from ->
        if (from != null) scope.launch {
            trouble = null; ready = null; busy = "Reading the file"
            try { ready = read(ctx, ui, l, from) { busy = it } } catch (e: BadFile) { trouble = e.message } catch (e: IOException) { trouble = "This file is damaged or can't be read." } catch (e: SecurityException) { trouble = "This file can't be read." }
            catch (e: TmdbProblem) { trouble = "${e.message}. It's needed to look up the titles in this file, so nothing was added." }
            busy = null
        }
    }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Top("Back up and import")
        Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("Save a copy", size = 18)
            Txt("You choose where it goes. Your TMDB key is never part of it.", 14, Modifier.padding(top = 6.dp, bottom = 8.dp), Medium, p.dim, height = 20.sp)
            Choice("Everything", "Your whole library with your pictures, for a new phone", false) { zip.launch("The Watcher $today.zip") }
            Choice("Everything, without pictures", "One JSON file", false) { json.launch("The Watcher $today.json") }
            Choice("Your viewing history", "A CSV file for any spreadsheet", false) { csv.launch("The Watcher history $today.csv") }
            val last = ui.settings.copied
            Txt(said ?: if (last > 0) "Last full copy: ${shortDay(dayOf(last, ZoneId.systemDefault())).lowercase()}" else "You haven't saved a full copy yet.", 14, Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), color = if (said != null) p.accent else p.dim)
        }
        Card(Modifier.padding(horizontal = 14.dp)) {
            Heading("Bring in a file", size = 18)
            Txt("A copy from The Watcher, or a CSV with a title and a date for each viewing, such as a Letterboxd diary. You see what's in it before anything is added.", 14, Modifier.padding(top = 6.dp, bottom = 14.dp), Medium, p.dim, height = 20.sp)
            if (busy == null) BigBtn("Choose a file", Ico.Plus, Modifier.fillMaxWidth(), solid = ready == null) { open.launch(arrayOf("*/*")) } else Txt(busy!!, 15, Modifier.padding(vertical = 14.dp), color = p.accent)
            trouble?.let { Txt(it, 15, Modifier.padding(top = 12.dp), Medium, height = 21.sp) }
        }
        ready?.let { r ->
            Card(Modifier.padding(horizontal = 14.dp), edge = p.accent) {
                val b = r.b; val films = b.viewings.count { it.title[0] == 'm' }; val episodes = b.viewings.size - films
                fun n(i: Int, one: String, many: String = one + "s") = if (i == 0) null else "$i ${if (i == 1) one else many}"
                Heading(if (b.isEmpty) "Nothing new in this file" else "This adds", size = 18)
                listOfNotNull(
                    n(films, "film viewing"), n(episodes, "episode viewing"), n(b.lists, "title on To watch", "titles on To watch"), n(b.ratings.size, "score of a whole series or an old one", "scores of whole series or old ones"), n(b.tracks.size, "status", "statuses"),
                    n(b.sittings.size, "saved place", "saved places"), n(b.shelves.size, "collection"), n(b.smarts.size, "smart collection"), n(b.plans.size, "plan"), n(b.follows.size, "title you follow", "titles you follow"), n(b.fans.size, "person you follow", "people you follow"), n(b.universes.size, "universe"),
                ).forEach { Txt(it, 17, Modifier.padding(top = 8.dp), Heavy) }
                b.viewings.takeIf { it.isNotEmpty() }?.let { v -> Txt("From ${monthName(v.minOf { it.at })} to ${monthName(v.maxOf { it.at })}", 14, Modifier.padding(top = 8.dp), Medium, p.dim) }
                if (b.same.isNotEmpty()) Txt("${n(b.same.size, "viewing")} ${if (b.same.size == 1) "is" else "are"} in your history already and won't be added twice.", 15, Modifier.padding(top = 12.dp), Medium, p.text, height = 21.sp)
                if (r.wrong.isNotEmpty()) {
                    Txt("${n(r.wrong.size, "row or title", "rows or titles")} can't be used:", 15, Modifier.padding(top = 12.dp), color = p.accent)
                    r.wrong.take(if (all) 200 else 4).forEach { Txt(it, 14, Modifier.padding(top = 5.dp), Medium, p.text, height = 19.sp) }
                    if (r.wrong.size > 4 && !all) Chip("Show all", false, Modifier.padding(top = 10.dp)) { all = true }
                }
                if (!b.isEmpty) BigBtn("Add to my library", Ico.Check, Modifier.padding(top = 16.dp).fillMaxWidth()) {
                    val new = l.library.isEmpty(); ready = null; busy = "Adding"
                    ui.scope.launch {
                        trouble = try {
                        withContext(Dispatchers.IO) { b.viewings.mapNotNull { it.photo }.forEach { f -> File(r.pictures, f).takeIf { it.exists() }?.copyTo(ui.photos.file(f), overwrite = true) }; r.pictures.deleteRecursively() }
                        ui.repo.bring(b); if (new) r.choices?.let(ui.settings::use)
                        "Done. Lengths and pictures that are missing fill in the next few times you open the app."
                        } catch (e: IOException) { NO_ROOM } catch (e: SQLException) { NO_ROOM }
                        busy = null
                    }
                } else Chip("Close", false, Modifier.padding(top = 14.dp)) { ready = null }
            }
        }
    }
}

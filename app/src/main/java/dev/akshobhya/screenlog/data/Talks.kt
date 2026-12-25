package dev.akshobhya.screenlog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** A conversation you chose to keep: the words and which titles were shown. Opening it runs nothing again. */
@Serializable data class Talk(val id: Long, val name: String, val said: List<Said>)
@Serializable data class Said(val asked: String, val text: String, val titles: List<String> = emptyList())

fun talkOf(turns: List<Turn>, at: Long) = Talk(at, turns.first().asked.take(80), turns.map { t -> Said(t.asked, t.answers.joinToString("\n") { it.text }, t.answers.flatMap { it.shown }.map { it.t.key }.distinct().take(60)) })
fun Talk.turns(titles: Map<String, Title>) = said.map { s -> Turn(s.asked, listOf(Answer(s.text, shown = s.titles.mapNotNull(titles::get).map { Shown(it) }))) }

/** Only what you save is here. The conversation you're in is forgotten when the app closes. */
class Talks(private val file: File) {
    suspend fun all(): List<Talk> = withContext(Dispatchers.IO) { runCatching { Json.decodeFromString<List<Talk>>(file.readText()) }.getOrDefault(emptyList()) }
    suspend fun save(list: List<Talk>) = withContext(Dispatchers.IO) { if (list.isEmpty()) file.delete() else { val new = File(file.path + ".new"); new.writeText(Json.encodeToString(list)); new.renameTo(file) }; Unit }
}

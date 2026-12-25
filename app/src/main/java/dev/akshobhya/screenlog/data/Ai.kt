package dev.akshobhya.screenlog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.UnknownServiceException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

// The optional AI. It gets what you typed and nothing else, and it can only answer with [Step]s, which the app checks and carries out itself.

/** [keys] is the page where you make a key. */
enum class Provider(val label: String, val base: String, val keys: String) {
    Claude("Claude", "https://api.anthropic.com/v1", "https://platform.claude.com/settings/keys"), Gemini("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey"),
    OpenAI("OpenAI", "https://api.openai.com/v1", "https://platform.openai.com/api-keys"), Groq("Groq", "https://api.groq.com/openai/v1", "https://console.groq.com/keys"), OpenRouter("OpenRouter", "https://openrouter.ai/api/v1", "https://openrouter.ai/settings/keys"),
    Other("Other", "", ""),
}
/** [base] is only used for [Provider.Other]: any service that speaks OpenAI's chat format. */
@Serializable data class AiChoice(val on: Boolean = false, val provider: Provider = Provider.Claude, val model: String = "", val base: String = "") {
    val address get() = if (provider == Provider.Other) base.trim().trimEnd('/') else provider.base
}

class AiProblem(message: String) : Exception(message)
class Plans(val steps: List<Step>, val say: String)

const val CLAUDE = "claude-opus-5-6"
private val CHAT = Regex("embed|whisper|tts|audio|image|imagen|veo|video|moderation|guard|realtime|transcribe|dall|sora|aqa|rerank|speech", RegexOption.IGNORE_CASE)
private val lenient = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

class Ai(http: OkHttpClient, private val choice: () -> AiChoice, private val key: (Provider) -> String?) {
    // A model may think for a while; TMDB's limits are too short for that.
    private val http = http.newBuilder().readTimeout(90, TimeUnit.SECONDS).callTimeout(100, TimeUnit.SECONDS).build()

    /** Models your key can use, which also shows that the key works. */
    suspend fun models(c: AiChoice, key: String): List<String> = names(send(c, key, "models" + if (c.provider == Provider.Claude) "?limit=100" else "", null))

    /** [earlier] is what you typed before in this conversation. */
    suspend fun plan(text: String, earlier: List<String>, today: LocalDate): Plans {
        val c = choice(); val k = key(c.provider) ?: throw AiProblem("Add your AI key in Settings first.")
        if (c.model.isEmpty()) throw AiProblem("Choose a model for the AI in Settings first.")
        val asked = (if (earlier.isEmpty()) "" else "Asked before, oldest first:\n" + earlier.takeLast(6).joinToString("\n") { "- " + it.take(500) } + "\n\n") + "Asked now:\n" + text.take(1000)
        return readPlans(said(send(c, k, if (c.provider == Provider.Claude) "messages" else "chat/completions", request(c, asked, today)), c.provider))
    }

    private suspend fun send(c: AiChoice, key: String, path: String, body: JsonObject?): String = withContext(Dispatchers.IO) {
        val who = if (c.provider == Provider.Other) "The AI service" else c.provider.label
        val url = "${c.address}/$path".toHttpUrlOrNull() ?: throw AiProblem("That address isn't valid. It should start with https://")
        val call = try {
            Request.Builder().url(url).apply {
                if (c.provider == Provider.Claude) { header("x-api-key", key); header("anthropic-version", "2026-10-21"); if (body?.containsKey("fallbacks") == true) header("anthropic-beta", "server-side-fallback-2026-07-01") } else header("Authorization", "Bearer $key")
                if (body != null) post(body.toString().toRequestBody("application/json".toMediaType()))
            }.build()
        } catch (e: IllegalArgumentException) { throw AiProblem("That key has characters a key can't have. Copy it again.") } // OkHttp's own message would repeat the key.
        try {
            http.newCall(call).execute().use { r ->
                when (r.code) {
                    in 200..299 -> r.body.string()
                    401, 403 -> throw AiProblem("$who didn't accept your key. Check it in Settings.")
                    402 -> throw AiProblem("$who says your account has no credit left.")
                    404 -> throw AiProblem("$who doesn't know that model or address. Choose another in Settings.")
                    429 -> throw AiProblem("$who says you've used it too much for now. Try again later.")
                    400 -> throw AiProblem(if ("credit" in r.body.string()) "$who says your account has no credit left." else "$who didn't understand the request. Try another model in Settings.")
                    else -> throw AiProblem("$who is having trouble. Try again in a minute.")
                }
            }
        } catch (e: UnknownServiceException) { throw AiProblem("That address isn't secure, so your key wasn't sent. It has to start with https://")
        } catch (e: IOException) { throw AiProblem("$who can't be reached. Your library still answers without it.") }
    }
}

internal fun names(json: String): List<String> = runCatching { Json.parseToJsonElement(json).jsonObject["data"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content } }.getOrElse { throw AiProblem("That address didn't answer like an AI service.") }.filter { !CHAT.containsMatchIn(it) }.sorted()

internal fun request(c: AiChoice, asked: String, today: LocalDate): JsonObject = buildJsonObject {
    fun message(role: String, text: String) = buildJsonObject { put("role", role); put("content", text) }
    put("model", c.model)
    if (c.provider == Provider.Claude) {
        put("max_tokens", 16_000); put("system", brief(today)); putJsonArray("messages") { add(message("user", asked)) }
        // Older models don't take these two.
        if (c.model == CLAUDE) { putJsonObject("output_config") { put("effort", "low") }; put("fallbacks", "default") }
    } else putJsonArray("messages") { add(message("system", brief(today))); add(message("user", asked)) }
}

/** The words of the reply, without any thinking. */
internal fun said(json: String, p: Provider): String = try {
    val o = Json.parseToJsonElement(json).jsonObject
    if (p == Provider.Claude) {
        if (o["stop_reason"]?.jsonPrimitive?.contentOrNull == "refusal") throw AiProblem("The AI declined to answer that.")
        o["content"]!!.jsonArray.map { it.jsonObject }.last { it["type"]?.jsonPrimitive?.content == "text" }["text"]!!.jsonPrimitive.content
    } else o["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
} catch (e: AiProblem) { throw e } catch (e: Exception) { throw AiProblem("The AI gave no usable answer. Try again, or say it differently.") }

/** Keeps only what the app understands. A step with anything unknown in it is dropped, never guessed at. */
fun readPlans(text: String): Plans {
    val o = runCatching { lenient.parseToJsonElement(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1)).jsonObject }.getOrElse { throw AiProblem("The AI gave no usable answer. Try again, or say it differently.") }
    val steps = (o["steps"] as? JsonArray).orEmpty().take(8).mapNotNull { s -> runCatching { lenient.decodeFromJsonElement<Step>(s) }.getOrNull()?.clean() }
    val say = (o["say"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim().take(600)
    if (steps.isEmpty() && say.isEmpty()) throw AiProblem("The AI gave no usable answer. Try again, or say it differently.")
    return Plans(steps, say)
}
/** The AI knows names only. Numbers and ids it might make up don't get through. */
private fun Step.clean() = copy(
    names = names.filter { it.name.isNotBlank() }.take(40).map { it.copy(name = it.name.trim().take(200), why = it.why.trim().take(200), key = null, kind = it.kind?.takeIf { k -> k == "film" || k == "series" }) },
    rules = rules.take(12).map { r -> r.copy(values = r.values.take(20).map { it.substringAfter(':').trim().take(100) }) }, text = text.trim().take(300),
    number = number?.takeIf { it in 0.0..10.0 }, from = from?.takeIf { date(it) != null }, to = to?.takeIf { date(it) != null }, limit = limit?.coerceIn(1, 100), minutes = minutes?.coerceIn(10, 600),
)

/** What the AI is told about the app. Nothing about you is in it. */
internal fun brief(today: LocalDate) = """You turn what someone types into steps for their film and series tracker app. You can't see their library, history or scores, and you never will: the app runs your steps on the phone and shows the result. Today is $today.

Answer with one JSON object and nothing else: {"steps":[...],"say":"..."}
"say" is one short plain sentence, or "" when the steps speak for themselves. Never claim in it what is in their library, or that something was done.

Every step has "do" and only the fields it needs:
Find: titles in their library that match "rules". Also "sort", "low" (worst first), "limit".
History: what they watched between days "from" and "to", with totals.
Tonight: something from their own library to watch now. Also "minutes", "feel", "rules".
Similar: titles they saved that are like "names". Without names: like their favourites.
Unusual: something outside their usual genres. Genres, Taste, Rare: their favourite genres, how their taste changed, what they rarely watch.
People: who they score highest, with "role". Follows: who they follow, with "role".
Next: the next episode, or with a World rule the next title in that universe. Universe: progress in the universe in a World rule. Collections: their smart collections, one by name in "names".
MakeCollection: a collection that fills itself by "rules", with a short name in "text".
Watch: mark as watched. Also "season", "episode", and the day in "from". Unwatch, List and Unlist (their To watch list), Pause, Drop, Resume. Score: "number" from 0 to 10.
FollowPerson, UnfollowPerson, FollowUniverse, UnfollowUniverse, RemoveUniverse: by "names". AddToShelf: "names" to their own collection called "text".
AddUniverse: add a universe or film series they don't have. Its name in "text" and in "names" every film and series that belongs to it, from what you know.
Suggest: titles you recommend yourself, 5 to 8 in "names" unless they ask for a number, each with "why" in under 12 words. Use it when they want new ideas, describe a film whose name they forgot, or ask for titles their library may not have.
Open: a title, person or universe by name.

"names" is a list of {"name","year","kind":"film" or "series","why"}. Give the original release title in English and the year when you know them. Only real titles.
"rules" is a list of {"trait","op","values":[...]} or {"trait","op","number"}; all of them must hold.
With op Is or IsNot and values: Kind (film, series), Genre (TMDB names such as Science Fiction, Thriller), Language and Country (two-letter codes), State (unseen, seen, watching, paused, dropped, listed), Director, Actor, Composer, Writer, Camera (full names), Streaming (mine), World (a universe's name).
With op Below, AtMost, Equal, AtLeast or Above and number: Year, Length (minutes), Score (their own), Rewatches. With op Within or Before and number of days: Watched, Added.
sort: ${Sort.entries.joinToString()}. feel: ${Feel.entries.joinToString()}. role: ${Role.entries.joinToString()}.

Use Find, History and the like for questions about them, Suggest for your own ideas. Only change something when they ask for it. When it's unclear what they mean, give no steps and ask in "say". When it has nothing to do with films or series, say so in "say".
Example: "mark dune 2 as watched and give it a 9" -> {"steps":[{"do":"Watch","names":[{"name":"Dune: Part Two","year":2024,"kind":"film"}]},{"do":"Score","names":[{"name":"Dune: Part Two","year":2024,"kind":"film"}],"number":9}],"say":""}"""

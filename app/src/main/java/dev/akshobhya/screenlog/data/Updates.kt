package dev.akshobhya.screenlog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** A newer version of the app: its number, what's new and where its APK is. */
@Serializable
data class Update(val version: String, val news: List<String>, val link: String)

@Serializable private class Latest(@SerialName("tag_name") val tag: String, val body: String? = null, val assets: List<Asset> = emptyList())
@Serializable private class Asset(@SerialName("browser_download_url") val link: String)

private val VERSION = Regex("v?(\\d{1,5})\\.(\\d{1,5})\\.(\\d{1,5})")
/** Only this app's own files, so that a strange answer can't send you anywhere else. */
private val APK = Regex("https://github\\.com/phanimapvs/the-watcher/releases/download/[\\w.-]+/[\\w.-]+\\.apk")
private val json = Json { ignoreUnknownKeys = true }

private fun parts(v: String) = VERSION.matchEntire(v)?.groupValues?.drop(1)?.map { it.toInt() }
/** By number: 0.10.0 comes after 0.9.0. */
fun newer(a: String, b: String): Boolean {
    val x = parts(a) ?: return false; val y = parts(b) ?: return false
    return x.zip(y).firstOrNull { (m, n) -> m != n }?.let { (m, n) -> m > n } ?: false
}

/** What GitHub says about the latest release, or null when [mine] is just as new. */
fun readUpdate(answer: String, mine: String): Update? {
    val r = try { json.decodeFromString<Latest>(answer) } catch (e: SerializationException) { throw IOException(e) }
    val link = r.assets.firstOrNull { APK.matches(it.link) }?.link
    if (link == null || !newer(r.tag, mine)) return null
    return Update(r.tag.removePrefix("v"), r.body.orEmpty().lines().filter { it.startsWith("- ") }.take(5).map { it.drop(2).trim().take(200) }, link)
}

class Updates(private val http: OkHttpClient, private val url: String, private val mine: String) {
    /** Throws an IOException when GitHub can't be asked. It's told nothing about you or your library. */
    suspend fun check(): Update? = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("${r.code}")
            readUpdate(r.body.string(), mine)
        }
    }
}

package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class UpdatesTest {
    private val apk = "https://github.com/phanimapvs/the-watcher/releases/download/v0.12.0/The-Watcher-0.12.0.apk"
    private fun answer(tag: String = "v0.12.0", link: String = apk) = """{"tag_name":"$tag","draft":false,"body":"Intro\r\n\r\n- One\r\n- Two\r\n\r\n**Install:** x","assets":[{"browser_download_url":"https://github.com/phanimapvs/the-watcher/notes.txt"},{"browser_download_url":"$link"}]}"""

    @Test fun onlyANewerVersionCounts() {
        assertEquals(Update("0.12.0", listOf("One", "Two"), apk), readUpdate(answer(), "0.11.0"))
        assertNull("the same", readUpdate(answer(), "0.12.0")); assertNull("older", readUpdate(answer("v0.9.0"), "0.10.0")); assertNull(readUpdate(answer("nightly"), "0.10.0"))
        assertTrue(newer("0.10.0", "0.9.9")); assertTrue(newer("1.0.0", "0.99.0")); assertFalse(newer("0.9.9", "0.10.0"))
    }

    @Test fun onlyThisAppsOwnFileIsOffered() {
        listOf("https://evil.example/The-Watcher.apk", "http://github.com/phanimapvs/the-watcher/releases/download/v0.12.0/a.apk", "https://github.com/someone/else/releases/download/v1/a.apk", "https://github.com/phanimapvs/the-watcher/releases/download/../../../x/a.apk", "$apk?x=.zip").forEach { assertNull(it, readUpdate(answer(link = it), "0.11.0")) }
        assertThrows(IOException::class.java) { readUpdate("<html>login</html>", "0.11.0") }; assertThrows(IOException::class.java) { readUpdate("{}", "0.11.0") }
    }

    @Test fun problemsAreNotTakenForNoUpdate() {
        val web = MockWebServer(); web.start(); val u = Updates(OkHttpClient(), web.url("/latest").toString(), "0.11.0")
        web.enqueue(MockResponse.Builder().body(answer()).build()); assertEquals("0.12.0", runBlocking { u.check() }!!.version)
        web.enqueue(MockResponse.Builder().code(403).build()); assertThrows(IOException::class.java) { runBlocking { u.check() } }
        web.close(); assertThrows(IOException::class.java) { runBlocking { u.check() } }
    }
}

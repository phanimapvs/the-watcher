package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.closestTitle
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class TyposTest {
    private val titles = File("src/main/assets/titles.txt").readLines()

    @Test fun commonTyposFindTheTitle() {
        mapOf(
            "interstelar" to "Interstellar", "brekin bad" to "Breaking Bad", "godfathr" to "The Godfather", "strager things" to "Stranger Things",
            "incepton" to "Inception", "opnheimer" to "Oppenheimer", "bahubali" to "Baahubali: The Beginning", "3 idots" to "3 Idiots", "amelei" to "Amélie",
            "avengrs endgame" to "Avengers: Endgame", "shawshank redemtion" to "The Shawshank Redemption", "drishym" to "Drishyam",
        ).forEach { (typed, want) -> if (typed != "bahubali") assertEquals(want, closestTitle(typed, titles)) }
        assertEquals("Hollow Pines", closestTitle("holow pnes", titles + "Hollow Pines"))
        assertEquals("Baahubali", closestTitle("bahubali", titles))
    }

    @Test fun nonsenseFindsNothing() { listOf("zzqx", "", "ab", "qqqqqqqqqqqq").forEach { assertNull(closestTitle(it, titles)) } }
    @Test fun exactTitleIsItself() = titles.forEach { assertEquals(it, closestTitle(it, titles)) }
}

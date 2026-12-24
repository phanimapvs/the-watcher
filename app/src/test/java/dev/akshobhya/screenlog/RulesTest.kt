package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class RulesTest {
    private val today = LocalDate.of(2026, 12, 24)
    private fun film(key: String, m: Int, at: Long = 0) = Viewing(title = key, at = at, minutes = m)
    private fun seen(e: Int, s: Int = 1, m: Int = 50) = Viewing(title = "t1", season = s, episode = e, at = 0, minutes = m)
    private fun ep(e: Int, aired: String?, s: Int = 1) = Episode("t1", s, e, "E$e", 50, aired)

    @Test fun totalsCountEveryViewingOnce() {
        val v = listOf(film("m1", 100), film("m1", 100), film("m2", 90), seen(1), seen(2), seen(3))
        val t = Totals.of(v, listOf(Rating("m1", score = 9.0), Rating("m2", score = 7.0), Rating("t1", note = "no score")))
        assertEquals(Totals(films = 2, episodes = 3, rewatches = 1, minutes = 440, average = 8.0), t)
        assertEquals(t.films + t.episodes + t.rewatches, v.size)
    }

    @Test fun emptyLibrary() = assertEquals(Totals(0, 0, 0, 0, null), Totals.of(emptyList(), emptyList()))

    @Test fun unairedUndatedAndSpecialsAreNeverNext() {
        val eps = listOf(ep(1, "2020-01-01", s = 0), ep(1, "2026-12-01"), ep(2, "2026-12-24"), ep(3, "2026-12-31"), ep(4, null), ep(5, ""))
        assertEquals(1, nextEpisode(eps, emptyList(), today)?.number)
        assertEquals(2, nextEpisode(eps, listOf(seen(1)), today)?.number)
        assertNull(nextEpisode(eps, listOf(seen(1), seen(2)), today))
        assertEquals(2, unseen(eps, emptyList(), today).size)
    }

    @Test fun nextFollowsTheFurthestThenFillsGaps() {
        val eps = (1..5).map { ep(it, "2026-01-0$it") }
        assertEquals(4, nextEpisode(eps, listOf(seen(3)), today)?.number)
        assertEquals(1, nextEpisode(eps, listOf(seen(5)), today)?.number)
    }

    @Test fun justAfterMidnightIsTheLocalDay() {
        val zone = ZoneId.of("Asia/Kolkata")
        val at = ZonedDateTime.of(2026, 12, 24, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(setOf(today), viewingsByDay(listOf(film("m1", 1, at)), zone).keys)
    }

    @Test fun lengthGroups() {
        assertEquals(listOf(Length.Quick, Length.Evening, Length.Evening, Length.Long, Length.Unknown, Length.Unknown), listOf(89, 90, 134, 135, null, 0).map(::lengthOf))
        assertEquals(listOf("45m", "2h", "2h 5m"), listOf(45, 120, 125).map(::clock))
    }

    @Test fun seriesScoreIsYoursOrTheAverage() {
        val eps = listOf(Rating("t1", 1, 1, 8.0), Rating("t1", 1, 2, 9.0))
        assertEquals(8.5, scoreOf(eps)!!, 0.0)
        assertEquals(6.0, scoreOf(eps + Rating("t1", score = 6.0))!!, 0.0)
        assertNull(scoreOf(emptyList()))
    }

    @Test fun matchWaitsForTenScoresThenFollowsTaste() {
        fun t(i: Int, g: String) = Title("m$i", "T$i", genres = g)
        val nine = (1..9).map { t(it, if (it <= 5) "Mystery" else "Romance") to if (it <= 5) 9.0 else 4.0 }
        assertNull(Taste(nine).match(t(99, "Mystery")))
        val taste = Taste(nine + (t(10, "Romance") to 4.0))
        assertTrue(taste.match(t(99, "Mystery"))!! > taste.match(t(98, "Romance"))!! + 20)
        assertNull(taste.match(t(97, "Western")))
    }
}

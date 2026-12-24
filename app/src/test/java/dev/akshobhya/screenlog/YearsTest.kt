package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class YearsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun film(i: Int, genre: String = "Drama", by: String = "") = Title("m$i", "Film $i", minutes = 100, genres = genre, director = by)
    private var id = 0L
    private fun saw(i: Int, day: String, score: Double? = null) = Viewing(++id, "m$i", at = at("${day}T21:00"), minutes = 100, score = score)
    private fun lib(titles: List<Title>, views: List<Viewing>) = Lib(titles, emptyList(), views, emptyList(), emptyList(), today = LocalDate.of(2026, 12, 24))

    @Test fun monthsFollowYourOwnClock() {
        val l = lib(listOf(film(1), film(2)), listOf(saw(1, "2026-01-31").copy(at = at("2026-01-31T23:59")), saw(2, "2026-02-01").copy(at = at("2026-02-01T00:01")), saw(2, "2026-02-10", 7.0)))
        val m = l.months(zone)
        assertEquals(listOf(YearMonth.of(2026, 2), YearMonth.of(2026, 1)), m.map { it.at }); assertEquals(1, m[0].p.films); assertEquals(200, m[0].p.minutes); assertEquals(2, m[0].days.size)
        assertEquals("the last day counts", 1, l.period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), zone).views.size)
    }

    @Test fun nothingIsClaimedFromTooLittle() {
        val l = lib((1..9).map { film(it) }, (1..4).map { saw(it, "2025-03-0$it", 9.0) } + (5..9).map { saw(it, "2026-03-0$it", 5.0) })
        assertTrue(l.shifts(l.yearOf(2025, zone), l.yearOf(2026, zone), "2025", "2026").isEmpty()); assertTrue(l.yearbook(2025, zone).isEmpty()); assertTrue(l.yearbook(2024, zone).isEmpty())
        assertFalse(l.yearbook(2026, zone).any { it.kicker == "How your taste moved" })
    }

    @Test fun shiftsSayWhatChanged() {
        val old = (1..5).map { film(it, "Drama") }; val new = (6..10).map { film(it, "Horror", if (it < 8) "Rao" else "") }
        val l = lib(old + new, old.mapIndexed { i, t -> saw(t.id, "2025-03-0${i + 1}", 8.0) } + new.mapIndexed { i, t -> saw(t.id, "2026-03-0${i + 1}", if (i < 2) 9.0 else 6.0) })
        val s = l.shifts(l.yearOf(2025, zone), l.yearOf(2026, zone), "2025", "2026").associate { it.what to it.said }
        assertEquals("You were stricter in 2026: 8.0 from 5 scores, then 7.2 from 5.", s["Your scores"]); assertEquals("From drama in 2025 to horror in 2026.", s["Your main genre"])
        assertEquals("You watched horror for the first time in 2026.", s["New genres"]); assertEquals("Rao: 2 films, 9.0 on average.", s["New favourites"]); assertFalse("Your mix" in s)
    }

    @Test fun yearbookPages() {
        val views = (1..6).map { saw(it, "2026-0$it-10", if (it == 1) 3.0 else 8.0) } + saw(2, "2026-09-01", 9.5).copy(keep = "The rain", note = "x") + saw(9, "2025-01-01") 
        val b = lib((1..9).map { film(it) }, views).yearbook(2026, zone).associateBy { it.kicker }
        assertEquals("6", b["Films"]!!.big); assertEquals("9.5", b["Your highest score"]!!.big); assertEquals("Film 1. They can't all be good.", b["Your lowest score"]!!.said); assertEquals("Film 2", b["Back for more"]!!.big)
        assertEquals("\u201CThe rain\u201D", b["Most memorable"]!!.said); assertEquals(12, b["Month by month"]!!.bars.size); assertNull("no director known", b["Favourite director"]); assertNull(b["Episodes"])
        val hidden = lib((1..9).map { film(it) }, views.map { it.copy(spoiler = true) }).yearbook(2026, zone).first { it.kicker == "Most memorable" }
        assertFalse("rain" in hidden.said)
    }
}

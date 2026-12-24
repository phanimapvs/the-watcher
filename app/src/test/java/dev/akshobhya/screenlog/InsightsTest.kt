package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class InsightsTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val now = today.atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun film(i: Int, genre: String = "Drama", minutes: Int? = 100, by: String = "D$i", cast: String = "", listed: Long? = null) = Title("m$i", "Film $i", "2024-05-01", minutes = minutes, genres = genre, director = by, cast = cast, listedAt = listed)
    private val show = Title("t1", "Show", "2020-01-01", minutes = 40, genres = "Mystery", listedAt = 5)
    private fun ep(n: Int, aired: String? = "2026-01-01", m: Int? = 40) = Episode("t1", 1, n, "E$n", m, aired)
    private var id = 0L
    private fun saw(key: String, daysAgo: Int, score: Double? = null, e: Int = 0) = Viewing(++id, key, if (e > 0) 1 else 0, e, now - daysAgo * DAY, 100, score)
    private fun lib(titles: List<Title>, views: List<Viewing> = emptyList(), eps: List<Episode> = emptyList(), x: Extras = Extras()) = Lib(titles, eps, views, emptyList(), emptyList(), x, today)

    @Test fun asManyEpisodesAsFit() {
        val l = lib(listOf(show, film(1), film(2, minutes = null)), listOf(saw("t1", 3, e = 1)), (1..5).map { ep(it) } + ep(6, "2027-01-01"))
        assertEquals(listOf(2, 3), l.fit(show, 100, today)!!.episodes.map { it.number }); assertEquals(80, l.fit(show, 100, today)!!.minutes)
        assertEquals("only what's out", 4, l.fit(show, 600, today)!!.episodes.size); assertNull(l.fit(show, 30, today))
        assertNull(l.fit(film(1), 99, today)); assertNotNull(l.fit(film(1), 100, today)); assertNull("unknown length", l.fit(l.titles["m2"]!!, 600, today))
    }

    @Test fun tonightKeepsToWhatYouAsked() {
        val done = lib(listOf(film(1, "Comedy"), film(2, "Comedy", 90), film(3, "Horror"), film(4, "Comedy", 200), film(5, "Comedy").copy(released = "2027-01-01"), show), listOf(saw("m1", 9)), listOf(ep(1)))
        fun best(n: Night) = done.tonight(n, today).best.map { it.t.key }.toSet()
        assertEquals(setOf("m2", "m3", "t1"), best(Night())); assertEquals(setOf("m2"), best(Night(feel = Feel.Funny))); assertEquals(setOf("m1", "m2"), best(Night(feel = Feel.Funny, rewatches = true)))
        assertEquals(setOf("t1"), best(Night(kind = 2))); assertTrue(best(Night(minutes = 30)).isEmpty())
        assertEquals("m2", done.tonight(Night(kind = 1, shorter = true), today).best[0].t.key)
        assertTrue("too little history to call anything different", done.tonight(Night(), today).different.isEmpty())
        val marked = lib(listOf(film(1, "Drama")), listOf(saw("m1", 9).copy(mood = "Tense|Funny")))
        assertEquals("your own mood counts too", 1, marked.tonight(Night(feel = Feel.Funny, rewatches = true), today).best.size)
    }

    @Test fun somethingDifferentSaysWhy() {
        val l = lib((1..4).map { film(it) } + film(5, "Western") + film(6, by = "New One") + film(7, by = "D1"), (1..4).map { saw("m$it", it) })
        assertEquals(listOf("m5" to "Your first western", "m6" to "Nothing by New One in your history yet"), l.tonight(Night(), today).different.map { (f, w) -> f.t.key to w })
    }

    @Test fun whyComesFromYourScores() {
        val l = lib(listOf(film(1, by = "Rao"), film(2, by = "Rao"), film(3), film(8, by = "Rao"), film(9, "Horror")), listOf(saw("m1", 1, 9.0), saw("m2", 2, 8.0), saw("m3", 3, 8.5)))
        assertEquals("You gave Film 1 9.0 and Film 2 8.0, also by Rao. Your drama scores average 8.5, from 3 titles.", l.why(l.titles["m8"]!!))
        assertNull(l.why(l.titles["m9"]!!)); assertNull("already seen", l.why(l.titles["m1"]!!))
    }

    @Test fun tasteTellsLovedFromOften() {
        val l = lib((1..3).map { film(it, "Animation") } + (4..8).map { film(it) } + film(9, "War"), (1..3).map { saw("m$it", 200, 9.0) } + (4..8).map { saw("m$it", 100, 6.0) } + saw("m9", 5, 10.0))
        assertEquals("one ten isn't a favourite", "Animation", l.map.favourites(l.map.genres)[0].name); assertEquals("Drama", l.map.mostWatched(l.map.genres)[0].name)
        assertEquals(listOf("War"), l.map.fresh(now).map { it.name }); assertEquals(9, l.map.average!!.second); assertTrue(l.map.rare(9).isEmpty())
        assertTrue("just started logging", lib(listOf(film(1)), listOf(saw("m1", 3))).map.fresh(now).isEmpty())
    }

    @Test fun rewatchesAndWhatIsDue() {
        val l = lib(listOf(film(1), film(2), film(3), show), listOf(saw("m1", 800, 9.0), saw("m1", 10, 9.8), saw("m2", 500, 8.5), saw("m3", 500, 7.0), saw("t1", 9, e = 1), saw("t1", 8, e = 1), saw("t1", 1, e = 2)), listOf(ep(1), ep(2)))
        val r = l.rewatched()
        assertEquals(listOf("t1" to 1, "m1" to 2), r.map { it.t.key to it.times }); assertEquals(listOf(9.0, 9.8), r[1].scores.map { it.second }); assertEquals(now - 8 * DAY, r[0].last)
        assertEquals(listOf("m2"), l.dueAgain(now).map { it.first.key })
    }

    @Test fun theWeekHasPlansEpisodesAndReleases() {
        val d = today.toEpochDay()
        val l = lib(listOf(show, film(1), film(2, listed = 1).copy(released = "2026-12-26"), film(3).copy(released = "2026-12-26")), emptyList(), listOf(ep(1), ep(2, "2026-12-25"), ep(3, "2026-12-25"), ep(4, "2027-02-01")),
            Extras(plans = listOf(Plan(1, d, 1230), Plan(2, d - 1), Plan(3, d, 600)), planned = listOf(PlanItem(1, 0, "m1"), PlanItem(2, 0, "m1"), PlanItem(3, 0, "t1", 1, 1))))
        val w = l.ahead(today, 7)
        assertEquals(listOf(3L, 1L), w[today]!!.map { (it as Screening).plan.id }); assertEquals(1, (w[today.plusDays(1)]!!.single() as Airs).more); assertEquals("m2", w[today.plusDays(2)]!!.single().t.key); assertEquals(3, w.size)
        assertEquals(40, l.length(PlanItem(3, 0, "t1", 1, 1)))
    }

    @Test fun widgetsShowWhatFits() {
        val day = java.time.LocalDate.of(2026, 12, 25); val eps = (1..3).map { Episode("t1", 1, it, "E$it", 40, if (it < 3) "2026-01-0$it" else "2027-01-01") }
        fun l(vararg seen: Int) = Lib((1..4).map { Title("m$it", "F$it", minutes = it * 50, listedAt = 1) } + Title("t1", "S", minutes = 40), eps, seen.map { Viewing(it.toLong(), "t1", 1, it, it.toLong(), 40) }, emptyList(), emptyList(), today = day)
        assertEquals(UpNext(l(1).titles.getValue("t1"), eps[1], 1, 2), l(1).upNext(day)); assertNull("the next one isn't out yet", l(1, 2).upNext(day)); assertNull(l().upNext(day))
        assertEquals(setOf("m1", "m2"), (0..5).map { l().listedFor(120, day, it)!!.first.key }.toSet()); assertEquals("no repeat before all had a turn", 4, (0..3).map { l().listedFor(500, day, it)!!.first.key }.toSet().size); assertNull(l().listedFor(30, day, 0)); assertTrue("never the same twice in a row", (0..20).map { l().listedFor(120, day, it)!!.first.key }.zipWithNext().all { (a, b) -> a != b })
    }
}

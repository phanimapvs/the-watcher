package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LibraryRulesTest {
    private val today = LocalDate.of(2026, 12, 24)
    private fun film(i: Int, listed: Long? = null, minutes: Int? = 100, genre: String = "Drama", on: String = "") = Title("m$i", "Film $i", minutes = minutes, genres = genre, listedAt = listed, watchOn = on)
    private val show = Title("t1", "Show", minutes = 40)
    private fun ep(n: Int, aired: String? = "2026-01-01") = Episode("t1", 1, n, "E$n", 40, aired)
    private fun saw(key: String, at: Long, e: Int = 0, score: Double? = null) = Viewing(at + e, key, if (e > 0) 1 else 0, e, at, 100, score)
    private fun lib(titles: List<Title>, views: List<Viewing> = emptyList(), eps: List<Episode> = emptyList(), kept: List<Rating> = emptyList(), x: Extras = Extras()) = Lib(titles, eps, views, kept, emptyList(), x, today)

    @Test fun filmStatus() {
        fun s(t: Title, views: List<Viewing> = emptyList(), track: Status? = null, mid: Boolean = false) = statusOf(t, track?.let { Track(t.key, it, 1) }, mid, views, emptyList(), today)
        assertNull(s(film(1)))
        assertEquals(Status.Planned, s(film(1, listed = 5)))
        assertEquals(Status.Completed, s(film(1), listOf(saw("m1", 9))))
        assertEquals("listed again after watching", Status.Planned, s(film(1, listed = 20), listOf(saw("m1", 9))))
        assertEquals(Status.Watching, s(film(1), mid = true))
        assertEquals("a rewatch under way", Status.Watching, s(film(1), listOf(saw("m1", 9)), mid = true))
        assertEquals("paused beats a saved place", Status.Paused, s(film(1), track = Status.Paused, mid = true))
        assertEquals(Status.Dropped, s(film(1), listOf(saw("m1", 9)), Status.Dropped))
    }

    @Test fun seriesStatus() {
        fun s(eps: List<Episode>, vararg seen: Int, track: Status? = null) = statusOf(show, track?.let { Track("t1", it, 1) }, false, seen.map { saw("t1", 1, it) }, eps, today)
        val two = listOf(ep(1), ep(2))
        assertNull(s(two)); assertEquals(Status.Watching, s(two, 1)); assertEquals(Status.Completed, s(two, 1, 2))
        assertEquals("more is coming", Status.Watching, s(two + ep(3, "2027-01-01"), 1, 2))
        assertEquals("no date yet", Status.Watching, s(two + ep(3, null), 1, 2))
        assertEquals("specials don't count", Status.Completed, s(two + ep(9, null).copy(season = 0), 1, 2))
        assertEquals(Status.Dropped, s(two, 1, track = Status.Dropped)); assertEquals(Status.Watching, s(two, track = Status.Watching))
        assertEquals("episodes not loaded yet", Status.Watching, s(emptyList(), 1))
    }

    @Test fun eachRewatchKeepsItsOwnScore() {
        val first = saw("m1", 1, score = 9.0).copy(note = "wow"); val second = saw("m1", 500, score = 9.8)
        val l = lib(listOf(film(1)), listOf(second, first))
        assertEquals(9.8, l.score("m1")!!, 0.0); assertEquals("wow", l.ratings.single().note)
        assertEquals("an unscored rewatch keeps your last score", 9.0, lib(listOf(film(1)), listOf(second.copy(score = null), first)).score("m1")!!, 0.0)
        assertNull("clearing a score isn't undone by the old copy", lib(listOf(film(1)), listOf(first.copy(score = null, note = "")), kept = listOf(Rating("m1", score = 9.0))).score("m1"))
        assertEquals("a whole series has no viewing", 7.0, lib(listOf(show), listOf(saw("t1", 1, 1)), kept = listOf(Rating("t1", score = 7.0))).score("t1")!!, 0.0)
    }

    @Test fun automaticCollections() {
        val l = lib(
            listOf(film(1), film(2, listed = 5, on = "Lumen"), film(3), film(4), film(5, on = "Lumen Extra")), listOf(saw("m1", 10, score = 8.0), saw("m1", 3), saw("m3", 20, score = 7.5).copy(before = true)),
            x = Extras(listOf(Track("m4", Status.Paused, 30)), items = listOf(ShelfItem(1, "m5", 0))),
        )
        fun a(x: Auto) = l.auto(x, setOf("Lumen")).map { it.key }
        assertEquals(listOf("m1"), a(Auto.HighestRated)); assertEquals(listOf("m1", "m3"), a(Auto.Rewatched)); assertEquals(listOf("m2"), a(Auto.MyServices))
        assertEquals(listOf("m2", "m4", "m5"), a(Auto.NeverWatched)); assertEquals(listOf("m4"), a(Auto.Paused)); assertEquals("m4", a(Auto.RecentlyAdded).first())
        assertTrue("only looked at", lib(listOf(film(9))).library.isEmpty())
    }

    @Test fun pickKeepsToTheFilters() {
        val soon = film(6, listed = 1).copy(released = "2027-02-01")
        val l = lib(
            listOf(film(1), film(2, listed = 5, minutes = 90, genre = "Comedy|Drama"), film(3, listed = 5, minutes = null), film(4, listed = 5, minutes = 180), film(5), soon, show.copy(listedAt = 5)), listOf(saw("m1", 10)), listOf(ep(1)),
            x = Extras(listOf(Track("m5", Status.Dropped, 30)), listOf(Sitting(1, "m4", 30, 120))),
        )
        fun p(f: PickFilter) = l.pickFrom(f, today).map { it.key }.toSet()
        assertEquals("no finished, dropped or unreleased ones", setOf("m2", "m3", "m4", "t1"), p(PickFilter()))
        assertEquals(setOf("m1", "m2", "m3", "m4", "t1"), p(PickFilter(rewatches = true)))
        assertEquals("time left counts, and an unknown length never fits", setOf("m2", "m4", "t1"), p(PickFilter(minutes = 90)))
        assertEquals(setOf("t1"), p(PickFilter(minutes = 45))); assertEquals(setOf("m2"), p(PickFilter(genres = setOf("Comedy")))); assertEquals(setOf("t1"), p(PickFilter(kind = 2)))
        assertTrue(p(PickFilter(services = setOf("Lumen"))).isEmpty())
    }

    @Test fun aFirstLogCanBeARewatch() = assertEquals(1, Totals.of(listOf(saw("m1", 1).copy(before = true)), emptyList()).rewatches)

    @Test fun longRunIsSplitBySeason() {
        val eps = listOf(3, 1, 2).flatMapIndexed { s, n -> (1..n).map { Episode("t1", s + 1, it, "E") } }
        assertEquals(listOf(Stretch(1, 0, 3, 3), Stretch(2, 3, 1, 0), Stretch(3, 4, 2, 1)), stretches(eps, setOf(1 to 1, 1 to 2, 1 to 3, 3 to 2, 0 to 1)))
        assertEquals("Season 14, Harbour War", show.copy(seasons = "1 East\n14 Harbour War").seasonName(14)); assertEquals("Season 4", show.copy(seasons = "14 Harbour War").seasonName(4))
        assertEquals(today, finishOn(3, 3, today)); assertEquals(today.plusDays(1), finishOn(4, 3, today)); assertEquals(LocalDate.of(2027, 7, 7), finishOn(588, 3, today))
    }
}

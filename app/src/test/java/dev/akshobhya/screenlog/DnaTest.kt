package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DnaTest {
    private val zone = ZoneId.systemDefault(); private val today = LocalDate.of(2026, 12, 25)
    private fun at(d: String) = LocalDate.parse(d).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
    private var id = 0L
    private fun film(i: Int, genres: String = "Drama", by: String = "", year: Int = 2020, x: String? = null, lang: String? = "en") = Title("m$i", "Film $i", "$year-05-01", minutes = 100, genres = genres, director = by, language = lang, keywords = x)
    private fun saw(key: String, day: String = "2026-03-01", score: Double? = null, e: Int = 0) = Viewing(++id, key, if (e > 0) 1 else 0, e, at(day), 100, score)
    private fun lib(titles: List<Title>, views: List<Viewing> = emptyList(), kept: List<Rating> = emptyList(), cast: Cast = Cast()) = Lib(titles, emptyList(), views, kept, emptyList(), Extras(cast = cast), today)
    private fun Lib.genre(n: String) = map.genres.first { it.name == n }

    @Test fun fewTensDontBeatManyNines() {
        assertEquals(8.5, adjusted(3, 10.0, 7.6), 1e-9); assertEquals(8.72, adjusted(20, 9.0, 7.6), 1e-9); assertEquals("nothing to go on", 7.0, adjusted(0, 0.0, 7.0), 1e-9)
        val l = lib((1..3).map { film(it, "Western") } + (4..23).map { film(it, "Drama") } + (24..43).map { film(it, "Horror") }, (1..3).map { saw("m$it", score = 10.0) } + (4..23).map { saw("m$it", score = 9.0) } + (24..43).map { saw("m$it", score = 4.0) })
        assertEquals(listOf("Drama", "Western", "Horror"), l.map.favourites(l.map.genres).map { it.name }); assertEquals(10.0, l.genre("Western").average!!, 0.0)
        assertEquals(Sure.Emerging, l.genre("Western").sure); assertEquals(Sure.Established, l.genre("Drama").sure)
        // The more there is, the closer to the plain average, from either side.
        (1..200).map { adjusted(it, 10.0, 5.0) }.zipWithNext { a, b -> assertTrue(b > a && b < 10) }; (1..200).map { adjusted(it, 0.0, 5.0) }.zipWithNext { a, b -> assertTrue(b < a && b > 0) }
    }

    @Test fun emptyOneAndTen() {
        val none = lib(emptyList()).map; none.ready(); assertNull(none.mean); assertNull(none.median); assertTrue(none.summary().isEmpty() && none.usual.isEmpty() && none.trend.isEmpty()); assertEquals(Sure.Limited, none.sure); assertEquals(0, none.share(0))
        val one = lib(listOf(film(1)), listOf(saw("m1", score = 0.0))).map; assertEquals("zero is a score", 0.0, one.mean!!, 0.0); assertEquals(1, one.scored.size); assertTrue(one.summary().isEmpty()); assertEquals(1, one.spread()[0].size)
        fun of(n: Int) = lib((1..n).map { film(it) }, (1..n).map { saw("m$it", score = (it % 11).toDouble()) }).map
        assertEquals(listOf(Sure.Limited, Sure.Emerging, Sure.Emerging, Sure.Established), listOf(9, 10, 24, 25).map { of(it).sure }); assertEquals(25, of(25).spread().sumOf { it.size })
        val wide = lib((1..30).map { film(it, "G$it") }, (1..30).map { saw("m$it", score = 8.0) }).map; assertEquals("no genre has enough behind it", Sure.Emerging, wide.sure)
    }

    @Test fun rewatchesAndMissingScores() {
        val l = lib(listOf(film(1, "Drama|War"), film(2), film(3)), listOf(saw("m1", "2024-01-01", 4.0), saw("m1", "2026-01-01", 8.0), saw("m1", "2026-02-01"), saw("m2", score = 6.0), saw("m3")))
        val m = l.map; assertEquals(3, m.watched.size); assertEquals(2, m.scored.size); assertEquals("every score given", 3, m.given); assertEquals("latest score, none is not zero", 7.0, m.mean!!, 0.0)
        assertEquals(3, l.genre("Drama").titles); assertEquals(2, l.genre("Drama").scored); assertEquals("once for each genre", 1, l.genre("War").titles); assertEquals(listOf("m1", "m2", "m3"), l.genre("Drama").all.map { it.key })
        val then = l.dna(Filter(from = LocalDate.of(2024, 1, 1).toEpochDay(), to = LocalDate.of(2024, 12, 31).toEpochDay())); assertEquals("what you gave it then", 4.0, then.mean!!, 0.0); assertEquals(1, then.watched.size)
        assertSame("worked out once", l.map, l.map); assertEquals(Filter(1, 5, 9), Filter.of("${Filter(1, 5, 9)}")); assertEquals(Filter(), Filter.of("${Filter()}"))
    }

    @Test fun aLongSeriesCountsOnce() {
        val show = Title("t1", "Show", "2020-01-01", genres = "Crime")
        val l = lib(listOf(film(1), film(2), show), listOf(saw("m1", score = 9.0), saw("m2", score = 9.0)) + (1..60).map { saw("t1", score = 3.0, e = it) } + saw("t1", "2026-05-01", 9.0, 1))
        assertEquals(7.03, l.map.mean!!, .01); assertEquals(listOf("t1"), l.dna(Filter(2)).scored.map { it.first.key }); assertEquals(2, l.dna(Filter(1)).watched.size); assertEquals(9.0, l.dna(Filter(1)).mean!!, 0.0)
        assertEquals("your own score for it wins", 5.0, lib(listOf(show), listOf(saw("t1", score = 3.0, e = 1)), listOf(Rating("t1", score = 5.0))).map.mean!!, 0.0)
    }

    @Test fun habits() {
        val m = lib((1..5).map { film(it) }, listOf(8.0, 8.0, 6.5, 9.4, 2.0).mapIndexed { i, s -> saw("m${i + 1}", "2026-0${i + 1}-01", s) }).map
        assertEquals(8.0, m.median!!, 0.0); assertEquals(listOf("8.0"), m.usual); assertEquals(listOf(2 to 1, 7 to 1, 8 to 2, 9 to 1), m.spread().mapIndexed { i, t -> i to t.size }.filter { it.second > 0 })
        assertEquals(listOf("Jan 26", "Feb 26", "Mar 26", "Apr 26", "May 26"), m.trend.map { it.name }); assertEquals(7.0, lib(listOf(film(1), film(2)), listOf(saw("m1", score = 6.0), saw("m2", score = 8.0))).map.median!!, 0.0)
        fun names(days: List<String>) = lib(days.indices.map { film(it) }, days.mapIndexed { i, d -> saw("m$i", d, 7.0) }).map.trend.map { it.name }
        assertEquals(listOf("Q1 26", "Q2 26", "Q3 26", "Q4 26"), names((1..12).map { "2026-%02d-01".format(it) })); assertEquals((2018..2025).map { "$it" }, names((2015..2025).map { "$it-06-01" }))
    }

    private val rao = Artist(7, "Asha Rao"); private val bell = Artist(8, "Ira Bell"); private val haddad = Artist(9, "Noor Haddad"); private val twin = Artist(10, "Asha Rao")
    @Test fun peopleComeFromTheirCredits() {
        val credits = listOf(Credit(7, "m1", Role.Director), Credit(8, "m1", Role.Director, place = 1000), Credit(9, "m1", Role.Composer), Credit(10, "m3", Role.Director), Credit(8, "m1", Role.Actor), Credit(7, "m4", Role.Director), Credit(7, "m5", Role.Director), Credit(8, "t1", Role.Director))
        val l = lib(listOf(film(1), film(2, by = "Ira Bell"), film(3), film(4), film(5, year = 2030), Title("t1", "Show", director = "Ira Bell")), listOf(saw("m1", score = 9.0), saw("m2", score = 7.0), saw("m3", score = 2.0), saw("t1", score = 1.0, e = 1)), cast = Cast(listOf(rao, bell, haddad, twin), credits))
        val d = l.map.directors.associateBy { it.id }
        assertEquals("both directors, an older page by name, never a series", 2, d["8"]!!.scored); assertEquals(8.0, d["8"]!!.average!!, 0.0); assertEquals("same name, someone else", 1, d["7"]!!.scored); assertEquals(2.0, d["10"]!!.average!!, 0.0)
        assertEquals(listOf("Noor Haddad" to 1), l.map.composers.map { it.name to it.titles }); assertEquals("out and unseen", listOf("m4"), l.unseenBy("7", Role.Director, today).map { it.key }); assertTrue(l.unseenBy("", Role.Director, today).isEmpty())
        assertEquals("two people share it", Tag("Asha Rao"), l.crew(film(6, by = "Asha Rao"), Role.Director).single())
    }

    @Test fun summarySaysOnlyWhatIsThere() {
        val l = lib((1..4).map { film(it, "Drama") } + (5..7).map { film(it, "Horror") }, (1..4).map { saw("m$it") } + (5..7).map { saw("m$it", score = 8.0) })
        assertEquals(listOf("You most often watch drama and horror: 4 and 3 of your 7 titles.", "Horror is the only genre with enough scores so far, averaging 8.0 across 3 titles."), l.map.summary())
        assertEquals(57, l.map.share(4))
    }

    @Test fun themesLeaveOutTheMakingOf() {
        val l = lib((1..4).map { film(it, x = if (it < 4) "1 time travel|2 aftercreditsstinger" else null) }, (1..4).map { saw("m$it") })
        assertEquals(listOf("time travel" to 3), l.map.themes.map { it.name to it.titles })
    }

    @Test fun zonesAndSuggestions() {
        val seen = (1..5).map { film(it, "Drama", "Rao") } + Title("t1", "Show", "2021-01-01", genres = "Sci-Fi & Fantasy", language = "ja")
        val new = listOf(film(20, "Drama", lang = "ja"), film(21, "Drama|War", lang = "ja"), film(22, "Drama", lang = "ja"), film(23, "Horror", lang = "ja"), film(24, "Drama", lang = "ja", year = 2030), film(25, "Drama", lang = "ko"), film(26, "", lang = "ja"))
        val l = lib(seen + new, (1..5).map { saw("m$it", score = 9.0) } + saw("t1", e = 1))
        val g = l.zones(Area.Genre, today).associateBy { it.id }; assertEquals("Limited: 1 watched", g["Fantasy"]!!.said); assertEquals("No recorded viewings", g["Horror"]!!.said); assertFalse("Drama" in g); assertFalse("television only", "Soap" in g)
        val ja = l.zones(Area.Language, today).first { it.id == "ja" }; assertEquals("Japanese", ja.name); assertEquals("Limited: 1 watched", ja.said)
        val s = l.suggest(ja, l.titles.values, today); assertEquals("two close to you, one that isn't", 3, s.size); assertEquals("m23", s[2].first.key); assertTrue(s.none { it.first.key in setOf("m24", "m25", "m26", "t1") }); assertTrue(s[2].second.endsWith("for some variety."))
        assertTrue(l.zones(Area.Decade, today).first().let { it.seen.isEmpty() && it.id == "2010s" })
        val text = (g.values.map { it.said } + s.map { it.second }).joinToString().lowercase(); assertFalse("dislike" in text || "hate" in text)
    }

    @Test fun changingRecordsChangesTheNumbers() {
        val t = (1..3).map { film(it) }; val v = (1..3).map { saw("m$it", score = 6.0) }
        assertEquals(6.0, lib(t, v).map.mean!!, 0.0); assertEquals("edited", 7.0, lib(t, v.map { if (it.title == "m1") it.copy(score = 9.0) else it }).map.mean!!, 0.0)
        assertEquals("viewing deleted", 2, lib(t, v.drop(1)).genre("Drama").titles); assertEquals("title deleted", 2, lib(t.drop(1), v).map.watched.size)
    }

    @Test fun evolutionNamesWhatIsNew() {
        val a = (1..5).map { film(it, "Drama", "Rao", 2020) }; val b = (6..10).map { film(it, if (it < 9) "Drama|War" else "War", if (it == 6) "Voss" else "Rao", if (it == 7) 1975 else 2021) }
        val l = lib(a + b, a.map { saw(it.key, "2025-02-01", 8.0) } + b.map { saw(it.key, "2026-02-01", 8.0) } + saw("m1", "2026-03-01", 9.0))
        val s = l.shifts(l.yearOf(2025, zone), l.yearOf(2026, zone), "2025", "2026").associate { it.what to it.said }
        assertEquals("In 2025, 0% of your titles were war. In 2026, 83% were.", s["More war"]); assertEquals("Voss.", s["Directors new to you"]); assertEquals("1970s.", s["Decades new to you"]); assertFalse("Composers new to you" in s)
        assertEquals("Of your 6 scores in 2026, 1 is for something you had already seen. The others are for new viewings.", s["Where the scores come from"])
    }

    /** A library far larger than most: 3,000 titles, 20,000 viewings, 60,000 credits. */
    @Test fun aLargeLibraryIsQuick() {
        val r = kotlin.random.Random(4); val g = FILM_GENRES; val people = (1..6000).map { Artist(it, "Person $it") }
        val t = (1..3000).map { film(it, g.shuffled(r).take(3).joinToString("|"), year = 1950 + r.nextInt(75), x = (1..8).joinToString("|") { k -> r.nextInt(900).let { "$it word $it" } }) }
        val c = t.flatMap { x -> (0 until 20).map { i -> Credit(1 + r.nextInt(6000), x.key, if (i == 0) Role.Director else if (i == 1) Role.Composer else if (i < 12) Role.Actor else Role.Producer, place = i) } }.distinctBy { Triple(it.person, it.title, it.role) }
        val v = (1..20_000).map { saw("m${1 + r.nextInt(3000)}", "20%02d-0%d-1%d".format(10 + r.nextInt(16), 1 + r.nextInt(9), r.nextInt(9)), if (r.nextInt(4) == 0) null else r.nextInt(101) / 10.0) }
        val l = lib(t, v, cast = Cast(people, c)); TasteMap(l).ready()
        val ms = (1..5).map { System.nanoTime().let { a -> TasteMap(l).ready(); (System.nanoTime() - a) / 1_000_000 } }.sorted()[2]; println("Cinema DNA, 3,000 titles and 20,000 viewings: $ms ms"); assertTrue("$ms ms", ms < 2_000)
    }
}

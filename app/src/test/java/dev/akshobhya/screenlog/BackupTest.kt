package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class BackupTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private val film = Title("m1", "Rain, \"again\"", "2020-05-01", minutes = 100); private val show = Title("t1", "Show", "2019-01-01", minutes = 40)
    private val views = listOf(
        Viewing(1, "m1", at = at("2026-01-02T21:00:05"), minutes = 100, score = 8.5, mood = "Tense|Slow", note = "Two\nlines, \"quoted\"; and more", spoiler = true, stood = "=1+1", keep = "नमस्ते", recommend = false),
        Viewing(2, "m1", at = at("2026-02-02T20:00"), minutes = 100), Viewing(3, "t1", 2, 5, at("2026-01-03T12:00"), 41, before = true),
    )
    private fun lib(titles: List<Title> = listOf(film, show), v: List<Viewing> = views, x: Extras = Extras(), eps: List<Episode> = listOf(Episode("t1", 2, 5, "Five, six", 41))) = Lib(titles, eps, v, emptyList(), emptyList(), x, LocalDate.of(2026, 12, 25))
    private val empty = lib(emptyList(), emptyList(), eps = emptyList())
    private fun Viewing.bare() = copy(id = 0)

    @Test fun spreadsheetComesBackTheSame() {
        val csv = lib().toCsv(zone); val (rows, wrong) = readCsv(csv, zone); assertTrue(wrong.isEmpty())
        val c = empty.fromRows(rows, emptyMap()); assertEquals(views.sortedBy { it.at }.map { it.bare() }, c.viewings.map { it.bare() }); assertEquals(setOf("m1", "t1"), c.titles.map { it.key }.toSet())
        val other = readCsv(csv, ZoneId.of("America/New_York")).first
        assertEquals("the same moment on a phone elsewhere", views.map { it.at }.sorted(), other.map { it.v.at }.sorted())
        val again = lib().bring(lib().fromRows(rows, emptyMap()), zone); assertTrue(again.isEmpty); assertEquals(3, again.same.size)
    }

    @Test fun otherSpreadsheets() {
        val (rows, wrong) = readCsv("Date,Name,Year,Letterboxd URI,Rating,Rewatch,Tags,Watched Date\n2024-02-02,Heat,1995,https://x,4.5,Yes,,2024-02-01\n2024-02-03,Up,2009,https://y,,,,2024-02-03\n", zone)
        assertTrue(wrong.isEmpty()); assertEquals(listOf(9.0, null), rows.map { it.v.score }); assertEquals(at("2024-02-01T12:00"), rows[0].v.at); assertTrue(rows[0].again && rows[0].film)
        assertTrue(matches(Title("m9", "HEAT", "1995-12-15"), rows[0])); assertFalse("another Heat", matches(Title("m8", "Heat", "1986-01-01"), rows[0])); assertFalse(matches(Title("t9", "Heat", "1995-01-01"), rows[0]))
        val c = empty.fromRows(rows, mapOf(rows[0] to Title("m9", "Heat", "1995-12-15", minutes = 170))); assertEquals("a title nobody found is left out", 1, c.viewings.size); assertTrue(c.viewings[0].before); assertEquals(170, c.viewings[0].minutes)
        assertEquals("Title;Date", listOf("A" to at("2024-01-01T12:00")), readCsv("Title;Date\nA;2024-01-01", zone).first.map { it.name to it.v.at })
    }

    @Test fun badRowsAreNamedByLine() {
        val (rows, wrong) = readCsv("Title,Date,Score,Type,Season,Episode\n\"Two\nlines\",2024-01-01,,,,\n,2024-01-01,,,,\nA,01/02/2024,,,,\nB,2024-01-01,11,,,\nC,2999-01-01,,,,\nD,2024-01-01,,Series,1,\n\nE,2024-01-01,7,Series,1,2\n", zone)
        assertEquals(listOf("Two\nlines", "E"), rows.map { it.name }); assertEquals(listOf("Line 4", "Line 5", "Line 6", "Line 7", "Line 8"), wrong.map { it.substringBefore(':') })
        assertThrows(BadFile::class.java) { readCsv("a,b\n1,2", zone) }; assertThrows(BadFile::class.java) { readCsv("", zone) }
    }

    @Test fun fullCopyIsMergedWithoutTouchingWhatYouHave() {
        val x = Extras(listOf(Track("t1", Status.Paused, 5)), listOf(Sitting(1, "m1", 7, 30, 1), Sitting(2, "m1", 9, 40)), listOf(Shelf(4, "Cosy", at = 1)), listOf(ShelfItem(4, "m1", 0), ShelfItem(4, "t1", 1)), listOf(Plan(3, 20_000, 1200)), listOf(PlanItem(3, 0, "m1")), listOf(Follow("t1", 1)))
        val c = Copy(at = 1, titles = listOf(film, show), viewings = views, tracks = x.tracks, sittings = x.sittings, shelves = x.shelves, items = x.items, plans = x.plans, planned = x.planned, follows = x.follows, episodes = listOf(Episode("t1", 2, 5, "Five", 41)))
        val (back, wrong) = readCopy(c.toJson()); assertTrue(wrong.isEmpty()); assertEquals(c, back)
        val all = empty.bring(back, zone); assertEquals(3, all.viewings.size); assertEquals(2, all.titles.size); assertEquals(1, all.shelves.size); assertEquals(1, all.plans.size); assertEquals(1, all.episodes.size); assertEquals(2, all.sittings.size)
        assertTrue("bringing in your own copy changes nothing", lib(x = x).bring(back, zone).isEmpty)
        val part = lib(v = views.take(1), x = Extras(shelves = listOf(Shelf(9, "cosy", at = 1)), items = listOf(ShelfItem(9, "t1", 0)))).bring(back, zone)
        assertEquals(listOf(3L, 2L), part.viewings.map { it.id }); assertEquals(mapOf(1L to 1L), part.same); assertEquals(9L to listOf("t1", "m1"), part.shelves.single().let { it.first.id to it.second }); assertTrue("yours stays as it is", part.tracks.isEmpty())
    }

    @Test fun sameDayCountsOnceWhenOneHasNoTime() {
        val l = lib(v = listOf(Viewing(7, "m1", at = at("2026-01-02T21:00"), minutes = 1))); fun n(vararg s: String) = l.bring(Copy(titles = listOf(film), viewings = s.mapIndexed { i, d -> Viewing(i + 1L, "m1", at = at(d), minutes = 1) }), zone).viewings.size
        assertEquals(0, n("2026-01-02T12:00")); assertEquals(1, n("2026-01-03T12:00")); assertEquals("twice in one day, both with a time", 1, n("2026-01-02T15:00")); assertEquals("the file repeats itself", 1, n("2026-01-05T12:00", "2026-01-05T12:00"))
        val listed = lib(listOf(film.copy(listedAt = at("2026-01-10T12:00"))), emptyList()); fun off(d: String) = listed.bring(Copy(titles = listOf(film), viewings = listOf(Viewing(1, "m1", at = at(d), minutes = 1))), zone).unlist
        assertEquals(listOf("m1"), off("2026-01-11T12:00")); assertEquals(emptyList<String>(), off("2026-01-01T12:00"))
    }

    @Test fun damagedCopies() {
        assertThrows(BadFile::class.java) { readCopy("{") }; assertThrows(BadFile::class.java) { readCopy("{\"a\":1}") }; assertThrows(BadFile::class.java) { readCopy(Copy(version = 2, at = 1).toJson()) }
        val (c, wrong) = readCopy(Copy(at = 1, titles = listOf(film, Title("../x", "Bad")), viewings = listOf(views[0].copy(photo = "../../secret"), views[1].copy(score = 99.0), views[2])).toJson())
        assertEquals(listOf("m1"), c.titles.map { it.key }); assertEquals(1, c.viewings.size); assertNull(c.viewings[0].photo); assertEquals(2, wrong.size)
        assertFalse("no field for a key", Regex("api|secret|tmdbKey", RegexOption.IGNORE_CASE).containsMatchIn(Copy(at = 1, choices = Choices("Teal", true, setOf("A"), 3, 120)).toJson()))
    }

    /** Each of these used to crash the app, and the first three again at every start. */
    @Test fun impossibleValuesStayOut() {
        fun read(c: Copy) = readCopy(c.copy(at = 1, titles = c.titles + film).toJson()).first
        val far = read(Copy(plans = listOf(Plan(1, Long.MAX_VALUE, remind = true), Plan(2, 20_000, 99_999), Plan(3, 20_000, 1200, remind = true)), planned = (1L..3L).map { PlanItem(it, 0, "m1") }))
        assertEquals(listOf(3L), far.plans.map { it.id }); assertEquals(listOf(3L), far.planned.map { it.plan })
        val f = read(Copy(follows = listOf(Follow("m1", 1, "+999999999-12-31")))); lib(x = Extras(follows = f.follows)).reminders(0, zone)
        assertEquals("longer than Android can read back from its database", 0, read(Copy(viewings = listOf(views[0].copy(note = "x".repeat(3_000_000))))).viewings.size)
        assertEquals(listOf("m2", "m1"), read(Copy(titles = listOf(Title("m2", "Odd", "soon", minutes = -5)))).titles.map { it.key }); assertNull(read(Copy(titles = listOf(Title("m2", "Odd", minutes = -5)))).titles[0].minutes)
        assertEquals("opening one asks TMDB for its number", emptyList<String>(), read(Copy(universes = listOf(Universe("cabc", "X", source = From.Tmdb)))).universes.map { it.id })
        assertTrue("a year that isn't one", matches(Title("m9", "Heat", "soon"), readCsv("Title,Date,Year\nHeat,2024-01-01,1995", zone).first[0]))
    }

    @Test fun notesAreNeverFormulas() {
        val odd = listOf("=HYPERLINK(\"x\")", "- great acting", "+1", "@home", "'- quoted", "it's fine"); val l = lib(v = odd.mapIndexed { i, s -> views[0].copy(id = i + 1L, at = views[0].at + i * 86_400_000L, note = s, stood = "", keep = "") })
        val cells = readRows(l.toCsv(zone)).drop(1).map { it.second[12] }; assertTrue("$cells", cells.none { it[0] in "=+-@" })
        assertEquals("and come back as you wrote them", odd, readCsv(l.toCsv(zone), zone).first.map { it.v.note })
    }
}

package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SmartTest {
    private val zone = ZoneId.of("Asia/Kolkata"); private val today = LocalDate.of(2026, 12, 25)
    private fun ago(days: Long) = today.minusDays(days).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private val a = Title("m1", "A", "2010-01-01", minutes = 90, genres = "Drama", director = "Asha Rao", listedAt = ago(200), fetchedAt = ago(1), watchOn = "Lumen", language = "en", country = "GB|US")
    private val b = Title("m2", "B", "1999-01-01", minutes = 150, genres = "Comedy", fetchedAt = ago(100), watchOn = "Lumen", language = "", listedAt = ago(5))
    private val c = Title("m3", "C", listedAt = ago(3))
    private val s = Title("t1", "S", "2020-01-01", minutes = 40, genres = "Drama|Crime", fetchedAt = ago(1), language = "ko", country = "KR")
    private val views = listOf(Viewing(1, "m2", at = ago(400), minutes = 150, score = 9.0, note = "x"), Viewing(2, "m2", at = ago(20), minutes = 150, score = 9.0), Viewing(3, "t1", 1, 1, ago(2), 40))
    private val cast = Cast(credits = listOf(Credit(7, "m1", Role.Director), Credit(7, "m3", Role.Director)), universes = listOf(Universe("u", "U", "Mine", followed = 1)), items = listOf(UniverseItem("u", "m1")))
    private fun lib(x: Extras = Extras(cast = cast), v: List<Viewing> = views) = Lib(listOf(a, b, c, s), listOf(Episode("t1", 1, 1, "1", 40, "2020-01-01"), Episode("t1", 1, 2, "2", 40, "2020-01-08")), v, emptyList(), emptyList(), x, today)
    private fun judge(l: Lib = lib(), services: Set<String> = setOf("Lumen")) = Judge(l, services, today, ago(0), zone)
    private fun pick(t: Trait, vararg id: String, op: Op = Op.Is) = Rule(t, op, id.map { Choose(it, it) })
    private fun num(t: Trait, op: Op, n: Double) = Rule(t, op, number = n)
    private fun found(r: RuleSet, j: Judge = judge()) = j.match(r).let { it.titles.joinToString("") { t -> t.name } to it.unsure }
    private fun found(r: Rule, j: Judge = judge()) = found(rules(r), j)

    @Test fun eachTrait() {
        assertEquals("ABC" to 0, found(pick(Trait.Kind, "film"))); assertEquals("AS" to 1, found(pick(Trait.Genre, "Drama"))); assertEquals("B" to 1, found(pick(Trait.Genre, "Drama", op = Op.IsNot)))
        assertEquals("AS" to 1, found(num(Trait.Year, Op.AtLeast, 2010.0))); assertEquals("S" to 1, found(num(Trait.Length, Op.Below, 90.0)))
        assertEquals("S" to 2, found(pick(Trait.Language, "ko"))); assertEquals("A" to 2, found(pick(Trait.Country, "US")))
        assertEquals("AC" to 0, found(pick(Trait.State, "unseen"))); assertEquals("one episode isn't the series", "B" to 0, found(pick(Trait.State, "seen"))); assertEquals("S" to 0, found(pick(Trait.State, "watching")))
        assertEquals("B" to 3, found(num(Trait.Score, Op.AtLeast, 8.0))); assertEquals("B" to 0, found(num(Trait.Rewatches, Op.AtLeast, 1.0))); assertEquals("B" to 0, found(num(Trait.PastYear, Op.Equal, 1.0), judge(lib(v = views.take(2)))))
        assertEquals("BS" to 2, found(num(Trait.Watched, Op.Within, 30.0))); assertEquals("A" to 0, found(num(Trait.Added, Op.Before, 100.0)))
        assertEquals("AC" to 2, found(pick(Trait.Director, "7"))); assertEquals("A" to 0, found(pick(Trait.World, "followed"))); assertEquals("BCS" to 0, found(pick(Trait.World, "u", op = Op.IsNot)))
        assertEquals("B" to 0, found(pick(Trait.Personal, "noted")))
    }

    @Test fun unknownNeverCounts() {
        assertEquals("old news isn't trusted", "A" to 2, found(pick(Trait.Streaming, "mine"))); assertEquals("S" to 2, found(pick(Trait.Streaming, "mine", op = Op.IsNot))); assertEquals("BC", found(pick(Trait.Streaming, "unknown")).first)
        assertEquals("nothing chosen in Settings", "", found(pick(Trait.Streaming, "mine"), judge(services = emptySet())).first)
        val drama = pick(Trait.Genre, "Drama"); val film = pick(Trait.Kind, "film"); val series = pick(Trait.Kind, "series")
        assertEquals("no beats unknown", false, judge().test(rules(drama, series), c)); assertNull(judge().test(rules(drama, film), c)); assertEquals("yes beats unknown", true, judge().test(RuleSet(listOf(Part(listOf(drama, film)))), c))
    }

    @Test fun groups() {
        val r = RuleSet(listOf(Part(listOf(pick(Trait.Genre, "Comedy"), num(Trait.Year, Op.AtLeast, 2015.0))), Part(listOf(pick(Trait.Kind, "film")))))
        assertEquals("B", found(r).first); assertEquals("ABCS", found(r.copy(all = false)).first); assertEquals("(Genre is Comedy or Release year at least 2015), and Type is film", r.say())
        assertEquals("", found(RuleSet(listOf(r.parts[0].copy(all = true)))).first)
        assertEquals(r, readRules(r.toJson()))
    }

    @Test fun changesShowAtOnce() {
        val r = pick(Trait.State, "unseen"); assertEquals("AC", found(r).first)
        assertEquals("C", found(r, judge(lib(v = views + Viewing(4, "m1", at = ago(0), minutes = 90, score = 8.0)))).first)
        assertEquals("AB", found(num(Trait.Score, Op.AtLeast, 8.0), judge(lib(v = views + Viewing(4, "m1", at = ago(0), minutes = 90, score = 8.0)))).first)
        assertEquals("C", found(pick(Trait.State, "dropped"), judge(lib(Extras(tracks = listOf(Track("m3", Status.Dropped, ago(1))), cast = cast)))).first)
    }

    @Test fun badRulesMatchNothing() {
        listOf("", "{}", """{"parts":[]}""", """{"parts":[{"rules":[{"trait":"Genre; DROP","op":"Is"}]}]}""", rules(pick(Trait.Genre, "x")).copy(v = 2).toJson(), rules(Rule(Trait.Score, Op.Is, number = 8.0)).toJson(), rules(num(Trait.Score, Op.Above, 11.0)).toJson(), rules(Rule(Trait.Genre, Op.Is)).toJson()).forEach { assertNull(it, readRules(it)) }
        STARTERS.forEach { assertTrue(it.first, it.second.valid) }
    }

    @Test fun sorting() {
        val l = lib(); fun by(s: Sort) = l.sorted(l.library, s).joinToString("") { it.name }
        assertEquals("SABC", by(Sort.Newest)); assertEquals("BASC", by(Sort.Oldest)); assertEquals("BACS", by(Sort.Best)); assertEquals("SABC", by(Sort.Short)); assertEquals("BASC", by(Sort.Long))
    }

    @Test fun copiesCarryThem() {
        val x = Smart(4, "Mine", rules = rules(pick(Trait.Genre, "Drama")).toJson(), at = 5, pinned = true)
        val back = readCopy(Copy(at = 1, titles = listOf(a), smarts = listOf(x, x.copy(rules = "nonsense"))).toJson()).first
        assertEquals(listOf(x), back.smarts); assertEquals(listOf(x.copy(id = 0)), lib().bring(back, zone).smarts); assertTrue(lib(Extras(smarts = listOf(x))).bring(back, zone).smarts.isEmpty())
    }
}

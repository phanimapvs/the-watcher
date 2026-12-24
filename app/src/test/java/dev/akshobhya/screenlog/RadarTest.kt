package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RadarTest {
    private val zone = ZoneId.of("Asia/Kolkata"); private val today = LocalDate.of(2026, 12, 24)
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun lib(plans: List<Plan> = emptyList(), items: List<PlanItem> = emptyList(), follows: List<Follow> = emptyList(), episodes: List<Episode> = emptyList()) = Lib(
        listOf(Title("m1", "One", minutes = 100), Title("m2", "Two", minutes = 80), Title("m3", "No length"), Title("t1", "Show", minutes = 30)), episodes, emptyList(), emptyList(), emptyList(), Extras(plans = plans, planned = items, follows = follows), today,
    )
    private fun of(vararg keys: String) = keys.mapIndexed { i, k -> PlanItem(1, i, k) }

    @Test fun scheduleCountsBreaksAndFlagsUnknownLengths() {
        val p = Plan(1, 0, 20 * 60, gap = 15); val s = lib().schedule(p, of("m1", "m3", "m2"))
        assertEquals(listOf(1200 to 1300, 1315 to 1315, 1330 to 1410), s.map { it.from to it.to }); assertEquals(listOf(true, false, true), s.map { it.known }); assertEquals(210, lib().span(p, of("m1", "m3", "m2")))
        assertEquals(0, lib().span(p, emptyList()))
    }

    @Test fun stoppingAfterMidnight() {
        val l = lib(); val p = Plan(1, 0, 22 * 60, gap = 10, until = 60)
        assertEquals(10, l.over(p, of("m1", "m2"))); assertEquals(-80, l.over(p, of("m1"))); assertNull(l.over(p.copy(until = null), of("m1"))); assertNull(l.over(p.copy(minute = null), of("m1")))
        assertEquals("same evening", 60, l.over(p.copy(minute = 20 * 60, until = 21 * 60 + 40, gap = 0), of("m1", "m2")).let { it!! - 20 })
    }

    @Test fun remindersComeOnTimeAndOnlyOnce() {
        val day = today.toEpochDay()
        val l = lib(listOf(Plan(1, day, 20 * 60, remind = true), Plan(2, day + 1, null, "Quiet night", remind = true), Plan(3, day, 21 * 60)), of("m1", "m2") + PlanItem(2, 0, "m2") + PlanItem(3, 0, "m1"))
        val all = l.reminders(at("2026-12-24T12:00"), zone)
        assertEquals(listOf(at("2026-12-24T19:30") to "One and 1 more", at("2026-12-25T18:00") to "Quiet night"), all.map { it.at to it.title }); assertEquals("Starts at 20:00, 3h", all[0].text)
        assertEquals(listOf("Quiet night"), l.reminders(at("2026-12-24T19:30"), zone).map { it.title })
    }

    @Test fun aFollowedSeriesRemindsForEveryEpisode() {
        val eps = listOf("2026-12-17", "2026-12-24", "2026-12-31").mapIndexed { i, d -> Episode("t1", 1, i + 1, "E", 30, d) }
        val l = lib(follows = listOf(Follow("t1", 0), Follow("m1", 0, "2026-12-24", How.Cinema, true), Follow("m2", 0, "2026-12-20"), Follow("m3", 0)), episodes = eps)
        assertEquals(listOf(at("2026-12-24T09:00"), at("2026-12-24T09:00")), l.reminders(at("2026-12-24T08:00"), zone).map { it.at })
        assertEquals("the next one after today's", listOf(at("2026-12-31T09:00")), l.reminders(at("2026-12-24T09:00"), zone).map { it.at })
        assertEquals(LocalDate.of(2026, 12, 20), l.comesOut(l.follows.getValue("m2"), today)); assertNull(l.comesOut(l.follows.getValue("m3"), today))
        assertEquals(setOf(today, today.plusDays(7)), l.ahead(today, 30).keys)
    }

    @Test fun radarPartsFollowToday() {
        fun r(key: String, day: String) = Release(Title(key, key), day, How.Cinema, true)
        val list = listOf(r("m1", "2026-12-23"), r("m2", "2026-12-24"), r("m3", "2026-12-30"), r("m4", "2026-12-31"), r("m5", "2026-12-01"), r("m6", "soon"))
        val s = soon(list, today).mapValues { (_, v) -> v.map { it.t.key } }
        assertEquals(mapOf(Soon.Week to listOf("m2", "m3"), Soon.Later to listOf("m4"), Soon.Recent to listOf("m1", "m5")), s)
        assertEquals(listOf("m1", "m2", "m5"), soon(list, today.plusDays(1))[Soon.Recent]!!.map { it.t.key }.sorted())
    }
}

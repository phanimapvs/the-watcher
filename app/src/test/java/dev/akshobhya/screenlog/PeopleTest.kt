package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class PeopleTest {
    private val today = LocalDate.of(2026, 12, 25)
    private fun lib(titles: List<Title>, views: List<Viewing> = emptyList(), cast: Cast = Cast(), eps: List<Episode> = emptyList()) = Lib(titles, eps, views, emptyList(), emptyList(), Extras(cast = cast), today)
    private fun saw(key: String, score: Double? = null, s: Int = 0, e: Int = 0) = Viewing(title = key, season = s, episode = e, at = 1, minutes = 100, score = score)

    @Test fun onlyRealComposersAreComposers() {
        assertEquals(Role.Composer, roleOf("Original Music Composer", "en")); assertEquals(Role.Composer, roleOf("Music Director", "te"))
        assertNull(roleOf("Music Director", "en")); assertNull(roleOf("Music Supervisor", "hi")); assertNull(roleOf("Sound Designer", "en")); assertNull(roleOf("Playback Singer", "hi")); assertNull(roleOf("Assistant Director", "en"))
    }

    @Test fun aFilmographyListsEachTitleOnce() = runBlocking {
        MockWebServer().use { s ->
            s.start(); s.enqueue(MockResponse.Builder().body("""{"id":5,"name":"Ann","known_for_department":"Directing","combined_credits":{"cast":[
                {"id":1,"media_type":"movie","title":"One","character":"A"},{"id":2,"media_type":"tv","name":"Late Show","genre_ids":[10767],"character":"Self"}],"crew":[
                {"id":1,"media_type":"movie","title":"One","job":"Director"},{"id":1,"media_type":"movie","title":"One","job":"Writer"},{"id":1,"media_type":"movie","title":"One","job":"Screenplay"},{"id":3,"media_type":"movie","title":"Three","job":"Gaffer"}]}}""").build())
            val f = Tmdb(OkHttpClient(), s.url("/3/")) { "k" }.person(5)
            assertEquals("/3/person/5", s.takeRequest().url.encodedPath); assertEquals(listOf("m1"), f.titles.map { it.key }); assertEquals(setOf(Role.Actor, Role.Director, Role.Writer), f.credits.map { it.role }.toSet()); assertEquals(3, f.credits.size)
            assertEquals("Writer, Screenplay", f.credits.first { it.role == Role.Writer }.job)
        }
    }

    @Test fun newsIsOnlyWhatIsNewAndNeverSaysItIsOut() {
        val now = Filmography(Artist(1, "Ann"), listOf(Title("m1", "Known", "2027-05-01"), Title("m2", "Old one added late", "1999-01-01"), Title("m3", "Soon", "2027-03-02"), Title("m4", "Someday"), Title("m5", "Just out", "2026-12-01"), Title("m6", "Only a year", "1980")), emptyList())
        assertEquals(listOf("m3", "m4", "m5"), news(setOf("m1"), now, today).map { it.key })
        assertEquals("New on TMDB for Ann and Bo. Listed for 2 Mar 2027", News(now.titles[2], listOf("Ann", "Bo")).text(today)); assertEquals("New on TMDB for Ann. No release date yet", News(now.titles[3], listOf("Ann")).text(today))
    }

    @Test fun yourRecordCountsEachTitleOnce() {
        val t = listOf(Title("m1", "A", "2001-01-01"), Title("m2", "B", "2002-01-01"), Title("m3", "C", "2030-01-01")); val c = listOf(Credit(1, "m1", Role.Director), Credit(1, "m1", Role.Writer), Credit(1, "m2", Role.Director), Credit(1, "m3", Role.Director))
        val l = lib(t, listOf(saw("m1", 8.0), saw("m1", 6.0).copy(at = 2)), Cast(listOf(Artist(1, "Ann", dept = "Sound")), c)); val w = l.worksOf(1); val r = l.recordOf(w, today)
        assertEquals(listOf("m3", "m2", "m1"), w.map { it.t.key }); assertEquals(1, r.seen.size); assertEquals(2, r.viewings); assertEquals(200, r.minutes); assertEquals("what isn't out yet isn't left to watch", listOf("m2"), r.left.map { it.key }); assertEquals(1, r.scored.size)
        assertEquals("Sound says nothing, their credits do", Role.Director, l.mainRole(l.artists.getValue(1)))
    }

    private val world = listOf(Title("m1", "One", "2001-01-01"), Title("m2", "Two", "1999-01-01"), Title("t3", "Three", "2005-01-01"), Title("m4", "Four", "2028-01-01"))
    private val items = listOf(UniverseItem("u", "m1", story = 2, place = 1), UniverseItem("u", "m2", story = 5, place = 0), UniverseItem("u", "t3", story = 1), UniverseItem("u", "m4"), UniverseItem("v", "m1"))
    private val eps = listOf(Episode("t3", 1, 1, "a", 40, aired = "2005-01-01"), Episode("t3", 1, 2, "b", 40, aired = "2005-01-08"))
    private fun List<Member>.keys() = map { it.t.key }

    @Test fun ordersAndProgress() {
        val l = lib(world, listOf(saw("m2"), saw("t3", s = 1, e = 1)), Cast(universes = listOf(Universe("u", "U"), Universe("v", "V")), items = items), eps); val all = l.members("u")
        assertEquals(listOf("m2", "m1", "t3", "m4"), l.inOrder(all, Order.Release, today).first.keys())
        l.inOrder(all, Order.Story, today).let { (sure, rest) -> assertEquals(listOf("t3", "m1", "m2"), sure.keys()); assertEquals("no place is made up", listOf("m4"), rest.keys()) }
        assertEquals("a started series stays", listOf("m1", "t3", "m4"), l.inOrder(all, Order.Next, today).first.keys()); assertEquals(listOf("m2", "m1"), l.inOrder(all, Order.Mine, today).first.keys().take(2))
        val p = l.progress(all, today); assertEquals(Progress(2, 1, 1, 0, 1), p); assertEquals(33, p.percent); assertEquals("a title counts in both", listOf("u", "v"), l.universesOf["m1"])
        assertEquals(0, l.progress(emptyList(), today).percent)
        val done = lib(world, listOf(saw("m1"), saw("m2"), saw("t3", s = 1, e = 1), saw("t3", s = 1, e = 2)), Cast(items = items), eps); assertEquals(100, done.progress(done.members("u"), today).percent)
    }

    @Test fun aCharacterNeedsOneActorTwice() {
        val c = listOf(Credit(1, "m1", Role.Actor, part = "Tony Stark / Iron Man"), Credit(1, "m2", Role.Actor, part = "Tony Stark (voice)"), Credit(2, "m1", Role.Actor, part = "Guard"), Credit(3, "m2", Role.Actor, part = "Guard"), Credit(4, "m1", Role.Actor, part = "Self"), Credit(4, "m2", Role.Actor, part = "Self"))
        val l = lib(world, cast = Cast((1..4).map { Artist(it, "P$it") }, c, items = items)); assertEquals(listOf("Tony Stark" to 2), l.figures(l.members("u")).map { it.name to it.titles.size })
    }

    @Test fun peopleAndUniversesComeBackFromACopy() {
        val zone = ZoneId.of("Asia/Kolkata"); val u = Universe("u1", "Mine", followed = 4)
        val c = Copy(at = 1, titles = world.map { it.copy(fetchedAt = 5) }, people = listOf(Artist(1, "Ann", fetchedAt = 9)), fans = listOf(Fan(1, 2, false, 9), Fan(7, 2)), universes = listOf(u, u.copy(id = "../x")), members = listOf(UniverseItem("u1", "m1", place = 0), UniverseItem("gone", "m1")))
        val back = readCopy(c.toJson()).first; assertEquals(listOf(1), back.fans.map { it.person }); assertEquals(listOf("u1"), back.universes.map { it.id }); assertEquals(1, back.members.size)
        val b = lib(emptyList()).bring(back, zone); assertEquals("news starts over, so nothing old counts as new", Fan(1, 2, false, 0), b.fans.single()); assertEquals(0L, b.people.single().fetchedAt); assertEquals(1, b.universes.single().second.size); assertFalse(b.isEmpty)
        val same = lib(back.titles, cast = Cast(back.people, fans = back.fans, universes = back.universes, items = back.members)); assertTrue(same.bring(back, zone).isEmpty)
        // A built-in universe already here gets the order and the titles from the copy.
        val bare = lib(world, cast = Cast(universes = listOf(u.copy(followed = null)), items = listOf(UniverseItem("u1", "m1", From.Wikidata)))).bring(back, zone).universes.single(); assertEquals(4L, bare.first.followed); assertEquals(0, bare.second.single().place)
    }

    @Test fun builtInUniversesAreSound() {
        val all = Json.decodeFromString<List<Seed>>(File("src/main/assets/universes.json").readText())
        all.forEach { s -> assertEquals(s.id, s.titles.size, s.titles.distinctBy { it.key }.size); assertTrue(s.titles.all { Regex("[mt]\\d+").matches(it.key) && Regex("\\d{4}(-\\d\\d-\\d\\d)?").matches(it.released) }); assertEquals("a story order names its source", s.titles.any { it.story != null }, s.storyBy.isNotEmpty()) }
        assertEquals("t114479", all.first { it.id == "star-wars" }.titles.minBy { it.story ?: 999 }.key)
    }

    @Test fun aRemovedUniverseIsOutOfSight() {
        val u = Universe("lotr", "Rings", source = From.Wikidata); val t = Title("m1", "One", listedAt = 1, collection = 9, collectionName = "Nine")
        fun lib(hidden: Boolean) = Lib(listOf(t), emptyList(), emptyList(), emptyList(), emptyList(), Extras(cast = Cast(universes = listOf(u.copy(hidden = hidden)), items = listOf(UniverseItem("lotr", "m1", From.Wikidata)))))
        lib(false).let { assertEquals(listOf("lotr"), it.universesOf["m1"]); assertTrue("already in one", it.unopened().isEmpty()) }
        lib(true).let { assertTrue(it.universes.isEmpty() && it.universesOf.isEmpty() && it.inUniverse.isEmpty()); assertEquals(listOf("Rings"), it.removed.map { r -> r.name }); assertEquals(9, it.unopened()[0].first) }
    }
}

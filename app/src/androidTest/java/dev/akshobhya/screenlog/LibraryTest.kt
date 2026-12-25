package dev.akshobhya.screenlog

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryTest {
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, Library::class.java).build()
    private val dao = db.dao()
    private fun v(at: Long) = Viewing(title = "t1", season = 1, episode = 1, at = at, minutes = 50)

    @Test fun doubleTapStoresOneViewingAndUndoRemovesOnlyIt() = runBlocking {
        val ids = (0..9).map { async { dao.mark(v(1000L + it)) } }.awaitAll().filterNotNull()
        assertEquals(1, ids.size)
        assertNull(dao.mark(v(2000), rewatch = true))
        val again = dao.mark(v(900_000), rewatch = true)
        assertNotNull(again)
        dao.remove(listOf(again!!))
        assertEquals(ids, dao.viewings().first().map { it.id })
    }

    @Test fun refreshingEpisodesKeepsViewings() = runBlocking {
        dao.mark(v(1)); val e = Episode("t1", 1, 1, "One")
        dao.saveEpisodes("t1", listOf(e, e.copy(number = 2))); dao.saveEpisodes("t1", listOf(e.copy(name = "New")))
        assertEquals(listOf("New"), dao.episodes().first().map { it.name }); assertEquals(1, dao.viewings().first().size)
    }

    private val film = Title("m1", "Film", minutes = 100, listedAt = 5)
    private fun once(at: Long) = listOf(Viewing(title = "m1", at = at, minutes = 100))

    @Test fun undoPutsBackTheListThePlaceAndThePause() = runBlocking {
        dao.save(film); dao.sit(Sitting(title = "m1", at = 10, minute = 45)); dao.saveTrack(Track("m1", Status.Paused, 11))
        val w = dao.watch(once(1000), true)!!
        assertNull(dao.title("m1")!!.listedAt); assertNull(dao.track("m1")); assertEquals(w.ids[0], dao.sittings().first()[0].viewing)
        dao.unwatch(w)
        assertEquals(film, dao.title("m1")); assertEquals(Status.Paused, dao.track("m1")!!.state); assertNull(dao.sittings().first()[0].viewing); assertTrue(dao.viewings().first().isEmpty())
    }

    @Test fun loggingLongAgoKeepsYourPlaceNow() = runBlocking {
        val day = 86_400_000L
        dao.save(film); dao.sit(Sitting(title = "m1", at = 100 * day, minute = 45))
        dao.watch(once(day), true)
        assertNull(dao.sittings().first()[0].viewing)
    }

    @Test fun collectionsKeepTheirOrder() = runBlocking {
        val id = dao.saveShelf(Shelf(name = "A", at = 1))
        listOf("m1", "m2", "m3").forEach { dao.putOn(id, it, true) }; dao.putOn(id, "m2", true)
        dao.arrange(id, listOf("m3", "m1", "m2")); dao.putOn(id, "m1", false)
        assertEquals(listOf("m3", "m2"), dao.shelfItems().first().map { it.title })
        dao.deleteShelf(id); assertTrue(dao.shelfItems().first().isEmpty())
    }

    @Test fun editingAMemoryLeavesOtherViewingsAlone() = runBlocking {
        val a = dao.mark(v(1))!!; val b = dao.mark(v(900_000), rewatch = true)!!; val one = dao.viewings().first().first { it.id == a }
        dao.editViewing(a, 1, 9.0, "", "Good", false, "The end", "The rain", true, "x.jpg")
        assertEquals(one.copy(score = 9.0, note = "Good", stood = "The end", keep = "The rain", recommend = true, photo = "x.jpg"), dao.viewings().first().first { it.id == a })
        assertFalse(dao.viewings().first().first { it.id == b }.isMemory)
    }

    @Test fun anImportLandsWhole() = runBlocking {
        val c = Copy(at = 1, titles = listOf(Title("m7", "Seven", minutes = 90), Title("t7", "Show")), episodes = listOf(Episode("t7", 1, 1, "One")), viewings = listOf(Viewing(50, "m7", at = 5_000_000, minutes = 90, score = 8.0), Viewing(51, "t7", 1, 1, 6_000_000, 40)),
            ratings = listOf(Rating("t7", score = 9.0)), sittings = listOf(Sitting(3, "m7", 4, 30, 50)), shelves = listOf(Shelf(8, "Mine", at = 1)), items = listOf(ShelfItem(8, "t7", 0), ShelfItem(8, "m7", 1)), plans = listOf(Plan(6, 20_000)), planned = listOf(PlanItem(6, 0, "m7")), follows = listOf(Follow("t7", 1)))
        suspend fun now() = Lib(dao.titles().first(), dao.episodes().first(), dao.viewings().first(), dao.ratings().first(), emptyList(), Extras(dao.tracks().first(), dao.sittings().first(), dao.shelves().first(), dao.shelfItems().first(), dao.plans().first(), dao.planItems().first(), dao.follows().first()))
        val zone = java.time.ZoneId.systemDefault()
        dao.bring(now().bring(c, zone)); val l = now()
        assertEquals(8.0, l.score("m7")!!, 0.0); assertEquals(l.seen.getValue("m7").single().id, l.sittings.getValue("m7").single().viewing); assertEquals(listOf("t7", "m7"), l.onShelf.values.single()); assertEquals("m7", l.planned.values.single().single().title); assertTrue("t7" in l.follows)
        assertTrue("a second time adds nothing", l.bring(c, zone).isEmpty)
    }

    @Test fun aPlanKeepsItsTitlesInOrder() = runBlocking {
        val items = listOf("m2", "m1").map { PlanItem(0, 0, it) }; val id = dao.savePlan(Plan(day = 5, minute = 1230), items)
        assertEquals(id, dao.savePlan(Plan(id, 6), items.reversed())); assertEquals(listOf(6L), dao.plans().first().map { it.day }); assertEquals(listOf("m1", "m2"), dao.planItems().first().map { it.title })
        dao.deletePlan(id); assertTrue(dao.planItems().first().isEmpty() && dao.plans().first().isEmpty())
    }

    @Test fun onlyTitlesThatArentYoursAreForgotten() = runBlocking {
        dao.save(film); dao.save(Title("m2", "Looked at")); dao.save(Title("m3", "Seen")); dao.save(Title("m4", "New", fetchedAt = 99))
        dao.mark(Viewing(title = "m3", at = 1, minutes = 1)); dao.forget(50)
        assertEquals(setOf("m1", "m3", "m4"), dao.titles().first().map { it.key }.toSet())
    }

    @Test fun followedPeopleAndUniversesKeepTheirTitles() = runBlocking {
        dao.saveFilmography(Filmography(Artist(1, "Followed", fetchedAt = 9), listOf(Title("m5", "Five")), listOf(Credit(1, "m5", Role.Director)))); dao.saveFan(Fan(1, 1))
        dao.saveFilmography(Filmography(Artist(2, "Looked at", fetchedAt = 9), listOf(Title("m6", "Six")), listOf(Credit(2, "m6", Role.Actor), Credit(2, "m5", Role.Actor))))
        dao.updateUniverse(Universe("x", "X", source = From.Wikidata), listOf(Title("m7", "Seven")), listOf(UniverseItem("x", "m7", From.Wikidata)))
        dao.updateUniverse(Universe("c1", "Old", source = From.Tmdb), listOf(Title("m8", "Eight")), listOf(UniverseItem("c1", "m8", From.Tmdb)))
        dao.forget(50)
        assertEquals(setOf("m5", "m7"), dao.titles().first().map { it.key }.toSet()); assertEquals(setOf("m5"), dao.credits().first().map { it.title }.toSet())
        assertEquals(9, dao.artist(1)!!.fetchedAt); assertEquals("their page loads again", 0, dao.artist(2)!!.fetchedAt); assertEquals(listOf("x"), dao.universes().first().map { it.id })
    }

    @Test fun updatingAUniverseKeepsWhatIsYours() = runBlocking {
        val u = Universe("x", "X", source = From.Wikidata); fun items(vararg k: String) = k.map { UniverseItem("x", it, From.Wikidata) }
        dao.save(Title("m1", "Full", minutes = 100, listedAt = 5, fetchedAt = 9)); dao.updateUniverse(u, listOf(Title("m1", "Light"), Title("m2", "Two")), items("m1", "m2"))
        assertEquals("a full page is never replaced", 100, dao.title("m1")!!.minutes)
        dao.saveUniverse(dao.universe("x")!!.copy(followed = 7)); dao.saveItems(listOf(UniverseItem("x", "m9"), items("m2")[0].copy(place = 3)))
        dao.updateUniverse(u.copy(name = "New"), listOf(Title("m3", "Three")), items("m2", "m3"))
        assertEquals("New" to 7L, dao.universe("x")!!.let { it.name to it.followed }); assertEquals(mapOf("m9" to null, "m2" to 3, "m3" to null), dao.itemsOf("x").associate { it.title to it.place })
    }

    @Test fun aRemovedUniverseStaysRemovedAfterAnUpdate() = runBlocking {
        val u = Universe("x", "X", source = From.Wikidata); val i = listOf(UniverseItem("x", "m1", From.Wikidata))
        dao.updateUniverse(u, listOf(Title("m1", "One")), i); dao.saveUniverse(u.copy(hidden = true)); dao.updateUniverse(u.copy(name = "New"), listOf(Title("m1", "One")), i)
        assertEquals(true to "New", dao.universe("x")!!.let { it.hidden to it.name })
    }

    @Test fun deletingASmartCollectionLeavesTitlesAlone() = runBlocking {
        dao.save(Title("m1", "One")); val r = rules(Rule(Trait.Kind, Op.Is, KINDS.take(1))).toJson()
        val a = dao.saveSmart(Smart(name = "A", rules = r, at = 1)); val b = dao.saveSmart(Smart(name = "B", rules = r, at = 2))
        dao.arrangeSmarts(listOf(b, a)); assertEquals(listOf("B", "A"), dao.smarts().first().map { it.name }); assertNotNull(dao.smarts().first()[0].read())
        dao.saveSmart(dao.smarts().first()[1].copy(pinned = true)); assertEquals(listOf("A", "B"), dao.smarts().first().map { it.name })
        dao.deleteSmart(a); assertEquals(listOf("B"), dao.smarts().first().map { it.name }); assertNotNull(dao.title("m1"))
    }

    @Test fun versionOneScoresMoveToTheLatestViewing() {
        val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), Library::class.java)
        helper.createDatabase("upgrade.db", 1).use { d ->
            d.execSQL("INSERT INTO Viewing (id,title,season,episode,at,minutes) VALUES (1,'m1',0,0,10,100),(2,'m1',0,0,20,100),(3,'t1',1,1,5,40),(4,'t1',1,2,6,40)")
            d.execSQL("INSERT INTO Rating (title,season,episode,score,mood,note) VALUES ('m1',0,0,9.5,'Tense','Good'),('t1',1,1,8,'',''),('t1',0,0,7,'','')")
        }
        helper.runMigrationsAndValidate("upgrade.db", 10, true).use { d ->
            d.query("SELECT id, score, mood, note, spoiler, before FROM Viewing ORDER BY id").use { c ->
                val rows = generateSequence { if (c.moveToNext()) (0..5).map { c.getString(it) } else null }.toList()
                assertEquals(listOf("1", null, "", "", "0", "0"), rows[0]); assertEquals(listOf("2", "9.5", "Tense", "Good", "0", "0"), rows[1]); assertEquals(8.0, rows[2][1]!!.toDouble(), 0.0); assertNull(rows[3][1])
            }
            d.query("SELECT COUNT(*) FROM Rating").use { it.moveToNext(); assertEquals(3, it.getInt(0)) }
        }
    }

    @Test fun aLongSeriesCanBeUnmarked() = runBlocking {
        val w = dao.watch((1..2100).map { Viewing(title = "t1", season = 1, episode = it, at = 1000L + it, minutes = 24) }, false)!!
        dao.remove(w.ids.drop(1)); assertEquals(w.ids.take(1), dao.viewings().first().map { it.id })
    }

    @Test fun aNewPageKeepsYourListAndFillsLengths() = runBlocking {
        dao.save(film); dao.mark(Viewing(title = "m1", at = 1, minutes = 0))
        dao.savePage(Page(film.copy(name = "Newer", minutes = 120, listedAt = null), emptyList(), emptyList(), emptyList()))
        assertEquals("Newer", dao.title("m1")!!.name); assertEquals(5L, dao.title("m1")!!.listedAt); assertEquals(120, dao.viewings().first()[0].minutes)
    }

    @Test fun keyIsStoredLocked() {
        val c = InstrumentationRegistry.getInstrumentation().targetContext
        val old = Settings(c).key()
        Settings(c).setKey("test-value-123")
        assertEquals("test-value-123", Settings(c).key())
        assertFalse(c.getSharedPreferences("secret", 0).all.toString().contains("test-value"))
        Settings(c).setKey(old)
    }
}

package dev.akshobhya.screenlog

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** What you tell the app to do, without any network: each change can be undone, and big ones wait for a yes. */
@RunWith(AndroidJUnit4::class)
class AskerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dao = Room.inMemoryDatabaseBuilder(context, Library::class.java).build().dao()
    private val http = OkHttpClient(); private val settings = Settings(context)
    private val repo = Repo(dao, Tmdb(http, "http://127.0.0.1:1/3/".toHttpUrl(), region = { "IN" }, key = { "k" }), { emptyList() }, CoroutineScope(Dispatchers.Default), context.cacheDir.resolve("test-radar.json"))
    private val asker = Asker(repo, settings, Ai(http, { AiChoice() }, { null }))
    private suspend fun views() = dao.viewings().first()
    private fun film(n: Int, name: String) = Title("m$n", name, "2010-01-01", minutes = 100, listedAt = 5, language = "en")

    private fun with(vararg t: Title, body: suspend () -> Unit) = runBlocking { t.forEach { dao.save(it) }; body() }

    @Test fun watchScoreAndUndo() = with(film(1, "Alpha")) {
        val w = asker.run(Step(Do.Watch, listOf(Called("alpha"))))!!
        assertEquals("Alpha is marked as watched.", w.text); assertEquals(1, views().size)
        val s = asker.run(Step(Do.Score, listOf(Called("Alpha")), number = 9.0))!!; assertEquals(9.0, views()[0].score!!, .0)
        s.undo!!(); assertNull(views()[0].score); w.undo!!(); assertTrue(views().isEmpty()); assertEquals(5L, dao.title("m1")!!.listedAt)
    }

    @Test fun deletingAndDoubleViewingsAsk() = with(film(1, "Alpha")) {
        asker.run(Step(Do.Watch, listOf(Called("Alpha"))))
        assertNotNull(asker.run(Step(Do.Watch, listOf(Called("Alpha"))))!!.sure); assertEquals(1, views().size)
        val out = asker.run(Step(Do.Unwatch, listOf(Called("Alpha"))))!!; assertEquals(1, views().size)
        val done = out.sure!!.second(); assertTrue(views().isEmpty()); done.undo!!(); assertEquals(1, views().size)
    }

    @Test fun longSeriesAsksFirst() = with(Title("t1", "Long One", "2000-01-01", listedAt = 1)) {
        dao.saveEpisodes("t1", (1..30).map { Episode("t1", 1, it, "$it", 20, "2000-01-01") })
        val a = asker.run(Step(Do.Watch, listOf(Called("Long One"))))!!; assertTrue(views().isEmpty())
        a.sure!!.second(); assertEquals(30, views().size)
    }

    @Test fun unclearNamesChangeNothing() = with(film(1, "Dune"), film(2, "Dune"), film(3, "Alpha")) {
        val a = asker.run(Step(Do.Watch, listOf(Called("Alpha"), Called("Dune"))))!!; assertEquals(2, a.picks.size); assertTrue(views().isEmpty())
        asker.run(a.picks[0].second); assertEquals(2, views().size)
    }

    @Test fun collectionsWaitForAYes() = with(film(1, "Alpha")) {
        val a = asker.ask("Create a collection of films from 2010", null, emptyList()).answers.single(); assertTrue(dao.smarts().first().isEmpty())
        val made = a.sure!!.second(); assertEquals(listOf("Alpha"), made.shown.map { it.t.name }); assertEquals(1, dao.smarts().first().size); made.undo!!(); assertTrue(dao.smarts().first().isEmpty())
    }

    @Test fun builtInUniversesComeBack() = with() {
        repo.seed(listOf(Seed("x", "Xverse", "", "", titles = listOf(SeedTitle("m9", "One", "2001-01-01")))))
        val a = asker.run(Step(Do.RemoveUniverse, listOf(Called("Xverse"))))!!; assertTrue(dao.universe("x")!!.hidden); a.undo!!(); assertFalse(dao.universe("x")!!.hidden)
        asker.run(Step(Do.RemoveUniverse, listOf(Called("Xverse")))); repo.lib.first { it?.removed?.size == 1 }; assertEquals("Xverse is back.", asker.run(Step(Do.AddUniverse, listOf(Called("Xverse"))))!!.text)
    }
}

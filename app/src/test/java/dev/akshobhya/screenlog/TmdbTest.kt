package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dns
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.time.LocalDate
import java.net.UnknownHostException

class TmdbTest {
    private val server = MockWebServer()
    private var key: String? = "k".repeat(32)
    private lateinit var tmdb: Tmdb

    @Before fun up() { server.start(); tmdb = Tmdb(OkHttpClient(), server.url("/3/")) { key } }
    @After fun down() = server.close()
    private fun answer(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private inline fun <reified T : Throwable> fails(noinline f: suspend () -> Unit) { assertThrows(T::class.java) { runBlocking { f() } } }

    @Test fun shortKeyAndLongTokenBothWork() = runBlocking {
        answer("{}"); tmdb.search("x")
        server.takeRequest().let { assertEquals(key, it.url.queryParameter("api_key")); assertNull(it.headers["Authorization"]) }
        key = "t".repeat(200); answer("{}"); tmdb.search("x")
        server.takeRequest().let { assertNull(it.url.queryParameter("api_key")); assertEquals("Bearer $key", it.headers["Authorization"]) }
    }

    @Test fun problemsAreNamed() {
        answer("{}", 401); fails<TmdbProblem.BadKey> { tmdb.search("x") }
        answer("{}", 500); fails<TmdbProblem.Server> { tmdb.search("x") }
        answer("<html>login to wifi</html>"); fails<TmdbProblem.Server> { tmdb.search("x") }
        key = "bad\nkey".repeat(10); fails<TmdbProblem.BadKey> { tmdb.search("x") }
        val before = server.requestCount
        key = null; fails<TmdbProblem.NoKey> { tmdb.search("x") }
        key = " "; fails<TmdbProblem.NoKey> { tmdb.search("x") }
        assertEquals(before, server.requestCount)
        server.close(); key = "k"; fails<TmdbProblem.Offline> { tmdb.search("x") }
    }

    @Test fun aFilmsDateIsTheOneInYourCountry() = runBlocking {
        val t = Tmdb(OkHttpClient(), server.url("/3/"), region = { "IN" }) { key }; val today = java.time.LocalDate.of(2026, 12, 24)
        val body = """{"results":[{"iso_3166_1":"US","release_dates":[{"release_date":"2026-12-25T00:00:00.000Z","type":3}]},{"iso_3166_1":"IN","release_dates":[{"release_date":"2027-02-01T00:00:00.000Z","type":4},{"release_date":"2026-12-26T00:00:00.000Z","type":1},{"release_date":"2027-01-08T00:00:00.000Z","type":3}]}]}"""
        answer(body); assertEquals("2027-01-08" to How.Cinema, t.release("m1", today)); assertEquals("/3/movie/1/release_dates", server.takeRequest().url.encodedPath)
        answer(body); assertEquals("2027-02-01" to How.Digital, t.release("m1", today.plusDays(30)))
        answer(body); assertEquals("the last one, once all are past", "2027-02-01" to How.Digital, t.release("m1", today.plusDays(300)))
        answer("""{"results":[]}"""); assertNull(t.release("m1", today))
    }

    @Test fun radarMarksWorldwideDatesAsEstimates() = runBlocking {
        val today = java.time.LocalDate.of(2026, 12, 24); val t = Tmdb(OkHttpClient(), server.url("/3/"), region = { "IN" }) { key }
        server.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse {
                val u = request.url; fun film(id: Int, day: String) = """{"id":$id,"title":"F$id","release_date":"$day"}"""
                val list = when {
                    u.encodedPath.endsWith("watch/providers") -> return MockResponse.Builder().code(500).build()
                    u.queryParameter("primary_release_date.gte") != null -> film(1, "2026-12-25") + "," + film(2, "2027-01-20")
                    u.queryParameter("with_release_type") == "3|2" && u.queryParameter("release_date.gte") == "2026-12-24" -> film(1, "2026-12-26") + "," + film(3, "2020-01-01")
                    u.queryParameter("with_release_type") == "4" && u.queryParameter("release_date.lte") == "2026-12-23" -> film(4, "2026-12-20")
                    else -> ""
                }
                return MockResponse.Builder().body("""{"results":[$list]}""").build()
            }
        }
        val got = t.releases(today).associateBy { it.t.key }
        assertEquals("a date outside the range is left out", setOf("m1", "m2", "m4"), got.keys); assertEquals("2026-12-26" to true, got.getValue("m1").let { it.day to it.sure }); assertFalse(got.getValue("m2").sure)
        assertEquals("no services known, still listed", "", got.getValue("m4").t.watchOn)
    }

    @Test fun ideasLeaveOutWhatYouKnow() = runBlocking {
        answer("""{"results":[{"id":1,"media_type":"movie","title":"A"},{"id":2,"media_type":"movie","title":"B"},{"id":3,"media_type":"movie","title":"C"},{"id":4,"media_type":"movie","title":"D"}]}""")
        val row = tmdb.row("trending/movie/week")
        assertEquals("/3/trending/movie/week", server.takeRequest().url.encodedPath)
        val (a, b, c) = row
        val seen = Viewing(title = a.key, at = 2, minutes = 90, score = 9.0); val meh = Viewing(title = c.key, at = 3, minutes = 90, score = 4.0)
        val l = Lib(listOf(a, b.copy(listedAt = 1), c), emptyList(), listOf(meh, seen), emptyList(), emptyList())
        assertEquals("A", likedLately(l)?.name)
        val ideas = Ideas(a, row.takeLast(1), row, row).newTo(l)
        assertEquals(listOf("D"), ideas.similar.map { it.name }); assertTrue(ideas.films.isEmpty()); assertTrue(ideas.series.isEmpty())
    }

    @Test fun keywordsForFilmsAndSeries() = runBlocking {
        answer("""{"id":7,"title":"A","keywords":{"keywords":[{"id":4379,"name":"time travel"},{"id":4379,"name":"time travel"},{"id":5,"name":"cat|dog"}]}}""")
        val t = tmdb.open("m7").title; assertEquals("no doubles", "4379 time travel|5 cat/dog", t.keywords); assertEquals(listOf("time travel", "cat/dog"), t.keywordList)
        assertTrue(server.takeRequest().url.queryParameter("append_to_response")!!.endsWith(",keywords"))
        answer("""{"id":8,"name":"B","keywords":{"results":[{"id":9,"name":"sea"}]}}"""); assertEquals("9 sea", tmdb.open("t8").title.keywords)
        answer("""{"id":7,"title":"A"}"""); assertEquals("asked, and it has none", "", tmdb.open("m7").title.keywords); assertNull("not asked yet", Title("m1", "").keywords)
    }

    @Test fun aZoneSendsNothingButTheZoneAndGenres() = runBlocking {
        val today = LocalDate.of(2026, 12, 25); suspend fun asked(z: Zone, like: List<String>): Map<String, String?> { answer("""{"results":[{"id":1,"title":"A","genre_ids":[18]}]}"""); assertEquals("m1", tmdb.discover(z, like, 200, today)[0].key); val u = server.takeRequest().url; return u.queryParameterNames.associateWith(u::queryParameter) - "api_key" }
        val ja = asked(Zone(Area.Language, "ja", "Japanese"), listOf("Science Fiction", "Drama")); assertEquals("878|18", ja["with_genres"]); assertEquals("ja", ja["with_original_language"]); assertEquals("2026-12-25", ja["primary_release_date.lte"])
        assertEquals("37,18", asked(Zone(Area.Genre, "Western", "Western"), listOf("Western", "Drama"))["with_genres"]); assertEquals("37", asked(Zone(Area.Genre, "Western", "Western"), emptyList())["with_genres"])
        val old = asked(Zone(Area.Decade, "1970s", "1970s"), emptyList()); assertEquals("1970-01-01" to "1979-12-31", old["primary_release_date.gte"] to old["primary_release_date.lte"])
        assertEquals(setOf("sort_by", "include_adult", "vote_count.gte", "primary_release_date.gte", "primary_release_date.lte"), old.keys)
    }

    @Test fun missingFieldsAreNull() = runBlocking {
        answer("""{"id":7,"title":"Bare","runtime":0,"release_date":"","poster_path":null,"overview":null}""")
        val t = tmdb.open("m7").title
        assertEquals("Bare", t.name); assertNull(t.minutes); assertNull(t.released); assertNull(t.poster)
        answer("""{"results":[{"id":1,"media_type":"movie","title":"A","genre_ids":[18]},{"id":2,"media_type":"person","name":"P","known_for":[{"id":1,"title":"A"}]},{"id":3,"media_type":"tv","name":null}]}""")
        val f = tmdb.search("a")
        assertEquals(listOf("m1"), f.titles.map { it.key }); assertEquals("Drama", f.titles[0].genres); assertEquals("A", f.people[0].knownFor)
    }

    @Test fun seriesLoadsEverySeasonButNotSpecials() = runBlocking {
        val seasons = (0..22).joinToString(",") { """{"season_number":$it}""" }
        answer("""{"id":9,"name":"Show","episode_run_time":[45],"seasons":[$seasons]}""")
        fun part(r: IntRange) = r.joinToString(",", "{", "}") { """"season/$it":{"episodes":[{"season_number":$it,"episode_number":1,"name":"","air_date":"2020-01-01"}]}""" }
        answer(part(1..20)); answer(part(21..22))
        val eps = tmdb.open("t9").episodes
        assertEquals((1..22).toList(), eps.map { it.season }); assertEquals(45, eps[0].minutes); assertEquals("Episode 1", eps[0].name)
    }

    @Test fun aBrokenSeasonIsAProblemNotACrash() { answer("""{"id":9,"name":"Show","seasons":[{"season_number":1}]}"""); answer("""{"season/1":{"episodes":[{"name":"no number"}]}}"""); fails<TmdbProblem.Server> { tmdb.open("t9") } }

    @Test fun secureLookupTakesOverWhenBlocked() {
        val real = InetAddress.getByName("18.160.10.1")
        val secure = Dns { listOf(real) }
        // Jio really answers with this public address of its own.
        assertEquals(listOf(real), SafeDns(Dns { listOf(InetAddress.getByName("49.44.79.236")) }, secure).lookup("api.themoviedb.org"))
        val fine = InetAddress.getByName("18.1.1.1")
        assertEquals(listOf(fine), SafeDns(Dns { listOf(fine) }, Dns { throw UnknownHostException() }).lookup("api.themoviedb.org"))
    }
}

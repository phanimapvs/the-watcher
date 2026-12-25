package dev.akshobhya.screenlog

import dev.akshobhya.screenlog.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AskTest {
    private val zone = ZoneId.of("Asia/Kolkata"); private val today = LocalDate.of(2026, 12, 25)
    private fun at(day: String) = LocalDate.parse(day).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private val inception = Title("m1", "Inception", "2010-07-16", minutes = 148, genres = "Science Fiction|Thriller", director = "Christopher Nolan", cast = "Leonardo DiCaprio|Tom Hardy", fetchedAt = at("2026-12-01"))
    private val tenet = Title("m2", "Tenet", "2020-08-26", minutes = 150, genres = "Science Fiction|Thriller", director = "Christopher Nolan", listedAt = at("2026-11-01"), fetchedAt = at("2026-12-01"))
    private val paddington = Title("m3", "Paddington", "2014-11-24", minutes = 95, genres = "Comedy|Family", director = "Paul King", fetchedAt = at("2026-12-01"))
    private val hope = Title("m4", "A New Hope", "1977-05-25", minutes = 121, genres = "Science Fiction|Adventure", fetchedAt = at("2026-12-01"))
    private val empire = Title("m5", "The Empire Strikes Back", "1980-05-20", minutes = 124, genres = "Science Fiction|Adventure", fetchedAt = at("2026-12-01"))
    private val dark = Title("t1", "Dark", "2017-12-01", minutes = 50, genres = "Drama|Mystery", fetchedAt = at("2026-12-01"))
    private val views = listOf(Viewing(1, "m1", at = at("2026-01-10"), minutes = 148, score = 9.0), Viewing(2, "m1", at = at("2026-11-10"), minutes = 148, score = 9.5), Viewing(3, "m3", at = at("2026-11-20"), minutes = 95, score = 7.0),
        Viewing(4, "m4", at = at("2025-05-04"), minutes = 121, score = 8.0), Viewing(5, "t1", 1, 1, at("2026-12-20"), 50))
    private val cast = Cast(listOf(Artist(525, "Christopher Nolan", dept = "Directing"), Artist(9, "Jonathan Nolan", dept = "Writing"), Artist(6193, "Leonardo DiCaprio", dept = "Acting")),
        listOf(Credit(525, "m1", Role.Director), Credit(525, "m2", Role.Director), Credit(9, "m2", Role.Writer), Credit(6193, "m1", Role.Actor)), listOf(Fan(525, 1)), listOf(Universe("star-wars", "Star Wars"), Universe("marvel", "Marvel Cinematic Universe"), Universe("saw", "Saw")), listOf(UniverseItem("star-wars", "m4"), UniverseItem("star-wars", "m5")))
    private val lib = Lib(listOf(inception, tenet, paddington, hope, empire, dark), listOf(Episode("t1", 1, 1, "Secrets", 50, "2017-12-01"), Episode("t1", 1, 2, "Lies", 50, "2017-12-01")), views, emptyList(), emptyList(), Extras(cast = cast), today)

    private fun Step.say() = listOfNotNull(act.name, names.joinToString("+") { it.name + (it.year?.let { y -> " $y" } ?: "") }.ifEmpty { null }, rules.joinToString(" ") { "${it.trait}:${it.op}:${it.number ?: it.values.joinToString("/")}" }.ifEmpty { null }, sort?.name, "low".takeIf { low }, limit?.toString(), from?.let { "$it..$to" }, number?.toString(), minutes?.let { "${it}min" }, feel?.name, season?.let { "s$it" }, episode?.let { "e$it" }, text.ifEmpty { null }).joinToString(" | ")
    private fun hear(q: String, last: Step? = null) = lib.understand(q, last, today).let { (it.step?.say() ?: "?") + if (it.missed.isEmpty()) "" else " !" + it.missed.joinToString(",") }
    private fun answer(q: String, last: Step? = null) = lib.answer(lib.understand(q, last, today).step!!, emptySet(), today, zone)!!
    private fun names(a: Answer) = a.shown.map { it.t.name }

    @Test fun understands() {
        val wrong = listOf(
            "What should I watch tonight?" to "Tonight", "Show my highest-rated movies." to "Find | Score:AtLeast:0.0 Kind:Is:film | Best", "Which directors do I follow?" to "Follows", "Which series haven't I finished?" to "Find | State:Is:watching/paused Kind:Is:series",
            "What are my favourite genres?" to "Genres", "Which films have I watched more than once?" to "Find | Rewatches:AtLeast:1.0 Kind:Is:film", "Show me unwatched Nolan films." to "Find | State:Is:unseen Kind:Is:film Director:Is:525:Christopher Nolan", "What did I watch last month?" to "History | 2026-11-01..2026-11-30",
            "Which movies did I rate above 9?" to "Find | Score:Above:9.0 Kind:Is:film", "Show my ten highest rated films" to "Find | Score:AtLeast:0.0 Kind:Is:film | Best | 10", "How many episodes did I watch this year?" to "History | 2026-01-01..2026-12-25", "What did I watch in March 2025?" to "History | 2025-03-01..2025-03-31",
            "Which Star Wars films haven't I watched?" to "Find | World:Is:star-wars State:Is:unseen Kind:Is:film", "Have I completed the MCU?" to "Universe | World:Is:marvel", "I saw nothing" to "Watch | nothing", "Which Leonardo DiCaprio films have I seen?" to "Find | Actor:Is:6193:Leonardo DiCaprio Kind:Is:film State:Is:seen/watching",
            "Something under 90 minutes for tonight" to "Tonight | Length:AtMost:90.0", "What can I watch in 45 minutes?" to "Tonight | 45min", "Create a collection of sci-fi films rated above 8" to "MakeCollection | Score:Above:8.0 Genre:Is:Science Fiction/Sci-Fi & Fantasy Kind:Is:film",
            "Korean thrillers from the 2010s" to "Find | Year:AtLeast:2010.0 Year:AtMost:2019.0 Genre:Is:Thriller Language:Is:ko", "How has my taste changed?" to "Taste", "Which genres do I rarely watch?" to "Rare", "Recommend something outside my usual genres" to "Unusual", "Who is my favourite director?" to "People",
            "Mark Dune as watched" to "Watch | Dune", "I watched Dune yesterday" to "Watch | Dune | 2026-12-24..null", "Rate The Dark Knight 9.5" to "Score | The Dark Knight | 9.5", "Add Dune (2021) to my watchlist" to "List | Dune 2021", "Mark Dark season 1 episode 2 as watched" to "Watch | Dark | s1 | e2", "Remove the Saw universe" to "RemoveUniverse | Saw", "Add the Hunger Games film series" to "AddUniverse | Hunger Games",
            "Follow Denis Villeneuve" to "FollowPerson | Denis Villeneuve", "Find something similar to Inception" to "Similar | Inception", "flibber the wug" to "? !flibber,wug", "What's the next episode of anything" to "Next !anything", "How far am I through Star Wars?" to "Universe | World:Is:star-wars",
            "Show everything I watched in December" to "History | 2026-12-01..2026-12-31", "Which films did I watch more than once?" to "Find | Rewatches:AtLeast:1.0 Kind:Is:film", "Which films did I rate below 5?" to "Find | Score:Below:5.0 Kind:Is:film", "What are my highest-rated series?" to "Find | Score:AtLeast:0.0 Kind:Is:series | Best",
            "Which director has the highest-rated films in my library?" to "People | Kind:Is:film | Best", "Which series am I currently watching?" to "Find | State:Is:watching Kind:Is:series", "Which series have I paused?" to "Find | State:Is:paused Kind:Is:series", "What's my next unwatched episode?" to "Next", "Show unfinished series" to "Find | State:Is:watching/paused Kind:Is:series",
            "Show all Christopher Nolan films I haven't watched." to "Find | State:Is:unseen Director:Is:525:Christopher Nolan Kind:Is:film", "What have I watched featuring Leonardo DiCaprio?" to "Find | Actor:Is:6193:Leonardo DiCaprio State:Is:seen/watching", "Which composers appear in my highest-rated films?" to "People | Kind:Is:film | Best", "Show my followed directors" to "Follows",
            "Have I completed the Marvel films?" to "Universe | World:Is:marvel Kind:Is:film", "Which Star Wars films have I not watched?" to "Find | World:Is:star-wars State:Is:unseen Kind:Is:film", "What is my progress through Star Wars?" to "Universe | World:Is:star-wars",
            "Show my Smart Collections" to "Collections", "Create a collection of thrillers rated above 8" to "MakeCollection | Score:Above:8.0 Genre:Is:Thriller", "Find short movies I haven't watched" to "Find | State:Is:unseen Length:AtMost:100.0 Kind:Is:film", "Which titles match my weekend collection?" to "Collections | weekend",
            "Recommend a movie for tonight" to "Tonight | Kind:Is:film", "Find something similar to my favourite films" to "Similar", "Suggest something outside my usual genres" to "Unusual", "Find a film under two hours that matches my taste" to "Tonight | Length:AtMost:120.0 Kind:Is:film",
            "What is my favourite genre?" to "Genres", "How has my viewing taste changed?" to "Taste", "Which directors do I rate highest?" to "People | Best", "What kinds of films do I rarely watch?" to "Rare | Kind:Is:film",
        ).mapNotNull { (q, want) -> hear(q).takeIf { it != want }?.let { "$q\n   want $want\n   got  $it" } }
        assertTrue(wrong.joinToString("\n", "\n"), wrong.isEmpty())
    }

    @Test fun answers() {
        assertEquals(listOf("The Empire Strikes Back"), names(answer("Which Star Wars films haven't I watched?"))); assertEquals(listOf("Tenet"), names(answer("Show me unwatched Nolan films")))
        assertEquals(listOf("Inception", "A New Hope", "Paddington"), names(answer("Show my highest-rated movies"))); assertEquals(listOf("Paddington"), names(answer("my lowest rated film").let { Answer("", shown = it.shown.take(1)) })); assertEquals(listOf("Inception"), names(answer("Which films have I watched more than once?")))
        answer("What did I watch last month?").let { assertEquals(listOf("Paddington", "Inception"), names(it)); assertTrue(it.text, "2 films" in it.text) }
        assertEquals("Not yet. You've seen 1 of 2 titles in Star Wars, 1 to go.", answer("Have I completed Star Wars?").text); assertEquals(listOf("Dark"), names(answer("Which series haven't I finished?")))
        assertEquals("Christopher Nolan", answer("Which directors do I follow?").links.single().first); assertTrue(answer("Which films did I watch in 1990?").shown.isEmpty()); assertEquals("Next is Dark, season 1 episode 2.", answer("What's my next episode?").text)
    }

    @Test fun followUps() {
        val first = lib.understand("Show my highest-rated movies", null, today).step!!
        assertEquals(listOf("Paddington"), names(answer("only the ones under 2 hours", first)))
        val wars = lib.understand("Have I completed Star Wars?", null, today).step!!
        assertEquals("Next in Star Wars is The Empire Strikes Back.", answer("What's the next unwatched film in this universe?", wars).text)
    }

    @Test fun unclearNamesAsk() {
        val s = Step(Do.Find, rules = listOf(Cond(Trait.World, values = listOf("Narnia")))); assertTrue(lib.answer(s, emptySet(), today, zone)!!.text.startsWith("There's no universe called Narnia"))
        val bad = Step(Do.Find, rules = listOf(Cond(Trait.Score, Op.Above, number = 99.0))); assertTrue(lib.answer(bad, emptySet(), today, zone)!!.shown.isEmpty())
        val writer = Step(Do.Find, rules = listOf(Cond(Trait.Writer, values = listOf("Nobody Known")))); assertTrue(lib.answer(writer, emptySet(), today, zone)!!.text.startsWith("I don't know Nobody Known"))
    }

    @Test fun keepsOnlyWhatTheAppKnows() {
        val p = readPlans("""Sure! ```json
            {"steps":[{"do":"Suggest","names":[{"name":"Dune","year":2021,"key":"m1","kind":"book"},{"name":" "}]},{"do":"DeleteEverything"},{"do":"Find","rules":[{"trait":"Director","op":"Is","values":["525:Denis Villeneuve"]}],"limit":9999,"sql":"DROP TABLE Title"},{"do":"Score","names":[{"name":"Dune"}],"number":99}],"say":"Here"}
            ```""")
        assertEquals(listOf(Do.Suggest, Do.Find, Do.Score), p.steps.map { it.act }); assertEquals(listOf(Called("Dune", 2021)), p.steps[0].names)
        assertEquals(listOf("Denis Villeneuve"), p.steps[1].rules[0].values); assertEquals(100, p.steps[1].limit); assertNull(p.steps[2].number); assertEquals("Here", p.say)
        listOf("", "no json", "{}", """{"steps":[{"do":"Nope"}]}""").forEach { assertThrows(it, AiProblem::class.java) { readPlans(it) } }
    }

    @Test fun readsBothFormats() {
        assertEquals("hi", said("""{"stop_reason":"end_turn","content":[{"type":"thinking","thinking":""},{"type":"text","text":"hi"}]}""", Provider.Claude)); assertEquals("hi", said("""{"choices":[{"message":{"content":"hi"}}]}""", Provider.Groq))
        assertThrows(AiProblem::class.java) { said("""{"stop_reason":"refusal","content":[]}""", Provider.Claude) }; assertThrows(AiProblem::class.java) { said("<html>", Provider.OpenAI) }
        assertEquals(listOf("a", "b"), names("""{"data":[{"id":"b"},{"id":"a"},{"id":"text-embedding"}]}"""))
        // An instruction names every step, so a new one can't be forgotten.
        val told = brief(today); Do.entries.filter { it != Do.Say }.forEach { assertTrue(it.name, Regex("\\b$it\\b").containsMatchIn(told)) }
    }

    @Test fun sendsOnlyWhatYouTyped() = kotlinx.coroutines.runBlocking {
        val web = okhttp3.mockwebserver.MockWebServer(); web.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"choices":[{"message":{"content":"{\"steps\":[{\"do\":\"Genres\"}]}"}}]}""")); web.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(401))
        val ai = Ai(okhttp3.OkHttpClient(), { AiChoice(true, Provider.Other, "m", web.url("/v1").toString()) }, { "secret" })
        assertEquals(Do.Genres, ai.plan("what do I like", listOf("hello"), today).steps.single().act)
        val r = web.takeRequest(); assertEquals("/v1/chat/completions", r.path); assertEquals("Bearer secret", r.getHeader("Authorization"))
        val o = kotlinx.serialization.json.Json.parseToJsonElement(r.body.readUtf8()) as kotlinx.serialization.json.JsonObject; assertEquals(setOf("model", "messages"), o.keys)
        assertEquals(request(AiChoice(true, Provider.Other, "m"), "Asked before, oldest first:\n- hello\n\nAsked now:\nwhat do I like", today), o)
        assertTrue(runCatching { ai.plan("x", emptyList(), today) }.exceptionOrNull()!!.message!!.contains("didn't accept your key")); web.shutdown()
    }
}

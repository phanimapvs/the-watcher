package dev.akshobhya.screenlog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.InetAddress
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class TmdbProblem(message: String) : Exception(message) {
    class NoKey : TmdbProblem("Add your TMDB key in Settings to search")
    class BadKey : TmdbProblem("TMDB didn't accept your key. Check it in Settings")
    class Offline : TmdbProblem("Can't reach TMDB. Check your connection and try again")
    class Server : TmdbProblem("TMDB is having trouble. Try again in a minute")
    class Busy : TmdbProblem("TMDB asked for a short pause. Try again in a minute")
}

data class Person(val id: Int, val name: String, val photo: String?, val knownFor: String, /** TMDB's department. */ val dept: String = "")
data class Found(val titles: List<Title>, val people: List<Person>)
data class Page(val title: Title, val episodes: List<Episode>, val people: List<Artist> = emptyList(), val credits: List<Credit> = emptyList())

@Serializable private data class Hits(val results: List<Hit> = emptyList())
@Serializable private data class Credits(val cast: List<Hit> = emptyList(), val crew: List<Hit> = emptyList())
@Serializable private data class Hit(
    val id: Int,
    @SerialName("media_type") val type: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("release_date") val released: String? = null,
    @SerialName("first_air_date") val firstAired: String? = null,
    @SerialName("poster_path") val poster: String? = null,
    @SerialName("backdrop_path") val backdrop: String? = null,
    @SerialName("profile_path") val photo: String? = null,
    @SerialName("genre_ids") val genres: List<Int> = emptyList(),
    val overview: String? = null,
    val popularity: Double = 0.0,
    @SerialName("known_for") val knownFor: List<Hit> = emptyList(),
    @SerialName("known_for_department") val dept: String? = null,
    @SerialName("original_language") val language: String? = null,
    val job: String? = null,
    val character: String? = null,
)
@Serializable private data class PersonIn(val id: Int, val name: String = "", val biography: String? = null, @SerialName("profile_path") val photo: String? = null, @SerialName("known_for_department") val dept: String? = null, @SerialName("combined_credits") val credits: Credits = Credits())
@Serializable private data class CollectionIn(val id: Int, val name: String = "", val overview: String? = null, @SerialName("poster_path") val poster: String? = null, @SerialName("backdrop_path") val backdrop: String? = null, val parts: List<Hit> = emptyList())
@Serializable private data class Named(val name: String = "", val job: String? = null, val id: Int = 0, val character: String? = null, @SerialName("profile_path") val photo: String? = null, @SerialName("known_for_department") val dept: String? = null)
@Serializable private data class People(val cast: List<Named> = emptyList(), val crew: List<Named> = emptyList())
@Serializable private data class Offer(@SerialName("provider_name") val name: String)
@Serializable private data class Offers(val flatrate: List<Offer> = emptyList(), val free: List<Offer> = emptyList())
@Serializable private data class Regions(val results: Map<String, Offers> = emptyMap())
@Serializable private data class DateIn(@SerialName("release_date") val at: String, val type: Int)
@Serializable private data class DatesIn(@SerialName("iso_3166_1") val region: String, @SerialName("release_dates") val dates: List<DateIn> = emptyList())
@Serializable private data class Dates(val results: List<DatesIn> = emptyList())
@Serializable private data class SeasonRef(@SerialName("season_number") val number: Int, val name: String? = null)
@Serializable private data class Land(@SerialName("iso_3166_1") val code: String = "")
/** TMDB names the list differently for films and series. */
@Serializable private data class Words(val keywords: List<Named> = emptyList(), val results: List<Named> = emptyList())
@Serializable private data class Detail(
    val id: Int,
    val title: String? = null,
    val name: String? = null,
    @SerialName("release_date") val released: String? = null,
    @SerialName("first_air_date") val firstAired: String? = null,
    @SerialName("poster_path") val poster: String? = null,
    @SerialName("backdrop_path") val backdrop: String? = null,
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeMinutes: List<Int> = emptyList(),
    val genres: List<Named> = emptyList(),
    val overview: String? = null,
    val credits: People = People(),
    @SerialName("belongs_to_collection") val collection: CollectionIn? = null,
    @SerialName("original_language") val language: String? = null,
    @SerialName("production_countries") val madeIn: List<Land> = emptyList(),
    @SerialName("origin_country") val from: List<String> = emptyList(),
    @SerialName("created_by") val createdBy: List<Named> = emptyList(),
    val seasons: List<SeasonRef> = emptyList(),
    @SerialName("vote_average") val vote: Double = 0.0,
    @SerialName("vote_count") val votes: Int = 0,
    @SerialName("watch/providers") val offers: Regions = Regions(),
    val keywords: Words = Words(),
) {
    /** Where it comes from; where it was made when TMDB doesn't say. */
    val country get() = from.ifEmpty { madeIn.map { it.code } }.filter { it.isNotEmpty() }.joinToString("|")
}
@Serializable private data class Season(val episodes: List<Ep> = emptyList())
@Serializable private data class Ep(
    @SerialName("season_number") val season: Int,
    @SerialName("episode_number") val number: Int,
    val name: String? = null,
    val runtime: Int? = null,
    @SerialName("air_date") val aired: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val still: String? = null,
)

// TMDB's own genre ids; search results carry only the numbers.
private val GENRES = mapOf(28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy", 80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family", 14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music", 9648 to "Mystery", 10749 to "Romance", 878 to "Science Fiction", 10770 to "TV Movie", 53 to "Thriller", 10752 to "War", 37 to "Western", 10759 to "Action & Adventure", 10762 to "Kids", 10763 to "News", 10764 to "Reality", 10765 to "Sci-Fi & Fantasy", 10766 to "Soap", 10767 to "Talk", 10768 to "War & Politics")

/** What films can be; the others are for television. */
val FILM_GENRES = GENRES.filterKeys { it < 10759 }.values.sorted()

private fun String?.orNull() = this?.takeIf { it.isNotBlank() }

class Tmdb(
    private val http: OkHttpClient,
    private val base: HttpUrl,
    private val now: () -> Long = System::currentTimeMillis,
    /** Two-letter country whose streaming services to show. */
    private val region: () -> String = { Locale.getDefault().country.ifEmpty { "IN" } },
    private val key: () -> String?,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private suspend fun get(path: String, vararg query: Pair<String, String>, withKey: String? = key()): String = withContext(Dispatchers.IO) {
        val k = withKey.orNull()?.trim() ?: throw TmdbProblem.NoKey()
        val url = base.newBuilder().addPathSegments(path)
        query.forEach { (n, v) -> url.addQueryParameter(n, v) }
        val request = Request.Builder()
        // TMDB hands out a short key and a long token; either one works here.
        // A key with odd characters can't be sent. OkHttp's own message would repeat the key, so it is dropped here.
        try { if (k.length > 40) request.header("Authorization", "Bearer $k") else url.addQueryParameter("api_key", k) } catch (e: IllegalArgumentException) { throw TmdbProblem.BadKey() }
        val call = request.url(url.build()).build()
        try {
            http.newCall(call).execute().use { r ->
                when {
                    r.isSuccessful -> r.body.string()
                    r.code == 401 -> throw TmdbProblem.BadKey()
                    r.code == 429 -> throw TmdbProblem.Busy()
                    else -> throw TmdbProblem.Server()
                }
            }
        } catch (e: IOException) { throw TmdbProblem.Offline() }
    }

    private inline fun <reified T> read(text: String): T =
        try { json.decodeFromString<T>(text) } catch (e: SerializationException) { throw TmdbProblem.Server() }

    suspend fun check(key: String) { get("authentication", withKey = key) }

    suspend fun search(text: String): Found = sort(read<Hits>(get("search/multi", "query" to text, "include_adult" to "false")).results)

    /** Someone's page with everything they worked on, in one request. Talk shows and news, where people appear as themselves, stay out. */
    suspend fun person(id: Int): Filmography {
        val p = read<PersonIn>(get("person/$id", "append_to_response" to "combined_credits"))
        val cast = p.credits.cast.filter { h -> h.genres.none { it == 10763 || it == 10767 } }.mapNotNull { h -> title(h)?.let { it to Credit(id, it.key, Role.Actor, part = h.character.orEmpty().trim()) } }
        val crew = p.credits.crew.mapNotNull { h -> val r = roleOf(h.job.orEmpty(), h.language) ?: return@mapNotNull null; title(h)?.let { it to Credit(id, it.key, r, h.job.orEmpty()) } }
        val all = cast + crew
        return Filmography(Artist(id, p.name, p.photo, p.dept.orEmpty(), p.biography.orEmpty().trim(), now()), all.map { it.first }.distinctBy { it.key }, join(all.map { it.second }))
    }

    /** One row for each role, also when TMDB lists two jobs or two parts. */
    private fun join(list: List<Credit>) = list.groupBy { Triple(it.person, it.title, it.role) }.values.map { c ->
        c[0].copy(job = c.map { it.job }.filter { it.isNotEmpty() }.distinct().joinToString(", "), part = c.map { it.part }.filter { it.isNotEmpty() }.distinct().joinToString(" / "), place = c.minOf { it.place })
    }

    /** Who made it, and the first ten of the cast. */
    private fun crew(key: String, d: Detail): Pair<List<Artist>, List<Credit>> {
        val made = d.createdBy.map { it.copy(job = "Creator") } + d.credits.crew
        val all = d.credits.cast.take(10).mapIndexed { i, n -> n to Credit(n.id, key, Role.Actor, part = n.character.orEmpty().trim(), place = i) } +
            made.mapIndexedNotNull { i, n -> roleOf(n.job.orEmpty(), d.language)?.let { n to Credit(n.id, key, it, n.job.orEmpty(), place = i) } }
        val real = all.filter { it.first.id > 0 && it.first.name.isNotBlank() }
        return real.map { (n, _) -> Artist(n.id, n.name, n.photo, n.dept.orEmpty()) }.distinctBy { it.id } to join(real.map { it.second })
    }

    /** Pictures, date and people of a title, without the details its own page loads. */
    suspend fun glance(key: String): Page {
        val film = key[0] == 'm'; val d = read<Detail>(get((if (film) "movie/" else "tv/") + key.drop(1), "append_to_response" to "credits")); val (people, credits) = crew(key, d)
        return Page(Title(key, (d.title ?: d.name).orEmpty(), (d.released ?: d.firstAired).orNull(), d.poster, d.backdrop, genres = d.genres.joinToString("|") { it.name }, overview = d.overview.orEmpty(), collection = d.collection?.id, collectionName = d.collection?.name.orEmpty(), language = d.language.orEmpty(), country = d.country), emptyList(), people, credits)
    }

    /** A film series and the films in it. */
    suspend fun collection(id: Int): Pair<Universe, List<Title>> {
        val c = read<CollectionIn>(get("collection/$id"))
        return Universe("c$id", c.name, "Film series", c.overview.orEmpty(), c.poster, c.backdrop, From.Tmdb) to c.parts.mapNotNull { title(it.copy(type = "movie"))?.copy(collection = id, collectionName = c.name) }
    }
    suspend fun collections(text: String): List<Universe> = read<Hits>(get("search/collection", "query" to text, "include_adult" to "false")).results.mapNotNull { h -> h.name.orNull()?.let { Universe("c${h.id}", it, "Film series", h.overview.orEmpty(), h.poster, h.backdrop, From.Tmdb) } }

    suspend fun popular(): List<String> =
        listOf("movie/popular", "tv/popular", "trending/all/week").flatMap { read<Hits>(get(it)).results }.mapNotNull { it.title ?: it.name }

    /** A ready-made TMDB list, such as "trending/movie/week" or "movie/27205/recommendations". */
    suspend fun row(path: String): List<Title> = sort(read<Hits>(get(path)).results).titles

    val country get() = region()

    /** Well-liked films in a discovery zone, with one of the genres in [like] if there are any. */
    suspend fun discover(z: Zone, like: List<String>, votes: Int, today: LocalDate): List<Title> {
        val ids = GENRES.entries.associate { (id, n) -> n to "$id" }; val near = like.filter { it != z.id }.mapNotNull(ids::get)
        // TMDB reads a comma as "and", a bar as "or".
        val genres = if (z.area == Area.Genre) listOfNotNull(ids[z.id], near.firstOrNull()).joinToString(",") else near.joinToString("|")
        val from = z.id.dropLast(1).toIntOrNull().takeIf { z.area == Area.Decade }
        val query = listOfNotNull("sort_by" to "vote_average.desc", "include_adult" to "false", "vote_count.gte" to "$votes", if (genres.isEmpty()) null else "with_genres" to genres, if (z.area == Area.Language) "with_original_language" to z.id else null,
            from?.let { "primary_release_date.gte" to "$it-01-01" }, "primary_release_date.lte" to minOf(today, LocalDate.of((from ?: 9000) + 9, 12, 31)).toString())
        return read<Hits>(get("discover/movie", *query.toTypedArray())).results.mapNotNull { title(it.copy(type = "movie")) }
    }

    /** What came out in the last month and what comes in the next four. TMDB's list for your country gives the date there; the worldwide list only fills gaps, as an estimate. */
    suspend fun releases(today: LocalDate): List<Release> = coroutineScope {
        val r = region()
        fun list(kind: String, field: String, how: How, from: Long, to: Long, vararg more: Pair<String, String>) = async {
            val a = today.plusDays(from).toString(); val b = today.plusDays(to).toString()
            read<Hits>(get("discover/$kind", "sort_by" to "popularity.desc", "include_adult" to "false", "$field.gte" to a, "$field.lte" to b, *more)).results
                .mapNotNull { h -> title(h.copy(type = kind)) }.filter { it.released.orEmpty() in a..b }.take(10).map { Release(it, it.released!!, how, field == "release_date") }
        }
        val parts = listOf(-30L to -1L, 0L to 6L, 7L to 120L).flatMap { (a, b) ->
            listOf(
                list("movie", "release_date", How.Cinema, a, b, "region" to r, "with_release_type" to "3|2"),
                list("movie", "release_date", How.Digital, a, b, "region" to r, "with_release_type" to "4"),
                // News, soaps and talk shows start every day.
                list("tv", "first_air_date", How.Series, a, b, "without_genres" to "10763,10766,10767"),
            )
        } + list("movie", "primary_release_date", How.Film, 0, 120)
        val here = parts.dropLast(1).awaitAll().flatten(); val known = here.mapTo(HashSet()) { it.t.key }
        val all = (here + parts.last().await().filter { it.t.key !in known }).distinctBy { it.t.key to it.how }
        // Only something that's out can be on a streaming service.
        val out = all.filter { it.day <= today.toString() }.map { it.t.key }.distinct().take(20).map { k ->
            async { k to try { services(read<Regions>(get((if (k[0] == 'm') "movie/" else "tv/") + k.drop(1) + "/watch/providers")).results[r]) } catch (e: TmdbProblem) { "" } }
        }.awaitAll().toMap()
        all.map { it.copy(t = it.t.copy(watchOn = out[it.t.key].orEmpty())) }
    }

    /** The next day a film comes out in your country, or the last one it did. Null when TMDB has none there. */
    suspend fun release(key: String, today: LocalDate): Pair<String, How>? {
        val days = read<Dates>(get("movie/${key.drop(1)}/release_dates")).results.firstOrNull { it.region == region() }?.dates.orEmpty()
            .filter { it.type in listOf(2, 3, 4, 6) }.map { it.at.take(10) to if (it.type == 4) How.Digital else if (it.type == 6) How.Film else How.Cinema }.sortedBy { it.first }
        return days.firstOrNull { it.first >= today.toString() } ?: days.lastOrNull()
    }

    private fun services(o: Offers?) = o?.let { it.flatrate + it.free }.orEmpty().map { it.name }.distinct().joinToString("|")

    private fun sort(hits: List<Hit>) = Found(
        hits.mapNotNull(::title),
        hits.filter { it.type == "person" }.map { p -> Person(p.id, p.name.orEmpty(), p.photo, p.knownFor.mapNotNull { it.title ?: it.name }.take(2).joinToString(", "), p.dept.orEmpty()) },
    )

    private fun title(h: Hit): Title? {
        val prefix = when (h.type) { "movie" -> "m"; "tv" -> "t"; else -> return null }
        return Title(
            key = prefix + h.id, name = (h.title ?: h.name).orNull() ?: return null,
            released = (h.released ?: h.firstAired).orNull(), poster = h.poster, backdrop = h.backdrop,
            genres = h.genres.mapNotNull(GENRES::get).joinToString("|"), overview = h.overview.orEmpty(), language = h.language.orNull(),
        )
    }

    suspend fun open(key: String): Page {
        val film = key[0] == 'm'
        val id = key.substring(1)
        val d = read<Detail>(get(if (film) "movie/$id" else "tv/$id", "append_to_response" to "credits,watch/providers,keywords"))
        val title = Title(
            key = key, name = (d.title ?: d.name).orEmpty(), released = (d.released ?: d.firstAired).orNull(),
            poster = d.poster, backdrop = d.backdrop,
            minutes = (if (film) d.runtime else d.episodeMinutes.firstOrNull())?.takeIf { it > 0 },
            genres = d.genres.joinToString("|") { it.name }, overview = d.overview.orEmpty(),
            director = d.credits.crew.firstOrNull { it.job == "Director" }?.name ?: d.createdBy.firstOrNull()?.name.orEmpty(),
            cast = d.credits.cast.take(6).joinToString("|") { it.name },
            watchOn = services(d.offers.results[region()]),
            fetchedAt = now(), vote = d.vote.takeIf { d.votes >= 50 },
            seasons = d.seasons.filter { it.number > 0 && !it.name.isNullOrBlank() && !it.name.trim().equals("Season ${it.number}", ignoreCase = true) }.joinToString("\n") { "${it.number} ${it.name!!.trim()}" },
            collection = d.collection?.id, collectionName = d.collection?.name.orEmpty(), language = d.language.orEmpty(), country = d.country,
            keywords = (d.keywords.keywords + d.keywords.results).filter { it.name.isNotBlank() }.distinctBy { it.id }.joinToString("|") { "${it.id} ${it.name.trim().replace('|', '/')}" },
        )
        // TMDB adds up to 20 extra parts to one answer, so a whole series is usually two requests.
        val episodes = if (film) emptyList() else d.seasons.map { it.number }.filter { it > 0 }.chunked(20).flatMap { numbers ->
            val parts = read<JsonObject>(get("tv/$id", "append_to_response" to numbers.joinToString(",") { "season/$it" }))
            numbers.mapNotNull { parts["season/$it"] }.flatMap { json.decodeFromJsonElement<Season>(it).episodes }
        }.map { Episode(key, it.season, it.number, it.name.orNull() ?: "Episode ${it.number}", it.runtime?.takeIf { m -> m > 0 } ?: title.minutes, it.aired.orNull(), it.overview.orEmpty(), it.still.orNull()) }
            .distinctBy { it.season to it.number }
        val (people, credits) = crew(key, d)
        return Page(title, episodes, people, credits)
    }
}

/**
 * Asks a secure lookup first. Some Indian providers answer for TMDB with a dead-end address of their own,
 * which looks like any other address, so the phone's normal lookup is only the fallback.
 */
class SafeDns(private val normal: Dns = Dns.SYSTEM, private val secure: Dns = cloudflare) : Dns {
    override fun lookup(hostname: String): List<InetAddress> =
        (try { secure.lookup(hostname) } catch (e: IOException) { emptyList() }).ifEmpty { normal.lookup(hostname) }

    companion object {
        private val cloudflare by lazy {
            DnsOverHttps.Builder().client(OkHttpClient.Builder().callTimeout(3, TimeUnit.SECONDS).build()).url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1")).build()
        }
    }
}

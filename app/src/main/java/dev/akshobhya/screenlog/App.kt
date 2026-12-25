package dev.akshobhya.screenlog

import android.app.Application
import android.telephony.TelephonyManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import coil3.request.crossfade
import dev.akshobhya.screenlog.data.Ai
import dev.akshobhya.screenlog.data.Library
import dev.akshobhya.screenlog.data.Repo
import dev.akshobhya.screenlog.data.SEED
import dev.akshobhya.screenlog.data.SafeDns
import dev.akshobhya.screenlog.data.Seed
import dev.akshobhya.screenlog.data.Photos
import dev.akshobhya.screenlog.data.Settings
import dev.akshobhya.screenlog.data.Tmdb
import dev.akshobhya.screenlog.data.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

class App : Application(), SingletonImageLoader.Factory {
    /** Saving outlives the screen that asked for it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings by lazy { Settings(this) }
    val photos by lazy { Photos(this) }
    private val http by lazy { OkHttpClient.Builder().dns(SafeDns()).connectTimeout(8, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build() }
    val ai by lazy { Ai(http, { settings.ai.value }, settings::aiKey) }
    val updates by lazy { Updates(http, BuildConfig.UPDATES, BuildConfig.VERSION_NAME) }
    val repo by lazy {
        Repo(Library.open(this).dao(), Tmdb(http, BuildConfig.API.toHttpUrl(), region = ::country, key = { settings.key() }), { assets.open("titles.txt").bufferedReader().readLines() }, scope, cacheDir.resolve("radar.json"))
    }

    override fun onCreate() {
        super.onCreate(); UpdateCheck.plan(this)
        // Whenever a plan or something you follow changes, also from an undo.
        scope.launch { repo.lib.filterNotNull().map { listOf(it.plans, it.planned, it.follows) }.distinctUntilChanged().collect { Reminders.run(this@App) } }
        scope.launch { if (settings.seeded < SEED) { withContext(Dispatchers.IO) { repo.seed(Json.decodeFromString<List<Seed>>(assets.open("universes.json").bufferedReader().readText())) }; settings.seeded = SEED } }
        scope.launch { combine(repo.lib.filterNotNull(), settings.news) { l, on -> on && l.fans.values.any { it.notify } }.distinctUntilChanged().collect { PeopleCheck.plan(this@App, it) } }
        // Only when something a widget shows may have changed; without a widget this does nothing.
        scope.launch { combine(repo.lib.filterNotNull(), settings.theme, settings.evening, settings.dice) { l, _, _, _ -> l }.collectLatest { delay(300); Watching.draw(this@App, it) } }
    }

    /** Where the phone is, not which language it's set to: an English (US) phone in India should show Indian services. */
    private fun country(): String {
        val phone = getSystemService(TelephonyManager::class.java)
        return listOf(phone?.networkCountryIso, phone?.simCountryIso, Locale.getDefault().country).firstOrNull { !it.isNullOrEmpty() }?.uppercase(Locale.ROOT) ?: "IN"
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        // Fixed caps keep the app light however many posters go by.
        .memoryCache { MemoryCache.Builder().maxSizeBytes(32L * 1024 * 1024).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("posters")).maxSizeBytes(120L * 1024 * 1024).build() }
        .allowRgb565(true).crossfade(180).build()
}

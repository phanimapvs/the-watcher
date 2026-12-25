@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.akshobhya.screenlog

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.akshobhya.screenlog.data.Area
import dev.akshobhya.screenlog.data.Filter
import dev.akshobhya.screenlog.data.Asker
import dev.akshobhya.screenlog.data.Auto
import dev.akshobhya.screenlog.data.Talks
import dev.akshobhya.screenlog.data.newer
import dev.akshobhya.screenlog.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(dark, dark)
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener(::leaveSplash)
        val app = application as App
        if (savedInstanceState == null) go = route(intent)
        setContent {
            val theme by app.settings.theme.collectAsStateWithLifecycle()
            val p = remember(theme) { paletteFor(theme) }
            LaunchedEffect(p) { window.decorView.setBackgroundColor(p.bg.toArgb()) }
            CompositionLocalProvider(LocalPalette provides p) { Root(app, go) { go = null } }
        }
    }

    /** The page a reminder or the widget asked for. */
    private var go by mutableStateOf<String?>(null)
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); go = route(intent) }

    /** Other apps can send this too, so only pages that open without changing anything count. */
    private fun route(i: Intent?) = i?.getStringExtra("go")?.takeIf { Regex("ask|week|night|pick|radar|marathon/\\d{1,9}|title/none/[mt]\\d{1,9}|person/\\d{1,9}").matches(it) }

    /** Home is ready: lets the W finish if it's still drawing (0.8 s at most), then melts it into Home. */
    @RequiresApi(31)
    private fun leaveSplash(splash: SplashScreenView) {
        if (!ValueAnimator.areAnimatorsEnabled()) return splash.remove()
        val start = splash.iconAnimationStart; val length = splash.iconAnimationDuration
        val left = if (start == null || length == null) 0 else Duration.between(Instant.now(), start + length).toMillis().coerceIn(0, 800)
        splash.iconView?.animate()?.setStartDelay(left)?.setDuration(220)?.scaleX(1.5f)?.scaleY(1.5f)
        splash.animate().setStartDelay(left).setDuration(220).alpha(0f).withEndAction(splash::remove)
    }
}

private enum class Tab(val route: String, val label: String, val icon: Ico) {
    Home("home", "Home", Ico.Home), ToWatch("towatch", "To watch", Ico.Mark), Search("search", "Search", Ico.Search), Watched("watched", "Watched", Ico.Seen), You("you", "You", Ico.User)
}

private class UndoItem(val text: String, val action: suspend () -> Unit)

@Composable
private fun Root(app: App, go: String?, went: () -> Unit) {
    val nav = rememberNavController()
    var undo by remember { mutableStateOf<UndoItem?>(null) }
    val ui = remember {
        Ui(app.repo, app.settings, app.photos, app.ai, app.updates, app.scope, { r -> nav.navigate(r) { launchSingleTop = true } }, { nav.popBackStack() }, { t, a -> undo = UndoItem(t, a) })
    }
    val lib by app.repo.lib.collectAsStateWithLifecycle()
    ReportDrawnWhen { lib != null }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }
    val search = remember { SearchState() }; val ask = remember { AskState(Asker(app.repo, app.settings, app.ai), Talks(app.filesDir.resolve("talks.json"))) }; val night = remember { NightState(app.settings.evening.value) }
    // Once per start, after Home has settled.
    LaunchedEffect(lib != null) { val l = lib ?: return@LaunchedEffect; delay(4_000); app.photos.tidy(l.viewings.mapNotNullTo(HashSet()) { it.photo }); app.repo.freshen(l) }

    LaunchedEffect(go, lib != null) { if (go != null && lib != null) { ui.go(go); went() } }

    CompositionLocalProvider(LocalUi provides ui) {
        Box(Modifier.fillMaxSize().room(pal)) {
            val l = lib
            if (l != null) SharedTransitionLayout {
                CompositionLocalProvider(LocalShared provides this) {
                    NavHost(
                        nav, "home",
                        enterTransition = { fadeIn(tween(220)) }, exitTransition = { fadeOut(tween(160)) },
                        popEnterTransition = { fadeIn(tween(220)) }, popExitTransition = { fadeOut(tween(160)) },
                    ) {
                        page("home") { HomeScreen(l) }
                        page("towatch") { ToWatchScreen(l) }
                        page("search") { SearchScreen(l, search) }
                        page("ask") { AskScreen(l, ask) }
                        page("ai") { AiScreen() }
                        page("watched") { WatchedScreen(l) }
                        page("you") { YouScreen(l) }
                        page("settings") { SettingsScreen(l) }
                        page("pick") { PickScreen(l) }
                        page("night") { NightScreen(l, night) }
                        page("week") { WeekScreen(l) }
                        page("marathon/{id}") { a -> MarathonScreen(l, a("id").toLong()) }
                        page("people") { PeopleScreen(l) }
                        page("person/{id}") { a -> PersonScreen(l, a("id").toInt()) }
                        page("universes") { UniversesScreen(l) }
                        page("universe/{id}") { a -> UniverseScreen(l, a("id")) }
                        page("radar") { RadarScreen(l) }
                        page("backup") { BackupScreen(l) }
                        page("taste") { TasteScreen(l) }
                        page("again") { RewatchScreen(l) }
                        page("journal") { JournalScreen(l) }
                        page("timeline") { TimelineScreen(l) }
                        page("change") { TasteScreen(l, 4) }
                        page("facts/{f}/{name}/{keys}") { a -> FactsScreen(l, Filter.of(a("f")), a("name"), a("keys").split(',')) }
                        page("zone/{area}/{id}") { a -> ZoneScreen(l, Area.valueOf(a("area")), a("id")) }
                        page("year/{y}") { a -> YearbookScreen(l, a("y").toInt()) }
                        page("day/{d}") { a -> DayScreen(l, LocalDate.ofEpochDay(a("d").toLong())) }
                        page("log/{key}") { a -> LogScreen(l, a("key")) }
                        page("shelf/{id}") { a -> ShelfScreen(l, a("id").toLong()) }
                        page("smart/{id}") { a -> SmartScreen(l, a("id").toLong()) }
                        page("build/{id}/{name}/{rules}") { a -> BuildScreen(l, a("id").toLong(), a("name"), a("rules")) }
                        page("auto/{name}") { a -> AutoScreen(l, Auto.valueOf(a("name"))) }
                        page("viewing/{id}") { a -> ViewingScreen(l, a("id").toLong()) }
                        page("title/{from}/{key}") { a -> TitleScreen(l, a("key"), a("from")) }
                        page("score/{key}/{s}/{e}") { a -> ScoreScreen(l, a("key"), a("s").toInt(), a("e").toInt()) }
                    }
                }
            }
            AnimatedVisibility(tab != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                Dock(tab) { t ->
                    nav.navigate(t.route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                }
            }
            // Out of the way while the undo bar needs the room.
            AnimatedVisibility(tab != null && undo == null, Modifier.align(Alignment.BottomEnd), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                IconBtn(Ico.Plus, "Log something you watched", Modifier.navigationBarsPadding().padding(end = 18.dp, bottom = 98.dp), pal.accent, pal.ink, 56.dp) { ui.go("log/-") }
            }
            val update by app.settings.update.collectAsStateWithLifecycle()
            // Only on Home, so it never lands on something you're typing. It may have been installed since it was found.
            if (tab == Tab.Home && l != null) update?.takeIf { newer(it.version, BuildConfig.VERSION_NAME) }?.let { UpdateSheet(it) { app.settings.setUpdate(null) } }
            UndoBar(undo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 98.dp)) { undo = null }
        }
    }
}

private fun NavGraphBuilder.page(route: String, content: @Composable AnimatedContentScope.((String) -> String) -> Unit) = composable(route) { entry ->
    CompositionLocalProvider(LocalPageScope provides this) { content { entry.arguments?.getString(it).orEmpty() } }
}

@Composable
private fun Dock(on: Tab?, pick: (Tab) -> Unit) {
    val p = pal
    // Keeps its last tab while sliding away.
    var last by remember { mutableStateOf(on) }
    if (on != null) last = on
    // Five labels share one row, so very large text is capped here; each tab still reads out in full.
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.15f))) {
        Box(Modifier.fillMaxWidth().floor(p.bg).navigationBarsPadding().padding(14.dp, 24.dp, 14.dp, 14.dp)) {
            Row(Modifier.fillMaxWidth().background(p.surf, CircleShape).border(1.dp, p.line, CircleShape).padding(5.dp)) {
                Tab.entries.forEach { t ->
                    val me = t == last; val c = if (me) p.accent else p.text
                    Column(
                        Modifier.weight(1f).tap(role = Role.Tab) { pick(t) }.background(if (me) p.soft else p.surf).heightIn(min = 58.dp).semantics { selected = me },
                        Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                    ) { Icon(t.icon, c); Txt(t.label, 12, color = c, lines = 1) }
                }
            }
        }
    }
}

@Composable
private fun UndoBar(item: UndoItem?, modifier: Modifier, done: () -> Unit) {
    val ui = LocalUi.current; val p = pal
    // Android can ask for longer, for people who need more time to read or reach.
    val time = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(5_000, containsText = true, containsControls = true) ?: 5_000
    LaunchedEffect(item) { if (item != null) { delay(time); done() } }
    var shown by remember { mutableStateOf(item) }
    if (item != null) shown = item
    AnimatedVisibility(item != null, modifier, enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
        val now = shown ?: return@AnimatedVisibility
        Row(
            Modifier.padding(horizontal = 14.dp).widthIn(max = 520.dp).fillMaxWidth().background(p.soft, CircleShape).border(1.dp, p.edge, CircleShape).padding(start = 20.dp, end = 4.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(now.text, 15, Modifier.weight(1f), lines = 2)
            Box(Modifier.tap { done(); ui.scope.launch { now.action() } }.heightIn(min = 52.dp).padding(horizontal = 18.dp), Alignment.Center) { Txt("Undo", 15, weight = Heavy, color = p.accent) }
        }
    }
}

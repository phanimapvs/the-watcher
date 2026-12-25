package dev.akshobhya.screenlog.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.akshobhya.screenlog.data.*
import java.time.LocalDate

@Composable
fun ToWatchScreen(l: Lib) {
    val ui = LocalUi.current; val p = pal; val today = LocalDate.now()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val films = remember(l) { l.listed.filter { it.isFilm }.sortedBy { it.minutes ?: Int.MAX_VALUE } }
    val shows = remember(l) { l.listed.filter { !it.isFilm } }
    // Series count the time of the episodes you haven't seen.
    val left = remember(l, today) { shows.associate { t -> t.key to unseen(l.episodes[t.key].orEmpty(), l.seen[t.key].orEmpty(), today) } }
    val list = if (tab == 0) films else shows
    val total = if (tab == 0) films.sumOf { it.minutes ?: 0 } else left.values.sumOf { e -> e.sumOf { it.minutes ?: 0 } }

    val services by ui.settings.services.collectAsStateWithLifecycle(); var making by remember { mutableStateOf(false) }; var ordering by remember { mutableStateOf(false) }

    if (making) ShelfEditor(l, null, null) { making = false }
    if (ordering) SmartOrder(l) { ordering = false }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = DockSpace)) {
        item(key = "switch") { Switch(listOf("Movies ${films.size}", "Series ${shows.size}", "Collections"), tab, Modifier.horizontalScroll(rememberScrollState()).padding(14.dp, 6.dp)) { tab = it } }
        if (tab == 2) return@LazyColumn shelves(l, services, { making = true }, { ordering = true }, { ui.buildSmart("", null) }, ui.go)
        if (list.isEmpty()) item {
            Nothing(if (tab == 0) "No films saved yet" else "No series saved yet", "Tap the plus on anything you find and it waits for you here.", "Find something", Modifier.padding(top = 80.dp)) { ui.go("search") }
        } else item {
            Row(Modifier.fillMaxWidth().padding(20.dp, 14.dp, 20.dp, 12.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
                Txt(clock(total), 32, weight = Heavy); Txt(if (tab == 0) "on your list, shortest first" else "of episodes left", 15, color = p.dim)
            }
        }
        if (list.isNotEmpty()) item(key = "pick") { Box(Modifier.padding(14.dp, 0.dp, 14.dp, 14.dp)) { Line(Ico.Dice, "Pick for me", "Can't decide?") { ui.go("pick") } } }
        if (tab == 0 && films.isNotEmpty()) {
            item {
                val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) { grow.animateTo(1f, tween(600)) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(30.dp).graphicsLayer { scaleX = grow.value; transformOrigin = TransformOrigin(0f, .5f) }.clearAndSetSemantics {}, Arrangement.spacedBy(if (films.size > 25) 1.dp else 4.dp)) {
                    films.filter { it.minutes != null }.take(60).forEach { t ->
                        Box(Modifier.weight(t.minutes!!.toFloat()).fillMaxHeight().background(when (lengthOf(t.minutes)) { Length.Quick -> p.accent; Length.Evening -> p.mid; else -> p.deep }, RoundedCornerShape(7.dp)))
                    }
                }
            }
            Length.entries.forEach { g ->
                val inGroup = films.filter { lengthOf(it.minutes) == g }
                if (inGroup.isNotEmpty()) item(key = g.name) {
                    Row(Modifier.fillMaxWidth().padding(20.dp, 24.dp, 20.dp, 10.dp), Arrangement.SpaceBetween, Alignment.Bottom) { Heading(g.label, size = 18); Txt(g.hint, 14, color = p.accent) }
                    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Longer films get wider cards, within reason.
                        items(inGroup, key = { it.key }) { t -> Poster(t, "list", Modifier.size(((t.minutes ?: 110) * 1.24f).coerceIn(96f, 230f).dp, 140.dp), lengthLabel(t)) }
                    }
                }
            }
        }
        if (tab == 1) items(shows.chunked(3), key = { it[0].key }) { three ->
            Row(Modifier.padding(14.dp, 5.dp), Arrangement.spacedBy(10.dp)) {
                three.forEach { t ->
                    val e = left[t.key].orEmpty()
                    Poster(t, "list", Modifier.weight(1f).height(172.dp), if (e.isEmpty()) "Nothing left" else "${e.size} left, ${clock(e.sumOf { it.minutes ?: 0 })}")
                }
                repeat(3 - three.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

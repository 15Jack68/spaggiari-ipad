package it.restyle.classeviva

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Rounded.Home),
    Voti("Voti", Icons.Rounded.Star),
    Agenda("Agenda", Icons.Rounded.DateRange),
    Altro("Altro", Icons.Rounded.Menu),
}

private val BAR_HEIGHT = 68.dp
private val BAR_MARGIN = 12.dp

@Composable
fun MainScreen(session: Session, store: Store, onLogout: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    // sotto-pagina: "Timeline"/"Lezioni" (Agenda) oppure "Bacheca"/"Assenze"/"Lezioni" (Altro)
    var sub by remember { mutableStateOf<String?>(null) }
    // giorno scelto nell'Agenda: resta anche se apri "Vedi tutti" e torni indietro
    var agendaDay by remember { mutableStateOf(java.time.LocalDate.now()) }
    BackHandler(enabled = sub != null) { sub = null }
    val go: (Int, String?) -> Unit = { t, s -> tab = t; sub = s }
    val cs = MaterialTheme.colorScheme
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    CompositionLocalProvider(
        LocalBarInset provides (BAR_HEIGHT + BAR_MARGIN + navInset),
        // senza Scaffold nessuno imposta il colore del testo: in modalità notte usciva nero su nero
        androidx.compose.material3.LocalContentColor provides cs.onBackground,
    ) {
        Box(Modifier.fillMaxSize().background(cs.background).statusBarsPadding()) {
            AnimatedContent(
                targetState = tab to sub,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val (fromTab, fromSub) = initialState
                    val (toTab, toSub) = targetState
                    when {
                        // si entra in una sottopagina: scivola da destra; si esce: da sinistra
                        fromTab == toTab && toSub != null && fromSub == null ->
                            (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(260))) togetherWith
                                (slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(180)))
                        fromTab == toTab && toSub == null && fromSub != null ->
                            (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { -it / 6 } + fadeIn(tween(260))) togetherWith
                                (slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 4 } + fadeOut(tween(180)))
                        else -> ContentTransform(fadeIn(tween(220, delayMillis = 60)), fadeOut(tween(120)))
                    }
                },
                label = "pages",
            ) { (t, s) ->
                when (t) {
                    0 -> HomeScreen(session, store, go)
                    1 -> GradesScreen(store)
                    2 -> when (s) {
                        "Timeline" -> AgendaTimelineScreen { sub = null }
                        "Lezioni" -> LessonsScreen { sub = null }
                        else -> AgendaScreen(day = agendaDay, onDay = { agendaDay = it }, onFull = { sub = "Timeline" }, onLessons = { sub = "Lezioni" })
                    }
                    else -> when (s) {
                        "Bacheca" -> NoticesScreen { sub = null }
                        "Assenze" -> AbsencesScreen { sub = null }
                        "Lezioni" -> LessonsScreen { sub = null }
                        else -> MoreScreen(session, store, onOpen = { sub = it }, onLogout = onLogout)
                    }
                }
            }

            FloatingBar(tab, { tab = it; sub = null }, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * Barra in basso che "galleggia" sopra i contenuti, come su iOS e nell'app originale.
 * Tieni premuto: la lente si ingrandisce (effetto "liquid glass") e puoi trascinarla su un'altra sezione;
 * rilasciando si apre quella sotto il dito. Un tocco normale cambia sezione subito.
 */
@Composable
private fun FloatingBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = LocalIsDark.current
    val n = Tab.entries.size
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val onSelectNow by androidx.compose.runtime.rememberUpdatedState(onSelect)
    val selectedNow by androidx.compose.runtime.rememberUpdatedState(selected)

    var widthPx by remember { mutableStateOf(0f) }
    val itemPx = if (widthPx > 0f) widthPx / n else 0f
    var pressing by remember { mutableStateOf(false) }
    var hover by remember { mutableIntStateOf(-1) }
    val lensX = remember { androidx.compose.animation.core.Animatable(0f) }

    // la lente raggiunge la sezione scelta (anche quando cambia da un tocco o dal tasto indietro)
    androidx.compose.runtime.LaunchedEffect(selected, itemPx) {
        if (!pressing && itemPx > 0f) lensX.animateTo(selected * itemPx, spring(dampingRatio = 0.72f, stiffness = 380f))
    }
    val bulgeX by androidx.compose.animation.core.animateFloatAsState(if (pressing) 1.18f else 1f, spring(0.55f, 420f), label = "bx")
    val bulgeY by androidx.compose.animation.core.animateFloatAsState(if (pressing) 1.32f else 1f, spring(0.55f, 420f), label = "by")
    val shown = if (pressing && hover >= 0) hover else selected

    Box(
        modifier
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = BAR_MARGIN)
            .shadow(18.dp, pill, ambientColor = Color.Black.copy(alpha = if (dark) 0.6f else 0.18f), spotColor = Color.Black.copy(alpha = if (dark) 0.6f else 0.25f)),
    ) {
        // fondo della barra
        Box(Modifier.matchParentSize().clip(pill).background(cs.surface.copy(alpha = 0.96f)).border(0.5.dp, cs.outlineVariant, pill))
        // lente
        Box(Modifier.matchParentSize().padding(6.dp)) {
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(lensX.value.toInt(), 0) }
                    .width(with(density) { itemPx.toDp() })
                    .fillMaxHeight()
                    .graphicsLayer { scaleX = bulgeX; scaleY = bulgeY }
                    .clip(pill)
                    .background(
                        if (pressing) androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(cs.primaryContainer.copy(alpha = 0.92f), cs.primary.copy(alpha = 0.28f)),
                        ) else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(cs.primaryContainer, cs.primaryContainer)),
                    )
                    .border(if (pressing) 1.dp else 0.dp, Color.White.copy(alpha = if (dark) 0.35f else 0.8f), pill),
            )
        }
        // voci + gesti
        Row(
            Modifier
                .padding(6.dp)
                .onSizeChanged { widthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val w = size.width.toFloat() / n
                        fun idx(x: Float) = (x / w).toInt().coerceIn(0, n - 1)
                        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                        if (up != null) { // tocco breve: cambia sezione
                            up.consume()
                            onSelectNow(idx(down.position.x))
                            return@awaitEachGesture
                        }
                        // pressione lunga: la lente si ingrandisce e segue il dito
                        pressing = true
                        hover = idx(down.position.x)
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            change.consume()
                            val x = change.position.x
                            val h = idx(x)
                            if (h != hover) { hover = h; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove) }
                            val target = (x - w / 2f).coerceIn(0f, w * (n - 1))
                            scope.launch { lensX.animateTo(target, spring(dampingRatio = 0.8f, stiffness = 700f)) }
                        }
                        val chosen = hover
                        pressing = false
                        hover = -1
                        if (chosen >= 0) {
                            scope.launch { lensX.animateTo(chosen * w, spring(dampingRatio = 0.72f, stiffness = 380f)) }
                            onSelectNow(chosen)
                        } else {
                            scope.launch { lensX.animateTo(selectedNow * w, spring(dampingRatio = 0.72f, stiffness = 380f)) }
                        }
                    }
                },
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Tab.entries.forEachIndexed { i, t -> BarItem(t, i == shown, pressing && i == shown, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun BarItem(t: Tab, selected: Boolean, lifted: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val fg by animateColorAsState(if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant, tween(200), label = "fg")
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (lifted) 1.12f else 1f, spring(dampingRatio = 0.6f, stiffness = 400f), label = "scale",
    )
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(t.icon, t.label, tint = fg)
        Text(t.label, color = fg, style = MaterialTheme.typography.labelSmall)
    }
}

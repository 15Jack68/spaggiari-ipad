package it.restyle.classeviva

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------- formattazione ----------

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)
fun niceDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(dayFmt) }.getOrDefault(iso)

fun fmtAvg(v: Double?): String = v?.let { fmt2(it) } ?: "—"

private val small = setOf("e", "ed", "di", "del", "della", "dello", "dell", "dei", "delle", "da", "a", "al", "alla", "in", "con", "per")
fun titleCase(s: String): String = s.lowercase().trim().split(Regex("\\s+")).mapIndexed { i, w ->
    if (i > 0 && w in small) w else w.replaceFirstChar { c -> c.uppercase() }
}.joinToString(" ")

fun initialsOf(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

fun gradeColor(v: Double?): Color = when {
    v == null -> Gray
    v >= 6.0 -> Green
    v >= 5.0 -> Orange
    else -> Red
}

/** Spazio occupato in basso dalla barra fluttuante (+ barra di sistema): le liste lo lasciano libero in fondo. */
val LocalBarInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

@Composable
fun listPad(): PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp + LocalBarInset.current)

// ---------- struttura ----------

/** Pagina con titolo grande. Il contenuto occupa tutto lo spazio rimasto. */
@Composable
fun Screen(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = if (onBack != null) 6.dp else 20.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Indietro") }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            actions()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    // le carte cliccabili si rimpiccioliscono un po' mentre le premi
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.975f else 1f, androidx.compose.animation.core.spring(stiffness = 500f), label = "press",
    )
    val base = modifier.fillMaxWidth()
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .background(MaterialTheme.colorScheme.surface)
        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    Column(
        (if (onClick != null) base.clickable(source, androidx.compose.foundation.LocalIndication.current, onClick = onClick) else base).padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelMedium,
        modifier = modifier.background(color.copy(alpha = 0.15f), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
fun Avatar(name: String, size: Dp = 40.dp, onClick: (() -> Unit)? = null) {
    val m = Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer)
    Box(if (onClick != null) m.clickable(onClick = onClick) else m, Alignment.Center) {
        Text(
            initialsOf(name), color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).sp,
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String? = null) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            Alignment.Center,
        ) { Icon(icon, null, Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
        if (hint != null) Text(
            hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Piccola icona orologio disegnata a mano (non c'è nel set base). */
@Composable
fun ClockIcon(color: Color, size: Dp = 14.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width * 0.11f
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.width / 2 - w / 2
        drawCircle(color, r, c, style = Stroke(w))
        drawLine(color, c, Offset(c.x, c.y - r * 0.6f), w, StrokeCap.Round)
        drawLine(color, c, Offset(c.x + r * 0.45f, c.y), w, StrokeCap.Round)
    }
}

/** Cerchio che si riempie in proporzione al voto (0–10), con l'etichetta al centro. */
@Composable
fun ScoreRing(
    value: Double?, label: String, size: Dp, ringColor: Color,
    trackColor: Color = ringColor.copy(alpha = 0.18f), textColor: Color = ringColor,
    strokeRatio: Float = 0.12f,
) {
    // il cerchio si riempie con un'animazione la prima volta che compare e quando il voto cambia
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }
    val target = ((value ?: 0.0) / 10.0).toFloat().coerceIn(0f, 1f)
    LaunchedEffect(target) {
        fill.animateTo(target, androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width * strokeRatio
            val stroke = Stroke(width = w, cap = StrokeCap.Round)
            val topLeft = Offset(w / 2, w / 2)
            val arc = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            drawArc(trackColor, 0f, 360f, false, topLeft, arc, style = stroke)
            if (value != null) drawArc(ringColor, -90f, fill.value * 360f, false, topLeft, arc, style = stroke)
        }
        val chars = label.length
        Text(
            label, color = textColor, fontWeight = FontWeight.Bold,
            fontSize = (size.value * (if (chars > 3) 0.22f else if (chars > 2) 0.27f else 0.32f)).sp,
        )
    }
}

/** Pulsante sole/luna: passa dal tema chiaro a quello scuro (e viceversa). Icone disegnate a mano. */
@Composable
fun ThemeToggleButton() {
    val dark = LocalIsDark.current
    val toggle = LocalToggleTheme.current
    val cs = MaterialTheme.colorScheme
    val bg = cs.surfaceVariant
    val tint = cs.onSurface
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(bg).clickable(onClick = toggle),
        Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val r = this.size.width / 2
            if (dark) {
                // è scuro: mostra il sole (tocca per passare al chiaro)
                drawCircle(tint, r * 0.42f, c)
                for (i in 0 until 8) {
                    val a = (i * 45.0 * kotlin.math.PI / 180.0)
                    val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
                    drawLine(tint, Offset(c.x + dx * r * 0.68f, c.y + dy * r * 0.68f), Offset(c.x + dx * r * 0.95f, c.y + dy * r * 0.95f), 2.dp.toPx(), StrokeCap.Round)
                }
            } else {
                // è chiaro: mostra la luna (tocca per passare allo scuro)
                drawCircle(tint, r * 0.85f, c)
                drawCircle(bg, r * 0.72f, Offset(c.x + r * 0.5f, c.y - r * 0.35f))
            }
        }
    }
}

// ---------- caricamento ----------

/** Carica dati in modo asincrono: caricamento, errore con "Riprova", aggiornamento trascinando. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun <T> Loader(key: Any = Unit, load: suspend () -> T, content: @Composable (T) -> Unit) {
    // dati già visti restano in memoria: tornando su una scheda si vedono subito e si aggiornano in silenzio
    val slot = androidx.compose.runtime.currentCompositeKeyHash.toString() + key.hashCode()
    @Suppress("UNCHECKED_CAST")
    var data by remember(key) { mutableStateOf(LoaderCache.map[slot] as T?) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    var refreshing by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, attempt) {
        error = null
        try {
            val fresh = load()
            LoaderCache.map[slot] = fresh as Any
            data = fresh
        } catch (e: ApiException) {
            if (data == null) error = e.message
        } catch (e: NetworkException) {
            if (data == null) error = "Connessione non riuscita"
        } catch (e: Exception) {
            if (data == null) error = "Risposta inattesa (${e::class.simpleName})"
        }
        refreshing = false
    }
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; attempt++ }, modifier = Modifier.fillMaxSize()) {
        val state = if (data != null) 0 else if (error != null) 1 else 2
        androidx.compose.animation.Crossfade(state, animationSpec = androidx.compose.animation.core.tween(220), label = "loader") { s ->
            Box(Modifier.fillMaxSize()) {
                when (s) {
                    0 -> data?.let { content(it) }
                    1 -> Column(
                        Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
                        TextButton({ attempt++ }) { Text("Riprova") }
                    }
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
        }
    }
}

/** Ultimi dati caricati per ogni schermata (si svuota all'uscita dall'account). */
object LoaderCache {
    val map = HashMap<String, Any>()
}

/** Sfondo pastello leggero per icone/valori. */
fun tint(c: Color, alpha: Float = 0.14f) = c.copy(alpha = alpha)

val pill: RoundedCornerShape = RoundedCornerShape(50)

/** Logo dell'app (la pagina con le tre righe), disegnato in codice così vale su Android e iPad. */
@Composable
fun AppLogo(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val s = size.width / 108f
        fun r(x: Float, y: Float, w: Float, h: Float, c: Color, rad: Float = 0f) = drawRoundRect(
            color = c, topLeft = androidx.compose.ui.geometry.Offset(x * s, y * s),
            size = androidx.compose.ui.geometry.Size(w * s, h * s),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(rad * s, rad * s),
        )
        r(34f, 30f, 40f, 48f, Color.White, 6f)
        r(42f, 42f, 24f, 4f, Color(0xFF007AFF))
        r(42f, 52f, 24f, 4f, Color(0xFF007AFF))
        r(42f, 62f, 14f, 4f, Color(0xFF34C759))
    }
}

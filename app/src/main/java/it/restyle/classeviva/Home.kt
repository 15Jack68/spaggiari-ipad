package it.restyle.classeviva

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class Dash(
    val grades: List<Grade>, val absences: List<Absence>, val periods: List<Period>,
    val notices: List<Notice>, val upcoming: List<AgendaEvent>, val homework: List<Homework>,
)

@Composable
private fun Ring(value: Double?, diameter: Dp, track: Color, progress: Color, text: Color) {
    Box(Modifier.size(diameter), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = diameter.toPx() * 0.12f
            val stroke = Stroke(width = w, cap = StrokeCap.Round)
            val topLeft = Offset(w / 2, w / 2)
            val arc = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, topLeft, arc, style = stroke)
            if (value != null) drawArc(progress, -90f, (value / 10.0 * 360.0).toFloat().coerceIn(0f, 360f), false, topLeft, arc, style = stroke)
        }
        Text(fmtAvg(value), color = text, fontWeight = FontWeight.Bold, fontSize = (diameter.value * 0.23f).sp)
    }
}

@Composable
fun HomeScreen(session: Session, store: Store, go: (Int, String?) -> Unit) {
    val first = titleCase(session.name.trim().substringBefore(" "))
    val today = LocalDate.now()
    val dateLine = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)).replaceFirstChar { it.uppercase() }
    Screen(
        title = if (first.isBlank()) "Ciao" else "Ciao, $first",
        subtitle = dateLine,
        actions = {
            ThemeToggleButton()
            Spacer(Modifier.width(10.dp))
            Avatar(session.name) { go(3, null) }
        },
    ) {
        Loader(load = {
            coroutineScope {
                val g = async { Api.grades().filter { !it.canceled } }
                val a = async { Api.absences() }
                val p = async { runCatching { Api.periods() }.getOrDefault(emptyList()) }
                val n = async { runCatching { Api.notices() }.getOrDefault(emptyList()) }
                val u = async { runCatching { Api.agenda(today, today.plusDays(7)) }.getOrDefault(emptyList()) }
                val h = async { runCatching { Api.homework() }.getOrDefault(emptyList()) }
                Dash(g.await(), a.await(), p.await(), n.await(), u.await(), h.await())
            }
        }) { d -> HomeContent(d, store, go) }
    }
}

@Composable
private fun HomeContent(d: Dash, store: Store, go: (Int, String?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = LocalIsDark.current
    val todayIso = LocalDate.now().toString()
    val tomorrowIso = LocalDate.now().plusDays(1).toString()

    val period = d.periods.firstOrNull { it.start <= todayIso && todayIso <= it.end }
        ?: d.periods.lastOrNull { it.end < todayIso } ?: d.periods.firstOrNull()
    val inPeriod = if (period != null) d.grades.filter { it.period == period.pos } else d.grades
    val avg = overallAverage(inPeriod)
    val counted = inPeriod.filter { it.counts }
    val last = d.grades.filter { it.counts }.sortedByDescending { it.date }.take(8)
    val unread = d.notices.count { !it.read && it.active }
    val overrides = store.doneOverrides()
    val todo = d.homework.filter { (it.due == todayIso || it.due == tomorrowIso) && !(overrides[it.id] ?: it.serverDone) }

    LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // --- media ---
        item {
            Box(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(heroBrush(dark))
                    .clickable { go(1, null) }.padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(avg, 112.dp, Color.White.copy(alpha = 0.25f), Color.White, Color.White)
                    Spacer(Modifier.width(20.dp))
                    Column {
                        Text("Media generale", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                        Text(period?.label ?: "Anno scolastico", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${counted.map { it.subjectId }.distinct().size} materie · ${counted.size} voti",
                            color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // --- da fare ---
        item {
            SectionTitle("Da fare", trailing = {
                Text("Tutti", color = cs.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable { go(2, null) }.padding(4.dp))
            })
        }
        item {
            AppCard(onClick = { go(2, null) }) {
                if (todo.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = Green, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Niente da consegnare", style = MaterialTheme.typography.titleSmall)
                            Text("Nessun compito per oggi o domani", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        todo.take(3).forEach { h ->
                            Row(verticalAlignment = Alignment.Top) {
                                Box(Modifier.padding(top = 5.dp).size(10.dp).background(subjectColor(h.subject), CircleShape))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(h.subject.ifBlank { "Compito" }, style = MaterialTheme.typography.titleSmall)
                                    Text(h.text, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Pill(if (h.due == todayIso) "Oggi" else "Domani", if (h.due == todayIso) Red else Orange)
                            }
                        }
                        if (todo.size > 3) Text("+ altri ${todo.size - 3}", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                }
            }
        }

        // --- ultime valutazioni ---
        if (last.isNotEmpty()) {
            item { SectionTitle("Ultime valutazioni") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                    items(last) { g ->
                        val c = gradeColor(g.decimal)
                        Column(
                            Modifier.width(138.dp).clip(MaterialTheme.shapes.large).background(cs.surface)
                                .clickable { go(1, null) }.padding(14.dp),
                        ) {
                            Box(Modifier.background(tint(c), CircleShape).padding(horizontal = 14.dp, vertical = 4.dp)) {
                                Text(g.value, color = c, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(titleCase(g.subject), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
                            Text(
                                listOf(g.type, niceDate(g.date)).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // --- prossimi giorni ---
        if (d.upcoming.isNotEmpty()) {
            item {
                SectionTitle("Prossimi giorni", trailing = {
                    Text("Agenda", color = cs.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable { go(2, null) }.padding(4.dp))
                })
            }
            item {
                AppCard(onClick = { go(2, null) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        d.upcoming.take(4).forEach { e ->
                            val date = runCatching { LocalDate.parse(e.day) }.getOrNull()
                            Row(verticalAlignment = Alignment.Top) {
                                Column(
                                    Modifier.width(46.dp).clip(MaterialTheme.shapes.small).background(cs.surfaceVariant).padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(date?.dayOfMonth?.toString() ?: "", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        date?.format(DateTimeFormatter.ofPattern("MMM", Locale.ITALIAN)).orEmpty(),
                                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(e.subject.ifBlank { titleCase(e.author) }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(e.notes.ifBlank { "—" }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (d.upcoming.size > 4) Text("+ altri ${d.upcoming.size - 4}", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                }
            }
        }

        // --- assenze ---
        item { SectionTitle("Assenze", trailing = {
            Text("Dettagli", color = cs.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable { go(3, "Assenze") }.padding(4.dp))
        }) }
        item {
            val a = d.absences.filter { it.code.startsWith("ABA") }
            val r = d.absences.filter { it.code.startsWith("ABR") }
            val u = d.absences.filter { it.code.startsWith("ABU") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Assenze", a.size, a.count { !it.justified }, Red, Modifier.weight(1f)) { go(3, "Assenze") }
                StatTile("Ritardi", r.size, r.count { !it.justified }, Orange, Modifier.weight(1f)) { go(3, "Assenze") }
                StatTile("Uscite", u.size, u.count { !it.justified }, Color(0xFFE0A800), Modifier.weight(1f)) { go(3, "Assenze") }
            }
        }

        // --- bacheca ---
        item {
            AppCard(onClick = { go(3, "Bacheca") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(tint(cs.primary), CircleShape), Alignment.Center) {
                        Icon(Icons.Rounded.Notifications, null, tint = cs.primary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Bacheca", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (unread == 0) "Tutto letto" else if (unread == 1) "1 comunicazione da leggere" else "$unread comunicazioni da leggere",
                            style = MaterialTheme.typography.bodySmall, color = if (unread == 0) Green else Orange,
                        )
                    }
                    if (unread > 0) Pill("$unread", Orange)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, count: Int, toJustify: Int, color: Color, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick, padding = 14.dp) {
        Text("$count", style = MaterialTheme.typography.headlineSmall, color = color)
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(
            if (toJustify == 0) "tutte ok" else "$toJustify da giust.",
            style = MaterialTheme.typography.bodySmall,
            color = if (toJustify == 0) MaterialTheme.colorScheme.onSurfaceVariant else Orange,
        )
    }
}

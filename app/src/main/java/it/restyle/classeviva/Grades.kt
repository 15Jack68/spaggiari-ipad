package it.restyle.classeviva

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/** Chip di filtro nello stile dell'app (selezionato = azzurro tenue, niente viola). */
@Composable
fun AppChip(selected: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    FilterChip(
        selected = selected, onClick = onClick, modifier = modifier,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        shape = pill,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = cs.surface, labelColor = cs.onSurface,
            selectedContainerColor = cs.primaryContainer, selectedLabelColor = cs.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = cs.outlineVariant, selectedBorderColor = Color.Transparent,
        ),
    )
}

private fun num(v: Double): String = String.format(Locale.ITALIAN, "%.2f", v).trimEnd('0').trimEnd(',')

/** Obiettivo di partenza, finché non ne scegli uno tu: il prossimo numero intero sopra la media (almeno 6). */
private fun defaultTarget(avg: Double?): Double? = when {
    avg == null -> null
    avg < 6.0 -> 6.0
    else -> minOf(10.0, kotlin.math.floor(avg) + 1.0)
}

/** Cosa serve per arrivare all'obiettivo: testo e tono (0 = ok, 1 = difficile, 2 = informativo). */
private fun needFor(grades: List<Grade>, target: Double): Pair<String, Int>? {
    val v = grades.filter { it.counts }
    if (v.isEmpty()) return null
    val w = v.sumOf { it.weight }
    val sum = v.sumOf { it.decimal!! * it.weight }
    val w1 = w / v.size
    val avg = sum / w
    if (avg >= target) return "Obiettivo raggiunto: la tua media è già ${num(avg)}." to 0
    for (n in 1..5) {
        // media che serve sui prossimi n voti (peso medio) per arrivare esattamente all'obiettivo
        val x = (target * (w + n * w1) - sum) / (n * w1)
        if (x <= 10.0) {
            val r = kotlin.math.ceil(x * 4) / 4
            return if (n == 1) "Ti serve almeno ${num(r)} al prossimo voto." to 2
            else "Con un solo voto non basta: servono $n voti con media almeno ${num(r)}." to 1
        }
    }
    return "Obiettivo molto lontano: servono più di 5 voti altissimi." to 1
}

@Composable
fun GradesScreen(store: Store) {
    Screen(title = "Voti") {
        Loader(load = {
            coroutineScope {
                val g = async { Api.grades().filter { !it.canceled } }
                val p = async { runCatching { Api.periods() }.getOrDefault(emptyList()) }
                g.await() to p.await()
            }
        }) { (everything, periods) ->
            if (everything.isEmpty()) return@Loader EmptyState(Icons.Rounded.Star, "Nessun voto", "Quando arriveranno li troverai qui")
            // null = tutto l'anno, altrimenti la posizione del periodo (1° / 2° quadrimestre)
            var sel by remember { mutableStateOf<Int?>(null) }
            var targets by remember { mutableStateOf(store.targets()) }
            val options = periods.ifEmpty { everything.map { it.period }.distinct().sorted().map { Period(it, "Periodo $it", "", "") } }
            val all = if (sel == null) everything else everything.filter { it.period == sel }
            val overall = overallAverage(all)
            val bySubject = all.groupBy { it.subjectId }.toList().sortedBy { (_, gs) -> gs.first().subject }

            Column {
                if (options.size > 1) Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppChip(sel == null, "Tutto l'anno", { sel = null })
                    options.forEach { p -> AppChip(sel == p.pos, p.label, { sel = p.pos }) }
                }
                if (all.isEmpty()) return@Column EmptyState(Icons.Rounded.Star, "Nessun voto in questo periodo")
                LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        val dark = LocalIsDark.current
                        Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(heroBrush(dark)).padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ScoreRing(
                                    overall, fmtAvg(overall), 104.dp, Color.White,
                                    trackColor = Color.White.copy(alpha = 0.25f), textColor = Color.White, strokeRatio = 0.1f,
                                )
                                Spacer(Modifier.width(18.dp))
                                Column {
                                    Text("Media generale", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                                    Text("${all.count { it.counts }} voti", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                                    Text(
                                        "${bySubject.size} materie", color = Color.White.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                    items(bySubject, key = { it.first }) { (subjectId, grades) ->
                        SubjectCard(
                            grades = grades,
                            target = targets[subjectId],
                            onTarget = { store.setTarget(subjectId, it); targets = store.targets() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectCard(grades: List<Grade>, target: Double?, onTarget: (Double) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val subject = grades.first().subject
    val avg = remember(grades) { weightedAverage(grades) }
    val accent = remember(subject) { subjectColor(subject) }
    val sorted = remember(grades) { grades.sortedByDescending { it.date } }
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val t = target ?: defaultTarget(avg)

    AppCard(Modifier.animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 300f)), padding = 0.dp) {
        // intestazione: tocca per vedere/nascondere tutti i voti
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScoreRing(avg, fmtAvg(avg), 64.dp, gradeColor(avg))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(accent, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(titleCase(subject), style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    grades.count { it.counts }.let { n -> if (n == 1) "1 voto" else "$n voti" } +
                        " · tocca per ${if (expanded) "nascondere" else "vederli"}",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = cs.onSurfaceVariant,
                modifier = Modifier.rotate(androidx.compose.animation.core.animateFloatAsState(if (expanded) 90f else 0f, androidx.compose.animation.core.tween(250), label = "arrow").value),
            )
        }

        // obiettivo: − / valore / +
        if (t != null) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Obiettivo", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    StepButton(plus = false) { onTarget((t - 0.25).coerceAtLeast(1.0)) }
                    Text(
                        num(t), style = MaterialTheme.typography.titleMedium, color = cs.primary,
                        modifier = Modifier.padding(horizontal = 6.dp).clip(pill).background(cs.primaryContainer)
                            .clickable { editing = true }.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    StepButton(plus = true) { onTarget((t + 0.25).coerceAtMost(10.0)) }
                }
                remember(grades, t) { needFor(grades, t) }?.let { (text, tone) ->
                    Text(
                        text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp),
                        color = when (tone) { 0 -> Green; 1 -> Orange; else -> cs.primary },
                    )
                }
            }
        }

        if (expanded) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sorted.forEach { g ->
                val tone = if (g.counts) gradeColor(g.decimal) else Gray
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreRing(if (g.counts) g.decimal else null, g.value, 46.dp, tone, strokeRatio = 0.1f)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            niceDate(g.date) + (if (g.type.isNotBlank()) " · ${g.type}" else "") + (if (g.counts) "" else " · non fa media"),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (g.notes.isNotBlank()) Text(g.notes, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (editing && t != null) TargetDialog(t, onDismiss = { editing = false }) { onTarget(it); editing = false }
}

@Composable
private fun StepButton(plus: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(36.dp).clip(CircleShape).background(cs.surfaceVariant).clickable(onClick = onClick), Alignment.Center) {
        if (plus) Icon(Icons.Rounded.Add, "Aumenta di 0,25", tint = cs.onSurface, modifier = Modifier.size(20.dp))
        else Box(Modifier.width(14.dp).height(2.5.dp).background(cs.onSurface, CircleShape))
    }
}

/** Finestra con la sola tastiera numerica per scrivere il voto obiettivo. */
@Composable
private fun TargetDialog(current: Double, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    val text0 = num(current)
    var field by remember { mutableStateOf(TextFieldValue(text0, TextRange(0, text0.length))) }
    val focus = remember { FocusRequester() }
    val parsed = field.text.replace(',', '.').toDoubleOrNull()?.takeIf { it in 1.0..10.0 }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Voto obiettivo") },
        text = {
            OutlinedTextField(
                value = field, onValueChange = { field = it }, singleLine = true,
                label = { Text("Da 1 a 10") }, isError = parsed == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { parsed?.let(onConfirm) }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onConfirm) }, enabled = parsed != null) { Text("Imposta") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

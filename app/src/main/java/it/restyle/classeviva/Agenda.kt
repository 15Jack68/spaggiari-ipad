package it.restyle.classeviva

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import java.time.Instant
import java.time.ZoneOffset

private sealed interface Item {
    data class Month(val key: String, val label: String) : Item
    data class Day(val date: LocalDate) : Item
    data class Ev(val e: AgendaEvent) : Item
}

private enum class Kind(val label: String, val color: Color) {
    TEST("Verifica", Red), ORAL("Interrogazione", Orange), HW("Compito", Green),
    MEET("Colloquio", Color(0xFF30B0C7)), ROOM("Aula", Color(0xFFBF5AF2)), NOTE("Avviso", Gray),
}

// stessa classificazione usata dall'estensione
private fun kindOf(e: AgendaEvent): Kind {
    val t = e.notes.lowercase()
    return when {
        e.code == "AGCR" -> Kind.ROOM
        Regex("interrogazion|interrogat").containsMatchIn(t) -> Kind.ORAL
        Regex("verific|compito in classe|c.mpito di |prova (scritta|di|comune)|\\btest\\b|simulazione").containsMatchIn(t) -> Kind.TEST
        Regex("colloqu|ricevimento|zoom\\.us|meet\\.google").containsMatchIn(t) -> Kind.MEET
        e.code == "AGHW" || Regex("studia|esercizi|leggere|ripass|svolgere|completare|consegna|pag\\.|p\\.\\s?\\d").containsMatchIn(t) -> Kind.HW
        else -> Kind.NOTE
    }
}

private fun timeRange(e: AgendaEvent): String? {
    if (e.fullDay) return null
    val s = e.start.drop(11).take(5)
    val en = e.end.drop(11).take(5)
    if (s.length < 5 || s == "00:00") return null
    return if (en.length == 5 && en != s) "$s – $en" else s
}

private val monthFmt = DateTimeFormatter.ofPattern("MMMM", Locale.ITALIAN)
private val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ITALIAN)
private val dayLabelFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)

private fun monthLabel(d: LocalDate): String =
    (if (d.year == LocalDate.now().year) d.format(monthFmt) else d.format(monthYearFmt)).replaceFirstChar { it.uppercase() }

/** Più recente in alto, come nell'app originale. */
private fun buildItems(events: List<AgendaEvent>): List<Item> {
    val out = mutableListOf<Item>()
    val byDay = events.groupBy { it.day }.toSortedMap(compareByDescending { it })
    var curMonth = ""
    for ((day, list) in byDay) {
        val d = runCatching { LocalDate.parse(day) }.getOrNull() ?: continue
        val mk = day.take(7)
        if (mk != curMonth) { curMonth = mk; out += Item.Month(mk, monthLabel(d)) }
        out += Item.Day(d)
        list.sortedWith(compareBy({ !it.fullDay }, { it.start })).forEach { out += Item.Ev(it) }
    }
    return out
}

/** Timeline di tutto l'anno (la raggiungi da "Vedi tutti"). */
@Composable
fun AgendaTimelineScreen(onBack: () -> Unit) {
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    Screen(
        title = "Agenda",
        onBack = onBack,
        actions = {
            IconButton({ searching = !searching; if (!searching) query = "" }) {
                Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Cerca")
            }
        },
    ) {
        Loader(load = { Api.agendaYear() }) { events ->
            AgendaContent(events, searching, query) { query = it }
        }
    }
}

@Composable
private fun AgendaContent(events: List<AgendaEvent>, searching: Boolean, query: String, onQuery: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var subject by remember { mutableStateOf<String?>(null) }
    var month by remember { mutableStateOf<String?>(null) }
    val subjects = remember(events) { events.flatMap { it.subject.split(" / ") }.filter { it.isNotBlank() }.distinct().sorted() }
    val months = remember(events) { events.map { it.day.take(7) }.filter { it.length == 7 }.distinct().sortedDescending() }
    val filtered = remember(events, subject, month, query) {
        val q = query.trim().lowercase()
        events.filter { e ->
            (subject == null || e.subject.split(" / ").contains(subject)) &&
                (month == null || e.day.startsWith(month!!)) &&
                (q.isBlank() || e.notes.lowercase().contains(q) || e.author.lowercase().contains(q) || e.subject.lowercase().contains(q))
        }
    }
    val items = remember(filtered) { buildItems(filtered) }
    // indice del primo giorno <= oggi (e della sua intestazione di mese, se subito sopra)
    val target = remember(items) {
        val today = LocalDate.now()
        val i = items.indexOfFirst { it is Item.Day && !it.date.isAfter(today) }
        when {
            i < 0 -> 0
            i > 0 && items[i - 1] is Item.Month -> i - 1
            else -> i
        }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(subject, month, query) { listState.scrollToItem(target) }
    val showFab by remember(target) { derivedStateOf { kotlin.math.abs(listState.firstVisibleItemIndex - target) > 4 } }

    Column {
        if (searching) TextField(
            query, onQuery, singleLine = true, placeholder = { Text("Cerca nell'agenda") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            shape = pill,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = cs.surface, unfocusedContainerColor = cs.surface,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            var subjectMenu by remember { mutableStateOf(false) }
            Box {
                AppChip(subject != null, subject ?: "Materia", { subjectMenu = true })
                DropdownMenu(subjectMenu, { subjectMenu = false }) {
                    DropdownMenuItem(text = { Text("Tutte le materie") }, onClick = { subject = null; subjectMenu = false })
                    subjects.forEach { s -> DropdownMenuItem(text = { Text(s) }, onClick = { subject = s; subjectMenu = false }) }
                }
            }
            var monthMenu by remember { mutableStateOf(false) }
            Box {
                AppChip(
                    month != null,
                    month?.let { monthLabel(LocalDate.parse("$it-01")) } ?: "Tutti i mesi",
                    { monthMenu = true },
                )
                DropdownMenu(monthMenu, { monthMenu = false }) {
                    DropdownMenuItem(text = { Text("Tutti i mesi") }, onClick = { month = null; monthMenu = false })
                    months.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(runCatching { monthLabel(LocalDate.parse("$m-01")) }.getOrDefault(m)) },
                            onClick = { month = m; monthMenu = false },
                        )
                    }
                }
            }
        }

        Box(Modifier.weight(1f)) {
            if (items.isEmpty()) {
                EmptyState(Icons.Rounded.DateRange, "Nessun evento", "Prova a cambiare i filtri")
            } else {
                LazyColumn(state = listState, contentPadding = listPad()) {
                    items(items, key = {
                        when (it) { is Item.Month -> "m${it.key}"; is Item.Day -> "d${it.date}"; is Item.Ev -> "e${it.e.id}" }
                    }) { item ->
                        when (item) {
                            is Item.Month -> TimelineRow(isMonth = true) {
                                Text(item.label, style = MaterialTheme.typography.titleLarge, color = cs.primary, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                            }
                            is Item.Day -> TimelineRow(dot = true) {
                                val today = item.date == LocalDate.now()
                                Row(Modifier.padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.date.format(dayLabelFmt).uppercase(Locale.ITALIAN),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (today) Green else cs.onSurfaceVariant,
                                    )
                                    if (today) Pill("OGGI", Green, Modifier.padding(start = 8.dp))
                                }
                            }
                            is Item.Ev -> TimelineRow { EventCard(item.e) }
                        }
                    }
                }
            }
            if (showFab && items.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { scope.launch { listState.animateScrollToItem(target) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                icon = { Icon(Icons.Rounded.DateRange, null) },
                text = { Text("Torna a oggi") },
                containerColor = Green, contentColor = Color.White,
            )
        }
    }
}

/** Riga con la linea della timeline a sinistra (il tracciato è disegnato dietro, quindi non serve conoscere l'altezza). */
@Composable
private fun TimelineRow(isMonth: Boolean = false, dot: Boolean = false, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val line = cs.outlineVariant
    val dotColor = cs.outline
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val x = 15.dp.toPx()
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            if (dot) drawCircle(dotColor, 5.dp.toPx(), Offset(x, 20.dp.toPx()))
        },
    ) {
        Box(Modifier.width(30.dp), Alignment.TopCenter) {
            if (isMonth) Icon(
                Icons.Rounded.DateRange, null, tint = cs.primary,
                modifier = Modifier.padding(top = 14.dp).background(cs.background).padding(vertical = 2.dp).size(20.dp),
            )
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun EventCard(e: AgendaEvent) {
    val cs = MaterialTheme.colorScheme
    val kind = kindOf(e)
    var expanded by remember { mutableStateOf(false) }
    val long = e.notes.length > 150 || e.notes.count { it == '\n' } > 3
    val time = timeRange(e)
    AppCard(Modifier.padding(bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                e.subject.ifBlank { titleCase(e.author) }, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Pill(kind.label, kind.color)
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Person, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            Text(titleCase(e.author), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (time != null) {
                Spacer(Modifier.width(12.dp))
                ClockIcon(cs.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text(time, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else if (e.fullDay) {
                Spacer(Modifier.width(12.dp))
                Text("Tutto il giorno", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = cs.outlineVariant)
        Text(
            e.notes.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        )
        if (long) Text(
            if (expanded) "Mostra meno" else "Leggi di più", style = MaterialTheme.typography.labelLarge, color = cs.primary,
            modifier = Modifier.padding(top = 6.dp).clickable { expanded = !expanded }.padding(vertical = 2.dp),
        )
    }
}

// ---------- Agenda "a giorni" (come la schermata Oggi dell'app originale) ----------

private fun mondayOf(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(day: LocalDate, onDay: (LocalDate) -> Unit, onFull: () -> Unit, onLessons: () -> Unit) {
    var picker by remember { mutableStateOf(false) }
    Screen(
        title = "Agenda",
        actions = {
            IconButton({ picker = true }) { Icon(Icons.Rounded.DateRange, "Scegli una data") }
        },
    ) {
        Loader(load = { Api.agendaYear() }) { events -> DayView(events, day, onDay, onFull, onLessons) }
    }
    if (picker) {
        // il selettore lavora in UTC: si converte in UTC in entrambe le direzioni
        val st = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { onDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ picker = false }) { Text("Annulla") } },
        ) { DatePicker(st) }
    }
}

private data class LessonBlock(val subject: String, val topic: String, val teacher: String, val hours: List<Int>)

private val PAGER_EPOCH: LocalDate = LocalDate.of(2020, 1, 1)
private const val PAGER_PAGES = 365 * 14
private fun pageOf(d: LocalDate): Int = java.time.temporal.ChronoUnit.DAYS.between(PAGER_EPOCH, d).toInt().coerceIn(0, PAGER_PAGES - 1)

@Composable
private fun DayView(events: List<AgendaEvent>, day: LocalDate, onDay: (LocalDate) -> Unit, onFull: () -> Unit, onLessons: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // lezioni scaricate una settimana per volta e tenute in memoria: passando da un giorno all'altro non si rifà la richiesta
    val weeks = remember { mutableStateMapOf<LocalDate, List<Lesson>>() }
    LaunchedEffect(day) {
        for (m in listOf(mondayOf(day), mondayOf(day.minusDays(3)), mondayOf(day.plusDays(3))).distinct()) {
            if (m !in weeks) runCatching { Api.lessons(m, m.plusDays(6)) }.onSuccess { weeks[m] = it }
        }
    }
    val today = LocalDate.now()
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = pageOf(day)) { PAGER_PAGES }
    val currentDay by androidx.compose.runtime.rememberUpdatedState(day)
    val onDayNow by androidx.compose.runtime.rememberUpdatedState(onDay)
    // scorri a destra/sinistra -> cambia il giorno (la striscia si aggiorna quando la pagina si ferma)
    LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { p ->
            val d = PAGER_EPOCH.plusDays(p.toLong())
            if (d != currentDay) onDayNow(d)
        }
    }
    // tocchi un giorno nella striscia o scegli una data -> il pager ci va (animato se vicino)
    LaunchedEffect(day) {
        val target = pageOf(day)
        if (pager.currentPage != target) {
            if (kotlin.math.abs(pager.currentPage - target) <= 7) pager.animateScrollToPage(target) else pager.scrollToPage(target)
        }
    }

    // il giorno "in tempo reale" (segue lo scorrimento): serve a mese e "Torna a oggi"
    val liveDay = PAGER_EPOCH.plusDays(pager.currentPage.toLong())
    Column {
        // altezza fissa: il mese non si sposta quando compare/sparisce "Torna a oggi"
        Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                liveDay.format(monthYearFmt).uppercase(Locale.ITALIAN), style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            if (liveDay != today) Text(
                "Torna a oggi", style = MaterialTheme.typography.labelLarge, color = cs.primary,
                modifier = Modifier.clip(pill).clickable { onDay(today) }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        WeekStrip(pager, onDay)
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { it },
            beyondViewportPageCount = 1,
        ) { page ->
            val d = PAGER_EPOCH.plusDays(page.toLong())
            val iso = d.toString()
            val weekLoaded = mondayOf(d) in weeks
            val blocks = weeks[mondayOf(d)].orEmpty().filter { it.date.take(10) == iso }
                .groupBy { it.subject to it.topic }
                .map { (k, g) -> LessonBlock(k.first, k.second, g.first().teacher, g.map { it.hour }.distinct().sorted()) }
                .sortedBy { it.hours.first() }
            val dayEvents = events.filter { it.day == iso }.sortedWith(compareBy({ !it.fullDay }, { it.start }))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { SectionRow("Lezioni", onLessons) }
                if (blocks.isEmpty()) item {
                    if (!weekLoaded) Box(Modifier.fillMaxWidth().padding(8.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
                    else Text("Nessuna lezione in questo giorno", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                }
                items(blocks, key = { "l${it.subject}${it.topic}${it.hours.first()}" }) { LessonCard(it) }
                item { SectionRow("Agenda", onFull) }
                if (dayEvents.isEmpty()) item {
                    Text("Nessun evento in questo giorno", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                }
                items(dayEvents, key = { "e${it.id}" }) { EventCard(it) }
            }
        }
    }
}

@Composable
private fun SectionRow(title: String, onAll: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Text(
            "Vedi tutti", style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer,
            modifier = Modifier.clip(pill).background(cs.primaryContainer).clickable(onClick = onAll).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun LessonCard(b: LessonBlock) {
    val cs = MaterialTheme.colorScheme
    val hours = if (b.hours.size > 1) "${b.hours.first()}–${b.hours.last()} ora" else "${b.hours.first()} ora"
    AppCard {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 6.dp, end = 10.dp).size(9.dp).background(subjectColor(b.subject), CircleShape))
            Text(b.subject.uppercase(Locale.ITALIAN), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Person, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            Text(titleCase(b.teacher), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(12.dp))
            Pill(hours, cs.primary)
        }
        if (b.topic.isNotBlank()) {
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = cs.outlineVariant)
            Text(b.topic, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Striscia dei giorni che scorre insieme alla pagina: il cerchio resta al centro e i giorni gli passano sotto
 * seguendo il dito. Tocca un giorno per sceglierlo.
 */
@Composable
private fun WeekStrip(pager: androidx.compose.foundation.pager.PagerState, onDay: (LocalDate) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val base = pager.currentPage // il giorno più vicino al centro (cambia a metà scorrimento)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(androidx.compose.ui.graphics.RectangleShape),
    ) {
        val cellW = maxWidth / 7
        val cellPx = with(androidx.compose.ui.platform.LocalDensity.current) { cellW.toPx() }
        // cerchio fisso al centro
        Box(Modifier.padding(top = 24.dp).offset(x = cellW * 3).width(cellW), Alignment.TopCenter) {
            Box(Modifier.size(42.dp).background(cs.primary, CircleShape))
        }
        for (off in -4..4) {
            val page = base + off
            if (page !in 0 until PAGER_PAGES) continue
            val d = PAGER_EPOCH.plusDays(page.toLong())
            val sel = off == 0
            Column(
                Modifier
                    .width(cellW)
                    // posizione = (distanza dal centro, in giorni, già con lo scorrimento in corso) x larghezza cella
                    .offset { androidx.compose.ui.unit.IntOffset(((3f + off - pager.currentPageOffsetFraction) * cellPx).toInt(), 0) }
                    .clickable { onDay(d) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("LMMGVSD"[d.dayOfWeek.value - 1].toString(), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(42.dp), Alignment.Center) {
                    Text(
                        "${d.dayOfMonth}", style = MaterialTheme.typography.titleMedium,
                        color = when { sel -> cs.onPrimary; d == today -> cs.primary; else -> cs.onSurface },
                    )
                }
            }
        }
    }
}

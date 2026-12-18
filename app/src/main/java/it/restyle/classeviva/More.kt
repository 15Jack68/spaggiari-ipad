package it.restyle.classeviva

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

// ---------- Altro ----------

@Composable
private fun MenuRow(icon: ImageVector, title: String, color: Color, badge: Int = 0, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(tint(color), CircleShape), Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (badge > 0) Pill("$badge", Orange)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MoreScreen(session: Session, store: Store, onOpen: (String) -> Unit, onLogout: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var notif by remember { mutableStateOf(store.notifEnabled) }
    fun enable(on: Boolean) {
        notif = on; store.notifEnabled = on
        if (on) Background.schedule(ctx) else Background.cancel(ctx)
    }
    // dal 13 in su serve il permesso per mostrare le notifiche
    val askPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> enable(granted) }
    Screen(title = "Altro") {
        LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(session.name, 56.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(titleCase(session.name), style = MaterialTheme.typography.titleLarge)
                            Text(session.ident, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                AppCard(padding = 0.dp) {
                    MenuRow(Icons.Rounded.Notifications, "Bacheca", cs.primary) { onOpen("Bacheca") }
                    HorizontalDivider(Modifier.padding(start = 68.dp), color = cs.outlineVariant)
                    MenuRow(Icons.Rounded.Person, "Assenze", Red) { onOpen("Assenze") }
                    HorizontalDivider(Modifier.padding(start = 68.dp), color = cs.outlineVariant)
                    MenuRow(Icons.AutoMirrored.Rounded.List, "Lezioni", Color(0xFF30B0C7)) { onOpen("Lezioni") }
                }
            }
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Notifiche", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Ti avviso quando arrivano nuovi voti, compiti o circolari (controllo ogni 30 minuti circa).",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(notif, { on ->
                            if (!on) enable(false)
                            else if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) !=
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            else enable(true)
                        })
                    }
                }
            }
            item {
                AppCard(padding = 0.dp) {
                    MenuRow(Icons.AutoMirrored.Rounded.ExitToApp, "Esci", cs.error) { confirm = true }
                }
            }
            item {
                Text(
                    "Spaggiari Restyle 1.0 · app non ufficiale",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Uscire dall'account?") },
        text = { Text("Le credenziali salvate su questo telefono verranno cancellate. I compiti che hai segnato come fatti restano.") },
        confirmButton = {
            TextButton({
                confirm = false
                Background.cancel(ctx); store.forgetSeen()
                onLogout()
            }) { Text("Esci", color = cs.error) }
        },
        dismissButton = { TextButton({ confirm = false }) { Text("Annulla") } },
    )
}

// ---------- Bacheca ----------

@Composable
fun NoticesScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var opened by remember { mutableStateOf<Notice?>(null) }
    androidx.activity.compose.BackHandler(enabled = opened != null) { opened = null }
    opened?.let { n -> return NoticeDetailScreen(n) { opened = null } }
    Screen(title = "Bacheca", onBack = onBack) {
        Loader(load = { Api.notices() }) { list ->
            var onlyActive by remember { mutableStateOf(true) }
            val shown = list.filter { !onlyActive || it.active }
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Nascondi comunicazioni non attive", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(onlyActive, { onlyActive = it })
                }
                if (shown.isEmpty()) return@Column EmptyState(Icons.Rounded.Email, "Nessuna comunicazione")
                LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(shown) { n ->
                        AppCard(onClick = { opened = n }) {
                            Row(verticalAlignment = Alignment.Top) {
                                if (!n.read) Box(Modifier.padding(top = 7.dp, end = 10.dp).size(9.dp).background(Orange, CircleShape))
                                Column {
                                    Text(n.title, style = MaterialTheme.typography.titleSmall)
                                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Pill(if (n.read) "Letto" else "Da leggere", if (n.read) Green else Orange)
                                        Text(
                                            runCatching { LocalDate.parse(n.date.take(10)).let { "%02d/%02d".format(it.dayOfMonth, it.monthValue) } }.getOrDefault(""),
                                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                                        )
                                        if (n.category.isNotBlank()) Text(n.category, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                        if (n.hasAttach) Pill("Allegati", cs.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeDetailScreen(n: Notice, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Screen(title = "Circolare", onBack = onBack) {
        Loader(key = n.pubId + n.evtCode, load = { Api.noticeDetail(n) }) { d ->
            LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    AppCard {
                        Text(n.title, style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                runCatching { LocalDate.parse(n.date.take(10)).let { "%02d/%02d/%d".format(it.dayOfMonth, it.monthValue, it.year) } }.getOrDefault(""),
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                            if (n.category.isNotBlank()) Text(n.category, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
                item {
                    AppCard {
                        Text(
                            d.text.ifBlank { "Questa comunicazione non ha un testo: potrebbe essere solo un allegato." },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                if (d.attachments.isNotEmpty() || n.hasAttach) item {
                    AppCard {
                        Text("Allegati", style = MaterialTheme.typography.titleSmall)
                        d.attachments.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = cs.primary, modifier = Modifier.padding(top = 6.dp)) }
                        Text(
                            "Per aprire gli allegati usa il sito o l'app originale.",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------- Assenze ----------

@Composable
fun AbsencesScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Screen(title = "Assenze", onBack = onBack) {
        Loader(load = { Api.absences() }) { list ->
            if (list.isEmpty()) return@Loader EmptyState(Icons.Rounded.Check, "Nessuna assenza", "Ottimo!")
            val toJustify = list.count { !it.justified }
            LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    val a = list.count { it.code.startsWith("ABA") }
                    val r = list.count { it.code.startsWith("ABR") }
                    val u = list.count { it.code.startsWith("ABU") }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(Triple("Assenze", a, Red), Triple("Ritardi", r, Orange), Triple("Uscite", u, Color(0xFFE0A800))).forEach { (label, n, c) ->
                            AppCard(Modifier.weight(1f), padding = 14.dp) {
                                Text("$n", style = MaterialTheme.typography.headlineSmall, color = c)
                                Text(label, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
                item {
                    Text(
                        if (toJustify == 0) "Tutto giustificato" else if (toJustify == 1) "1 evento da giustificare" else "$toJustify eventi da giustificare",
                        style = MaterialTheme.typography.titleSmall, color = if (toJustify == 0) Green else Orange,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                items(list) { a ->
                    val (label, color) = when (a.code.take(3)) {
                        "ABA" -> "Assenza" to Red
                        "ABR" -> ("Ritardo" + (a.hour?.let { " · ${it}ª ora" } ?: "")) to Orange
                        "ABU" -> ("Uscita anticipata" + (a.hour?.let { " · ${it}ª ora" } ?: "")) to Color(0xFFE0A800)
                        else -> a.code to Gray
                    }
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(color, CircleShape))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(niceDate(a.date).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                                Text(label, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                if (a.reason.isNotBlank()) Text(a.reason, style = MaterialTheme.typography.bodySmall)
                            }
                            Pill(if (a.justified) "Giustificata" else "Da giustificare", if (a.justified) Green else Orange)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Lezioni ----------

@Composable
fun LessonsScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Screen(title = "Lezioni", onBack = onBack) {
        Loader(load = {
            val today = LocalDate.now()
            Api.lessons(today.minusDays(14), today)
        }) { list ->
            if (list.isEmpty()) return@Loader EmptyState(Icons.AutoMirrored.Rounded.List, "Nessuna lezione", "Negli ultimi 14 giorni")
            val byDay = list.groupBy { it.date }.toList().sortedByDescending { it.first }
            LazyColumn(contentPadding = listPad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(byDay, key = { it.first }) { (day, lessons) ->
                    Column {
                        Text(
                            niceDate(day).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall,
                            color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                        )
                        AppCard {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                // ore consecutive con stessa materia e stesso argomento -> una sola riga ("1ª–2ª")
                                lessons.sortedBy { it.hour }.groupBy { it.subject to it.topic }.values
                                    .sortedBy { g -> g.minOf { it.hour } }.forEach { grp ->
                                        val l = grp.first()
                                        val hours = grp.map { it.hour }.distinct().sorted()
                                        Row {
                                            Box(Modifier.width(4.dp).height(44.dp).background(subjectColor(l.subject), CircleShape))
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(titleCase(l.subject), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                                    Pill(if (hours.size > 1) "${hours.first()}ª–${hours.last()}ª" else "${hours.first()}ª", cs.primary)
                                                }
                                                if (l.topic.isNotBlank()) Text(l.topic, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                                                Text(titleCase(l.teacher), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                                            }
                                        }
                                    }
                            }
                        }
                    }
                }
            }
        }
    }
}

package it.restyle.classeviva

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Controllo in background delle novità (notifiche) e dati del widget. */
object Background {
    private const val CHANNEL = "novita"
    private const val WORK = "controllo-novita"

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<CheckWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(WORK)
    }

    /** Rifà il login con le credenziali salvate (cifrate) se in questo processo non c'è una sessione. */
    suspend fun ensureSession(store: Store): Boolean {
        if (Api.session != null) return true
        if (!store.has()) return false
        Api.login(store.uid, store.pass)
        return true
    }

    private fun gradeKey(g: Grade) = "${g.subjectId}|${g.date}|${g.value}|${g.type}"
    private fun noticeKey(n: Notice) = "${n.title}|${n.date}"

    /**
     * Confronta voti, compiti e circolari con l'ultimo elenco visto e avvisa solo delle novità.
     * La prima volta si limita a memorizzare lo stato di partenza (niente raffica di notifiche).
     */
    suspend fun check(ctx: Context) {
        val store = androidStore(ctx)
        if (!store.notifEnabled || !ensureSession(store)) return
        val (grades, homework, notices) = coroutineScope {
            val g = async { Api.grades().filter { !it.canceled } }
            val h = async { Api.homework() }
            val n = async { runCatching { Api.notices() }.getOrDefault(emptyList()) }
            Triple(g.await(), h.await(), n.await())
        }
        val gKeys = grades.map(::gradeKey).toSet()
        val hKeys = homework.map { it.id.toString() }.toSet()
        val nKeys = notices.map(::noticeKey).toSet()
        val seenG = store.seen("g"); val seenH = store.seen("h"); val seenN = store.seen("n")
        if (seenG != null && seenH != null && seenN != null) {
            val newGrades = grades.filter { gradeKey(it) !in seenG }
            val newHw = homework.filter { it.id.toString() !in seenH && !it.serverDone }
            val newNotices = notices.filter { noticeKey(it) !in seenN && it.active && !it.read }
            notify(ctx, 1, "Nuovi voti", "Nuovo voto", newGrades.map { "${titleCase(it.subject)}: ${it.value}" })
            notify(ctx, 2, "Nuovi compiti", "Nuovo compito", newHw.map { "${it.subject}: ${it.text}" })
            notify(ctx, 3, "Nuove circolari", "Nuova circolare", newNotices.map { it.title })
        }
        store.setSeen("g", gKeys); store.setSeen("h", hKeys); store.setSeen("n", nKeys)
        saveWidget(store, widgetDataFrom(store, grades, homework))
        WidgetProvider.render(ctx)
    }

    private fun notify(ctx: Context, id: Int, titleMany: String, titleOne: String, lines: List<String>) {
        if (lines.isEmpty()) return
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Novità dal registro", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (lines.size == 1) titleOne else "${lines.size} ${titleMany.lowercase()}")
            .setContentText(lines.first())
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.take(5).forEach { s.addLine(it) } })
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id, n) }
    }

    // ---------- widget ----------

    data class WidgetData(val avg: Double?, val todo: List<String>)

    fun widgetDataFrom(store: Store, grades: List<Grade>, homework: List<Homework>): WidgetData {
        val overrides = store.doneOverrides()
        val today = LocalDate.now().toString()
        val todo = homework
            .filter { !(overrides[it.id] ?: it.serverDone) && it.due.take(10) >= today }
            .sortedBy { it.due }
            .take(3)
            .map { "${it.subject} · ${niceDate(it.due)}" }
        return WidgetData(overallAverage(grades.filter { !it.canceled }), todo)
    }

    suspend fun widgetData(ctx: Context): WidgetData? {
        val store = androidStore(ctx)
        if (!ensureSession(store)) return null
        val (grades, homework) = coroutineScope {
            val g = async { Api.grades() }
            val h = async { Api.homework() }
            g.await() to h.await()
        }
        return widgetDataFrom(store, grades, homework)
    }

    fun saveWidget(store: Store, d: WidgetData) {
        store.widgetCache = (listOf(d.avg?.toString() ?: "") + d.todo).joinToString("\n")
    }

    fun loadWidget(store: Store): WidgetData? {
        val s = store.widgetCache
        if (s.isEmpty()) return null
        val lines = s.split("\n")
        return WidgetData(lines.first().toDoubleOrNull(), lines.drop(1).filter { it.isNotBlank() })
    }

    /** Aggiorna il widget in un lavoro in background: il sistema gli garantisce la rete e lo riprova se fallisce. */
    fun refreshWidgetData(ctx: Context) {
        val req = androidx.work.OneTimeWorkRequestBuilder<WidgetWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("widget", androidx.work.ExistingWorkPolicy.REPLACE, req)
    }
}

class WidgetWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        val d = Background.widgetData(applicationContext)
        if (d != null) {
            Background.saveWidget(androidStore(applicationContext), d)
            WidgetProvider.render(applicationContext)
        }
        Result.success()
    } catch (e: NetworkException) {
        Result.retry()
    } catch (e: Exception) {
        Result.success()
    }
}

class CheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        Background.check(applicationContext)
        Result.success()
    } catch (e: NetworkException) {
        Result.retry()
    } catch (e: Exception) {
        Result.success() // credenziali cambiate o errore del server: riprova al prossimo giro
    }
}

class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context)                      // subito: ultimi dati salvati
        Background.refreshWidgetData(context) // poi: dati freschi, con la rete garantita dal sistema
    }

    companion object {
        private fun build(ctx: Context, d: Background.WidgetData?, loggedIn: Boolean): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            v.setTextViewText(R.id.w_avg, fmtAvg(d?.avg))
            v.setTextViewText(
                R.id.w_todo,
                when {
                    d == null && !loggedIn -> "Apri l'app per accedere"
                    d == null -> "Caricamento…"
                    d.todo.isEmpty() -> "Niente da fare"
                    else -> d.todo.joinToString("\n")
                },
            )
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            return v
        }

        /** Disegna tutti i widget con gli ultimi dati salvati (nessuna rete). */
        fun render(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, WidgetProvider::class.java))
            if (ids.isEmpty()) return
            val store = androidStore(ctx)
            val views = build(ctx, Background.loadWidget(store), store.has())
            ids.forEach { mgr.updateAppWidget(it, views) }
        }
    }
}

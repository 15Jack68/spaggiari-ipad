package it.restyle.classeviva

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k)

class ApiException(val code: Int, message: String) : Exception(message)

class Session(val token: String, val ident: String, val name: String) {
    /** ident arriva come "S1234567X": l'id numerico dello studente sono le sole cifre. */
    val studentId: String get() = ident.filter { it.isDigit() }
}

/** Credenziali salvate in modo cifrato (Keystore). */
class Store(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "creds",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    var uid: String
        get() = prefs.getString("uid", "") ?: ""
        set(v) = prefs.edit().putString("uid", v).apply()
    var pass: String
        get() = prefs.getString("pass", "") ?: ""
        set(v) = prefs.edit().putString("pass", v).apply()

    fun has() = uid.isNotBlank() && pass.isNotBlank()
    fun clear() = prefs.edit().clear().apply()

    // Compiti segnati come "fatti" a mano: promemoria solo locale, non va sul registro. Non sensibile, niente cifratura.
    // Ogni voce è "id=1" (fatto) o "id=0" (da fare) e vince sul valore del registro.
    private val plain: SharedPreferences = context.getSharedPreferences("local", Context.MODE_PRIVATE)
    fun doneOverrides(): Map<Long, Boolean> =
        (plain.getStringSet("done", emptySet()) ?: emptySet()).mapNotNull {
            val p = it.split("=")
            p.getOrNull(0)?.toLongOrNull()?.let { id -> id to (p.getOrNull(1) == "1") }
        }.toMap()

    /** Ultimi dati mostrati dal widget (prima riga: media, poi un compito per riga). */
    var widgetCache: String
        get() = plain.getString("widget", "") ?: ""
        set(v) = plain.edit().putString("widget", v).apply()

    /** Notifiche di novità attive (controllo in background). */
    var notifEnabled: Boolean
        get() = plain.getBoolean("notif", false)
        set(v) = plain.edit().putBoolean("notif", v).apply()

    /** Ultimo elenco visto per tipo ("g" voti, "h" compiti, "n" circolari); null = mai salvato. */
    fun seen(kind: String): Set<String>? = plain.getStringSet("seen_$kind", null)
    fun setSeen(kind: String, keys: Set<String>) = plain.edit().putStringSet("seen_$kind", keys).apply()
    fun forgetSeen() = plain.edit().remove("seen_g").remove("seen_h").remove("seen_n").remove("widget").putBoolean("notif", false).apply()

    /** Tema dell'app: "system" (come il telefono), "light" o "dark". */
    var themeMode: String
        get() = plain.getString("theme", "system") ?: "system"
        set(v) = plain.edit().putString("theme", v).apply()

    /** Voto obiettivo scelto per ogni materia (chiave: subjectId). */
    fun targets(): Map<Int, Double> =
        (plain.getStringSet("targets", emptySet()) ?: emptySet()).mapNotNull {
            val p = it.split("=")
            val id = p.getOrNull(0)?.toIntOrNull()
            val v = p.getOrNull(1)?.toDoubleOrNull()
            if (id != null && v != null) id to v else null
        }.toMap()

    fun setTarget(subjectId: Int, value: Double) {
        val m = targets().toMutableMap()
        m[subjectId] = value
        plain.edit().putStringSet("targets", m.map { "${it.key}=${it.value}" }.toSet()).apply()
    }

    fun setDone(id: Long, done: Boolean) {
        val m = doneOverrides().toMutableMap()
        m[id] = done
        plain.edit().putStringSet("done", m.map { "${it.key}=${if (it.value) 1 else 0}" }.toSet()).apply()
    }
}

object Api {
    private const val BASE = "https://web.spaggiari.eu/rest/v1"
    private const val DEV_KEY = "Tg1NWEwNGIgIC0K"
    private const val USER_AGENT = "CVVS/std/4.1.7 Android/10"

    @Volatile
    var session: Session? = null
    private var uid = ""
    private var pass = ""

    private val ymd = DateTimeFormatter.ofPattern("yyyyMMdd")
    fun fmt(d: LocalDate): String = d.format(ymd)

    private fun request(method: String, path: String, body: String?, token: String?): String {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 20000
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Z-Dev-ApiKey", DEV_KEY)
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("Z-Auth-Token", token)
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val info = runCatching { JSONObject(text).optString("info") }.getOrDefault("")
                throw ApiException(code, info.ifBlank { "Errore HTTP $code" })
            }
            // diagnostica: solo metodo, percorso (senza id studente) e chiavi JSON. Mai token/password/corpo.
            if (BuildConfig.DEBUG) {
                val keys = runCatching { JSONObject(text).keys().asSequence().toList() }.getOrDefault(emptyList())
                android.util.Log.d("CV", "$method ${path.replace(Regex("/students/\\d+"), "/students/#")} -> $code keys=$keys")
            }
            return text
        } finally {
            c.disconnect()
        }
    }

    suspend fun login(user: String, password: String): Session = withContext(Dispatchers.IO) {
        val body = JSONObject().put("ident", JSONObject.NULL).put("pass", password).put("uid", user).toString()
        val j = JSONObject(request("POST", "/auth/login", body, null))
        val s = Session(
            token = j.getString("token"),
            ident = j.getString("ident"),
            name = "${j.optString("firstName")} ${j.optString("lastName")}".trim(),
        )
        uid = user
        pass = password
        session = s
        s
    }

    fun logout() {
        subjectsCache = null
        yearCache = null
        LoaderCache.map.clear()
        session = null
        uid = ""
        pass = ""
    }

    /** GET autenticata. Se il token è scaduto rifà il login e riprova una volta. */
    private suspend fun get(path: String, method: String = "GET", body: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val s = session ?: throw ApiException(401, "Non hai effettuato l'accesso")
        val full = "/students/${s.studentId}$path"
        try {
            JSONObject(request(method, full, body, s.token))
        } catch (e: ApiException) {
            if ((e.code == 401 || e.code == 403) && uid.isNotBlank()) {
                val n = login(uid, pass)
                JSONObject(request(method, "/students/${n.studentId}$path", body, n.token))
            } else throw e
        }
    }

    suspend fun grades(): List<Grade> {
        val a = get("/grades").optJSONArray("grades") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Grade(
                subject = it.str("subjectDesc"),
                date = it.str("evtDate"),
                value = it.str("displayValue"),
                decimal = if (it.isNull("decimalValue")) null else it.optDouble("decimalValue"),
                notes = it.str("notesForFamily"),
                period = it.optInt("periodPos"),
                canceled = it.optBoolean("canceled"),
                type = it.str("componentDesc"),
                subjectId = it.optInt("subjectId"),
                weight = it.optDouble("weightFactor", 1.0).let { w -> if (w > 0) w else 1.0 },
                // i voti "blu" (o con noAverage) non fanno media in Classeviva
                noAverage = it.optBoolean("noAverage") || it.str("color") == "blue",
            )
        }
    }

    private var subjectsCache: List<Subject>? = null

    suspend fun subjects(): List<Subject> {
        subjectsCache?.let { return it }
        val a = get("/subjects").optJSONArray("subjects") ?: return emptyList()
        val list = (0 until a.length()).map { a.getJSONObject(it) }.map { s ->
            val t = s.optJSONArray("teachers")
            Subject(
                name = s.str("description"),
                teachers = if (t == null) emptyList() else (0 until t.length()).map { t.getJSONObject(it).str("teacherName") },
            )
        }
        subjectsCache = list
        return list
    }

    private fun words(s: String) = s.uppercase().split(Regex("\\s+")).filter { it.isNotBlank() }.sorted().joinToString(" ")

    private val small = setOf("e", "ed", "di", "del", "della", "dello", "dell", "dei", "delle", "da", "a", "al", "alla", "in", "con", "per")
    private fun cap(s: String) = s.lowercase().split(" ").mapIndexed { i, w ->
        if (i > 0 && w in small) w else w.replaceFirstChar { c -> c.uppercase() }
    }.joinToString(" ")

    /**
     * L'API mobile non dà la materia degli eventi di agenda: la ricavo dal docente. Se un docente ne insegna
     * più di una (es. Matematica e Fisica) le elenco tutte, perché non posso sapere quale sia.
     */
    private suspend fun subjectOf(author: String): String {
        if (author.isBlank()) return ""
        val key = words(author)
        return subjects().filter { !it.name.contains("CIVICA", true) && it.teachers.any { t -> words(t) == key } }
            .joinToString(" / ") { cap(it.name) }
    }

    suspend fun agenda(from: LocalDate, to: LocalDate): List<AgendaEvent> {
        val a = get("/agenda/all/${fmt(from)}/${fmt(to)}").optJSONArray("agenda") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            val author = it.str("authorName")
            AgendaEvent(
                id = it.optLong("evtId"),
                code = it.str("evtCode"),
                start = it.str("evtDatetimeBegin"),
                end = it.str("evtDatetimeEnd"),
                subject = it.str("subjectDesc").ifBlank { subjectOf(author) },
                notes = it.str("notes"),
                author = author,
                fullDay = it.optBoolean("isFullDay"),
            )
        }.sortedBy { it.start }
    }

    /** Agenda dell'intero anno scolastico (dai periodi), richiesta un mese per volta in parallelo. */
    private var yearCache: Pair<Long, List<AgendaEvent>>? = null

    suspend fun agendaYear(): List<AgendaEvent> {
        yearCache?.let { (t, list) -> if (System.currentTimeMillis() - t < 60_000) return list }
        return loadAgendaYear().also { yearCache = System.currentTimeMillis() to it }
    }

    private suspend fun loadAgendaYear(): List<AgendaEvent> = coroutineScope {
        val today = LocalDate.now()
        val periods = runCatching { periods() }.getOrDefault(emptyList())
        fun parse(s: String?) = s?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val start = parse(periods.firstOrNull()?.start)
            ?: LocalDate.of(if (today.monthValue >= 9) today.year else today.year - 1, 9, 1)
        val end = parse(periods.lastOrNull()?.end) ?: start.plusMonths(10)
        subjects() // una volta sola, prima dei blocchi paralleli
        generateSequence(start.withDayOfMonth(1)) { it.plusMonths(1) }.takeWhile { !it.isAfter(end) }.toList()
            .map { first ->
                val a = if (first.isBefore(start)) start else first
                val last = first.plusMonths(1).minusDays(1)
                val b = if (last.isAfter(end)) end else last
                async { agenda(a, b) }
            }
            .awaitAll().flatten().distinctBy { it.id }
    }

    /** Compiti assegnati dai docenti (endpoint /homeworks), dal più recente. */
    suspend fun homework(): List<Homework> {
        val a = get("/homeworks").optJSONArray("items") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Homework(
                id = it.optLong("evtId"),
                subject = cap(it.str("subjectDesc")),
                teacher = it.str("teacherName"),
                text = it.str("homeworkDesc"),
                assigned = it.str("assignmentDate").take(10),
                due = it.str("expiryDate").take(10),
                serverDone = it.optBoolean("homeworkMarkedDone"),
                newMessages = it.optBoolean("newMessages"),
                hasFiles = listOf("teacherFiles", "teacherLinks").any { k -> (it.optJSONArray(k)?.length() ?: 0) > 0 },
            )
        }.sortedWith(compareByDescending<Homework> { it.assigned }.thenByDescending { it.id })
    }

    suspend fun periods(): List<Period> {
        val a = get("/periods").optJSONArray("periods") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Period(
                pos = it.optInt("periodPos"),
                label = it.str("periodLabel").ifBlank { it.str("periodDesc") },
                start = it.str("dateStart"),
                end = it.str("dateEnd"),
            )
        }.sortedBy { it.pos }
    }

    /** Testo di una circolare. Attenzione: come nell'app originale, aprirla la segna come "letta" sul registro. */
    suspend fun noticeDetail(n: Notice): NoticeDetail {
        val r = get("/noticeboard/read/${n.evtCode}/${n.pubId}/101", method = "POST", body = """{"action":"read"}""")
        val item = r.optJSONObject("item") ?: r
        val att = item.optJSONArray("attachments")
        return NoticeDetail(
            text = item.str("text").ifBlank { item.str("cntText") },
            attachments = att?.let { a -> (0 until a.length()).map { a.getJSONObject(it).str("fileName") } }.orEmpty(),
        )
    }

    /** L'elenco non cambia lo stato di lettura: solo il dettaglio (noticeDetail) lo fa. */
    suspend fun notices(): List<Notice> {
        val a = get("/noticeboard").optJSONArray("items") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
            .filter { it.str("cntStatus") != "deleted" }
            .map {
                Notice(
                    title = it.str("cntTitle"),
                    category = it.str("cntCategory"),
                    date = it.str("pubDT"),
                    read = it.optBoolean("readStatus"),
                    hasAttach = it.optBoolean("cntHasAttach"),
                    pubId = it.str("pubId"),
                    evtCode = it.str("evtCode"),
                    // attiva = oggi cade tra "valida dal" e "valida fino al" (se mancano, non c'è limite)
                    active = LocalDate.now().toString().let { today ->
                        val from = it.str("cntValidFrom").take(10)
                        val to = it.str("cntValidTo").take(10)
                        (from.isBlank() || from <= today) && (to.isBlank() || to >= today)
                    },
                )
            }.sortedByDescending { it.date }
    }

    suspend fun absences(): List<Absence> {
        val a = get("/absences/details").optJSONArray("events") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Absence(
                code = it.str("evtCode"),
                date = it.str("evtDate"),
                hour = if (it.isNull("evtHPos")) null else it.optInt("evtHPos"),
                justified = it.optBoolean("isJustified"),
                reason = it.str("justifReasonDesc"),
            )
        }.sortedByDescending { it.date }
    }

    suspend fun lessons(from: LocalDate, to: LocalDate): List<Lesson> {
        val a = get("/lessons/${fmt(from)}/${fmt(to)}").optJSONArray("lessons") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Lesson(
                date = it.str("evtDate"),
                hour = it.optInt("evtHPos"),
                subject = it.str("subjectDesc"),
                topic = it.str("lessonArg"),
                teacher = it.str("authorName"),
            )
        }.sortedWith(compareByDescending<Lesson> { it.date }.thenBy { it.hour })
    }
}

data class Grade(
    val subject: String, val date: String, val value: String, val decimal: Double?,
    val notes: String, val period: Int, val canceled: Boolean, val type: String,
    val subjectId: Int, val weight: Double, val noAverage: Boolean,
) {
    val counts: Boolean get() = !canceled && !noAverage && decimal != null
}

/** Media pesata dei voti che contano; null se non ce ne sono. */
fun weightedAverage(list: List<Grade>): Double? {
    val v = list.filter { it.counts }
    if (v.isEmpty()) return null
    return v.sumOf { it.decimal!! * it.weight } / v.sumOf { it.weight }
}

/** Suggerimento su un singolo voto futuro. tone: 0 = positivo, 1 = attenzione, 2 = obiettivo. */
data class Advice(val text: String, val tone: Int)

/** Voto minimo al prossimo compito (peso medio dei voti già presi) per arrivare al prossimo intero o alla sufficienza. */
fun adviceFor(list: List<Grade>): Advice? {
    val v = list.filter { it.counts }
    if (v.isEmpty()) return null
    val w = v.sumOf { it.weight }
    val sum = v.sumOf { it.decimal!! * it.weight }
    val w1 = w / v.size
    val avg = sum / w

    fun show(target: Int, intro: String): Advice {
        val x = (target * (w + w1) - sum) / w1
        return when {
            x <= 1 -> Advice("$intro: sei già sicuro anche con un voto basso.", 0)
            x > 10 -> Advice("$intro: con un solo voto non basta, servono più voti buoni.", 1)
            else -> {
                val r = kotlin.math.ceil(x * 4) / 4 // al quarto di voto
                val txt = String.format(java.util.Locale.ITALIAN, "%.2f", r).trimEnd('0').trimEnd(',')
                Advice("$intro: ti serve almeno $txt al prossimo voto.", if (target <= 6) 1 else 2)
            }
        }
    }
    return when {
        avg < 6 -> show(6, "Per tornare alla sufficienza")
        avg >= 9.5 -> Advice("Media altissima, continua così.", 0)
        else -> {
            val next = minOf(10, kotlin.math.floor(avg).toInt() + 1)
            show(next, "Per arrivare a $next")
        }
    }
}

/** Media generale: media di tutti i voti che contano (col peso, se il docente ne ha dato uno). */
fun overallAverage(list: List<Grade>): Double? = weightedAverage(list)

/** Media delle medie per materia, come fa Classeviva. */
fun meanOfMeans(list: List<Grade>): Double? =
    list.groupBy { it.subjectId }.values.mapNotNull { weightedAverage(it) }.takeIf { it.isNotEmpty() }?.average()

data class Subject(val name: String, val teachers: List<String>)

data class Homework(
    val id: Long, val subject: String, val teacher: String, val text: String,
    val assigned: String, val due: String, val serverDone: Boolean, val newMessages: Boolean, val hasFiles: Boolean,
)

data class Period(val pos: Int, val label: String, val start: String, val end: String)

data class Notice(
    val title: String, val category: String, val date: String,
    val read: Boolean, val hasAttach: Boolean, val active: Boolean,
    val pubId: String = "", val evtCode: String = "",
)

data class NoticeDetail(val text: String, val attachments: List<String>)

data class AgendaEvent(
    val id: Long, val code: String,
    val start: String, val end: String, val subject: String, val notes: String, val author: String, val fullDay: Boolean,
) {
    val day: String get() = start.take(10)
}

data class Absence(val code: String, val date: String, val hour: Int?, val justified: Boolean, val reason: String)

data class Lesson(val date: String, val hour: Int, val subject: String, val topic: String, val teacher: String)

@file:OptIn(kotlin.time.ExperimentalTime::class)

package it.restyle.classeviva

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.math.floor

/**
 * Piccola copia dell'API di java.time.LocalDate usata dall'app, costruita su kotlinx-datetime,
 * così il codice dell'interfaccia resta identico su Android e iOS.
 */
class LocalDate internal constructor(internal val v: kotlinx.datetime.LocalDate) : Comparable<LocalDate> {
    val year: Int get() = v.year
    val monthValue: Int get() = v.month.number
    val dayOfMonth: Int get() = v.day

    /** 1 = lunedì ... 7 = domenica, come java.time.DayOfWeek.value. */
    val dayOfWeek: DayOfWeek get() = DayOfWeek(v.dayOfWeek.isoDayNumber)

    fun plusDays(n: Long) = LocalDate(v.plus(n.toInt(), DateTimeUnit.DAY))
    fun minusDays(n: Long) = plusDays(-n)
    fun plusMonths(n: Long) = LocalDate(v.plus(n.toInt(), DateTimeUnit.MONTH))
    fun minusMonths(n: Long) = plusMonths(-n)
    fun withDayOfMonth(d: Int) = LocalDate(kotlinx.datetime.LocalDate(v.year, v.month.number, d))

    fun isBefore(o: LocalDate) = this < o
    fun isAfter(o: LocalDate) = this > o

    /** Giorni dall'epoca (1970-01-01), come java.time.LocalDate.toEpochDay. */
    fun toEpochDay(): Long = v.toEpochDays().toLong()

    /** Mezzanotte UTC di questo giorno in millisecondi (serve al selettore di date). */
    fun toEpochMilli(): Long = toEpochDay() * 86_400_000L

    override fun compareTo(other: LocalDate): Int = v.compareTo(other.v)
    override fun equals(other: Any?) = other is LocalDate && other.v == v
    override fun hashCode() = v.hashCode()
    override fun toString() = v.toString()

    fun format(f: DateTimeFormatter): String = f.format(this)

    companion object {
        fun now(): LocalDate = LocalDate(kotlin.time.Clock.System.todayIn(TimeZone.currentSystemDefault()))
        fun of(y: Int, m: Int, d: Int) = LocalDate(kotlinx.datetime.LocalDate(y, m, d))
        fun parse(s: String) = LocalDate(kotlinx.datetime.LocalDate.parse(s))
        fun ofEpochMilli(ms: Long) =
            LocalDate(kotlinx.datetime.LocalDate.fromEpochDays(floor(ms / 86_400_000.0).toLong().toInt()))
    }
}

class DayOfWeek(val value: Int)

/** Numero di giorni tra due date (b - a). */
fun daysBetween(a: LocalDate, b: LocalDate): Long = a.v.daysUntil(b.v).toLong()

/** Lingua usata per i testi di data. L'app è solo in italiano. */
enum class Locale { ITALIAN }

fun String.uppercase(@Suppress("UNUSED_PARAMETER") l: Locale): String = uppercase()

private val MONTHS = listOf(
    "gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno",
    "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre",
)
private val MONTHS_SHORT = listOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic")
private val DAYS = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica")
private val DAYS_SHORT = listOf("lun", "mar", "mer", "gio", "ven", "sab", "dom")

/** Sostituisce java.time.format.DateTimeFormatter per i soli pattern che servono (MMMM, MMM, yyyy, EEEE, EEE, d). */
class DateTimeFormatter private constructor(private val pattern: String) {
    fun format(d: LocalDate): String {
        val sb = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            var j = i
            while (j < pattern.length && pattern[j] == c) j++
            val n = j - i
            when (c) {
                'M' -> sb.append(
                    when {
                        n >= 4 -> MONTHS[d.monthValue - 1]
                        n == 3 -> MONTHS_SHORT[d.monthValue - 1]
                        n == 2 -> d.monthValue.toString().padStart(2, '0')
                        else -> d.monthValue.toString()
                    },
                )
                'E' -> sb.append(if (n >= 4) DAYS[d.dayOfWeek.value - 1] else DAYS_SHORT[d.dayOfWeek.value - 1])
                'y' -> sb.append(d.year.toString())
                'd' -> sb.append(if (n >= 2) d.dayOfMonth.toString().padStart(2, '0') else d.dayOfMonth.toString())
                else -> repeat(n) { sb.append(c) }
            }
            i = j
        }
        return sb.toString()
    }

    companion object {
        fun ofPattern(p: String, @Suppress("UNUSED_PARAMETER") l: Locale = Locale.ITALIAN) = DateTimeFormatter(p)
    }
}

/** Numero con 2 decimali e la virgola, come String.format(Locale.ITALIAN, "%.2f", v). */
fun fmt2(v: Double): String {
    val neg = v < 0
    val n = floor(kotlin.math.abs(v) * 100 + 0.5).toLong()
    return (if (neg && n != 0L) "-" else "") + "${n / 100},${(n % 100).toString().padStart(2, '0')}"
}

fun pad2(n: Int): String = n.toString().padStart(2, '0')

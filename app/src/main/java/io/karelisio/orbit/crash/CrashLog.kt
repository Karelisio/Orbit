package io.karelisio.orbit.crash

import android.content.Context
import android.content.SharedPreferences
import android.os.Process
import androidx.core.content.edit
import io.karelisio.orbit.BuildConfig
import java.io.File
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.system.exitProcess

/** Dernière fermeture brutale enregistrée. */
data class CrashReport(val timeMillis: Long, val version: String, val thread: String, val trace: String)

/** Format du fichier de fermeture brutale (logique pure, testée sans Android). */
object CrashReportFormat {
    /** Taille maximale de la trace gardée (~8 Ko). */
    const val MAX_TRACE_CHARS = 8_000
    private const val TAIL_CHARS = 2_000
    private const val CUT_MARKER = "\n… (trace tronquée) …\n"

    /**
     * Trace tronquée à [MAX_TRACE_CHARS] : le début (exception et premières
     * lignes) et la fin (« Caused by » de la cause première) sont gardés.
     */
    fun truncate(trace: String): String {
        if (trace.length <= MAX_TRACE_CHARS) return trace
        val head = MAX_TRACE_CHARS - TAIL_CHARS - CUT_MARKER.length
        return trace.take(head) + CUT_MARKER + trace.takeLast(TAIL_CHARS)
    }

    fun format(report: CrashReport): String = buildString {
        append("time=").append(report.timeMillis).append('\n')
        append("version=").append(report.version).append('\n')
        append("thread=").append(report.thread.replace('\n', ' ')).append('\n')
        append('\n')
        append(truncate(report.trace))
    }

    /** Fichier relu ; null s'il est vide ou illisible. */
    fun parse(text: String?): CrashReport? {
        if (text.isNullOrEmpty()) return null
        val separator = text.indexOf("\n\n")
        if (separator < 0) return null
        val headers = text.substring(0, separator).lines().mapNotNull { line ->
            val index = line.indexOf('=')
            if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
        }.toMap()
        val time = headers["time"]?.toLongOrNull() ?: return null
        return CrashReport(
            timeMillis = time,
            version = headers["version"].orEmpty(),
            thread = headers["thread"].orEmpty(),
            trace = text.substring(separator + 2)
        )
    }

    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH:mm", Locale.FRENCH)

    /** « 2 décembre 2026 à 14:03 ». */
    fun dateLabel(timeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DATE.format(Instant.ofEpochMilli(timeMillis).atZone(zone))

    /** Texte copié par le bouton « Copier ». */
    fun shareText(report: CrashReport, zone: ZoneId = ZoneId.systemDefault()): String =
        "Orbit ${report.version} — fermeture brutale le ${dateLabel(report.timeMillis, zone)} [${report.thread}]\n\n${report.trace}"
}

/**
 * Dernière fermeture brutale de l'appli (portage de CrashLogPlugin.java) :
 * une exception non rattrapée (widget, receveur, coroutine...) tue le
 * processus sans rien laisser de visible ; elle est écrite dans un fichier
 * privé avant qu'Android ne termine le processus, puis affichée dans
 * Réglages au lancement suivant. « Vue » = date de la fermeture déjà
 * montrée (SharedPreferences), pour ne la mettre en avant qu'une fois.
 */
class CrashLog(private val file: File, private val prefs: SharedPreferences) {

    /** Fermeture enregistrée (lecture disque : hors du thread principal). */
    fun read(): CrashReport? = try {
        if (file.exists()) CrashReportFormat.parse(file.readText()) else null
    } catch (_: IOException) {
        null
    }

    fun isUnseen(report: CrashReport): Boolean = prefs.getLong(KEY_SEEN, 0L) != report.timeMillis

    fun markSeen(report: CrashReport) {
        prefs.edit { putLong(KEY_SEEN, report.timeMillis) }
    }

    fun clear() {
        file.delete()
        prefs.edit { remove(KEY_SEEN) }
    }

    companion object {
        const val PREFS_NAME = "orbit_crash"
        private const val KEY_SEEN = "seen_time"

        fun file(context: Context): File = File(File(context.filesDir, "crash"), "last_crash.txt")

        /** À appeler en tout premier dans `OrbitApp.onCreate`. */
        fun install(context: Context) {
            val target = file(context.applicationContext ?: context)
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                try {
                    val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
                    val report = CrashReport(System.currentTimeMillis(), BuildConfig.VERSION_NAME, thread.name, trace)
                    target.parentFile?.mkdirs()
                    // Écriture synchrone : le processus meurt juste après.
                    target.writeText(CrashReportFormat.format(report))
                } catch (_: Throwable) {
                    // Rien de plus à faire : laisser Android terminer.
                }
                if (previous != null) {
                    previous.uncaughtException(thread, error)
                } else {
                    Process.killProcess(Process.myPid())
                    exitProcess(10)
                }
            }
        }
    }
}

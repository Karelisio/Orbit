package io.karelisio.orbit.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.karelisio.orbit.MainActivity
import io.karelisio.orbit.R
import io.karelisio.orbit.deeplink.calendarLink
import io.karelisio.orbit.logic.REMINDER_TITLE
import java.time.Instant
import java.time.ZoneId

/** Canal « Rappels » et notification d'un rappel d'événement. */
object ReminderNotifications {
    const val CHANNEL_ID = "reminders"

    /** Au démarrage de l'appli (sans effet s'il existe déjà). */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Rappels", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rappels des événements du calendrier"
        }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    /**
     * Affiche le rappel (titre « Orbit », texte « {titre} — {relatif} ») ; un
     * tap ouvre le calendrier au jour de l'occurrence. Rien sans la
     * permission de notifier (demandée dans Réglages).
     */
    fun post(context: Context, id: Int, body: String, occurrenceMs: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val day = Instant.ofEpochMilli(occurrenceMs).atZone(ZoneId.systemDefault()).toLocalDate()
        val open = Intent(Intent.ACTION_VIEW, calendarLink(day).toUri(), context, MainActivity::class.java)
        val tap = PendingIntent.getActivity(
            context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_orbit)
            .setContentTitle(REMINDER_TITLE)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }
}

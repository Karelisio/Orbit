package io.karelisio.orbit.system

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri

/**
 * Autorisations « système » d'Orbit et écrans de réglages correspondants :
 * notifications et alarmes exactes (rappels à l'heure), installation d'APK
 * (mises à jour in-app), exclusion de l'optimisation batterie et
 * gestionnaire de démarrage Honor/Huawei (sync et widgets à jour en fond).
 */
object SystemSettings {

    /** Gestionnaires de démarrage Honor/Huawei connus, essayés dans l'ordre. */
    private val HONOR_STARTUP_COMPONENTS = listOf(
        ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
    )

    /** Notifications permises (POST_NOTIFICATIONS dès Android 13, sinon réglage de l'appli). */
    fun notificationsEnabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Alarmes exactes (« Alarmes et rappels ») : toujours permises avant Android 12. */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return true
        return alarms.canScheduleExactAlarms()
    }

    /** Orbit peut-il installer des APK (« sources inconnues ») ? */
    fun canInstallPackages(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Orbit est-il exclu de l'optimisation batterie ? */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return true
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** Téléphone Honor ou Huawei (gestionnaire de démarrage maison) ? */
    fun isHonorLike(manufacturer: String = Build.MANUFACTURER): Boolean =
        manufacturer.equals("honor", ignoreCase = true) || manufacturer.equals("huawei", ignoreCase = true)

    /** Réglages de notification d'Orbit (permission refusée pour de bon, ou avant Android 13). */
    fun openNotificationSettings(context: Context): Boolean =
        context.tryStart(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        ) || openAppDetails(context)

    /** Réglage « Alarmes et rappels » d'Orbit (Android 12+), sinon détails de l'appli. */
    fun openExactAlarmSettings(context: Context): Boolean =
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.tryStart(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context))))
            || openAppDetails(context)

    /** Réglage « Installer des applis inconnues » d'Orbit. */
    fun openUnknownSources(context: Context): Boolean =
        context.tryStart(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri(context)))
            || openAppDetails(context)

    /**
     * Demande d'exclusion de l'optimisation batterie (dialogue système), sinon
     * la liste des applis optimisées, sinon les détails de l'appli.
     */
    // Orbit n'est pas distribuée sur le Play Store (APK GitHub) : la demande
    // directe est voulue, sync et widgets étant retardés sur Honor/MagicOS sans elle.
    @SuppressLint("BatteryLife")
    fun openBatteryOptimization(context: Context): Boolean =
        context.tryStart(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context)))
            || context.tryStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            || openAppDetails(context)

    /** Gestionnaire de lancement Honor/Huawei (lancement auto, en arrière-plan), sinon détails de l'appli. */
    fun openHonorStartupManager(context: Context): Boolean =
        HONOR_STARTUP_COMPONENTS.any { context.tryStart(Intent().setComponent(it)) } || openAppDetails(context)

    fun openAppDetails(context: Context): Boolean =
        context.tryStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context)))

    private fun packageUri(context: Context): Uri = "package:${context.packageName}".toUri()

    private fun Context.tryStart(intent: Intent): Boolean {
        if (this !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            // Activité non exportée sur cette version du système.
            Log.w(TAG, "Réglage inaccessible : ${intent.component ?: intent.action}", e)
            false
        }
    }

    private const val TAG = "Orbit"
}

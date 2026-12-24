package tech.hawkon.pinshift.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Relaunches the launcher activity in a fresh process after a short delay. */
fun restartApp(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    val pending = PendingIntent.getActivity(
        context,
        9071,
        launch,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val alarm = context.getSystemService(AlarmManager::class.java)
    if (alarm != null) {
        alarm.set(AlarmManager.RTC, System.currentTimeMillis() + 250L, pending)
        Runtime.getRuntime().exit(0)
    } else {
        context.startActivity(launch)
    }
}

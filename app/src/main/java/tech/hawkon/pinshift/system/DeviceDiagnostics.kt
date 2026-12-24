package tech.hawkon.pinshift.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.util.Locale

/** Read-only device checks and deep links used by onboarding, home and diagnostics. */
object DeviceDiagnostics {
    fun hasFineLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCoarseLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isMockLocationAllowed(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    Process.myUid(),
                    context.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Throwable) {
            false
        }
    }

    fun isProviderEnabled(context: Context, provider: String): Boolean {
        return try {
            val manager = context.getSystemService(LocationManager::class.java) ?: return false
            manager.isProviderEnabled(provider)
        } catch (_: Throwable) {
            false
        }
    }

    fun isGpsEnabled(context: Context): Boolean = isProviderEnabled(context, LocationManager.GPS_PROVIDER)

    fun isNetworkEnabled(context: Context): Boolean = isProviderEnabled(context, LocationManager.NETWORK_PROVIDER)

    fun isDeveloperOptionsEnabled(context: Context): Boolean = try {
        Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0,
        ) != 0
    } catch (_: Throwable) {
        false
    }

    @SuppressLint("MissingPermission")
    fun lastKnownLocation(context: Context, provider: String): Location? {
        if (!hasFineLocation(context) && !hasCoarseLocation(context)) return null
        return try {
            context.getSystemService(LocationManager::class.java)?.getLastKnownLocation(provider)
        } catch (_: Throwable) {
            null
        }
    }

    fun androidVersionLabel(): String =
        "Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）"

    fun signingSha1(context: Context): String? {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
                info.signingInfo?.apkContentsSigners?.toList().orEmpty()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.toList().orEmpty()
            }
            val digest = MessageDigest.getInstance("SHA-1")
            signatures.firstOrNull()?.let { signature ->
                digest.digest(signature.toByteArray())
                    .joinToString(":") { "%02X".format(Locale.US, it) }
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun openDeveloperOptions(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
                // Nothing else we can safely do; the caller keeps the dialog open.
            }
        }
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Throwable) {
                // Ignore; the caller reports the permission is still missing.
            }
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
        )
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            openAppSettings(context)
        }
    }

    fun openLocationSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            // Ignore: the diagnostics screen still shows the disabled state.
        }
    }

    fun openAppSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
            // Ignore: the caller keeps its explanation dialog available.
        }
    }
}

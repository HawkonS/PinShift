package tech.hawkon.pinshift.map

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.baidu.mapapi.CoordType
import com.baidu.mapapi.RequestAuthResultListener
import com.baidu.mapapi.SDKInitializer
import tech.hawkon.pinshift.core.model.AppSettings
import tech.hawkon.pinshift.core.model.GeoPoint

sealed interface BaiduAuthState {
    data object Unknown : BaiduAuthState
    data object Pending : BaiduAuthState
    data object Ok : BaiduAuthState
    data class Error(val code: Int, val message: String) : BaiduAuthState
}

data class MapViewportSnapshot(
    val center: GeoPoint,
    val zoom: Float,
)

/**
 * Process-wide Baidu SDK initialisation. The SDK must not be touched before the
 * user has accepted the user agreement (which includes the privacy terms), and
 * the privacy flag must be set before initialize(). The AK is supplied by the
 * user in-app and is never committed.
 */
object BaiduMapRuntime {
    private const val TAG = "PinShift/BaiduMap"

    var initializedKey: String? = null
        private set
    var initError: String? = null
        private set
    var authState: BaiduAuthState by mutableStateOf(BaiduAuthState.Unknown)
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private var authListenerRegistered = false

    /** Last camera position, kept across tab switches while this process lives. */
    var viewport: MapViewportSnapshot? = null
    var lastCenteredSelectionId: String? = null

    fun initializeIfPossible(context: Context, settings: AppSettings): Boolean {
        if (!settings.consentAccepted) return false
        val key = settings.baiduAk.trim()
        if (key.isEmpty()) return false
        if (isReady() && initializedKey == key) return true
        if (isReady()) {
            // A different AK cannot replace the one the SDK loaded in this
            // process; the UI asks the user to restart in that case.
            return false
        }
        return try {
            val appContext = context.applicationContext
            SDKInitializer.setAgreePrivacy(appContext, true)
            SDKInitializer.setApiKey(key)
            SDKInitializer.initialize(appContext)
            SDKInitializer.setCoordType(CoordType.BD09LL)
            authState = BaiduAuthState.Pending
            if (!authListenerRegistered) {
                authListenerRegistered = true
                SDKInitializer.addAuthResultListener(object : RequestAuthResultListener {
                    override fun onAuthResult(status: Int, message: String?) {
                        val next = if (status == 0) {
                            BaiduAuthState.Ok
                        } else {
                            BaiduAuthState.Error(
                                code = status,
                                message = message?.trim().orEmpty(),
                            )
                        }
                        mainHandler.post { authState = next }
                    }
                })
            }
            initializedKey = key
            initError = null
            true
        } catch (error: Throwable) {
            initError = error.message ?: error.javaClass.simpleName
            Log.e(TAG, "Baidu SDK initialization failed", error)
            false
        }
    }

    fun isReady(): Boolean = try {
        SDKInitializer.isInitialized()
    } catch (_: Throwable) {
        false
    }

    fun hasKeyMismatch(settings: AppSettings): Boolean {
        val loaded = initializedKey ?: return false
        return isReady() && loaded != settings.baiduAk.trim()
    }
}

package tech.hawkon.pinshift

import android.app.Application
import android.content.res.Configuration
import tech.hawkon.pinshift.core.model.MapProviderIds
import tech.hawkon.pinshift.data.AppStore
import tech.hawkon.pinshift.location.MockLocationRuntime
import tech.hawkon.pinshift.map.BaiduMapRuntime
import tech.hawkon.pinshift.overlay.FloatingOverlayController

class PinShiftApplication : Application() {
    lateinit var store: AppStore
        private set
    lateinit var runtime: MockLocationRuntime
        private set

    private var overlayInstance: FloatingOverlayController? = null
    val overlay: FloatingOverlayController
        get() = overlayInstance ?: FloatingOverlayController(this, runtime, store).also {
            overlayInstance = it
        }

    override fun onCreate() {
        super.onCreate()
        store = AppStore(this)
        runtime = MockLocationRuntime(this, store)
        runtime.cleanupPendingProvidersOnStartup()
        val settings = store.settings.value
        if (settings.consentAccepted && settings.mapProviderId == MapProviderIds.BAIDU && settings.baiduAk.isNotBlank()) {
            BaiduMapRuntime.initializeIfPossible(this, settings)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayInstance?.onConfigurationChanged()
    }

    override fun onTerminate() {
        overlayInstance?.destroy()
        overlayInstance = null
        super.onTerminate()
    }
}

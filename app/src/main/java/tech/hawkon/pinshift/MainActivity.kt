package tech.hawkon.pinshift

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tech.hawkon.pinshift.ui.PinShiftRoot
import tech.hawkon.pinshift.ui.theme.PinShiftTheme

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        (application as PinShiftApplication).runtime.retryPendingProviderCleanup()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PinShiftApplication
        setContent {
            val settings by app.store.settings.collectAsStateWithLifecycle()
            PinShiftTheme(preference = settings.theme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    PinShiftRoot(app)
                }
            }
        }
    }
}

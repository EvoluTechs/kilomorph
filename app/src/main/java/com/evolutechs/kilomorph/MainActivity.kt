package com.evolutechs.kilomorph

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.evolutechs.kilomorph.data.RunNotifier
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Sounds
import com.evolutechs.kilomorph.data.StravaSync
import com.evolutechs.kilomorph.ui.KilomorphApp
import com.evolutechs.kilomorph.ui.theme.KilomorphTheme
import com.evolutechs.kilomorph.widget.KilomorphWidget

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState
    /** Accès aux notifications (Android 13+), demandé dès le premier lancement. */
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) state.setNotifications(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(0xFF0B161C.toInt()),
        )
        state = AppState(applicationContext)
        Sounds.init(applicationContext)
        com.evolutechs.kilomorph.gl.ShopModels.init(applicationContext)
        state.handleIntent(intent)
        if (android.os.Build.VERSION.SDK_INT >= 33 && RunNotifier.needsPermission(this) && state.firstNotificationAsk()) {
            askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            KilomorphTheme { KilomorphApp(state) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        state.reload()
        state.handleIntent(intent)
    }

    override fun onPause() {
        super.onPause()
        state.syncProgress()
        KilomorphWidget.refresh(this)
        Sounds.setForeground(false)
    }

    override fun onResume() {
        super.onResume()
        Sounds.setForeground(true)
        // Ce que la vérification de fond a trouvé, puis une vérification si la dernière date un peu.
        state.reload()
        state.syncPlayer()
        if (state.real) {
            StravaSync.schedule(applicationContext)
            state.syncStrava()
            state.refreshBonus()
            state.syncProgress()
        }
    }
}

package com.evolutechs.kilomorph.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.RunNotifier

/**
 * Mode démo : « Détection +10 km » simule une nouvelle course détectée sur Strava.
 * Demande l'autorisation des notifications (Android 13+) la première fois.
 */
@Composable
fun DemoRunButton(state: AppState, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        state.detectDemoRun(ctx)
    }
    Column(modifier) {
        PrimaryButton("Détection +10 km", Modifier.fillMaxWidth()) {
            if (state.notificationsOn && Build.VERSION.SDK_INT >= 33 && RunNotifier.needsPermission(ctx)) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                state.detectDemoRun(ctx)
            }
        }
        Text(
            "Mode démo : simule une nouvelle course Strava de 10 km. Touche la notification pour voir ton compagnon avancer sur le chemin.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

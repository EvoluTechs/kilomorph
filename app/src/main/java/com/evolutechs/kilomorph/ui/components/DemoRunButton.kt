package com.evolutechs.kilomorph.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.ui.theme.Km
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.RunNotifier

/**
 * Profil seulement. Strava relié : synchronisation. GOD mode (ou vérification sur émulateur) : en
 * plus, « Générer une course » ajoute une course de test, toujours marquée comme générée.
 * Demande l'autorisation des notifications (Android 13+) la première fois.
 */
@Composable
fun DemoRunButton(state: AppState, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        state.detectDemoRun(ctx)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.real) StravaSyncButton(state, Modifier.fillMaxWidth())
        if (state.godMode || !state.real) {
            PrimaryButton("Générer une course (+10 km)", Modifier.fillMaxWidth(), color = Km.Orange) {
                if (state.notificationsOn && Build.VERSION.SDK_INT >= 33 && RunNotifier.needsPermission(ctx)) {
                    ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    state.detectDemoRun(ctx)
                }
            }
            Text(
                "GOD mode : course de test générée par l’app, jamais présentée comme une sortie Strava. Touche la notification pour la balade, ou « Revoir ma dernière course ».",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Avec Strava relié : synchronisation à la demande (sinon toutes les 30 minutes environ). */
@Composable
fun StravaSyncButton(state: AppState, modifier: Modifier = Modifier) {
    Column(modifier) {
        PrimaryButton(if (state.stravaBusy) "Synchronisation…" else "Synchroniser Strava", Modifier.fillMaxWidth()) {
            state.syncStrava(manual = true)
        }
        val last = state.stravaLastSync
        Text(
            state.stravaMessage ?: if (last > 0) {
                "Dernière vérification : " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE).format(java.util.Date(last)) +
                    ". Tes nouvelles sorties arrivent toutes seules, avec une notification."
            } else {
                "Tes nouvelles sorties arrivent toutes seules, avec une notification."
            },
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

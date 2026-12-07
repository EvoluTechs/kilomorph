package com.evolutechs.kilomorph.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.BuildConfig
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Demo
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.Strava
import com.evolutechs.kilomorph.data.StravaStatus
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.BadgesGrid
import com.evolutechs.kilomorph.ui.components.DemoRunButton
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun ProfileScreen(state: AppState) {
    val species = state.species ?: return
    val ctx = LocalContext.current

    ScreenColumn {
        ScreenHeader("Profil")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Companion3D(species, state.stage, 96.dp)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Km.Glass).padding(12.dp)) {
                Text(species.label, style = MaterialTheme.typography.titleLarge)
                Text("Niveau ${state.level} · ${Fmt.km(state.totalKm)}", style = MaterialTheme.typography.bodySmall)
                Text("Série de ${Demo.streakWeeks} semaines", style = MaterialTheme.typography.bodySmall)
            }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            BadgesGrid(state.stats)
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Connexion Strava", style = MaterialTheme.typography.titleMedium)
            val status = when (state.strava) {
                StravaStatus.AUTHORIZED -> "Compte Strava autorisé. L’import des sorties arrivera avec le serveur Kilomorph."
                else -> "Mode démo : les chiffres affichés sont des exemples."
            }
            Text(status, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize))
            if (state.strava != StravaStatus.AUTHORIZED) {
                if (Strava.configured) {
                    PrimaryButton("Se connecter avec Strava", color = Km.Strava, textColor = Km.Text) {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Strava.authorizeUri()))
                    }
                } else {
                    Text("L’appli développeur Strava n’est pas encore créée. Étapes :", style = MaterialTheme.typography.titleSmall)
                    Strava.setupSteps.forEachIndexed { i, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(Km.LimeDark), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelSmall.copy(color = Km.Lime))
                            }
                            Text(step, style = MaterialTheme.typography.bodySmall.copy(color = Km.Text), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Mode de jeu", style = MaterialTheme.typography.titleMedium)
            Text(
                if (state.performanceMode) "Performance : ligues par division, défis d’allure, records."
                else "Découverte : objectifs doux, duels en % de ton objectif.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlineButton("Passer en mode ${if (state.performanceMode) "Découverte" else "Performance"}") { state.togglePerformance() }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Nouvelle course", style = MaterialTheme.typography.titleMedium)
            DemoRunButton(state, Modifier.fillMaxWidth())
            state.kmToNextStage?.let { need ->
                OutlineButton("Simuler une évolution (course de ${Fmt.km(kotlin.math.ceil((need + 0.5) * 10.0) / 10.0)})") {
                    state.detectDemoEvolution(ctx)
                }
            }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Recommencer", style = MaterialTheme.typography.titleMedium)
            Text("Choisir un autre compagnon et refaire l’accueil (version de test).", style = MaterialTheme.typography.bodySmall)
            OutlineButton("Recommencer l’accueil") { state.restart() }
        }

        Text(
            "Kilomorph ${BuildConfig.VERSION_NAME} · version de test",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        )
    }
}

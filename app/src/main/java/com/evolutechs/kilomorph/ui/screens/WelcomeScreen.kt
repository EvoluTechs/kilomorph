package com.evolutechs.kilomorph.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.gl.Look
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.ConfettiLayer
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.buzz
import com.evolutechs.kilomorph.ui.components.rememberConfetti
import com.evolutechs.kilomorph.ui.theme.Km
import kotlinx.coroutines.delay

/** Plein écran : le compagnon de saison qu'on vient de gagner arrive sur l'île et fait la fête. */
@Composable
fun WelcomeScreen(companion: Species, look: Look, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val view = LocalView.current
    val confetti = rememberConfetti(companion)
    var cheer by remember { mutableIntStateOf(0) }
    LaunchedEffect(companion) {
        delay(700) // le modèle 3D se charge
        view.buzz(true)
        cheer++
        confetti.burst(0.2f, 0.55f, angleDeg = -70f)
        confetti.burst(0.8f, 0.55f, angleDeg = -110f)
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Km.Bg)
            .background(Brush.verticalGradient(listOf(companion.accent.copy(alpha = 0.45f), companion.accent.copy(alpha = 0.06f))))
            // Les touchers ne traversent pas vers l'onglet du dessous.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
            val scene = maxWidth.coerceAtMost(maxHeight * 0.5f)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Text("Compagnon de saison · ${companion.element}", style = MaterialTheme.typography.titleSmall.copy(color = companion.accent), textAlign = TextAlign.Center)
                Text("${companion.label} te rejoint !", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Companion3D(companion, scene, mood = Expression.JOIE, look = look, cheer = cheer)
                Text(companion.description, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Text(
                    "La route est finie, bravo : ce compagnon est à toi pour toujours.",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
                PrimaryButton("Courir avec ${companion.label}", onClick = onClose)
            }
        }
        ConfettiLayer(confetti)
    }
}

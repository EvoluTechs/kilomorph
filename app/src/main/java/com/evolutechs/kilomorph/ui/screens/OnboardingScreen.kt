package com.evolutechs.kilomorph.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.data.Strava
import com.evolutechs.kilomorph.data.StravaStatus
import com.evolutechs.kilomorph.gl.Expression
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.CompanionStill
import com.evolutechs.kilomorph.ui.components.Icons
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.PseudoField
import com.evolutechs.kilomorph.ui.components.LocalDaySky
import com.evolutechs.kilomorph.ui.theme.Km

/** Accueil en 3 étapes : pseudo, choix du compagnon, puis connexion Strava (ou démo). */
@Composable
fun OnboardingScreen(state: AppState, scroll: ScrollState) {
    val ctx = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            buildAnnotatedString {
                append("kilo")
                withStyle(SpanStyle(color = Km.Lime)) { append("morph") }
            },
            style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize * 0.9f),
            modifier = Modifier.skyPlate(),
        )

        if (state.pseudo == null) {
            Spacer(Modifier.height(90.dp))
            Column(Modifier.skyPlate(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Étape 1 sur 3", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                Text("Choisis ton pseudo", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "C’est ton nom de joueur : tes amis te trouvent avec. Un code #XXXX est ajouté pour qu’il soit unique (ex. Yannick#7K2Q).",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Km.Muted),
                )
            }
            PseudoField(state, "Continuer")
            // Réinstallation : la connexion Strava rend la progression sauvegardée, pseudo compris.
            if (state.strava == StravaStatus.NONE && Strava.configured) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Km.Card).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Déjà joueur ?", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Reconnecte-toi avec Strava pour retrouver ton pseudo, ton compagnon et ta progression.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = Km.Muted),
                    )
                    com.evolutechs.kilomorph.ui.components.StravaConnectButton(state.stravaBusy) {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Strava.authorizeUri()))
                    }
                }
            }
            state.stravaMessage?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium.copy(color = Km.Lime), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        } else if (state.onboardingStep == 0 || state.species == null) {
            Spacer(Modifier.height(60.dp))
            Column(Modifier.skyPlate(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bienvenue ${state.handle} !", style = MaterialTheme.typography.titleMedium.copy(color = Km.Lime))
                Text("Étape 2 sur 3", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                Text("Choisis ton compagnon", style = MaterialTheme.typography.headlineLarge)
                Text("Sa forme suit tes courses : distance, dénivelé et allure. Tu pourras en changer plus tard, et adopter d’autres compagnons dans la boutique.", style = MaterialTheme.typography.bodyLarge.copy(color = Km.Muted))
            }
            Species.entries.filter { it.free }.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sp ->
                        val sel = state.species == sp
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .border(2.dp, if (sel) Km.Lime else Color.Transparent, RoundedCornerShape(18.dp))
                                .background(if (sel) Km.Selected else Km.Card)
                                .selectable(selected = sel, role = Role.RadioButton) { state.chooseSpecies(sp) }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CompanionStill(sp, bob = sel, modifier = Modifier.size(120.dp))
                            Text(sp.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                            Text(sp.element, style = MaterialTheme.typography.labelMedium.copy(color = sp.accent))
                        }
                    }
                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            PrimaryButton(if (state.species == null) "Choisis un compagnon" else "Continuer avec ${state.species!!.label}") {
                if (state.species != null) state.onboardingStep = 1
            }
        } else {
            val sp = state.species!!
            Row(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalArrangement = Arrangement.Center) {
                Companion3D(sp, 150.dp, mood = Expression.JOIE)
            }
            Column(Modifier.skyPlate(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Étape 3 sur 3", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                Text("${sp.label} attend tes kilomètres", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Relie ton compte Strava : chaque sortie terminée fait bouger ses jauges de forme (km, dénivelé, allure).",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Km.Muted),
                )
            }
            Info(null, "100", "XP par km de course, 50 par km de marche ou de rando")
            Info(Icons.Lock, null, "Lecture seule de tes activités. Rien n’est publié sur Strava.")
            Info(Icons.Target, null, "Les saisies manuelles ne comptent pas : seules les sorties enregistrées font progresser.")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.stravaMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium.copy(color = Km.Lime), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (Strava.configured) {
                    com.evolutechs.kilomorph.ui.components.StravaConnectButton(state.stravaBusy) {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Strava.authorizeUri()))
                    }
                    Text(
                        "Kilomorph a besoin de ton compte Strava : tes sorties sont la seule source de progression.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        "La connexion Strava n’est pas encore configurée dans cette version.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { state.onboardingStep = 0 },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Changer de compagnon", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** De jour, plaque foncée derrière les textes posés sur le ciel clair. */
@Composable
private fun Modifier.skyPlate(): Modifier =
    if (LocalDaySky.current) clip(RoundedCornerShape(18.dp)).background(Km.Glass).padding(horizontal = 14.dp, vertical = 10.dp) else this

@Composable
private fun Info(icon: ImageVector?, badge: String?, text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Km.Card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Km.Lime, modifier = Modifier.size(34.dp))
        } else {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Km.LimeDark), contentAlignment = Alignment.Center) {
                Text(badge ?: "", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
            }
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

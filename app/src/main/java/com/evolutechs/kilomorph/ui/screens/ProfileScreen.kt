package com.evolutechs.kilomorph.ui.screens

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import com.evolutechs.kilomorph.data.RunNotifier
import android.content.Intent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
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
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.data.Guide
import com.evolutechs.kilomorph.data.Strava
import com.evolutechs.kilomorph.data.StravaStatus
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.BadgesGrid
import com.evolutechs.kilomorph.ui.components.DemoRunButton
import com.evolutechs.kilomorph.ui.components.KmCard
import com.evolutechs.kilomorph.ui.components.OutlineButton
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.PromoCodeCard
import com.evolutechs.kilomorph.ui.components.PseudoCard
import com.evolutechs.kilomorph.ui.components.ReferralCard
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.theme.Km
import com.evolutechs.kilomorph.widget.KilomorphWidget

@Composable
fun ProfileScreen(state: AppState, scroll: ScrollState) {
    val species = state.species ?: return
    val ctx = LocalContext.current

    ScreenColumn(scroll) {
        ScreenHeader("Profil")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Companion3D(species, 96.dp, look = state.look)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Km.Glass).padding(12.dp)) {
                Text(species.label, style = MaterialTheme.typography.titleLarge)
                Text("Niveau ${state.level} · ${Fmt.km(state.totalKm)}", style = MaterialTheme.typography.bodySmall)
                Text("Série de ${state.streakWeeks} semaine${if (state.streakWeeks > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall)
            }
        }

        PseudoCard(state)
        PromoCodeCard(state)
        ReferralCard(state)

        RecordsCard(state)
        RecentRunsCard(state)

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            BadgesGrid(state.stats)
        }

        WidgetCard()
        NotificationsCard(state)
        SoundCard()

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Connexion Strava", style = MaterialTheme.typography.titleMedium)
            val status = when (state.strava) {
                StravaStatus.AUTHORIZED ->
                    "Relié" + (if (state.stravaName.isNotBlank()) " au compte de ${state.stravaName}" else "") +
                        " : ${state.stravaRuns.size} sortie(s) comptée(s). Lecture seule, rien n’est publié sur Strava."
                else -> "Mode démo : les chiffres affichés sont des exemples."
            }
            Text(status, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize))
            if (state.strava == StravaStatus.AUTHORIZED) {
                com.evolutechs.kilomorph.ui.components.PoweredByStrava()
                var confirmOff by remember { mutableStateOf(false) }
                OutlineButton(if (confirmOff) "Confirmer : débrancher Strava" else "Débrancher Strava") {
                    if (confirmOff) state.disconnectStrava() else confirmOff = true
                }
            } else {
                state.stravaMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(color = Km.Lime)) }
                if (Strava.configured) {
                    com.evolutechs.kilomorph.ui.components.StravaConnectButton(state.stravaBusy) {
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
            Text(if (state.godMode) "Mes sorties Strava · GOD mode" else "Mes sorties Strava", style = MaterialTheme.typography.titleMedium)
            if (state.canReplay) OutlineButton("Revoir ma dernière course", Modifier.fillMaxWidth()) { state.replayLastRun() }
            DemoRunButton(state, Modifier.fillMaxWidth())
            if (state.godMode) OutlineButton("Désactiver le GOD mode") { state.setGod(false) }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Un peu perdu ?", style = MaterialTheme.typography.titleMedium)
            Text("${species.label} te refait faire le tour de l’appli, en ${Guide.entries.size} étapes.", style = MaterialTheme.typography.bodySmall)
            OutlineButton("Revoir le guide") { state.showGuide(Guide.entries.first()) }
        }

        KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
            Text("Recommencer", style = MaterialTheme.typography.titleMedium)
            Text(
                "Repartir de zéro : ton compagnon, tes éclats, tes objets et ta sauvegarde sont effacés. Ton pseudo reste.",
                style = MaterialTheme.typography.bodySmall,
            )
            var confirmRestart by remember { mutableStateOf(false) }
            OutlineButton(if (confirmRestart) "Confirmer : tout effacer" else "Recommencer l’accueil") {
                if (confirmRestart) state.restart() else confirmRestart = true
            }
        }

        Text(
            "Politique de confidentialité",
            style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime, fontWeight = FontWeight.Bold),
            modifier = Modifier.clickable(role = Role.Button) {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Strava.PRIVACY_URL)))
            },
        )
        Text(
            "Kilomorph ${BuildConfig.VERSION_NAME} · version de test",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        )
    }
}

/** Records personnels : plus longue sortie, meilleur D+, meilleure allure ; remise à zéro en deux appuis. */
@Composable
private fun RecordsCard(state: AppState) {
    var confirm by remember { mutableStateOf(false) }
    val r = state.records
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Text("Mes records", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecordTile("Plus longue sortie", r.km?.let { Fmt.km(it) } ?: "—", Modifier.weight(1f))
            RecordTile("Meilleur D+", r.elevation?.let { "${Fmt.int(it)} m" } ?: "—", Modifier.weight(1f))
            RecordTile("Meilleure allure", r.paceSec?.let { Fmt.pace(it) } ?: "—", Modifier.weight(1f))
        }
        Text("Gardés d’une course à l’autre ; chaque nouvelle sortie peut les battre.", style = MaterialTheme.typography.bodySmall)
        if (!confirm) {
            OutlineButton("Réinitialiser mes records") { confirm = true }
        } else {
            Text("Remettre les 3 records à zéro ? Tes courses et tes jauges ne changent pas.", style = MaterialTheme.typography.bodySmall.copy(color = Km.Text))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("Annuler", Modifier.weight(1f)) { confirm = false }
                PrimaryButton("Remettre à zéro", Modifier.weight(1f)) { state.resetRecords(); confirm = false }
            }
        }
    }
}

@Composable
private fun RecordTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Km.Bg).padding(10.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = Km.Muted), maxLines = 2)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(color = Km.Lime))
    }
}

/** Réglage des notifications « nouvelle course » ; redemande l'accès au téléphone si besoin. */
@Composable
private fun NotificationsCard(state: AppState) {
    val ctx = LocalContext.current
    val openSettings = {
        ctx.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        state.setNotifications(granted)
        if (!granted) openSettings()
    }
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Notifications", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.notificationsOn) "Une notification à chaque nouvelle course détectée." else "Coupées : la balade s’ouvre quand tu reviens dans l’app.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = state.notificationsOn,
                onCheckedChange = { on ->
                    when {
                        !on -> state.setNotifications(false)
                        Build.VERSION.SDK_INT >= 33 && RunNotifier.needsPermission(ctx) -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                        !NotificationManagerCompat.from(ctx).areNotificationsEnabled() -> { state.setNotifications(true); openSettings() }
                        else -> state.setNotifications(true)
                    }
                },
                colors = SwitchDefaults.colors(checkedThumbColor = Km.Bg, checkedTrackColor = Km.Lime),
            )
        }
    }
}

/** Ajout du widget à l'écran d'accueil du téléphone, si son lanceur le permet. */
@Composable
private fun WidgetCard() {
    val ctx = LocalContext.current
    val canPin = remember { KilomorphWidget.canPin(ctx) }
    if (!canPin) return
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Text("Widget", style = MaterialTheme.typography.titleMedium)
        Text(
            "Ton compagnon sur son île et l’avancement de ton défi, sur l’écran d’accueil de ton téléphone.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlineButton("Ajouter le widget") { KilomorphWidget.pin(ctx) }
    }
}

/** Musique d'accueil, ambiance des biomes et bruit de pas : un seul interrupteur. */
@Composable
private fun SoundCard() {
    var on by remember { mutableStateOf(com.evolutechs.kilomorph.data.Sounds.enabled) }
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Musique et sons", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (on) "Musique d’accueil, sons de la nature et bruit de pas pendant la balade." else "Coupés.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = on,
                onCheckedChange = { on = it; com.evolutechs.kilomorph.data.Sounds.setEnabled(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = Km.Bg, checkedTrackColor = Km.Lime),
            )
        }
    }
}

/** Récap des dernières sorties intégrées : 5 visibles, les autres sur demande. */
@Composable
private fun RecentRunsCard(state: AppState) {
    val ctx = LocalContext.current
    val runs = state.recentRuns
    var all by remember { mutableStateOf(false) }
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mes dernières sorties", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                if (state.real) "${state.stravaRuns.size} comptée${if (state.stravaRuns.size > 1) "s" else ""}" else "démo",
                style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime),
            )
        }
        if (runs.isEmpty()) {
            Text("Aucune sortie pour l’instant : ta prochaine course apparaîtra ici.", style = MaterialTheme.typography.bodySmall)
        }
        runs.take(if (all) runs.size else 5).forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Km.Bg).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    val details = buildList {
                        add(Fmt.km(r.km))
                        r.elevation?.let { add("${Fmt.int(it)} m D+") }
                        r.paceSec?.let { add(Fmt.pace(it)) }
                    }.joinToString(" · ")
                    Text("${r.whenLabel} · $details", style = MaterialTheme.typography.bodySmall)
                    when {
                        r.manual -> Text("Saisie manuelle : ne compte pas", style = MaterialTheme.typography.labelSmall.copy(color = Km.Muted))
                        r.half -> Text("Marche ou rando : XP à 50 %", style = MaterialTheme.typography.labelSmall.copy(color = Km.Muted))
                    }
                    r.stravaId?.let { id ->
                        Text(
                            "View on Strava",
                            style = MaterialTheme.typography.labelMedium.copy(color = Km.Strava, fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(top = 2.dp).clickable(role = Role.Button) {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.strava.com/activities/$id")))
                            },
                        )
                    }
                }
                Text("+${Fmt.int(r.xp)} XP", style = MaterialTheme.typography.titleSmall.copy(color = Km.Lime, fontWeight = FontWeight.Bold))
            }
        }
        if (runs.size > 5) {
            OutlineButton(if (all) "Voir moins" else "Voir les ${runs.size} sorties") { all = !all }
        }
        if (state.real) com.evolutechs.kilomorph.ui.components.PoweredByStrava()
    }
}

package com.evolutechs.kilomorph.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.ui.theme.Km

/** Champ « code promo » (ou code d'un parrain) : les éclats sont crédités après validation par le serveur. */
@Composable
fun PromoCodeCard(state: AppState, modifier: Modifier = Modifier) {
    var code by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        state.redeemCode(code)
    }
    // Code accepté : on vide le champ.
    LaunchedEffect(state.bonusMessage) { if (state.bonusMessage?.second == true) code = "" }

    KmCard(modifier.fillMaxWidth(), radius = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Shard, contentDescription = null, tint = Km.Lime, modifier = Modifier.size(18.dp))
            Text("Code promo", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "Un code promo ou le code d’un ami qui te parraine : les éclats sont ajoutés tout de suite.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = code,
            onValueChange = { v -> code = v.filter { it.isLetterOrDigit() || it == '-' || it == '!' }.take(32).uppercase() },
            singleLine = true,
            enabled = !state.bonusBusy,
            placeholder = { Text("Ex. BIENVENUE", color = Km.Muted) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            textStyle = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Km.Lime, unfocusedBorderColor = Km.Line2, cursorColor = Km.Lime,
                focusedTextColor = Km.Text, unfocusedTextColor = Km.Text, disabledTextColor = Km.Muted,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        PrimaryButton(if (state.bonusBusy) "Vérification…" else "Valider le code") { if (code.isNotBlank()) submit() }
        state.bonusMessage?.let { (text, ok) ->
            Text(text, style = MaterialTheme.typography.bodySmall.copy(color = if (ok) Km.Lime else Km.Orange, fontWeight = FontWeight.Medium))
        }
        if (!state.bonusReady) {
            Text("Les codes demandent un compte Strava relié (plus bas dans le Profil).", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Parrainage : le code personnel à partager, les filleuls et les éclats gagnés. */
@Composable
fun ReferralCard(state: AppState, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    LaunchedEffect(state.bonusReady) { state.refreshBonus() }
    val ref = state.referral
    val code = ref?.code ?: state.savedReferralCode
    val each = ref?.rewardReferrer ?: 300
    KmCard(modifier.fillMaxWidth(), radius = 16.dp) {
        Text("Parraine tes amis", style = MaterialTheme.typography.titleMedium)
        Text(
            "Ton ami entre ton code dans les ${ref?.days ?: 30} jours après sa première connexion Strava : " +
                "il reçoit ${ref?.rewardReferee ?: 300} éclats et toi $each éclats.",
            style = MaterialTheme.typography.bodySmall,
        )
        when {
            !state.bonusReady ->
                Text("Relie ton compte Strava pour obtenir ton code de parrainage.", style = MaterialTheme.typography.bodySmall.copy(color = Km.Text))
            code == null ->
                OutlineButton(if (state.bonusBusy) "Chargement…" else "Afficher mon code") { state.refreshBonus(force = true) }
            else -> {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Km.Bg)
                        .clickable(role = Role.Button) { copy(ctx, code) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Mon code", style = MaterialTheme.typography.labelSmall.copy(color = Km.Muted))
                        Text(code, style = MaterialTheme.typography.headlineSmall.copy(color = Km.Lime, letterSpacing = 3.sp))
                    }
                    Text("Copier", style = MaterialTheme.typography.labelMedium.copy(color = Km.Muted))
                }
                PrimaryButton("Partager mon code") { share(ctx, code, ref?.rewardReferee ?: 300) }
                ref?.let {
                    val n = it.count
                    Text(
                        when (n) {
                            0 -> "Pas encore de filleul."
                            1 -> "1 ami parrainé · ${fmt(each)} éclats gagnés."
                            else -> "$n amis parrainés · ${fmt(n.coerceAtMost(it.max) * each)} éclats gagnés."
                        } + if (n >= it.max) " Maximum de ${it.max} filleuls récompensés atteint." else "",
                        style = MaterialTheme.typography.bodySmall.copy(color = Km.Text),
                    )
                }
            }
        }
    }
}

private fun fmt(n: Int) = com.evolutechs.kilomorph.data.Fmt.int(n)

private fun copy(ctx: Context, code: String) {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Code Kilomorph", code))
    Toast.makeText(ctx, "Code copié", Toast.LENGTH_SHORT).show()
}

/** Fiche Google Play de Kilomorph : le lien que portent tous les partages (parrainage, photo du studio). */
const val DOWNLOAD_URL = "https://play.google.com/store/apps/details?id=com.evolutechs.kilomorph"

private fun share(ctx: Context, code: String, reward: Int) {
    val text = "Viens courir avec moi sur Kilomorph : tes sorties Strava font évoluer ton compagnon 3D ! " +
        "Entre mon code $code dans Profil › Code promo et reçois $reward éclats.\n" +
        "Télécharge l’app sur Google Play : $DOWNLOAD_URL"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, "Partager mon code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

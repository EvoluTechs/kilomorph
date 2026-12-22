package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.AppState
import com.evolutechs.kilomorph.data.Player
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
private fun kmFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Km.Lime, unfocusedBorderColor = Km.Line2, cursorColor = Km.Lime,
    focusedTextColor = Km.Text, unfocusedTextColor = Km.Text, disabledTextColor = Km.Muted,
)

/** Saisie du pseudo (installation, Profil, Amis). [onSaved] reçoit true si le serveur a donné le code. */
@Composable
fun PseudoField(state: AppState, button: String, onSaved: (Boolean) -> Unit = {}) {
    var text by rememberSaveable { mutableStateOf(state.pseudo ?: "") }
    val focus = LocalFocusManager.current
    val submit = { focus.clearFocus(); state.choosePseudo(text, onSaved) }
    OutlinedTextField(
        value = text,
        onValueChange = { v -> text = v.filter { it.isLetterOrDigit() || it in "_.-" }.take(16) },
        singleLine = true,
        enabled = !state.socialBusy,
        placeholder = { Text("Ton pseudo", color = Km.Muted) },
        supportingText = { Text("3 à 16 lettres ou chiffres. Un code #XXXX est ajouté pour te rendre unique.", color = Km.Muted) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        textStyle = MaterialTheme.typography.titleMedium,
        colors = kmFieldColors(),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    PrimaryButton(if (state.socialBusy) "Enregistrement…" else button) { if (!state.socialBusy) submit() }
    state.socialMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(color = Km.Orange)) }
}

/** Mon pseudo#code, ou la saisie du pseudo s'il manque. */
@Composable
fun PseudoCard(state: AppState, modifier: Modifier = Modifier) {
    var editing by rememberSaveable { mutableStateOf(false) }
    KmCard(modifier.fillMaxWidth(), radius = 16.dp) {
        Text("Mon pseudo", style = MaterialTheme.typography.titleMedium)
        val p = state.pseudo
        if (p == null || editing) {
            if (p == null) Text("Choisis un pseudo : tes amis te trouveront avec.", style = MaterialTheme.typography.bodySmall)
            PseudoField(state, if (p == null) "Valider mon pseudo" else "Changer de pseudo") { ok -> if (ok) editing = false }
            if (editing) OutlineButton("Annuler") { editing = false }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p, style = MaterialTheme.typography.headlineSmall.copy(color = Km.Text))
                Text(
                    state.playerTag?.let { "#$it" } ?: " #…",
                    style = MaterialTheme.typography.headlineSmall.copy(color = Km.Lime),
                    modifier = Modifier.weight(1f),
                )
                OutlineButton("Modifier") { editing = true }
            }
            if (state.playerTag == null) {
                Text(
                    state.socialMessage ?: "Ton code #XXXX sera attribué dès que le serveur répondra.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** Défis › Amis : barre de recherche, résultats, liste d'amis. Pseudo, code et compagnon seulement. */
@Composable
fun FriendsSearch(state: AppState) {
    var q by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(state.playerTag) { state.loadFriends() }
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        Text("Trouver des amis", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = q,
            onValueChange = { v -> q = v.take(24); state.searchPlayers(q) },
            singleLine = true,
            placeholder = { Text("Rechercher un pseudo ou pseudo#code", color = Km.Muted) },
            leadingIcon = { androidx.compose.material3.Icon(Icons.Search, contentDescription = null, tint = Km.Muted) },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            colors = kmFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        val results = state.searchResults
        when {
            q.trim().length < 2 -> Text("Tape au moins 2 lettres. Ton pseudo : ${state.handle ?: "—"}", style = MaterialTheme.typography.bodySmall)
            results == null -> Text("Recherche…", style = MaterialTheme.typography.bodySmall)
            results.isEmpty() -> Text("Aucun joueur trouvé.", style = MaterialTheme.typography.bodySmall)
            else -> results.forEach { PlayerRow(state, it) }
        }
        state.socialMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(color = Km.Lime)) }
    }
    KmCard(Modifier.fillMaxWidth(), radius = 16.dp) {
        val list = state.friends
        Text("Mes amis${list?.let { " (${it.size})" } ?: ""}", style = MaterialTheme.typography.titleMedium)
        when {
            list == null -> Text("Chargement…", style = MaterialTheme.typography.bodySmall)
            list.isEmpty() -> Text("Pas encore d’ami : cherche leur pseudo ci-dessus.", style = MaterialTheme.typography.bodySmall)
            else -> list.forEach { PlayerRow(state, it) }
        }
    }
}

@Composable
private fun PlayerRow(state: AppState, p: Player) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Km.Bg).padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        p.species?.let { CompanionStill(it, bob = false, modifier = Modifier.size(44.dp)) }
        Column(Modifier.weight(1f)) {
            Row {
                Text(p.pseudo, style = MaterialTheme.typography.titleSmall)
                Text("#${p.tag}", style = MaterialTheme.typography.titleSmall.copy(color = Km.Lime))
            }
            p.species?.let { Text(it.label, style = MaterialTheme.typography.bodySmall) }
        }
        if (p.friend) OutlineButton("Retirer") { state.setFriend(p, false) }
        else OutlineButton("+ Ajouter") { state.setFriend(p, true) }
    }
}

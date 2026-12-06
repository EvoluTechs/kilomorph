package com.evolutechs.kilomorph.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.data.Demo
import com.evolutechs.kilomorph.data.Fmt
import com.evolutechs.kilomorph.ui.components.Companion3D
import com.evolutechs.kilomorph.ui.components.PrimaryButton
import com.evolutechs.kilomorph.ui.components.ScreenHeader
import com.evolutechs.kilomorph.ui.components.ShardBadge
import com.evolutechs.kilomorph.ui.theme.Km

@Composable
fun ShopScreen() {
    var yearly by remember { mutableStateOf(true) }
    val ctx = LocalContext.current
    val soon = { Toast.makeText(ctx, "Paiements pas encore activés dans cette version de test.", Toast.LENGTH_SHORT).show() }

    ScreenColumn {
        ScreenHeader("Boutique") { ShardBadge("${Fmt.int(Demo.shards)} éclats") }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, Color(0xFF4B5E1C), RoundedCornerShape(20.dp))
                .background(Color(0xF0142418))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Saison Hiver · 8 semaines", style = MaterialTheme.typography.labelMedium.copy(color = Km.Lime))
                Text("Passe de saison", style = MaterialTheme.typography.titleLarge)
                Text(
                    "+20 % d’XP sur chaque km couru et la piste premium : 20 paliers de plus que les 10 gratuits.",
                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFC2CBB4), fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Plan("4,99 €/mois", "Sans engagement", !yearly, Modifier.weight(1f)) { yearly = false }
                Plan("34,99 €/an", "Soit 2,92 €/mois", yearly, Modifier.weight(1f)) { yearly = true }
            }
            PrimaryButton("S’abonner · ${if (yearly) "34,99 €/an" else "4,99 €/mois"}", onClick = soon)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Progression du Passe", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("1 palier = 10 km", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Demo.tiers.forEach { t ->
                    val done = t.n <= Demo.passTier
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${t.n}", style = MaterialTheme.typography.labelSmall.copy(color = if (done) Km.Lime else Km.Muted), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Tier(t.free, if (done) Color(0xFF2F3A20) else Km.Card, Km.Text)
                        Tier(t.premium, if (done) Color(0xFF4B5E1C) else Color(0xFF1A2E35), if (done) Km.Text else Color(0xFFC2CBB4))
                    }
                }
            }
            Text("Ligne du haut gratuite, ligne du bas avec le Passe", style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Cosmétiques", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Demo.shop.forEach { item ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Km.Card)
                            .selectable(selected = false, role = Role.Button, onClick = soon)
                            .padding(top = 6.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Companion3D(item.species, item.stage, 64.dp, spin = false, island = false)
                        Text(item.name, style = MaterialTheme.typography.labelSmall)
                        Text("${item.price}", style = MaterialTheme.typography.labelSmall.copy(color = Km.Lime))
                    }
                }
            }
        }
    }
}

@Composable
private fun Plan(price: String, note: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(2.dp, if (selected) Km.Lime else Km.Line2, RoundedCornerShape(12.dp))
            .background(Km.Bg)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(price, style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize))
        Text(note, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize))
    }
}

@Composable
private fun Tier(text: String, bg: Color, fg: Color) {
    Box(
        Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(8.dp)).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(color = fg, fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.9f), textAlign = TextAlign.Center)
    }
}

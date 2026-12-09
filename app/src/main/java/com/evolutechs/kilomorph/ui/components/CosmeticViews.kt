package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.evolutechs.kilomorph.data.Cosmetic
import com.evolutechs.kilomorph.data.CosmeticSlot
import com.evolutechs.kilomorph.data.Species
import com.evolutechs.kilomorph.gl.Thumbnails
import com.evolutechs.kilomorph.ui.theme.Km

/**
 * Vrai visuel d'un cosmétique : le chapeau ou l'île en 3D (vignette dessinée hors écran),
 * et pour une célébration, le geste qu'elle fait faire au compagnon.
 */
@Composable
fun CosmeticImage(c: Cosmetic, species: Species, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val ctx = LocalContext.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(c.rarity.color.copy(alpha = 0.32f), Color.Transparent))),
        contentAlignment = Alignment.Center,
    ) {
        when (c.slot) {
            CosmeticSlot.EMOTE -> Text(
                when (c.id) {
                    "emote_toupie" -> "🌀"
                    "emote_salto" -> "🤸"
                    "emote_danse" -> "💃"
                    "emote_supersaut" -> "🚀"
                    else -> "🎉"
                },
                fontSize = (size.value * 0.5f).sp,
            )
            else -> {
                val img by produceState<ImageBitmap?>(null, c.id, species) {
                    value = when (c.slot) {
                        CosmeticSlot.CHAPEAU -> Thumbnails.hat(c.id)
                        CosmeticSlot.FAMILIER, CosmeticSlot.DECO -> Thumbnails.prop(c.id)
                        else -> Thumbnails.island(ctx.applicationContext, species.id, c.id)
                    }?.asImageBitmap()
                }
                img?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) }
            }
        }
    }
}

/** Vignette d'un cosmétique : visuel, nom, rareté et état (prix, porté, acquis, passe). */
@Composable
fun CosmeticTile(
    c: Cosmetic,
    species: Species,
    selected: Boolean,
    status: String,
    statusColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .border(2.dp, if (selected) c.rarity.color else Color.Transparent, RoundedCornerShape(14.dp))
            .background(if (selected) Km.Selected else Km.Card)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        CosmeticImage(c, species)
        Text(c.name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.heightIn(min = 30.dp))
        Text(c.rarity.label, style = MaterialTheme.typography.labelSmall.copy(color = c.rarity.color))
        Text(status, style = MaterialTheme.typography.labelSmall.copy(color = statusColor))
    }
}

/** Vignette d'un compagnon : image, nom, genre (route, trail…) et état ou prix. */
@Composable
fun SpeciesTile(sp: Species, selected: Boolean, status: String?, statusColor: Color, modifier: Modifier = Modifier, imageSize: Dp = 76.dp, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .border(2.dp, if (selected) Km.Lime else Color.Transparent, RoundedCornerShape(14.dp))
            .background(if (selected) Km.Selected else Km.Card)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CompanionStill(sp, bob = selected, modifier = Modifier.size(imageSize))
        Text(sp.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
        Text(sp.element, style = MaterialTheme.typography.labelSmall.copy(color = sp.accent))
        if (status != null) Text(status, style = MaterialTheme.typography.labelSmall.copy(color = statusColor))
    }
}

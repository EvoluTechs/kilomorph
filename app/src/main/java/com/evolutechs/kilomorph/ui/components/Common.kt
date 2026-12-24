package com.evolutechs.kilomorph.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.ui.theme.Km

/** Icône à traits à partir d'un chemin SVG 24 × 24 (style des pré-visuels). */
fun strokeIcon(d: String, name: String = "icon", width: Float = 2f): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString(d).toNodes(),
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

fun fillIcon(d: String, name: String = "icon"): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString(d).toNodes(),
        fill = SolidColor(Color.White),
    ).build()

object Icons {
    val Home = strokeIcon("M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z", "accueil")
    val Flag = strokeIcon("M5 21V4h11l-2 4 2 4H5", "defis")
    val Creature = strokeIcon("M12 21c-5 0-8-3-8-7 0-5 4-9 8-9s8 4 8 9c0 4-3 7-8 7zM9 12h.01M15 12h.01", "compagnon")
    val Bag = strokeIcon("M4 8h16l-1 12H5zM9 8a3 3 0 0 1 6 0", "boutique")
    val User = strokeIcon("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21c1-4 4-6 8-6s7 2 8 6", "profil")
    val Shard = fillIcon("M12 2l4 8-4 12-4-12z", "eclat")
    val Lock = strokeIcon("M5 11h14v9H5zM8 11V8a4 4 0 0 1 8 0v3", "lock")
    val Search = strokeIcon("M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM16 16l5 5", "recherche")
    val Check = strokeIcon("M5 13l5 5L20 7", "check", 2.6f)
    val Runner = fillIcon(
        "M13.49 5.48c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zM9.89 19.38l1-4.4 2.1 2v6h2v-7.5l-2.1-2 .6-3c1.3 1.5 3.3 2.5 5.5 2.5v-2c-1.9 0-3.5-1-4.3-2.4l-1-1.6c-.4-.6-1-1-1.7-1-.3 0-.5.1-.8.1l-5.2 2.2v4.7h2v-3.4l1.8-.7-1.6 8.1-4.9-1-.4 2z",
        "coureur",
    )
    // Types de défis.
    val Pin = strokeIcon("M12 21s7-6.2 7-11a7 7 0 0 0-14 0c0 4.8 7 11 7 11zM14.5 10a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0", "distance")
    val Calendar = strokeIcon("M4 6h16v14H4zM4 10h16M8 3v4M16 3v4M9 15l2 2 4-4", "regularite")
    val Mountain = strokeIcon("M2 20l7-13 4 7 2-3 7 9z", "denivele")
    val Clock = strokeIcon("M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0M12 7v5l3 2", "duree")
    val Pulse = strokeIcon("M2 12h4l3-7 5 14 3-7h5", "endurance")
    val Sun = strokeIcon("M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.4 1.4M17.6 17.6L19 19M19 5l-1.4 1.4M6.4 17.6L5 19", "horaire")
    val Bolt = strokeIcon("M13 2L5 14h6l-1 8 9-12h-6z", "allure")
    val Target = strokeIcon("M12 3v4M12 17v4M3 12h4M17 12h4M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0", "target")
}

val shadowed = TextStyle(shadow = Shadow(Color(0xCC0E1B22), blurRadius = 12f))

/** Vrai quand le fond des onglets est le paysage de jour, au ciel clair. */
val LocalDaySky = staticCompositionLocalOf { false }

/** Style des titres posés sur le ciel : foncés le jour, blancs et ombrés la nuit. */
@Composable
fun skyHeader(): TextStyle = if (LocalDaySky.current) TextStyle(color = Color(0xFF12263F)) else shadowed.copy(color = Km.Text)

/**
 * Texte posé sur le paysage, hors des cartes. En défilant il passe du sol sombre au ciel clair :
 * le jour, une plaque foncée le garde lisible partout.
 */
@Composable
fun SkyText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    if (LocalDaySky.current) Text(
        text, style = style,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(Km.Glass).padding(horizontal = 10.dp, vertical = 6.dp),
    ) else Text(text, style = style.merge(shadowed), modifier = modifier)
}

@Composable
fun KmCard(
    modifier: Modifier = Modifier,
    color: Color = Km.Card,
    radius: Dp = 14.dp,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(color)
            .padding(horizontal = padding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun ProgressBar(fraction: Float, label: String, modifier: Modifier = Modifier, height: Dp = 8.dp, track: Color = Km.Line, color: Color = Km.Lime) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(track)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
            },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(height / 2))
                .background(color),
        )
    }
}

@Composable
fun Pill(text: String, color: Color, background: Color = Km.Glass, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(color = color),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
fun ShardBadge(amount: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Km.Card)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Shard, contentDescription = null, tint = Km.Lime, modifier = Modifier.size(16.dp))
        Text(amount, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, color: Color = Km.Lime, textColor: Color = Km.Bg, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(color = textColor, fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, Km.Line2, RoundedCornerShape(22.dp))
            .background(Km.Card2)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize))
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium.merge(skyHeader()).copy(fontWeight = FontWeight.SemiBold))
            Text(title, style = MaterialTheme.typography.headlineMedium.merge(skyHeader()))
        }
        trailing?.invoke()
    }
}

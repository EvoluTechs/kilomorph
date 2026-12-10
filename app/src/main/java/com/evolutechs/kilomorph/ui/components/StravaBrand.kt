package com.evolutechs.kilomorph.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.evolutechs.kilomorph.ui.theme.Km

/**
 * Marque Strava : images officielles, jamais modifiées (règles de marque Strava), tirées des
 * archives « Connect with Strava » et « Strava API Logos » de developers.strava.com et rangées
 * dans assets/strava/. Sans elles (versions anciennes), repli sur un bouton texte.
 */
private object StravaAssets {
    const val CONNECT = "strava/btn_strava_connect_orange.png"
    const val POWERED = "strava/api_logo_pwrdBy_strava_horiz_white.png"
}

@Composable
private fun rememberAsset(path: String): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(path) {
        runCatching { ctx.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    }
}

/** Bouton officiel « Connect with Strava » (48 dp de haut, comme le demande Strava). */
@Composable
fun StravaConnectButton(busy: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val img = rememberAsset(StravaAssets.CONNECT)
    if (img == null || busy) {
        PrimaryButton(if (busy) "Connexion…" else "Se connecter avec Strava", modifier, color = Km.Strava, textColor = Km.Text) {
            if (!busy) onClick()
        }
        return
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            img,
            contentDescription = "Connect with Strava",
            contentScale = ContentScale.FillHeight,
            modifier = Modifier.height(48.dp).clickable(role = Role.Button, onClick = onClick),
        )
    }
}

/** Logo officiel « Powered by Strava », partout où des données Strava sont affichées. */
@Composable
fun PoweredByStrava(modifier: Modifier = Modifier, height: Dp = 18.dp) {
    val img = rememberAsset(StravaAssets.POWERED)
    if (img == null) {
        // Repli tant que les images officielles ne sont pas dans assets/strava/.
        androidx.compose.material3.Text(
            "Powered by Strava",
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(color = com.evolutechs.kilomorph.ui.theme.Km.Muted),
            modifier = modifier,
        )
        return
    }
    Image(img, contentDescription = "Powered by Strava", contentScale = ContentScale.FillHeight, modifier = modifier.height(height))
}

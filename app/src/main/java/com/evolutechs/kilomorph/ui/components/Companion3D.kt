package com.evolutechs.kilomorph.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import com.evolutechs.kilomorph.data.Progression
import com.evolutechs.kilomorph.data.Species

/**
 * Compagnon 3D rendu en temps réel (three.js dans une WebView transparente,
 * fichiers embarqués dans l'app, aucun accès réseau).
 * Glisser horizontalement fait tourner le compagnon.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Companion3D(
    species: Species,
    stage: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    spin: Boolean = true,
    island: Boolean = true,
    onTap: (() -> Unit)? = null,
) {
    var web by remember { mutableStateOf<WebView?>(null) }
    val key = "${species.id},$stage"
    val label = "${species.label}, stade $stage sur 7 : ${Progression.stageNames[stage - 1]}"
    Box(modifier.size(size).semantics { contentDescription = label }) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AColor.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = WebView.OVER_SCROLL_NEVER
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = true
                    webViewClient = WebViewClient()
                    tag = key
                    val flags = "${if (spin) 1 else 0},${if (island) 1 else 0}"
                    loadUrl("file:///android_asset/companion/index.html#$key,$flags")
                    web = this
                }
            },
            update = { wv ->
                if (wv.tag != key) {
                    wv.tag = key
                    wv.evaluateJavascript("window.km && km.set('${species.id}', $stage)", null)
                }
            },
            onRelease = { it.destroy() },
        )
        // Calque tactile : tape (réaction) et glisser (rotation).
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(onTap) { detectTapGestures { onTap?.invoke() } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        web?.evaluateJavascript("window.km && km.drag(${dx / density})", null)
                    }
                },
        )
    }
}

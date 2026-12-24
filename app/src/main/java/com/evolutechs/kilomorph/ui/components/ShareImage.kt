package com.evolutechs.kilomorph.ui.components

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.core.content.FileProvider
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Copie de la zone [r] de la fenêtre, vue 3D comprise (null si elle n'est pas entièrement visible). */
suspend fun captureWindow(window: Window, r: Rect): Bitmap? {
    val root = window.decorView
    if (r.width() <= 0 || r.height() <= 0 || r.left < 0 || r.top < 0 || r.right > root.width || r.bottom > root.height) return null
    val bmp = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { k ->
        runCatching {
            PixelCopy.request(window, r, bmp, { code -> k.resume(if (code == PixelCopy.SUCCESS) bmp else null) }, Handler(Looper.getMainLooper()))
        }.onFailure { k.resume(null) }
    }
}

/** Ouvre le partage d'Android avec l'image et [text] ; false si l'image n'a pas pu être écrite. */
suspend fun shareImage(ctx: Context, bmp: Bitmap, text: String, title: String): Boolean = runCatching {
    val file = withContext(Dispatchers.IO) {
        File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("kilomorph.png").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_TEXT, text)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    ctx.startActivity(Intent.createChooser(send, title))
}.isSuccess

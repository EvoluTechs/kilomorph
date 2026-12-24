package com.evolutechs.kilomorph.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import com.evolutechs.kilomorph.BuildConfig
import com.evolutechs.kilomorph.gl.Portrait
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** Dessin du widget : le paysage de l'accueil, de jour ou de nuit, et le compagnon sur son île. */
object WidgetArt {
    // Repère du dessin du fond (tools/home-backdrop/render.js), comme dans HomeBackdrop.
    private const val IMAGE_W = 571f
    private const val IMAGE_H = 660f
    /** Largeur montrée : le milieu du paysage, avec l'astre et le lac. */
    private const val VIEW_W = 411f
    /** Bas de l'image pour un widget très plat : la rive du lac. */
    private const val SHORE = 391f
    private const val SHORE_H = 216f

    private class Layer(val file: String, val top: Float, val bottom: Float)
    private val layers = listOf(Layer("sky", 0f, 400f), Layer("far", 200f, 400f), Layer("lake", 350f, 540f), Layer("near", 240f, 660f))

    /**
     * Image de fond de [w] × [h] pixels aux coins arrondis de [radius], le compagnon posé dans
     * [place] (en pixels), centré et aussi grand que possible.
     */
    fun scene(ctx: Context, companion: Bitmap?, day: Boolean, w: Int, h: Int, place: RectF, radius: Float): Bitmap {
        val flat = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(flat)
        c.drawColor(if (day) 0xFFC6E5E4.toInt() else 0xFF224873.toInt())
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        // Partie du paysage montrée, sans jamais dépasser le dessin.
        val aspect = w.toFloat() / h
        val vw = min(VIEW_W, IMAGE_H * aspect)
        val vh = vw / aspect
        val bottom = (SHORE + (vh - SHORE_H) * 0.4f).coerceIn(vh, IMAGE_H)
        val s = w / vw
        // Le compagnon est devant l'astre et le lac, même quand il n'est pas au milieu.
        val left = (VIEW_W / 2f - place.centerX() / s).coerceIn(0f, IMAGE_W - vw)
        layers.forEach { l ->
            ctx.assets.open("backdrops/${if (day) "jour" else "nuit"}_${l.file}.webp").use { BitmapFactory.decodeStream(it) }?.let { img ->
                val top = (l.top - (bottom - vh)) * s
                c.drawBitmap(img, null, RectF(-left * s, top, (IMAGE_W - left) * s, top + (l.bottom - l.top) * s), smooth)
                img.recycle()
            }
        }
        if (companion != null) {
            val k = min(place.width() / companion.width, place.height() / companion.height)
            val cw = companion.width * k; val ch = companion.height * k
            val x = place.centerX() - cw / 2; val y = place.bottom - ch
            c.drawBitmap(companion, null, RectF(x, y, x + cw, y + ch), smooth)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(flat, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, paint)
        flat.recycle()
        return out
    }

    /**
     * Le compagnon tel qu'il est habillé, photographié en 3D. La photo est gardée dans un fichier :
     * la 3D ne tourne que si le compagnon, sa tenue ou son humeur changent.
     */
    fun companion(ctx: Context, game: WidgetGame): Bitmap? {
        val look = game.look
        val key = listOf(game.species.id, look.hat, look.island, look.pet, look.deco, game.mood.name, BuildConfig.VERSION_CODE).joinToString("+") { "${it ?: ""}" }
        val dir = File(ctx.cacheDir, "widget").apply { mkdirs() }
        val file = File(dir, "$key.png")
        if (file.exists()) BitmapFactory.decodeFile(file.path)?.let { return it }
        val shot = Portrait.take(ctx, game.species, look, game.mood)
        if (shot != null) {
            runCatching {
                dir.listFiles()?.forEach { it.delete() }
                val tmp = File(dir, "nouveau.tmp")
                tmp.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(file)
            }.onFailure { Log.w("KilomorphWidget", "Photo non gardée", it) }
            return shot
        }
        // Pas de 3D sur ce téléphone : la vue fixe du compagnon.
        return runCatching { ctx.assets.open("frames/${game.species.id}.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()
    }

    fun stravaLogo(ctx: Context): Bitmap? =
        runCatching { ctx.assets.open("strava/api_logo_pwrdBy_strava_horiz_white.png").use { BitmapFactory.decodeStream(it) } }.getOrNull()

    fun px(dp: Float, scale: Float): Int = (dp * scale).roundToInt().coerceAtLeast(1)
}

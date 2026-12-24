package com.evolutechs.kilomorph.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log
import androidx.annotation.WorkerThread
import com.evolutechs.kilomorph.data.Species
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Photo du compagnon sur son île, prise hors écran (widget) : la même scène que l'accueil, tenue
 * comprise, sur fond transparent. Le contexte OpenGL ne vit que le temps de la photo : rien ne
 * reste en mémoire graphique pour un widget redessiné quelques fois par jour.
 */
object Portrait {
    private const val TAG = "KilomorphPortrait"
    /** Côté de l'image dessinée, réduite de moitié ensuite pour lisser les bords. */
    private const val RENDER = 1440
    /** Le compagnon prend la pose, et son familier sa place, avant la photo. */
    private const val WARM_UP = 10
    private const val STEP_NANOS = 90_000_000L

    /** Image recadrée au plus juste ; null si la 3D n'est pas disponible. À appeler hors du fil principal. */
    @WorkerThread
    fun take(ctx: Context, species: Species, look: Look, mood: Expression): Bitmap? = runCatching {
        ShopModels.init(ctx)
        val scene = CompanionScene(Models.load(ctx, species.id), seed = species.ordinal * 10 + 3, speciesId = species.id)
        scene.look = look
        scene.mood = mood
        scene.stepBack = 1.5f
        offScreen {
            scene.onCreated(GlProgram())
            var t = 1L
            repeat(WARM_UP) { scene.onDraw(t, 16, 16); t += STEP_NANOS }
            scene.onDraw(t, RENDER, RENDER)
            GLES20.glFinish()
            read()
        }
    }.onFailure { Log.w(TAG, "Portrait de ${species.id}", it) }.getOrNull()

    /** Lit l'image OpenGL (origine en bas), sans ses bords vides, retournée et réduite de moitié. */
    private fun read(): Bitmap {
        val buf = ByteBuffer.allocateDirect(RENDER * RENDER * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, RENDER, RENDER, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        check(GLES20.glGetError() == GLES20.GL_NO_ERROR) { "glReadPixels" }
        var x0 = RENDER; var x1 = -1; var y0 = RENDER; var y1 = -1
        for (y in 0 until RENDER step 2) for (x in 0 until RENDER step 2) {
            if (buf.get((y * RENDER + x) * 4 + 3).toInt() != 0) {
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        check(x1 > x0 && y1 > y0) { "image vide" }
        x0 = (x0 - 2).coerceAtLeast(0); y0 = (y0 - 2).coerceAtLeast(0)
        x1 = (x1 + 4).coerceAtMost(RENDER); y1 = (y1 + 4).coerceAtMost(RENDER)
        val full = Bitmap.createBitmap(RENDER, RENDER, Bitmap.Config.ARGB_8888)
        buf.position(0)
        full.copyPixelsFromBuffer(buf)
        val flip = Matrix().apply { setScale(0.5f, -0.5f) }
        return Bitmap.createBitmap(full, x0, y0, x1 - x0, y1 - y0, flip, true).also { full.recycle() }
    }

    private fun <T> offScreen(block: () -> T): T {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
        val attrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        check(EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) && n[0] > 0) { "eglChooseConfig" }
        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        try {
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, RENDER, EGL14.EGL_HEIGHT, RENDER, EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface" }
            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent" }
            return block()
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
        }
    }
}

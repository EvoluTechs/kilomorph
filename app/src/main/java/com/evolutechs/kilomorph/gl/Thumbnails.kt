package com.evolutechs.kilomorph.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.Matrix
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Vignettes 3D des objets de la boutique (chapeaux, îles), dessinées hors écran avec le même
 * shader que les scènes, une fois pour toutes, sur un fil dédié (contexte EGL « pbuffer »).
 */
object Thumbnails {
    private const val TAG = "KilomorphThumbs"
    /** Côté de la vignette (dessinée au double puis réduite, pour lisser les bords). */
    const val SIZE = 192
    private const val RENDER = SIZE * 2

    private val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, TAG) }.asCoroutineDispatcher()
    private val cache = LruCache<String, Bitmap>(140)
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program: GlProgram? = null
    private val identity = FloatArray(MAX_BONES * 12).also { for (b in 0 until MAX_BONES) { it[b * 12] = 1f; it[b * 12 + 5] = 1f; it[b * 12 + 10] = 1f } }

    /** Chapeau seul, vu de trois quarts, légèrement d'en haut. */
    suspend fun hat(id: String): Bitmap? = render("hat:$id") {
        val m = Accessories.hat(id, HatAnchor(0f, 0f, 0f, 1f), 0) ?: return@render null
        draw(m, 0, m.count, null, floatArrayOf(0.55f, 0.75f, 1f), 1.02f)
    }

    /** Objet de boutique tiré d'un GLB (familier, déco), vu de trois quarts face. */
    suspend fun prop(id: String): Bitmap? = render("prop:$id") {
        val sh = ShopModels.load(id) ?: return@render null
        draw(sh.model, 0, sh.model.count, null, floatArrayOf(0.6f, 0.45f, 1f), 0.95f)
    }

    /** Île de [speciesId] avec le thème [islandId] (sans le compagnon). */
    suspend fun island(ctx: Context, speciesId: String, islandId: String): Bitmap? = render("ile:$speciesId:$islandId") {
        val m = Models.load(ctx, speciesId)
        draw(m, m.decorStart, m.decorCount, Accessories.island(islandId), floatArrayOf(0.3f, 0.9f, 1f), 0.68f)
    }

    private suspend fun render(key: String, block: () -> Bitmap?): Bitmap? {
        cache.get(key)?.let { return it }
        return withContext(dispatcher) {
            cache.get(key) ?: runCatching {
                setUp()
                block()
            }.onFailure { Log.w(TAG, "Vignette $key", it) }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    /** Dessine les sommets [first, first + count) de [model], cadrés sur leur boîte englobante. */
    private fun draw(model: KmmModel, first: Int, count: Int, tint: FloatArray?, dir: FloatArray, zoom: Float): Bitmap {
        val p = program!!
        // Boîte englobante des sommets dessinés.
        val v = model.vertices.duplicate().order(ByteOrder.nativeOrder())
        val lo = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        val hi = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (i in first until first + count) {
            for (k in 0 until 3) {
                val x = v.getFloat(i * model.stride + k * 4)
                lo[k] = minOf(lo[k], x); hi[k] = max(hi[k], x)
            }
        }
        val cx = (lo[0] + hi[0]) / 2; val cy = (lo[1] + hi[1]) / 2; val cz = (lo[2] + hi[2]) / 2
        val r = 0.5f * sqrt((hi[0] - lo[0]).let { it * it } + (hi[1] - lo[1]).let { it * it } + (hi[2] - lo[2]).let { it * it })
        val l = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        // sin(15°) : demi-angle du champ de 30° ; zoom < 1 serre le cadrage (île plate vue d'en haut).
        val dist = r / 0.2588f * zoom
        val proj = FloatArray(16); val view = FloatArray(16); val m = FloatArray(16)
        Matrix.perspectiveM(proj, 0, 30f, 1f, dist * 0.05f, dist * 4f)
        Matrix.setLookAtM(view, 0, cx + dir[0] / l * dist, cy + dir[1] / l * dist, cz + dir[2] / l * dist, cx, cy, cz, 0f, 1f, 0f)
        Matrix.setIdentityM(m, 0)
        p.begin(RENDER, RENDER)
        p.camera(proj, view)
        p.fog(0f, 0f, 0f)
        p.model(m)
        p.bones(identity)
        if (tint != null) p.tint(tint)
        val mesh = GlMesh(model)
        mesh.bind()
        mesh.draw(first, count)
        GLES20.glFinish()
        val buf = ByteBuffer.allocateDirect(RENDER * RENDER * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, RENDER, RENDER, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        mesh.release()
        val full = Bitmap.createBitmap(RENDER, RENDER, Bitmap.Config.ARGB_8888)
        buf.position(0)
        full.copyPixelsFromBuffer(buf)
        // L'image OpenGL a l'origine en bas : on la retourne en la réduisant.
        val flip = android.graphics.Matrix().apply { setScale(0.5f, -0.5f) }
        return Bitmap.createBitmap(full, 0, 0, RENDER, RENDER, flip, true).also { full.recycle() }
    }

    private fun setUp() {
        if (program != null) return
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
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
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        surface = EGL14.eglCreatePbufferSurface(display, configs[0], intArrayOf(EGL14.EGL_WIDTH, RENDER, EGL14.EGL_HEIGHT, RENDER, EGL14.EGL_NONE), 0)
        check(surface != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface" }
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent" }
        program = GlProgram()
    }
}

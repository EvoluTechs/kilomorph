package com.evolutechs.kilomorph.gl

import android.content.Context
import android.opengl.Matrix
import android.util.LruCache
import com.evolutechs.kilomorph.data.Cosmetics
import java.nio.ByteOrder
import kotlin.math.max

/**
 * Petits modèles statiques des objets de boutique tirés de GLB (familiers, déco d'île, chapeaux
 * rigolos) : assets/models/shop/<id>.kmm, hauteur 1, base à y = 0, centrés (tools/glb-import/shop.py).
 */
object ShopModels {
    private var app: Context? = null
    private val cache = LruCache<String, Shape>(24)

    /** Modèle et son encombrement au sol (largeur x, profondeur z, pour une hauteur de 1). */
    class Shape(val model: KmmModel, val w: Float, val d: Float)

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun load(id: String): Shape? {
        synchronized(cache) { cache.get(id)?.let { return it } }
        val ctx = app ?: return null
        val m = runCatching { ctx.assets.open("models/shop/$id.kmm").use { KmmModel.parse(it.readBytes()) } }.getOrNull() ?: return null
        val v = m.vertices.duplicate().order(ByteOrder.nativeOrder())
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
        for (i in 0 until m.count) {
            val x = v.getFloat(i * m.stride); val z = v.getFloat(i * m.stride + 8)
            x0 = minOf(x0, x); x1 = max(x1, x); z0 = minOf(z0, z); z1 = max(z1, z)
        }
        val s = Shape(m, x1 - x0, z1 - z0)
        synchronized(cache) { cache.put(id, s) }
        return s
    }
}

/**
 * Objet de boutique posé dans une scène (familier ou déco) : maillage chargé à la demande sur le fil
 * OpenGL, dessiné avec sa propre matrice (os 0 = identité).
 */
internal class PropSlot {
    private var built: String? = null
    private var mesh: GlMesh? = null
    private var shape: ShopModels.Shape? = null
    private val m = FloatArray(16)

    /** Échelle à appliquer pour que l'objet [id] fasse [height] de haut sans dépasser [maxW] de large. */
    fun scale(id: String?, height: Float, maxW: Float): Float {
        prepare(id)
        val s = shape ?: return 0f
        return minOf(height, maxW / max(1e-3f, max(s.w, s.d)))
    }

    private fun prepare(id: String?) {
        if (id == built) return
        mesh?.release()
        mesh = null; shape = null
        built = id
        if (id == null) return
        shape = ShopModels.load(id)?.also { mesh = GlMesh(it.model) }
    }

    /**
     * Dessine l'objet [id] dans le repère [parent], en (x, y, z), tourné de [yaw] radians, à l'échelle
     * [scale]. Les os doivent être à l'identité.
     */
    fun draw(program: GlProgram, id: String?, parent: FloatArray, x: Float, y: Float, z: Float, yaw: Float, scale: Float) {
        prepare(id)
        val mm = mesh ?: return
        val sh = shape ?: return
        Matrix.translateM(m.also { parent.copyInto(it) }, 0, x, y, z)
        Matrix.rotateM(m, 0, yaw * (180f / Math.PI.toFloat()), 0f, 1f, 0f)
        Matrix.scaleM(m, 0, scale, scale, scale)
        program.model(m)
        mm.bind()
        mm.draw(0, sh.model.count)
    }

    /** Dessine le familier [id] dans la pose calculée par [body], à l'échelle [scale]. */
    fun draw(program: GlProgram, id: String?, parent: FloatArray, body: PetBody, scale: Float) {
        prepare(id)
        val mm = mesh ?: return
        val sh = shape ?: return
        val deg = 180f / Math.PI.toFloat()
        Matrix.translateM(m.also { parent.copyInto(it) }, 0, body.x, body.y, body.z)
        Matrix.rotateM(m, 0, body.yaw * deg, 0f, 1f, 0f)
        Matrix.rotateM(m, 0, body.pitch * deg, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, body.roll * deg, 0f, 0f, 1f)
        Matrix.scaleM(m, 0, scale * body.sx, scale * body.sy, scale * body.sz)
        program.model(m)
        mm.bind()
        mm.draw(0, sh.model.count)
    }
}

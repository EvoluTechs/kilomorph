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
    class Shape(val model: KmmModel, val w: Float, val d: Float, val anim: PetAnim? = null)

    fun init(ctx: Context) { app = ctx.applicationContext }

    private val isles = LruCache<String, KmmModel>(4)

    /** Île flottante [id] (voir [Isles]) ; null si le modèle n'existe pas. */
    fun isle(id: String): KmmModel? {
        synchronized(isles) { isles.get(id)?.let { return it } }
        val ctx = app ?: return null
        val m = runCatching { ctx.assets.open("models/isles/$id.kmm").use { KmmModel.parse(it.readBytes()) } }.getOrNull() ?: return null
        synchronized(isles) { isles.put(id, m) }
        return m
    }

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
        // Familiers animés : squelette et clips échantillonnés (tools/glb-import/pets.py).
        val anim = runCatching { ctx.assets.open("models/shop/$id.kma").use { PetAnim.parse(it.readBytes()) } }.getOrNull()
        val s = if (anim != null) Shape(m, anim.w, anim.d, anim) else Shape(m, x1 - x0, z1 - z0)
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

    private val rows = FloatArray(MAX_BONES * 12)
    private val identity = FloatArray(MAX_BONES * 12).also { for (b in 0 until MAX_BONES) { it[b * 12] = 1f; it[b * 12 + 5] = 1f; it[b * 12 + 10] = 1f } }

    /** Animations du familier [id] (null pour un modèle rigide). */
    fun anim(id: String?): PetAnim? { prepare(id); return shape?.anim }

    /**
     * Dessine le familier [id] dans la pose calculée par [body], à l'échelle [scale] : position,
     * orientation, écrasement, et pattes / ailes animées quand le modèle a un squelette.
     */
    fun draw(program: GlProgram, id: String?, parent: FloatArray, body: PetBody, scale: Float) {
        prepare(id)
        val mm = mesh ?: return
        val sh = shape ?: return
        val an = sh.anim
        if (an != null) {
            body.pose(an, rows)
            program.bones(rows)
        }
        val deg = 180f / Math.PI.toFloat()
        Matrix.translateM(m.also { parent.copyInto(it) }, 0, body.x, body.y, body.z)
        Matrix.rotateM(m, 0, body.yaw * deg, 0f, 1f, 0f)
        Matrix.rotateM(m, 0, body.pitch * deg, 1f, 0f, 0f)
        Matrix.rotateM(m, 0, body.roll * deg, 0f, 0f, 1f)
        Matrix.scaleM(m, 0, scale * body.sx, scale * body.sy, scale * body.sz)
        program.model(m)
        mm.bind()
        mm.draw(0, sh.model.count)
        if (an != null) program.bones(identity)
    }
}

/**
 * Animations d'un familier (format KMA1, tools/glb-import/pets.py) : pour chaque clip, matrices de
 * peau 3x4 de chaque os, image par image, déjà dans le repère du modèle.
 */
class PetAnim(val bones: Int, val w: Float, val d: Float, val clips: Array<Clip?>) {
    /** [frames] : nb_images x os x 12 flottants. */
    class Clip(val frames: Int, val duration: Float, val data: FloatArray)

    val idle get() = clips[IDLE]
    val walk get() = clips[WALK] ?: clips[RUN]
    val run get() = clips[RUN] ?: clips[WALK]
    val fly get() = clips[FLY]

    /** Ajoute [weight] fois la pose du clip [c] à la fraction de cycle [u] (0 à 1) dans [out]. */
    fun accumulate(c: Clip, u: Float, weight: Float, out: FloatArray) {
        if (weight <= 0f) return
        val f = ((u % 1f + 1f) % 1f) * c.frames
        val i0 = f.toInt().coerceIn(0, c.frames - 1)
        val i1 = (i0 + 1) % c.frames
        val k = f - i0
        val n = bones * 12
        val a = i0 * n; val b = i1 * n
        val w0 = weight * (1f - k); val w1 = weight * k
        for (j in 0 until n) out[j] += c.data[a + j] * w0 + c.data[b + j] * w1
    }

    companion object {
        const val IDLE = 0; const val WALK = 1; const val RUN = 2; const val FLY = 3
        private const val MAGIC = 0x31414D4B

        fun parse(bytes: ByteArray): PetAnim {
            val b = java.nio.ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(b.int == MAGIC) { "Animation invalide" }
            val nb = b.int
            require(nb <= MAX_BONES) { "Trop d'os" }
            val nc = b.int
            val w = b.float; val d = b.float
            val clips = arrayOfNulls<Clip>(4)
            repeat(nc) {
                val kind = b.int; val nf = b.int; val dur = b.float
                val data = FloatArray(nf * nb * 12) { b.float }
                if (kind in 0..3) clips[kind] = Clip(nf, dur, data)
            }
            return PetAnim(nb, w, d, clips)
        }
    }
}

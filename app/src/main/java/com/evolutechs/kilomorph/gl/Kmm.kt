package com.evolutechs.kilomorph.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Modèle 3D au format KMM4 (avec squelette articulé), exporté depuis les créatures three.js des pré-visuels
 * (voir tools/companion-render/export.js). Sommets : position, normale, couleur sRGB, émissif.
 * Ordre : compagnon [0, creatureCount), décor, puis ombre au sol (shadowCount derniers sommets).
 */
class KmmModel(
    val vertices: ByteBuffer,
    val count: Int,
    val creatureCount: Int,
    val shadowCount: Int,
    val lookY: Float,
    val dist: Float,
    val height: Float,
    /** Squelette : 0 œuf, 1 quadrupède, 2 serpent (Brise). */
    val kind: Int,
    val eyeR: Float,
    val headR: Float,
    val boneCount: Int,
    val boneParent: IntArray,
    val boneRole: IntArray,
    val boneRank: IntArray,
    /** Pivot (x, y, z) de chaque os, au repos. */
    val bonePivot: FloatArray,
    /** Points du chemin (x, y, z) pour le paysage de la balade. */
    val path: FloatArray,
    /** Octets par sommet : 24 (KMM4), 28 (KMM5, avec coordonnées de texture). */
    val stride: Int = STRIDE,
    /** Texture de couleur (modèles importés, KMM5). */
    var texture: Bitmap? = null,
) {
    val textured: Boolean get() = stride == STRIDE_TEX
    val decorStart: Int get() = creatureCount
    val decorCount: Int get() = count - creatureCount - shadowCount
    val shadowStart: Int get() = count - shadowCount

    companion object {
        const val STRIDE = 24
        const val STRIDE_TEX = 28
        private const val MAGIC = 0x344D4D4B
        private const val MAGIC_TEX = 0x354D4D4B

        fun parse(bytes: ByteArray): KmmModel {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = b.int
            require(magic == MAGIC || magic == MAGIC_TEX) { "Modèle 3D invalide" }
            val stride = if (magic == MAGIC_TEX) STRIDE_TEX else STRIDE
            val count = b.int
            val creature = b.int
            val shadow = b.int
            val lookY = b.float
            val dist = b.float
            val height = b.float
            val kind = b.int
            val eyeR = b.float
            val headR = b.float
            val nb = b.int
            require(nb <= MAX_BONES) { "Trop d'os" }
            val parent = IntArray(nb); val role = IntArray(nb); val rank = IntArray(nb); val piv = FloatArray(nb * 3)
            for (i in 0 until nb) {
                parent[i] = b.int; role[i] = b.int; rank[i] = b.int
                piv[i * 3] = b.float; piv[i * 3 + 1] = b.float; piv[i * 3 + 2] = b.float
            }
            val np = b.int
            val path = FloatArray(np * 3) { b.float }
            val verts = ByteBuffer.allocateDirect(count * stride).order(ByteOrder.nativeOrder())
            verts.put(bytes, b.position(), count * stride)
            verts.position(0)
            return KmmModel(verts, count, creature, shadow, lookY, dist, height, kind, eyeR, headR, nb, parent, role, rank, piv, path, stride)
        }
    }
}

/** Cache des modèles lus dans les assets (models/<nom>.kmm). */
object Models {
    private val cache = LruCache<String, KmmModel>(12)

    /** Compagnons importés : un seul modèle pour tous les stades (ex. citrouille_3 -> citrouille). */
    private val single = setOf("citrouille")

    fun file(name: String): String = name.substringBeforeLast('_').takeIf { it in single } ?: name

    fun load(ctx: Context, requested: String): KmmModel {
        val name = file(requested)
        synchronized(cache) { cache.get(name)?.let { return it } }
        val model = ctx.assets.open("models/$name.kmm").use { KmmModel.parse(it.readBytes()) }
        if (model.textured) {
            model.texture = ctx.assets.open("models/$name.webp").use { BitmapFactory.decodeStream(it) }
        }
        synchronized(cache) { cache.put(name, model) }
        return model
    }
}

package com.evolutechs.kilomorph.gl

import android.content.Context
import android.util.LruCache
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Modèle 3D au format KMM3, exporté depuis les créatures three.js des pré-visuels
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
    /** 16 pivots (x, y, z) des parties animables. */
    val pivots: FloatArray,
    /** Points du chemin (x, y, z) pour le paysage de la balade. */
    val path: FloatArray,
) {
    val decorStart: Int get() = creatureCount
    val decorCount: Int get() = count - creatureCount - shadowCount
    val shadowStart: Int get() = count - shadowCount

    companion object {
        const val STRIDE = 20
        private const val MAGIC = 0x334D4D4B

        fun parse(bytes: ByteArray): KmmModel {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(b.int == MAGIC) { "Modèle 3D invalide" }
            val count = b.int
            val creature = b.int
            val shadow = b.int
            val lookY = b.float
            val dist = b.float
            val height = b.float
            val kind = b.int
            val eyeR = b.float
            val headR = b.float
            val pivots = FloatArray(48) { b.float }
            val np = b.int
            val path = FloatArray(np * 3) { b.float }
            val verts = ByteBuffer.allocateDirect(count * STRIDE).order(ByteOrder.nativeOrder())
            verts.put(bytes, b.position(), count * STRIDE)
            verts.position(0)
            return KmmModel(verts, count, creature, shadow, lookY, dist, height, kind, eyeR, headR, pivots, path)
        }
    }
}

/** Cache des modèles lus dans les assets (models/<nom>.kmm). */
object Models {
    private val cache = LruCache<String, KmmModel>(12)

    fun load(ctx: Context, name: String): KmmModel {
        synchronized(cache) { cache.get(name)?.let { return it } }
        val model = ctx.assets.open("models/$name.kmm").use { KmmModel.parse(it.readBytes()) }
        synchronized(cache) { cache.put(name, model) }
        return model
    }
}

package com.evolutechs.kilomorph.gl

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Apparence choisie dans la boutique : chapeau, aura au sol, thème de l'île, célébration.
 * Les valeurs sont les identifiants des cosmétiques (voir data/Cosmetics.kt) ; null = aucun.
 */
data class Look(
    val hat: String? = null,
    val aura: String? = null,
    val island: String? = null,
    val emote: String? = null,
)

/** Où poser un chapeau sur la tête d'un compagnon (repère du modèle : x vers l'avant, y vers le haut). */
data class HatAnchor(val x: Float, val y: Float, val z: Float, val size: Float)

object Accessories {
    /** Haut de la tête de chaque compagnon, relevé sur les modèles (tools/glb-import). */
    private val anchors = mapOf(
        "citrouille" to HatAnchor(-0.06f, 0.98f, 0f, 0.42f),
        "raton" to HatAnchor(0.02f, 0.79f, 0f, 0.30f),
        "squelette" to HatAnchor(-0.04f, 1.12f, 0f, 0.42f),
        "robot" to HatAnchor(0.0f, 0.77f, 0f, 0.36f),
        "taureau" to HatAnchor(0.24f, 0.74f, 0f, 0.32f),
        "esprit" to HatAnchor(-0.05f, 0.88f, 0f, 0.44f),
        "poupee" to HatAnchor(-0.08f, 0.98f, 0f, 0.34f),
        "fantome" to HatAnchor(0.10f, 0.94f, 0f, 0.26f),
        "faucheuse" to HatAnchor(-0.03f, 0.95f, 0f, 0.32f),
        "dragonnet" to HatAnchor(-0.02f, 0.98f, 0f, 0.32f),
    )

    fun anchor(speciesId: String): HatAnchor = anchors[speciesId] ?: HatAnchor(0f, 1f, 0f, 0.35f)

    /** Couleur (r, g, b) et intensité d'une aura ; l'arc-en-ciel change de teinte avec le temps. */
    fun aura(id: String?, t: Float): FloatArray? {
        val c = when (id) {
            "aura_braise" -> floatArrayOf(1f, 0.45f, 0.1f)
            "aura_givre" -> floatArrayOf(0.45f, 0.85f, 1f)
            "aura_foret" -> floatArrayOf(0.35f, 1f, 0.4f)
            "aura_royale" -> floatArrayOf(1f, 0.82f, 0.2f)
            "aura_neon" -> floatArrayOf(1f, 0.2f, 0.85f)
            "aura_ombre" -> floatArrayOf(0.45f, 0.2f, 0.9f)
            "aura_arcenciel" -> hue(t * 0.25f)
            else -> return null
        }
        val a = 0.42f + 0.12f * sin(t * 2.6f)
        return floatArrayOf(c[0] * a, c[1] * a, c[2] * a, a)
    }

    private fun hue(h: Float): FloatArray {
        val x = (h - kotlin.math.floor(h)) * 6f
        fun ch(o: Float): Float { val k = (x + o) % 6f; return 1f - maxOf(0f, minOf(k, 4f - k, 1f)) }
        return floatArrayOf(ch(5f), ch(3f), ch(1f))
    }

    /** Thème de l'île : teinte (r, g, b, part), puis neige sur les faces tournées vers le ciel. */
    fun island(id: String?): FloatArray = when (id) {
        "ile_automne" -> floatArrayOf(1.5f, 0.85f, 0.4f, 0.85f, 0f)
        "ile_hiver" -> floatArrayOf(0.9f, 0.95f, 1.1f, 0.5f, 0.85f)
        "ile_volcan" -> floatArrayOf(0.55f, 0.38f, 0.36f, 0.9f, 0f)
        "ile_desert" -> floatArrayOf(1.45f, 1.15f, 0.65f, 0.85f, 0f)
        "ile_nuit" -> floatArrayOf(0.5f, 0.55f, 1.05f, 0.8f, 0f)
        "ile_fee" -> floatArrayOf(1.4f, 0.8f, 1.25f, 0.8f, 0f)
        else -> floatArrayOf(1f, 1f, 1f, 0f, 0f)
    }

    /** Numéro de célébration (voir [Life.celebrate]). */
    fun emote(id: String?): Int = when (id) {
        "emote_toupie" -> 1
        "emote_salto" -> 2
        "emote_danse" -> 3
        "emote_supersaut" -> 4
        else -> 0
    }

    /** Maillage du chapeau [id], posé sur la tête (os [headBone]) selon [a]. Null si inconnu. */
    fun hat(id: String?, a: HatAnchor, headBone: Int): KmmModel? {
        val b = Builder()
        when (id) {
            "hat_fete_rose" -> partyHat(b, 0xFF6FB0, 0xFFF1A6)
            "hat_fete_bleu" -> partyHat(b, 0x5EC8FF, 0xF2F4F8)
            "hat_couronne" -> crown(b, 0xF2C230, 0xE0303A)
            "hat_couronne_givre" -> crown(b, 0xBFE8FF, 0x4FA8FF)
            "hat_bonnet_rouge" -> beanie(b, 0xD8343A, 0xF5F0E6)
            "hat_bonnet_vert" -> beanie(b, 0x3FA34D, 0xF2D35B)
            "hat_haut_forme" -> topHat(b, 0x222428, 0xB0303A)
            "hat_haut_forme_violet" -> topHat(b, 0x5B2C83, 0xF2C230)
            "hat_aureole" -> b.torus(0.36f, 0.045f, 0.55f, 0xFFE27A, 0.9f)
            "hat_sorciere" -> witch(b)
            "hat_cornes" -> horns(b, 0xD8343A, 0.25f)
            "hat_viking" -> viking(b)
            "hat_helice" -> propeller(b)
            "hat_fleurs" -> flowers(b)
            "hat_noel" -> santa(b)
            else -> return null
        }
        return b.build(a, headBone)
    }

    private fun partyHat(b: Builder, c1: Int, c2: Int) {
        val bands = 4
        for (i in 0 until bands) {
            val y0 = 0.78f * i / bands; val y1 = 0.78f * (i + 1) / bands
            b.frustum(0.3f * (1f - y0 / 0.78f), 0.3f * (1f - y1 / 0.78f), y0, y1, if (i % 2 == 0) c1 else c2)
        }
        b.sphere(0f, 0.8f, 0f, 0.07f, c2)
    }

    private fun crown(b: Builder, gold: Int, gem: Int) {
        b.frustum(0.36f, 0.39f, 0f, 0.2f, gold, em = 0.15f)
        for (k in 0 until 6) {
            val ang = k * PI.toFloat() / 3f
            b.cone(0.36f * cos(ang), 0.2f, 0.36f * sin(ang), 0.07f, 0.18f, gold, 0.15f)
            b.sphere(0.385f * cos(ang + 0.52f), 0.1f, 0.385f * sin(ang + 0.52f), 0.04f, gem, 0.3f)
        }
    }

    private fun beanie(b: Builder, c: Int, rim: Int) {
        b.dome(0.43f, 0.36f, 0.06f, c)
        b.frustum(0.45f, 0.44f, -0.02f, 0.1f, rim)
        b.sphere(0f, 0.44f, 0f, 0.13f, rim)
    }

    private fun topHat(b: Builder, c: Int, band: Int) {
        b.frustum(0.52f, 0.52f, 0f, 0.03f, c)
        b.frustum(0.3f, 0.33f, 0.03f, 0.13f, band)
        b.frustum(0.33f, 0.35f, 0.13f, 0.62f, c)
    }

    private fun witch(b: Builder) {
        val c = 0x4A2C73
        b.frustum(0.62f, 0.6f, 0f, 0.025f, c)
        b.frustum(0.32f, 0.3f, 0.025f, 0.12f, 0x7FD45A)
        b.frustum(0.3f, 0.17f, 0.12f, 0.55f, c)
        b.cone(-0.08f, 0.55f, 0f, 0.17f, 0.42f, c, tiltZ = 0.55f)
    }

    private fun horns(b: Builder, c: Int, spread: Float) {
        b.cone(0f, 0.02f, spread, 0.09f, 0.38f, c, tiltX = -0.55f)
        b.cone(0f, 0.02f, -spread, 0.09f, 0.38f, c, tiltX = 0.55f)
    }

    private fun viking(b: Builder) {
        b.dome(0.42f, 0.34f, 0.02f, 0x8D96A0, em = 0.05f)
        b.frustum(0.44f, 0.43f, -0.02f, 0.09f, 0x8A5A2B)
        b.cone(0f, 0.12f, 0.38f, 0.08f, 0.34f, 0xF0E4C8, tiltX = -1.0f)
        b.cone(0f, 0.12f, -0.38f, 0.08f, 0.34f, 0xF0E4C8, tiltX = 1.0f)
    }

    private fun propeller(b: Builder) {
        b.dome(0.42f, 0.3f, 0.02f, 0xE0303A)
        b.frustum(0.43f, 0.42f, -0.01f, 0.07f, 0x2F7DE1)
        b.frustum(0.03f, 0.03f, 0.3f, 0.42f, 0x333333)
        b.sphere(0.17f, 0.43f, 0f, 0.05f, 0xF2C230, sx = 3.4f, sy = 0.35f, sz = 1f)
        b.sphere(-0.17f, 0.43f, 0f, 0.05f, 0x3FA34D, sx = 3.4f, sy = 0.35f, sz = 1f)
    }

    private fun flowers(b: Builder) {
        b.torus(0.36f, 0.035f, 0.04f, 0x4E9A3A)
        val cols = intArrayOf(0xFF7FB0, 0xFFF1A6, 0xFFFFFF, 0xB58CFF)
        for (k in 0 until 8) {
            val ang = k * PI.toFloat() / 4f
            b.sphere(0.36f * cos(ang), 0.07f, 0.36f * sin(ang), 0.075f, cols[k % 4])
            b.sphere(0.36f * cos(ang), 0.11f, 0.36f * sin(ang), 0.03f, 0xF2C230)
        }
    }

    private fun santa(b: Builder) {
        b.frustum(0.4f, 0.22f, 0f, 0.36f, 0xD8343A)
        b.cone(-0.06f, 0.36f, 0f, 0.22f, 0.38f, 0xD8343A, tiltZ = 1.0f)
        b.torus(0.41f, 0.07f, 0.02f, 0xF7F7F2)
        b.sphere(-0.36f, 0.49f, 0f, 0.09f, 0xF7F7F2)
    }

    /** Petit constructeur de maillage : triangles à facettes, une couleur par pièce. */
    private class Builder {
        val pos = ArrayList<Float>()
        val col = ArrayList<Int>()
        val em = ArrayList<Float>()

        fun tri(a: FloatArray, b: FloatArray, c: FloatArray, color: Int, e: Float) {
            for (p in arrayOf(a, b, c)) { pos += p[0]; pos += p[1]; pos += p[2] }
            col += color; em += e
        }

        fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, color: Int, e: Float) {
            tri(a, b, c, color, e); tri(a, c, d, color, e)
        }

        /** Tronc de cône vertical (rayons r0 en bas, r1 en haut), fermé en haut. */
        fun frustum(r0: Float, r1: Float, y0: Float, y1: Float, color: Int, em: Float = 0f, seg: Int = 18) {
            for (i in 0 until seg) {
                val a0 = i * 2f * PI.toFloat() / seg; val a1 = (i + 1) * 2f * PI.toFloat() / seg
                val p00 = floatArrayOf(r0 * cos(a0), y0, r0 * sin(a0)); val p01 = floatArrayOf(r0 * cos(a1), y0, r0 * sin(a1))
                val p10 = floatArrayOf(r1 * cos(a0), y1, r1 * sin(a0)); val p11 = floatArrayOf(r1 * cos(a1), y1, r1 * sin(a1))
                quad(p00, p01, p11, p10, color, em)
                if (r1 > 0.001f) tri(floatArrayOf(0f, y1, 0f), p10, p11, color, em)
            }
        }

        /** Cône (base au point donné), éventuellement incliné autour de x (côté) ou de z (avant/arrière). */
        fun cone(x: Float, y: Float, z: Float, r: Float, h: Float, color: Int, em: Float = 0f, tiltX: Float = 0f, tiltZ: Float = 0f, seg: Int = 12) {
            fun tr(p: FloatArray): FloatArray {
                // Rotation autour de z puis de x, puis translation.
                var px = p[0] * cos(tiltZ) - p[1] * sin(tiltZ); var py = p[0] * sin(tiltZ) + p[1] * cos(tiltZ); var pz = p[2]
                val qy = py * cos(tiltX) - pz * sin(tiltX); val qz = py * sin(tiltX) + pz * cos(tiltX)
                py = qy; pz = qz
                return floatArrayOf(px + x, py + y, pz + z)
            }
            val tip = tr(floatArrayOf(0f, h, 0f))
            for (i in 0 until seg) {
                val a0 = i * 2f * PI.toFloat() / seg; val a1 = (i + 1) * 2f * PI.toFloat() / seg
                val p0 = tr(floatArrayOf(r * cos(a0), 0f, r * sin(a0))); val p1 = tr(floatArrayOf(r * cos(a1), 0f, r * sin(a1)))
                tri(p0, p1, tip, color, em)
                tri(tr(floatArrayOf(0f, 0f, 0f)), p1, p0, color, em)
            }
        }

        fun sphere(x: Float, y: Float, z: Float, r: Float, color: Int, em: Float = 0f, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f, seg: Int = 10) {
            val rings = seg / 2 + 1
            fun p(i: Int, j: Int): FloatArray {
                val th = i * PI.toFloat() / rings; val ph = j * 2f * PI.toFloat() / seg
                return floatArrayOf(x + r * sx * sin(th) * cos(ph), y + r * sy * cos(th), z + r * sz * sin(th) * sin(ph))
            }
            for (i in 0 until rings) for (j in 0 until seg) quad(p(i, j), p(i, j + 1), p(i + 1, j + 1), p(i + 1, j), color, em)
        }

        /** Demi-sphère (calotte) de rayon r, hauteur h, posée en y0. */
        fun dome(r: Float, h: Float, y0: Float, color: Int, em: Float = 0f, seg: Int = 18) {
            val rings = 6
            fun p(i: Int, j: Int): FloatArray {
                val th = i * (PI.toFloat() / 2f) / rings; val ph = j * 2f * PI.toFloat() / seg
                return floatArrayOf(r * cos(th) * cos(ph), y0 + h * sin(th), r * cos(th) * sin(ph))
            }
            for (i in 0 until rings) for (j in 0 until seg) quad(p(i, j), p(i, j + 1), p(i + 1, j + 1), p(i + 1, j), color, em)
        }

        fun torus(R: Float, r: Float, y: Float, color: Int, em: Float = 0f, su: Int = 24, sv: Int = 8) {
            fun p(i: Int, j: Int): FloatArray {
                val u = i * 2f * PI.toFloat() / su; val v = j * 2f * PI.toFloat() / sv
                val rr = R + r * cos(v)
                return floatArrayOf(rr * cos(u), y + r * sin(v), rr * sin(u))
            }
            for (i in 0 until su) for (j in 0 until sv) quad(p(i, j), p(i + 1, j), p(i + 1, j + 1), p(i, j + 1), color, em)
        }

        /** Sommets au format KMM4 (24 octets), tous liés à l'os de la tête. */
        fun build(a: HatAnchor, headBone: Int): KmmModel {
            val n = pos.size / 3
            val buf = ByteBuffer.allocateDirect(n * KmmModel.STRIDE).order(ByteOrder.nativeOrder())
            val s = a.size
            val sink = 0.1f * s
            for (t in 0 until n / 3) {
                val v = FloatArray(9) { pos[t * 9 + it] }
                val ux = v[3] - v[0]; val uy = v[4] - v[1]; val uz = v[5] - v[2]
                val wx = v[6] - v[0]; val wy = v[7] - v[1]; val wz = v[8] - v[2]
                var nx = uy * wz - uz * wy; var ny = uz * wx - ux * wz; var nz = ux * wy - uy * wx
                val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f)
                nx /= l; ny /= l; nz /= l
                val c = col[t]
                val e = (em[t] * 254f).toInt().coerceIn(0, 254)
                for (k in 0 until 3) {
                    buf.putFloat(a.x + v[k * 3] * s)
                    buf.putFloat(a.y - sink + v[k * 3 + 1] * s)
                    buf.putFloat(a.z + v[k * 3 + 2] * s)
                    buf.put((nx * 127f).toInt().toByte()); buf.put((ny * 127f).toInt().toByte()); buf.put((nz * 127f).toInt().toByte()); buf.put(0)
                    buf.put(((c shr 16) and 255).toByte()); buf.put(((c shr 8) and 255).toByte()); buf.put((c and 255).toByte()); buf.put(e.toByte())
                    buf.put(headBone.toByte()); buf.put(headBone.toByte()); buf.put(255.toByte()); buf.put(0)
                }
            }
            buf.position(0)
            return KmmModel(
                buf, n, n, 0, 0f, 0f, 1f, 3, 0f, 0f, 0,
                IntArray(0), IntArray(0), IntArray(0), FloatArray(0), FloatArray(0),
            )
        }
    }
}

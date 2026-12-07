package com.evolutechs.kilomorph.gl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Expressions faciales des compagnons. */
enum class Expression { NEUTRE, JOIE, SURPRISE, FIER, FATIGUE, EFFORT }

/** Visage : ouverture des yeux, sourcils, bouche, port de tête. */
private data class Face(
    val eyeOpen: Float, val eyeScale: Float, val browY: Float, val browTilt: Float,
    val mouthOpen: Float, val mouthWide: Float, val headPitch: Float,
)

// Valeurs vérifiées visuellement dans tools/companion-render (rig.js).
private val FACES = mapOf(
    Expression.NEUTRE to Face(1f, 1f, 0f, 0f, 0.35f, 1f, 0f),
    Expression.JOIE to Face(0.45f, 1f, 0.3f, 0.12f, 1.5f, 1.25f, 0.12f),
    Expression.SURPRISE to Face(1.15f, 1.22f, 0.5f, 0.1f, 1.9f, 0.8f, 0.15f),
    Expression.FIER to Face(0.2f, 1f, 0.2f, -0.05f, 0.9f, 1.3f, 0.32f),
    Expression.FATIGUE to Face(0.38f, 1f, -0.12f, 0.4f, 1.1f, 0.9f, -0.25f),
    Expression.EFFORT to Face(0.7f, 1f, -0.18f, -0.4f, 0.8f, 1.15f, -0.05f),
)

/** Posture d'une image : angles et échelles de chaque partie. */
class Pose {
    var breath = 1f
    var headPitch = 0f; var headYaw = 0f; var headRoll = 0f; var headY = 0f
    var tailYaw = 0f; var tailPitch = 0f
    val legs = FloatArray(4)
    var flap = 0f
    var eyeOpen = 1f; var eyeScale = 1f; var lookY = 0f; var lookZ = 0f
    var mouthOpen = 0.35f; var mouthWide = 1f; var browY = 0f; var browTilt = 0f
    var wavePhase = 0f; var waveAmp = 0f; var waveK = 0f
    var eggTilt = 0f; var eggSquash = 1f
    /** Déplacement vertical du compagnon entier (pas, saut), en unités du modèle. */
    var bodyY = 0f
    var roll = 0f
}

/** Matrices 4×4 colonne-major (mêmes conventions que rig.js). */
internal object M4 {
    fun id() = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }
    fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (c in 0 until 4) for (r in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[k * 4 + r] * b[c * 4 + k]
            o[c * 4 + r] = s
        }
        return o
    }
    fun t(x: Float, y: Float, z: Float) = id().also { it[12] = x; it[13] = y; it[14] = z }
    fun s(x: Float, y: Float, z: Float) = id().also { it[0] = x; it[5] = y; it[10] = z }
    fun rx(a: Float) = id().also { val c = cos(a); val s = sin(a); it[5] = c; it[6] = s; it[9] = -s; it[10] = c }
    fun ry(a: Float) = id().also { val c = cos(a); val s = sin(a); it[0] = c; it[2] = -s; it[8] = s; it[10] = c }
    fun rz(a: Float) = id().also { val c = cos(a); val s = sin(a); it[0] = c; it[1] = s; it[4] = -s; it[5] = c }
    fun about(p: FloatArray, m: FloatArray) = mul(t(p[0], p[1], p[2]), mul(m, t(-p[0], -p[1], -p[2])))
}

/** Squelette simple d'un compagnon : une matrice par partie animable (16). */
class Rig(private val model: KmmModel) {
    val kind = model.kind
    private val pv = Array(16) { k -> floatArrayOf(model.pivots[k * 3], model.pivots[k * 3 + 1], model.pivots[k * 3 + 2]) }
    val matrices = FloatArray(256)
    val identity = FloatArray(256).also { for (k in 0 until 16) M4.id().copyInto(it, k * 16) }

    private fun waveZ(x: Float, p: Pose) = p.waveAmp * sin(p.wavePhase + x * p.waveK)
    private fun waveY(x: Float, p: Pose) = p.waveAmp * 0.35f * cos(p.wavePhase * 0.5f + x * p.waveK * 0.5f)

    fun apply(p: Pose) {
        val mats = Array(16) { M4.id() }
        if (kind == 0) {
            val q = 1f / sqrt(p.eggSquash)
            mats[0] = M4.mul(M4.rz(p.eggTilt), M4.mul(M4.rx(p.eggTilt * 0.6f), M4.s(q, p.eggSquash, q)))
        } else {
            val bs = 1f + (p.breath - 1f) * 0.5f
            mats[0] = M4.about(pv[0], M4.s(bs, p.breath, bs))
            val serp = kind == 2
            fun wt(v: FloatArray) = if (serp) M4.t(0f, waveY(v[0], p), waveZ(v[0], p)) else M4.id()
            val h = M4.mul(
                M4.mul(wt(pv[1]), M4.t(0f, p.headY, 0f)),
                M4.about(pv[1], M4.mul(M4.ry(p.headYaw), M4.mul(M4.rz(p.headPitch), M4.rx(p.headRoll)))),
            )
            mats[1] = h
            mats[2] = M4.mul(wt(pv[2]), M4.about(pv[2], M4.mul(M4.ry(p.tailYaw), M4.rz(p.tailPitch))))
            for (l in 0 until 4) mats[3 + l] = M4.about(pv[3 + l], M4.rz(p.legs[l]))
            mats[7] = M4.mul(wt(pv[7]), M4.about(pv[7], M4.rx(p.flap)))
            mats[8] = M4.mul(wt(pv[8]), M4.about(pv[8], M4.rx(-p.flap)))
            val r = model.eyeR
            for (k in 0 until 2) {
                val es = M4.s(p.eyeScale, p.eyeScale * p.eyeOpen, p.eyeScale)
                mats[9 + k] = M4.mul(h, M4.about(pv[9 + k], es))
                mats[11 + k] = M4.mul(h, M4.mul(M4.about(pv[11 + k], es), M4.t(0f, p.lookY * r, p.lookZ * r)))
                mats[14 + k] = M4.mul(h, M4.mul(M4.t(0f, p.browY * r, 0f), M4.about(pv[14 + k], M4.rz(p.browTilt))))
            }
            mats[13] = M4.mul(h, M4.about(pv[13], M4.s(p.mouthWide, p.mouthOpen, p.mouthWide)))
        }
        for (k in 0 until 16) mats[k].copyInto(matrices, k * 16)
    }
}

/**
 * La « vie » d'un compagnon : respiration, clignements, regard qui se promène,
 * queue et ailes, petites humeurs passagères, marche, sauts et réactions.
 */
class Life(private val rig: Rig, private val height: Float, seed: Int) {
    private val rnd = Random(seed)
    /** Humeur de fond. */
    @Volatile var mood = Expression.NEUTRE
    private var burst: Expression? = null
    private var burstLeft = 0f
    private var nextBurst = 8f + rnd.nextFloat() * 6f
    private var blinkT = -1f
    private var nextBlink = 1.5f + rnd.nextFloat() * 2.5f
    private var lookYaw = 0f; private var lookYawTarget = 0f
    private var lookY = 0f; private var lookZ = 0f; private var lookTargetY = 0f; private var lookTargetZ = 0f
    private var nextLook = 2f
    private var hopT = -1f
    private var shakeT = -1f
    private var cur = FACES.getValue(Expression.NEUTRE)
    private var eyeOpen = 1f; private var eyeScale = 1f; private var browY = 0f; private var browTilt = 0f
    private var mouthOpen = 0.35f; private var mouthWide = 1f; private var headPitch = 0f
    private var walkAmt = 0f
    val pose = Pose()

    /** Réaction passagère (appui sur le compagnon, arrivée, etc.). */
    fun react(e: Expression, seconds: Float = 2f, hop: Boolean = true) {
        burst = e
        burstLeft = seconds
        if (hop) hopT = 0f
    }

    val expression: Expression get() = burst ?: mood

    /**
     * Calcule la posture. [walking] : le compagnon se déplace (pattes en mouvement) ;
     * [phase] : phase du pas, en radians (avance avec la distance parcourue).
     */
    fun update(t: Float, dt: Float, walking: Boolean, phase: Float): Pose {
        val p = pose
        // Humeurs passagères quand rien ne se passe.
        if (burst != null) {
            burstLeft -= dt
            if (burstLeft <= 0f) burst = null
        } else if (!walking && mood == Expression.NEUTRE) {
            nextBurst -= dt
            if (nextBurst <= 0f) {
                nextBurst = 9f + rnd.nextFloat() * 8f
                val pick = listOf(Expression.JOIE, Expression.JOIE, Expression.SURPRISE, Expression.FATIGUE, Expression.FIER)[rnd.nextInt(5)]
                react(pick, 1.6f + rnd.nextFloat(), hop = pick == Expression.JOIE && rnd.nextBoolean())
                if (rig.kind == 0) shakeT = 0f
            }
        }
        val e = expression
        val target = FACES.getValue(e)
        val k = min(1f, dt * 7f)
        eyeOpen += (target.eyeOpen - eyeOpen) * k
        eyeScale += (target.eyeScale - eyeScale) * k
        browY += (target.browY - browY) * k
        browTilt += (target.browTilt - browTilt) * k
        mouthOpen += (target.mouthOpen - mouthOpen) * k
        mouthWide += (target.mouthWide - mouthWide) * k
        headPitch += (target.headPitch - headPitch) * k
        walkAmt += ((if (walking) 1f else 0f) - walkAmt) * min(1f, dt * 8f)

        // Clignements.
        nextBlink -= dt
        if (nextBlink <= 0f && blinkT < 0f) { blinkT = 0f; nextBlink = 2.2f + rnd.nextFloat() * 3.5f }
        var blink = 1f
        if (blinkT >= 0f) {
            blinkT += dt
            val u = blinkT / 0.16f
            blink = if (u < 0.5f) 1f - u * 1.84f else 0.08f + (u - 0.5f) * 1.84f
            if (u >= 1f) { blinkT = -1f; blink = 1f }
        }
        // Regard qui se promène.
        nextLook -= dt
        if (nextLook <= 0f) {
            nextLook = 1.8f + rnd.nextFloat() * 2.6f
            lookYawTarget = (rnd.nextFloat() - 0.5f) * 0.7f
            lookTargetY = (rnd.nextFloat() - 0.5f) * 0.25f
            lookTargetZ = (rnd.nextFloat() - 0.5f) * 0.3f
        }
        val lk = min(1f, dt * 3f)
        lookYaw += ((if (walking) 0f else lookYawTarget) - lookYaw) * lk
        lookY += (lookTargetY - lookY) * min(1f, dt * 8f)
        lookZ += (lookTargetZ - lookZ) * min(1f, dt * 8f)

        val tired = e == Expression.FATIGUE
        val breathRate = if (tired || walking) 3.2f else 1.9f
        val breathAmp = if (tired) 0.045f else 0.022f
        p.breath = 1f + sin(t * breathRate) * breathAmp
        p.headY = sin(t * breathRate - 0.6f) * height * 0.006f
        p.headYaw = lookYaw
        p.headRoll = if (e == Expression.SURPRISE || e == Expression.JOIE) sin(t * 2.2f) * 0.08f else 0f
        p.headPitch = headPitch + walkAmt * sin(phase * 2f) * 0.07f
        val happy = e == Expression.JOIE || e == Expression.FIER
        p.tailYaw = when {
            happy -> sin(t * 9f) * 0.38f
            walking -> sin(phase) * 0.22f
            else -> sin(t * 1.7f) * 0.16f
        }
        p.tailPitch = if (tired) -0.15f else sin(t * 0.9f) * 0.05f
        val stride = 0.55f * walkAmt
        p.legs[0] = sin(phase) * stride
        p.legs[3] = sin(phase) * stride
        p.legs[1] = sin(phase + PI.toFloat()) * stride
        p.legs[2] = sin(phase + PI.toFloat()) * stride
        p.flap = when {
            happy || e == Expression.SURPRISE -> 0.2f + sin(t * 8f) * 0.3f
            walking -> 0.08f + sin(phase) * 0.1f
            else -> 0.04f + sin(t * 1.3f) * 0.05f
        }
        p.eyeOpen = eyeOpen * blink
        p.eyeScale = eyeScale
        p.lookY = lookY
        p.lookZ = lookZ
        p.mouthOpen = mouthOpen + if (tired) abs(sin(t * 3.2f)) * 0.5f else 0f
        p.mouthWide = mouthWide
        p.browY = browY
        p.browTilt = browTilt
        // Brise : ondulation du corps, plus vive en déplacement.
        p.waveK = 2f
        p.waveAmp = if (rig.kind == 2) 0.07f + walkAmt * 0.1f else 0f
        p.wavePhase = t * 2f + phase * 0.8f
        // Pas : petits rebonds ; saut de joie.
        var y = abs(sin(phase)) * walkAmt * height * 0.03f
        if (hopT >= 0f) {
            hopT += dt
            val u = hopT / 0.5f
            if (u >= 1f) hopT = -1f else y += 4f * u * (1f - u) * height * 0.16f
        }
        p.roll = sin(phase) * walkAmt * 0.04f
        // L'œuf : se dandine, tremble parfois, sautille pour avancer.
        if (rig.kind == 0) {
            var tilt = sin(t * 1.3f) * 0.04f
            if (shakeT >= 0f) {
                shakeT += dt
                if (shakeT > 0.7f) shakeT = -1f else tilt += sin(shakeT * 40f) * 0.12f * (1f - shakeT / 0.7f)
            }
            if (walking) {
                val hop = abs(sin(phase * 0.5f))
                y += hop * height * 0.18f
                p.eggSquash = 1f - (1f - hop) * 0.12f
                tilt += sin(phase * 0.5f) * 0.1f
            } else {
                p.eggSquash = 1f + sin(t * 1.9f) * 0.015f
            }
            p.eggTilt = tilt
        }
        p.bodyY = y
        rig.apply(p)
        return p
    }
}

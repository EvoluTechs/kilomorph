package com.evolutechs.kilomorph.gl

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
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

private const val DEG = (180.0 / PI).toFloat()

/**
 * Squelette simple d'un compagnon : une matrice par partie animable (16).
 * Calcul sans allocation (tableaux réutilisés) pour éviter les pauses mémoire.
 */
class Rig(private val model: KmmModel) {
    val kind = model.kind
    private val pv = model.pivots
    val matrices = FloatArray(256)
    val identity = FloatArray(256).also { for (k in 0 until 16) Matrix.setIdentityM(it, k * 16) }
    private val h = FloatArray(16)
    private val loc = FloatArray(16)

    private fun waveZ(x: Float, p: Pose) = p.waveAmp * sin(p.wavePhase + x * p.waveK)
    private fun waveY(x: Float, p: Pose) = p.waveAmp * 0.35f * cos(p.wavePhase * 0.5f + x * p.waveK * 0.5f)

    private fun px(k: Int) = pv[k * 3]
    private fun py(k: Int) = pv[k * 3 + 1]
    private fun pz(k: Int) = pv[k * 3 + 2]

    /** Début d'une matrice de partie : ondulation éventuelle, puis pivot. */
    private fun begin(m: FloatArray, off: Int, k: Int, p: Pose, serp: Boolean) {
        Matrix.setIdentityM(m, off)
        if (serp) Matrix.translateM(m, off, 0f, waveY(px(k), p), waveZ(px(k), p))
        Matrix.translateM(m, off, px(k), py(k), pz(k))
    }

    private fun end(m: FloatArray, off: Int, k: Int) = Matrix.translateM(m, off, -px(k), -py(k), -pz(k))

    fun apply(p: Pose) {
        val mm = matrices
        for (k in 0 until 16) Matrix.setIdentityM(mm, k * 16)
        if (kind == 0) {
            val q = 1f / sqrt(p.eggSquash)
            Matrix.rotateM(mm, 0, p.eggTilt * DEG, 0f, 0f, 1f)
            Matrix.rotateM(mm, 0, p.eggTilt * 0.6f * DEG, 1f, 0f, 0f)
            Matrix.scaleM(mm, 0, q, p.eggSquash, q)
            return
        }
        val serp = kind == 2
        val bs = 1f + (p.breath - 1f) * 0.5f
        begin(mm, 0, 0, p, false); Matrix.scaleM(mm, 0, bs, p.breath, bs); end(mm, 0, 0)
        // Tête (et cou) : les yeux, la bouche et les sourcils la suivent.
        Matrix.setIdentityM(h, 0)
        if (serp) Matrix.translateM(h, 0, 0f, waveY(px(1), p), waveZ(px(1), p))
        Matrix.translateM(h, 0, 0f, p.headY, 0f)
        Matrix.translateM(h, 0, px(1), py(1), pz(1))
        Matrix.rotateM(h, 0, p.headYaw * DEG, 0f, 1f, 0f)
        Matrix.rotateM(h, 0, p.headPitch * DEG, 0f, 0f, 1f)
        Matrix.rotateM(h, 0, p.headRoll * DEG, 1f, 0f, 0f)
        end(h, 0, 1)
        h.copyInto(mm, 16)
        begin(mm, 32, 2, p, serp)
        Matrix.rotateM(mm, 32, p.tailYaw * DEG, 0f, 1f, 0f)
        Matrix.rotateM(mm, 32, p.tailPitch * DEG, 0f, 0f, 1f)
        end(mm, 32, 2)
        for (l in 0 until 4) {
            val o = (3 + l) * 16
            begin(mm, o, 3 + l, p, false); Matrix.rotateM(mm, o, p.legs[l] * DEG, 0f, 0f, 1f); end(mm, o, 3 + l)
        }
        begin(mm, 7 * 16, 7, p, serp); Matrix.rotateM(mm, 7 * 16, p.flap * DEG, 1f, 0f, 0f); end(mm, 7 * 16, 7)
        begin(mm, 8 * 16, 8, p, serp); Matrix.rotateM(mm, 8 * 16, -p.flap * DEG, 1f, 0f, 0f); end(mm, 8 * 16, 8)
        val r = model.eyeR
        for (k in 0 until 2) {
            // Œil.
            begin(loc, 0, 9 + k, p, false)
            Matrix.scaleM(loc, 0, p.eyeScale, p.eyeScale * p.eyeOpen, p.eyeScale)
            end(loc, 0, 9 + k)
            Matrix.multiplyMM(mm, (9 + k) * 16, h, 0, loc, 0)
            // Pupille : suit la paupière et le regard.
            begin(loc, 0, 11 + k, p, false)
            Matrix.scaleM(loc, 0, p.eyeScale, p.eyeScale * p.eyeOpen, p.eyeScale)
            end(loc, 0, 11 + k)
            Matrix.translateM(loc, 0, 0f, p.lookY * r, p.lookZ * r)
            Matrix.multiplyMM(mm, (11 + k) * 16, h, 0, loc, 0)
            // Sourcil.
            Matrix.setIdentityM(loc, 0)
            Matrix.translateM(loc, 0, 0f, p.browY * r, 0f)
            Matrix.translateM(loc, 0, px(14 + k), py(14 + k), pz(14 + k))
            Matrix.rotateM(loc, 0, p.browTilt * DEG, 0f, 0f, 1f)
            end(loc, 0, 14 + k)
            Matrix.multiplyMM(mm, (14 + k) * 16, h, 0, loc, 0)
        }
        begin(loc, 0, 13, p, false)
        Matrix.scaleM(loc, 0, p.mouthWide, p.mouthOpen, p.mouthWide)
        end(loc, 0, 13)
        Matrix.multiplyMM(mm, 13 * 16, h, 0, loc, 0)
    }
}

/** Lissage exponentiel indépendant de la fréquence d'affichage. */
private fun approach(cur: Float, target: Float, rate: Float, dt: Float) = cur + (target - cur) * (1f - exp(-rate * dt))

/**
 * La « vie » d'un compagnon : respiration, clignements, regard qui se promène,
 * queue et ailes, petites humeurs passagères, marche, sauts et réactions.
 * Toutes les transitions sont lissées : aucun mouvement ne change brusquement.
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
    private var eyeOpen = 1f; private var eyeScale = 1f; private var browY = 0f; private var browTilt = 0f
    private var mouthOpen = 0.35f; private var mouthWide = 1f; private var headPitch = 0f
    private var walkAmt = 0f
    private var happyAmt = 0f; private var surpriseAmt = 0f; private var tiredAmt = 0f
    private var breathPhase = 0f; private var breathRate = 1.9f; private var breathAmp = 0.022f
    private var wagPhase = 0f; private var wagRate = 1.7f
    private var flapPhase = 0f; private var flapRate = 1.3f
    val pose = Pose()

    /** Réaction passagère (appui sur le compagnon, arrivée, etc.). */
    fun react(e: Expression, seconds: Float = 2f, hop: Boolean = true) {
        burst = e
        burstLeft = seconds
        if (hop && hopT < 0f) hopT = 0f
    }

    val expression: Expression get() = burst ?: mood

    /**
     * Calcule la posture. [walk] : 0 à 1, part de marche (pattes en mouvement) ;
     * [phase] : phase du pas, en radians (avance avec la distance parcourue).
     */
    fun update(t: Float, dt: Float, walk: Float, phase: Float): Pose {
        val p = pose
        val walking = walk > 0.05f
        // Humeurs passagères quand rien ne se passe.
        if (burst != null) {
            burstLeft -= dt
            if (burstLeft <= 0f) burst = null
        } else if (!walking && mood == Expression.NEUTRE) {
            nextBurst -= dt
            if (nextBurst <= 0f) {
                nextBurst = 9f + rnd.nextFloat() * 8f
                val pick = when (rnd.nextInt(5)) { 0, 1 -> Expression.JOIE; 2 -> Expression.SURPRISE; 3 -> Expression.FATIGUE; else -> Expression.FIER }
                react(pick, 1.8f + rnd.nextFloat(), hop = pick == Expression.JOIE && rnd.nextBoolean())
                if (rig.kind == 0) shakeT = 0f
            }
        }
        val e = expression
        val target = FACES.getValue(e)
        eyeOpen = approach(eyeOpen, target.eyeOpen, 6f, dt)
        eyeScale = approach(eyeScale, target.eyeScale, 6f, dt)
        browY = approach(browY, target.browY, 6f, dt)
        browTilt = approach(browTilt, target.browTilt, 6f, dt)
        mouthOpen = approach(mouthOpen, target.mouthOpen, 7f, dt)
        mouthWide = approach(mouthWide, target.mouthWide, 7f, dt)
        headPitch = approach(headPitch, target.headPitch, 4f, dt)
        walkAmt = approach(walkAmt, walk.coerceIn(0f, 1f), 6f, dt)
        happyAmt = approach(happyAmt, if (e == Expression.JOIE || e == Expression.FIER) 1f else 0f, 4f, dt)
        surpriseAmt = approach(surpriseAmt, if (e == Expression.SURPRISE) 1f else 0f, 5f, dt)
        tiredAmt = approach(tiredAmt, if (e == Expression.FATIGUE) 1f else 0f, 3f, dt)

        // Clignements (fermeture et ouverture en douceur).
        nextBlink -= dt
        if (nextBlink <= 0f && blinkT < 0f) { blinkT = 0f; nextBlink = 2.2f + rnd.nextFloat() * 3.5f }
        var blink = 1f
        if (blinkT >= 0f) {
            blinkT += dt
            val u = blinkT / 0.2f
            if (u >= 1f) blinkT = -1f else blink = 1f - 0.92f * sin(u * PI.toFloat())
        }
        // Regard qui se promène.
        nextLook -= dt
        if (nextLook <= 0f) {
            nextLook = 1.8f + rnd.nextFloat() * 2.6f
            lookYawTarget = (rnd.nextFloat() - 0.5f) * 0.7f
            lookTargetY = (rnd.nextFloat() - 0.5f) * 0.25f
            lookTargetZ = (rnd.nextFloat() - 0.5f) * 0.3f
        }
        lookYaw = approach(lookYaw, lookYawTarget * (1f - walkAmt), 2.2f, dt)
        lookY = approach(lookY, lookTargetY, 6f, dt)
        lookZ = approach(lookZ, lookTargetZ, 6f, dt)

        // Oscillateurs à phase continue : changer de rythme ne crée jamais de saut.
        breathRate = approach(breathRate, 1.9f + 1.3f * maxOf(tiredAmt, walkAmt), 2f, dt)
        breathAmp = approach(breathAmp, 0.022f + 0.023f * tiredAmt, 2f, dt)
        breathPhase += dt * breathRate
        wagRate = approach(wagRate, 1.7f + 7.3f * happyAmt, 3f, dt)
        wagPhase += dt * wagRate
        flapRate = approach(flapRate, 1.3f + 6.7f * maxOf(happyAmt, surpriseAmt), 3f, dt)
        flapPhase += dt * flapRate

        p.breath = 1f + sin(breathPhase) * breathAmp
        p.headY = sin(breathPhase - 0.6f) * height * 0.006f
        p.headYaw = lookYaw
        p.headRoll = sin(t * 2.2f) * 0.08f * maxOf(happyAmt, surpriseAmt)
        p.headPitch = headPitch + walkAmt * sin(phase * 2f) * 0.06f
        val still = 1f - walkAmt
        p.tailYaw = sin(wagPhase) * (0.16f + 0.22f * happyAmt) * still + sin(phase) * 0.22f * walkAmt
        p.tailPitch = sin(t * 0.9f) * 0.05f - 0.15f * tiredAmt
        val stride = 0.55f * walkAmt
        p.legs[0] = sin(phase) * stride
        p.legs[3] = sin(phase) * stride
        p.legs[1] = -sin(phase) * stride
        p.legs[2] = -sin(phase) * stride
        val excited = maxOf(happyAmt, surpriseAmt)
        p.flap = (0.04f + 0.16f * excited + sin(flapPhase) * (0.05f + 0.25f * excited)) * still +
            (0.08f + sin(phase) * 0.1f) * walkAmt
        p.eyeOpen = eyeOpen * blink
        p.eyeScale = eyeScale
        p.lookY = lookY
        p.lookZ = lookZ
        p.mouthOpen = mouthOpen + abs(sin(breathPhase)) * 0.5f * tiredAmt
        p.mouthWide = mouthWide
        p.browY = browY
        p.browTilt = browTilt
        // Brise : ondulation du corps, plus vive en déplacement.
        p.waveK = 2f
        p.waveAmp = if (rig.kind == 2) 0.07f + walkAmt * 0.1f else 0f
        p.wavePhase = t * 2f + phase * 0.8f
        // Pas : petits rebonds ; saut de joie (montée et réception adoucies).
        var y = abs(sin(phase)) * walkAmt * height * 0.03f
        if (hopT >= 0f) {
            hopT += dt
            val u = hopT / 0.55f
            if (u >= 1f) hopT = -1f else y += sin(u * PI.toFloat()).let { it * it } * height * 0.16f
        }
        p.roll = sin(phase) * walkAmt * 0.04f
        // L'œuf : se dandine, tremble parfois, sautille pour avancer.
        if (rig.kind == 0) {
            var tilt = sin(t * 1.3f) * 0.04f
            if (shakeT >= 0f) {
                shakeT += dt
                if (shakeT > 0.7f) shakeT = -1f else tilt += sin(shakeT * 40f) * 0.12f * sin(shakeT / 0.7f * PI.toFloat())
            }
            val hop = abs(sin(phase * 0.5f))
            y += hop * walkAmt * height * 0.18f
            p.eggSquash = 1f + sin(t * 1.9f) * 0.015f * still - (1f - hop) * 0.12f * walkAmt
            tilt += sin(phase * 0.5f) * 0.1f * walkAmt
            p.eggTilt = tilt
        }
        p.bodyY = y
        rig.apply(p)
        return p
    }
}

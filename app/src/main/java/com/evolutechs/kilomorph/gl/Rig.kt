package com.evolutechs.kilomorph.gl

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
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

// Valeurs vérifiées visuellement dans tools/companion-render (rig-preview.js).
private val FACES = mapOf(
    Expression.NEUTRE to Face(1f, 1f, 0f, 0f, 0.35f, 1f, 0f),
    Expression.JOIE to Face(0.45f, 1f, 0.3f, 0.12f, 1.5f, 1.25f, 0.12f),
    Expression.SURPRISE to Face(1.15f, 1.22f, 0.5f, 0.1f, 1.9f, 0.8f, 0.15f),
    Expression.FIER to Face(0.2f, 1f, 0.2f, -0.05f, 0.9f, 1.3f, 0.32f),
    Expression.FATIGUE to Face(0.38f, 1f, -0.12f, 0.4f, 1.1f, 0.9f, -0.25f),
    Expression.EFFORT to Face(0.7f, 1f, -0.18f, -0.4f, 0.8f, 1.15f, -0.05f),
)

/** Rôle anatomique d'un os (identique à export.js). */
object Role {
    const val ROOT = 0; const val SPINE = 1; const val CHEST = 2; const val NECK = 3; const val HEAD = 4
    const val MOUTH = 5; const val EYE_L = 6; const val EYE_R = 7; const val PUPIL_L = 8; const val PUPIL_R = 9
    const val BROW_L = 10; const val BROW_R = 11; const val TAIL = 12; const val LEG_UP = 13; const val LEG_LOW = 14
    const val WING_L = 15; const val WING_R = 16; const val SEG = 17; const val FOOT = 18
    const val ARM_UP = 19; const val ARM_LOW = 20; const val HAND = 21
}

private const val DEG = (180.0 / PI).toFloat()
const val MAX_BONES = 30

/**
 * Squelette articulé : bassin, colonne, poitrail, cou, tête, queue en segments,
 * pattes (cuisse ou épaule, puis genou), ailes, et os du visage. Chaque sommet de la
 * peau suit un ou deux os, ce qui plie le corps en douceur aux articulations.
 * Calcul sans allocation (tableaux réutilisés).
 */
class Skeleton(model: KmmModel) {
    val kind = model.kind
    val count = model.boneCount
    val parent = model.boneParent
    val role = model.boneRole
    val rank = model.boneRank
    val pivot = model.bonePivot
    val yaw = FloatArray(count); val pitch = FloatArray(count); val roll = FloatArray(count)
    val sx = FloatArray(count); val sy = FloatArray(count); val sz = FloatArray(count)
    val tx = FloatArray(count); val ty = FloatArray(count); val tz = FloatArray(count)
    /** Matrices monde (16 flottants par os), valables après [compute]. */
    val world = FloatArray(max(1, count) * 16)
    private val loc = FloatArray(16)
    /** Os envoyés au shader : 3 lignes (vec4) par os. */
    val rows = FloatArray(MAX_BONES * 12)
    val identityRows = FloatArray(MAX_BONES * 12).also { for (b in 0 until MAX_BONES) { it[b * 12] = 1f; it[b * 12 + 5] = 1f; it[b * 12 + 10] = 1f } }

    init { identityRows.copyInto(rows); reset() }

    fun reset() {
        yaw.fill(0f); pitch.fill(0f); roll.fill(0f)
        sx.fill(1f); sy.fill(1f); sz.fill(1f)
        tx.fill(0f); ty.fill(0f); tz.fill(0f)
    }

    fun compute() {
        for (i in 0 until count) {
            val px = pivot[i * 3]; val py = pivot[i * 3 + 1]; val pz = pivot[i * 3 + 2]
            Matrix.setIdentityM(loc, 0)
            Matrix.translateM(loc, 0, px + tx[i], py + ty[i], pz + tz[i])
            if (yaw[i] != 0f) Matrix.rotateM(loc, 0, yaw[i] * DEG, 0f, 1f, 0f)
            if (pitch[i] != 0f) Matrix.rotateM(loc, 0, pitch[i] * DEG, 0f, 0f, 1f)
            if (roll[i] != 0f) Matrix.rotateM(loc, 0, roll[i] * DEG, 1f, 0f, 0f)
            Matrix.scaleM(loc, 0, sx[i], sy[i], sz[i])
            Matrix.translateM(loc, 0, -px, -py, -pz)
            val p = parent[i]
            if (p >= 0) Matrix.multiplyMM(world, i * 16, world, p * 16, loc, 0) else loc.copyInto(world, i * 16)
            val o = i * 12
            for (r in 0 until 3) {
                rows[o + r * 4] = world[i * 16 + r]
                rows[o + r * 4 + 1] = world[i * 16 + 4 + r]
                rows[o + r * 4 + 2] = world[i * 16 + 8 + r]
                rows[o + r * 4 + 3] = world[i * 16 + 12 + r]
            }
        }
    }
}

private fun wrap(a: Float): Float {
    var x = a
    while (x > PI) x -= (2 * PI).toFloat()
    while (x < -PI) x += (2 * PI).toFloat()
    return x
}

private fun smoothstep(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

/**
 * Pattes pilotées par cinématique inverse (deux os + pied) : on choisit où poser
 * chaque pied, les angles de la cuisse et de la jambe s'en déduisent. Pendant l'appui
 * le pied reste fixe au sol (il recule exactement de ce que le corps avance), pendant
 * le pas il se lève en arc, se déroule au décollage et se pose à plat. Genou vers
 * l'avant pour les pattes avant, jarret vers l'arrière pour les pattes arrière.
 */
private class Legs(private val sk: Skeleton) {
    val n: Int
    private val up = IntArray(4); private val low = IntArray(4); private val foot = IntArray(4)
    private val front = BooleanArray(4)
    private val l1 = FloatArray(4); private val l2 = FloatArray(4)
    private val rest0 = FloatArray(4); private val rest1 = FloatArray(4)
    val legLen: Float
    private val inv = FloatArray(16)
    private val v = FloatArray(4)
    private val r = FloatArray(4)

    init {
        var c = 0
        for (k in 0 until 4) {
            val u = find(Role.LEG_UP, k); val l = find(Role.LEG_LOW, k); val f = find(Role.FOOT, k)
            if (u < 0 || l < 0 || f < 0) continue
            up[c] = u; low[c] = l; foot[c] = f; front[c] = k < 2
            val p = sk.pivot
            val hx = p[u * 3]; val hy = p[u * 3 + 1]; val kx = p[l * 3]; val ky = p[l * 3 + 1]; val ax = p[f * 3]; val ay = p[f * 3 + 1]
            l1[c] = hypot(kx - hx, ky - hy); l2[c] = hypot(ax - kx, ay - ky)
            rest0[c] = atan2(ky - hy, kx - hx); rest1[c] = atan2(ay - ky, ax - kx)
            c++
        }
        n = c
        legLen = if (c == 0) 0f else (0 until c).map { l1[it] + l2[it] }.average().toFloat()
    }

    private fun find(role: Int, rank: Int): Int {
        for (i in 0 until sk.count) if (sk.role[i] == role && sk.rank[i] == rank) return i
        return -1
    }

    /** Avancée du corps (unités du modèle) pendant l'appui d'un pied. */
    val stride: Float get() = (legLen * 0.9f).coerceIn(0.12f, 0.6f)

    /**
     * Pose les pattes. [phase] : cycle de pas (radians) ; [walk] : 0 à 1 ;
     * [air] : 0 à 1 pendant un saut, [airLift] : hauteur du saut (unités du modèle) ;
     * [rear] : 0 à 1 quand il se cabre (pattes avant repliées contre le poitrail).
     */
    fun solve(t: Float, phase: Float, walk: Float, strideScale: Float, air: Float, airLift: Float, rear: Float, run: Float, athlete: Boolean = false) {
        val p = sk.pivot
        val w = sk.world
        val twoPi = (2 * PI).toFloat()
        for (k in 0 until n) {
            val iu = up[k]; val il = low[k]; val iff = foot[k]
            val par = sk.parent[iu]
            val hx = p[iu * 3]; val hy = p[iu * 3 + 1]
            val ax = p[iff * 3]; val ay = p[iff * 3 + 1]; val az = p[iff * 3 + 2]
            val ll = l1[k] + l2[k]
            // Cycle de pas : appui (pied fixe au sol) puis pas (pied levé en arc).
            val rank = sk.rank[iu]
            val off = if (rank == 0 || rank == 3) 0f else PI.toFloat()
            var u = (phase + off) / twoPi
            u -= floor(u)
            // Course : grandes enjambées, appui court, pieds levés plus haut (phase de vol).
            val stride = this.stride * strideScale * (1f + 0.6f * run)
            val lh = 0.32f * ll * (1f + 0.8f * run)
            val stance = 0.5f - 0.22f * run
            var fx: Float; var lift: Float; var fang: Float
            if (athlete) {
                // Coureur humain : appui court sous le bassin, talon qui remonte vers la fesse
                // juste après la poussée, puis genou qui revient devant (identique à la marche si run = 0).
                val sA = this.stride * strideScale * (1f + 0.25f * run)
                val lA = 0.32f * ll * (1f + 1.1f * run)
                val stA = 0.5f - 0.14f * run
                val front = 0.5f - 0.1f * run
                if (u < stA) {
                    val st = u / stA
                    fx = sA * (front - st)
                    val r0 = 0.7f - 0.1f * run
                    val roll = smoothstep((st - r0) / (1f - r0))
                    lift = (0.12f + 0.02f * run) * lA * roll
                    fang = -(0.6f + 0.1f * run) * roll
                } else {
                    val sw = (u - stA) / (1f - stA)
                    fx = sA * (front - 1f + smoothstep(sw))
                    val arc = sin(PI.toFloat() * sw.toDouble().pow((1f - 0.55f * run).toDouble()).toFloat())
                    lift = lA * arc + 0.12f * lA * (1f - sw) * (1f - smoothstep(sw * 3f))
                    fang = -(0.6f + 0.1f * run + 0.35f * arc) * (1f - smoothstep(sw * 1.25f)) + 0.12f * arc * sw * (1f - run)
                }
            } else if (u < stance) {
                val st = u / stance
                fx = stride * (0.5f - st)
                val roll = smoothstep((st - 0.7f) / 0.3f) // le talon se lève, les orteils restent posés
                lift = 0.12f * lh * roll
                fang = -0.6f * roll
            } else {
                val sw = (u - stance) / (1f - stance)
                val arc = sin(sw * PI.toFloat())
                fx = stride * (-0.5f + smoothstep(sw))
                lift = lh * arc + 0.12f * lh * (1f - sw) * (1f - smoothstep(sw * 3f))
                fang = -(0.6f + 0.35f * arc) * (1f - smoothstep(sw * 1.25f)) + 0.12f * arc * sw
            }
            fx *= walk; lift *= walk; fang *= walk
            // Saut : pieds qui quittent le sol, pattes repliées sous le corps.
            var tx = ax + fx + air * 0.12f * ll * (if (front[k]) 1f else -1f)
            var ty = ay + lift + air * airLift
            var tz = az
            fang -= air * 0.5f
            // Cabré : pattes avant ramenées contre le poitrail, qui pédalent.
            if (front[k] && rear > 0.001f) {
                v[0] = ax + 0.3f * ll; v[1] = ay + 0.55f * ll + sin(t * 9f + rank * PI.toFloat()) * 0.08f * ll; v[2] = az; v[3] = 1f
                Matrix.multiplyMV(r, 0, w, par * 16, v, 0)
                tx += (r[0] - tx) * rear; ty += (r[1] - ty) * rear; tz += (r[2] - tz) * rear
                fang += (-1.1f - fang) * rear
            }
            // Cible ramenée dans le repère de repos du parent (bassin ou poitrail).
            Matrix.invertM(inv, 0, w, par * 16)
            v[0] = tx; v[1] = ty; v[2] = tz; v[3] = 1f
            Matrix.multiplyMV(r, 0, inv, 0, v, 0)
            val dx = r[0] - hx; val dy = r[1] - hy
            val a = l1[k]; val b = l2[k]
            val d = hypot(dx, dy).coerceIn(max(abs(a - b) + 1e-3f, 0.3f * ll), 0.995f * ll)
            val phi = atan2(dy, dx)
            val alpha = acos(((a * a + d * d - b * b) / (2f * a * d)).coerceIn(-1f, 1f))
            val thU = phi + (if (front[k]) alpha else -alpha)
            val kx = hx + a * cos(thU); val ky = hy + a * sin(thU)
            val thL = atan2(hy + d * sin(phi) - ky, hx + d * cos(phi) - kx)
            val pu = wrap(thU - rest0[k])
            val pl = wrap(thL - rest1[k] - pu)
            sk.pitch[iu] = pu
            sk.pitch[il] = pl
            // Pied : angle voulu par rapport au sol, moins l'inclinaison du corps et de la patte.
            val body = atan2(w[par * 16 + 1], w[par * 16])
            sk.pitch[iff] = wrap(fang - body - pu - pl)
        }
    }
}

/** Lissage exponentiel indépendant de la fréquence d'affichage. */
private fun approach(cur: Float, target: Float, rate: Float, dt: Float) = cur + (target - cur) * (1f - exp(-rate * dt))

/**
 * La « vie » d'un compagnon, sur son squelette : respiration du poitrail, clignements,
 * regard (cou et tête se partagent le mouvement), queue qui ondule segment par segment,
 * marche en diagonale avec genoux qui plient et colonne qui se balance, sauts et
 * réactions, expressions du visage. Toutes les transitions sont lissées.
 */
class Life(private val sk: Skeleton, private val height: Float, private val eyeR: Float, seed: Int) {
    private val rnd = Random(seed)
    /** Humeur de fond. */
    @Volatile var mood = Expression.NEUTRE
    private var burst: Expression? = null
    private var burstLeft = 0f
    private var nextBurst = 8f + rnd.nextFloat() * 6f
    private var blinkT = -1f
    private var nextBlink = 1.5f + rnd.nextFloat() * 2.5f
    private var lookYaw = 0f; private var lookYawTarget = 0f
    private var lookPitch = 0f; private var lookPitchTarget = 0f
    private var lookY = 0f; private var lookZ = 0f; private var lookTargetY = 0f; private var lookTargetZ = 0f
    private var nextLook = 2f
    private var hopT = -1f
    private var hopHeight = 0.16f
    private var shakeT = -1f
    private var eyeOpen = 1f; private var eyeScale = 1f; private var browY = 0f; private var browTilt = 0f
    private var mouthOpen = 0.35f; private var mouthWide = 1f; private var headPitch = 0f
    private var walkAmt = 0f
    private var runAmt = 0f
    /**
     * Part de course (0 à 1), donnée par la scène quand le compagnon avance plus vite que
     * sa cadence maximale : le pas est alors plafonné et l'allure devient une course.
     */
    var run = 0f
    /** Cadence maximale (cycles de pas par seconde) : au-delà, les pattes scintilleraient. */
    val maxCadence: Float get() = when (sk.kind) { 4 -> 0.9f; 1, 5 -> 2.6f; 6 -> 2.5f; else -> 2.3f }
    /** Coureur humain (genre 6) : bipède à la foulée de course réaliste. */
    private val athlete = sk.kind == 6
    private val biped = sk.kind == 3 || athlete
    private var happyAmt = 0f; private var surpriseAmt = 0f; private var tiredAmt = 0f; private var proudAmt = 0f
    private var breathPhase = 0f; private var breathRate = 1.9f; private var breathAmp = 0.022f
    private var wagPhase = 0f; private var wagRate = 1.7f
    private var flapPhase = 0f; private var flapRate = 1.3f
    private var wavePhase = 0f
    private var lastDt = 1f / 60f
    private val legs = Legs(sk)
    private val armP = FloatArray(2); private val armR = FloatArray(2); private val foreP = FloatArray(2)
    private var lanternP = 0f; private var lanternVel = 0f
    /** Longueur du pas (1 = sans glisser sur un chemin ; plus court pour piétiner sur place). */
    var strideScale = 1f
    /** Distance (unités du modèle) parcourue par le corps pendant un demi-cycle de pas. */
    val stride: Float get() = when {
        legs.n > 0 -> legs.stride
        sk.kind == 5 -> 0.2f * height
        sk.kind == 4 -> 0.6f * height
        else -> 0.571f
    }
    // Célébration de victoire : se cabre en criant, ailes grandes ouvertes, puis sauts de joie.
    private var celebT = -1f
    private var rear = 0f
    private var cheer = 0f
    private var hopsDone = 0
    /** Célébration choisie en boutique : 0 classique, 1 toupie, 2 salto, 3 danse, 4 super saut. */
    private var emote = 0
    private var emoteYaw = 0f; private var emotePitch = 0f; private var emoteRoll = 0f

    /** Réaction passagère (appui sur le compagnon, arrivée, etc.). */
    fun react(e: Expression, seconds: Float = 2f, hop: Boolean = true, hopScale: Float = 1f) {
        burst = e
        burstLeft = seconds
        if (hop && hopT < 0f) { hopT = 0f; hopHeight = 0.16f * hopScale }
    }

    /** Pose de victoire (environ 3,4 s) : cabré et cri de joie, puis trois sauts. */
    fun celebrate(emote: Int = 0) {
        this.emote = emote
        celebT = 0f
        hopsDone = 0
        emoteYaw = 0f; emotePitch = 0f; emoteRoll = 0f
        burst = Expression.FIER
        burstLeft = 1.2f
        if (sk.kind == 0) shakeT = 0f
    }

    val celebrating: Boolean get() = celebT >= 0f

    val expression: Expression get() = burst ?: mood

    /**
     * Anime le squelette pour cette image. [walk] : 0 à 1, part de marche ;
     * [phase] : phase du pas en radians (avance avec la distance parcourue).
     */
    fun update(t: Float, dt: Float, walk: Float, phase: Float) {
        lastDt = dt
        val walking = walk > 0.05f
        if (burst != null) {
            burstLeft -= dt
            if (burstLeft <= 0f) burst = null
        } else if (!walking && mood == Expression.NEUTRE) {
            nextBurst -= dt
            if (nextBurst <= 0f) {
                nextBurst = 9f + rnd.nextFloat() * 8f
                val pick = when (rnd.nextInt(5)) { 0, 1 -> Expression.JOIE; 2 -> Expression.SURPRISE; 3 -> Expression.FATIGUE; else -> Expression.FIER }
                react(pick, 1.8f + rnd.nextFloat(), hop = pick == Expression.JOIE && rnd.nextBoolean())
                if (sk.kind == 0) shakeT = 0f
            }
        }
        // Déroulé de la célébration.
        var rearTarget = 0f
        var cheerTarget = 0f
        if (celebT >= 0f) {
            celebT += dt
            val c = celebT
            rearTarget = if (c < 1.15f) 1f else 0f
            cheerTarget = if (c < 2.9f) 1f else 0f
            val hopAt = floatArrayOf(1.2f, 1.85f, 2.5f)
            if (hopsDone < 3 && c >= hopAt[hopsDone]) {
                hopT = 0f
                hopHeight = 0.16f * (if (hopsDone == 2) 1.55f else 1.2f)
                if (emote == 2 && hopsDone == 1) hopHeight = 0.16f * 2.1f
                if (emote == 4 && hopsDone == 2) hopHeight = 0.16f * 3.2f
                if (sk.kind == 0) shakeT = 0f
                hopsDone++
                burst = Expression.JOIE; burstLeft = 1.4f
            }
            val tw = (2f * PI).toFloat()
            when (emote) {
                1 -> emoteYaw = 2f * tw * smoothstep((c - 1.15f) / 1.5f)
                2 -> emotePitch = tw * smoothstep((c - 1.88f) / 0.5f)
                3 -> { emoteRoll = sin(c * 13f) * 0.22f * (if (c in 1.1f..3.0f) 1f else 0f); emoteYaw = sin(c * 6.5f) * 0.35f * (if (c in 1.1f..3.0f) 1f else 0f) }
            }
            if (c > 3.4f) { celebT = -1f; emoteYaw = 0f; emotePitch = 0f; emoteRoll = 0f }
        }
        rear = approach(rear, rearTarget, if (rearTarget > rear) 5f else 4f, dt)
        cheer = approach(cheer, cheerTarget, 4f, dt)
        val e = expression
        val f = FACES.getValue(e)
        eyeOpen = approach(eyeOpen, f.eyeOpen, 6f, dt)
        eyeScale = approach(eyeScale, f.eyeScale, 6f, dt)
        browY = approach(browY, f.browY, 6f, dt)
        browTilt = approach(browTilt, f.browTilt, 6f, dt)
        mouthOpen = approach(mouthOpen, f.mouthOpen, 7f, dt)
        mouthWide = approach(mouthWide, f.mouthWide, 7f, dt)
        headPitch = approach(headPitch, f.headPitch, 4f, dt)
        walkAmt = approach(walkAmt, walk.coerceIn(0f, 1f), 6f, dt)
        runAmt = approach(runAmt, run.coerceIn(0f, 1f) * walkAmt, 4f, dt)
        happyAmt = approach(happyAmt, if (e == Expression.JOIE || e == Expression.FIER) 1f else 0f, 4f, dt)
        proudAmt = approach(proudAmt, if (e == Expression.FIER) 1f else 0f, 3f, dt)
        surpriseAmt = approach(surpriseAmt, if (e == Expression.SURPRISE) 1f else 0f, 5f, dt)
        tiredAmt = approach(tiredAmt, if (e == Expression.FATIGUE) 1f else 0f, 3f, dt)

        // Clignements.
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
            lookYawTarget = (rnd.nextFloat() - 0.5f) * 0.8f
            lookPitchTarget = (rnd.nextFloat() - 0.4f) * 0.25f
            lookTargetY = (rnd.nextFloat() - 0.5f) * 0.25f
            lookTargetZ = (rnd.nextFloat() - 0.5f) * 0.3f
        }
        val still = 1f - walkAmt
        lookYaw = approach(lookYaw, lookYawTarget * still, 2.2f, dt)
        lookPitch = approach(lookPitch, lookPitchTarget * still, 2.2f, dt)
        lookY = approach(lookY, lookTargetY, 6f, dt)
        lookZ = approach(lookZ, lookTargetZ, 6f, dt)

        // Oscillateurs à phase continue.
        breathRate = approach(breathRate, 1.9f + 1.3f * max(tiredAmt, walkAmt), 2f, dt)
        breathAmp = approach(breathAmp, 0.022f + 0.023f * tiredAmt, 2f, dt)
        breathPhase += dt * breathRate
        wagRate = approach(wagRate, 1.7f + 7.3f * happyAmt + 4f * cheer, 3f, dt)
        wagPhase += dt * wagRate
        flapRate = approach(flapRate, 1.3f + 6.7f * max(happyAmt, surpriseAmt) + 5f * cheer, 3f, dt)
        flapPhase += dt * flapRate
        wavePhase += dt * (1.8f + 3.2f * walkAmt)

        // Saut : montée et réception adoucies ; les pattes se replient en l'air.
        var air = 0f
        if (hopT >= 0f) {
            hopT += dt
            val u = hopT / 0.55f
            if (u >= 1f) hopT = -1f else air = sin(u * PI.toFloat()).let { it * it }
        }
        val breath = sin(breathPhase) * breathAmp
        val excited = max(happyAmt, surpriseAmt)
        val flap = (0.04f + 0.16f * excited + sin(flapPhase) * (0.05f + 0.25f * excited)) * still +
            (0.08f + sin(phase) * 0.1f) * walkAmt + rear * 0.55f + sin(flapPhase) * 0.2f * cheer
        val nod = sin(phase * 2f) * 0.05f * walkAmt
        var seg0Yaw = 0f

        sk.reset()
        for (i in 0 until sk.count) {
            val k = sk.rank[i]
            when (sk.role[i]) {
                Role.ROOT -> {
                    sk.ty[i] = (-cos(2f * phase) * 0.025f * walkAmt + air * hopHeight + (if (biped) 0f else rear * 0.1f)) * height
                    sk.roll[i] = sin(phase) * 0.03f * walkAmt + sin(t * 0.5f) * 0.012f * still
                    // Course : rebond à chaque foulée et buste penché en avant.
                    if (athlete) {
                        // Le corps est au plus bas à mi-appui, au plus haut pendant la phase de vol.
                        sk.ty[i] += (-cos(2f * (phase - PI.toFloat() * 0.36f)) * 0.03f * height - 0.03f * legs.legLen) * runAmt
                        sk.ty[i] += cos(2f * phase) * 0.025f * walkAmt * height * runAmt // annule le rebond de marche
                    } else if (sk.kind != 4) sk.ty[i] += abs(sin(phase)) * 0.07f * height * runAmt
                    if (biped) {
                        sk.pitch[i] -= (if (athlete) 0.13f else 0.16f) * runAmt
                        // Bipède : bassin qui tourne avec les pas, genoux souples.
                        sk.yaw[i] = sin(phase) * (0.1f + (if (athlete) 0.06f * runAmt else 0f)) * walkAmt
                        sk.ty[i] -= legs.legLen * (0.05f + 0.04f * walkAmt) * (1f - air)
                    }
                    if (sk.kind == 1) {
                        sk.pitch[i] = rear * 0.38f + air * 0.1f * cheer + sin(2f * phase) * 0.05f * runAmt
                        // Légèrement accroupi : genoux et jarrets restent souples.
                        sk.ty[i] -= legs.legLen * (0.07f + 0.03f * walkAmt) * (1f - air)
                    }
                    if (sk.kind == 0) egg(i, t, phase)
                    if (sk.kind == 4) {
                        // Flottant : plane au-dessus du sol, penché vers l'avant quand il file.
                        sk.ty[i] += (0.06f + 0.025f * sin(t * 1.7f) + 0.03f * walkAmt) * height
                        sk.pitch[i] = -0.13f * walkAmt - 0.12f * runAmt + 0.22f * rear + sin(t * 1.3f) * 0.03f * still
                        sk.roll[i] = sin(t * 1.1f) * 0.04f * still + sin(phase) * 0.05f * walkAmt
                        sk.yaw[i] = sin(t * 0.7f) * 0.08f * still
                    }
                    if (sk.kind == 5) {
                        // Dandineur : bascule d'un pied sur l'autre, petit rebond à chaque pas.
                        sk.roll[i] = sin(phase) * 0.12f * walkAmt + sin(t * 0.9f) * 0.03f * still
                        sk.ty[i] += abs(sin(phase)) * 0.035f * height * walkAmt
                        sk.pitch[i] = -0.05f * walkAmt - 0.1f * runAmt + 0.1f * rear
                        sk.yaw[i] = sin(phase) * 0.06f * walkAmt
                    }
                }
                Role.SPINE -> {
                    sk.yaw[i] = sin(phase) * 0.05f * walkAmt + sin(t * 0.4f) * 0.02f * still
                    sk.sy[i] = 1f + breath * 0.6f; sk.sz[i] = 1f + breath * 0.6f
                }
                Role.CHEST -> {
                    // Les épaules tournent à l'inverse du bassin (plus fort en course pour un coureur).
                    sk.yaw[i] = -sin(phase) * (0.08f + (if (athlete) 0.17f * runAmt else 0f)) * walkAmt
                    sk.roll[i] = -sin(phase) * 0.03f * walkAmt
                    sk.pitch[i] = 0.06f * proudAmt - 0.05f * tiredAmt + air * 0.08f + rear * 0.12f
                    sk.sy[i] = 1f + breath; sk.sz[i] = 1f + breath
                }
                Role.NECK -> {
                    sk.pitch[i] = headPitch * 0.45f + lookPitch * 0.4f + nod + rear * 0.14f + (if (athlete) 0.06f * runAmt else 0f)
                    sk.yaw[i] = lookYaw * 0.4f + sin(phase) * (0.05f + (if (athlete) 0.1f * runAmt else 0f)) * walkAmt
                    sk.ty[i] = breath * height * 0.1f
                }
                Role.HEAD -> {
                    sk.pitch[i] = (if (sk.kind == 2) headPitch else headPitch * 0.55f) + lookPitch * 0.6f - nod * 0.8f
                    sk.yaw[i] = (if (sk.kind == 2) lookYaw else lookYaw * 0.6f) - seg0Yaw
                    sk.roll[i] = sin(t * 2.2f) * 0.08f * excited + sin(t * 7f) * 0.07f * cheer * (1f - rear)
                    if (sk.kind == 2) sk.pitch[i] += rear * 0.35f
                    if (athlete) sk.pitch[i] += 0.05f * runAmt // regard droit devant malgré le buste penché
                }
                Role.TAIL -> {
                    val grow = 1f + 0.5f * k
                    sk.yaw[i] = sin(wagPhase - k * 0.8f) * (0.08f + 0.1f * happyAmt) * grow * still +
                        sin(phase - k * 0.8f) * (0.12f + 0.06f * k) * walkAmt
                    sk.pitch[i] = sin(t * 0.9f - k * 0.5f) * 0.03f - 0.06f * tiredAmt * grow + 0.04f * happyAmt +
                        0.1f * cheer - 0.12f * rear
                    if (sk.kind == 4) {
                        // Traîne de fumée ou queue : ondule et file vers l'arrière.
                        sk.roll[i] = sin(wavePhase - k * 0.9f) * (0.07f + 0.05f * k) * (1f + walkAmt)
                        sk.pitch[i] += -0.14f * walkAmt
                    }
                }
                // Bras (bipède) : balancier opposé aux jambes, coude souple ; bras levés pour
                // fêter. La main gauche tient une lanterne qui reste pendue à la verticale.
                // Rang pair = gauche, impair = droite ; rang / 2 : 0 bras libre, 1 lanterne, 2 tient un objet.
                Role.ARM_UP -> {
                    val r = k % 2; val style = k / 2
                    val sign = if (r == 0) -1f else 1f
                    val amp = when { sk.kind == 4 -> 0.15f; athlete && style == 0 -> 0.5f - 0.05f * runAmt; style == 0 -> 0.5f + 0.45f * runAmt; else -> 0.13f }
                    val raise = when (style) { 1 -> 0.9f; 2 -> 0.45f; else -> 1.9f }
                    armP[r] = sign * cos(phase) * amp * walkAmt + sin(t * 1.1f + r * 2f) * 0.05f * still +
                        sin(t * 7f + r * PI.toFloat()) * 0.2f * cheer * (1f - rear) * (if (style == 2) 0.3f else 1f) -
                        (if (sk.kind == 4) 0.3f * walkAmt else 0f)
                    armR[r] = -sign * (rear * raise + 0.25f * cheer + 0.06f * excited) + sin(t * 8f + r) * 0.2f * rear * (if (style == 2) 0.3f else 1f)
                    if (sk.kind == 4) armR[r] += -sign * (0.1f + sin(t * 1.4f + r) * 0.06f) * still
                    // Coureur : bras ramenés un peu en arrière et légèrement écartés du buste.
                    if (athlete && style == 0) { armP[r] -= 0.25f * runAmt; armR[r] -= sign * 0.1f * runAmt }
                    sk.pitch[i] = armP[r]; sk.roll[i] = armR[r]
                }
                Role.ARM_LOW -> {
                    val r = k % 2; val style = k / 2
                    val swing = (if (r == 0) -1f else 1f) * cos(phase)
                    foreP[r] = (0.1f + 0.25f * max(0f, swing)) * walkAmt * (if (style == 0) 1f else 0.4f) +
                        rear * (if (style == 2) 0.1f else 0.35f) + 0.15f * tiredAmt + (if (style == 0) 0.9f else 0.3f) * runAmt
                    // Coureur : coude plié à angle droit, qui se ferme quand le bras passe devant.
                    if (athlete && style == 0) foreP[r] += (0.45f + 0.2f * swing - (0.1f + 0.25f * max(0f, swing)) * walkAmt) * runAmt
                    sk.pitch[i] = foreP[r]
                }
                Role.FOOT -> if (sk.kind == 5) {
                    // Pied d'un dandineur : se lève et avance à tour de rôle.
                    val s = sin(phase + (k % 2) * PI.toFloat())
                    val lift = max(0f, s)
                    sk.ty[i] = lift * (0.05f + 0.04f * runAmt) * height * walkAmt + air * 0.02f * height
                    sk.tx[i] = cos(phase + (k % 2) * PI.toFloat()) * 0.03f * height * walkAmt
                    sk.pitch[i] = lift * 0.35f * walkAmt
                }
                Role.HAND -> {
                    val r = k % 2; val style = k / 2
                    if (style == 1) {
                        lanternVel += (-(armP[r] + foreP[r]) - lanternP) * 40f * dt - lanternVel * 4f * dt
                        lanternP += lanternVel * dt
                        sk.pitch[i] = lanternP
                        sk.roll[i] = -armR[r] * 0.9f
                    } else if (style == 0) {
                        sk.pitch[i] = 0.2f * walkAmt + 0.3f * rear + (if (athlete) 0.2f * runAmt else 0f)
                    }
                }
                Role.WING_L -> sk.roll[i] = flap
                Role.WING_R -> sk.roll[i] = -flap
                Role.SEG -> {
                    val y = sin(wavePhase - k * 0.7f) * (0.05f + 0.13f * walkAmt + 0.12f * cheer)
                    sk.yaw[i] = y
                    sk.pitch[i] = cos(wavePhase * 0.5f - k * 0.5f) * 0.035f
                    if (k == 0) seg0Yaw = y
                }
                Role.MOUTH -> {
                    sk.sx[i] = mouthWide; sk.sz[i] = mouthWide
                    sk.sy[i] = mouthOpen + abs(sin(breathPhase)) * 0.5f * tiredAmt + rear * 0.9f
                }
                Role.EYE_L, Role.EYE_R -> {
                    sk.sx[i] = eyeScale; sk.sz[i] = eyeScale; 
                    // Grands yeux ronds : content ou fier, ils se plissent à peine ; seule la fatigue les ferme à moitié.
                    val open = if (eyeOpen < 1f) 1f - (1f - eyeOpen) * (0.25f + 0.75f * tiredAmt) else eyeOpen
                    sk.sy[i] = eyeScale * open * blink
                }
                Role.PUPIL_L, Role.PUPIL_R -> { sk.ty[i] = lookY * eyeR; sk.tz[i] = lookZ * eyeR }
                Role.BROW_L, Role.BROW_R -> { sk.ty[i] = browY * eyeR; sk.pitch[i] = browTilt }
            }
        }
        if (emoteYaw != 0f || emotePitch != 0f || emoteRoll != 0f) {
            for (i in 0 until sk.count) if (sk.role[i] == Role.ROOT) {
                sk.yaw[i] += emoteYaw; sk.pitch[i] += emotePitch; sk.roll[i] += emoteRoll
            }
        }
        sk.compute()
        // Pendant un salto, les pattes restent repliées (pas de cible au sol).
        val flipping = emotePitch > 0.05f && emotePitch < (2 * PI).toFloat() - 0.05f
        if (legs.n > 0 && !flipping) {
            legs.solve(t, phase, walkAmt, strideScale, air, hopHeight * height * 0.85f + 0.15f * legs.legLen, if (sk.kind == 1) rear else 0f, runAmt, athlete)
            sk.compute()
        }
    }

    /** L'œuf : se dandine, tremble parfois, sautille pour avancer. */
    private fun egg(i: Int, t: Float, phase: Float) {
        var tilt = sin(t * 1.3f) * 0.04f
        if (shakeT >= 0f) {
            shakeT += lastDt
            if (shakeT > 0.7f) shakeT = -1f else tilt += sin(shakeT * 40f) * 0.12f * sin(shakeT / 0.7f * PI.toFloat())
        }
        val hop = abs(sin(phase * 0.5f))
        sk.ty[i] += hop * walkAmt * height * 0.18f
        val squash = 1f + sin(t * 1.9f) * 0.015f * (1f - walkAmt) - (1f - hop) * 0.12f * walkAmt
        tilt += sin(phase * 0.5f) * 0.1f * walkAmt
        val q = 1f / sqrt(squash)
        sk.pitch[i] = tilt; sk.roll[i] = tilt * 0.6f
        sk.sx[i] = q; sk.sy[i] = squash; sk.sz[i] = q
    }
}

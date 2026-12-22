package com.evolutechs.kilomorph.gl

import com.evolutechs.kilomorph.data.Cosmetics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2.0 * PI).toFloat()
private const val PIF = PI.toFloat()

/**
 * Corps d'un familier (modèle rigide de la boutique) animé « comme un être vivant » :
 * - il suit sa cible avec de l'inertie (ressort amorti avec anticipation de la vitesse) ;
 * - il se promène autour de sa place (dérive douce, petites échappées en avant) ;
 * - allure propre à chaque espèce : trot, galop, sauts, rebonds de slime, dandinement,
 *   pas lourds, trottinette d'araignée, crabe de côté, serpent qui ondule, vols ;
 * - écrasement / étirement aux appuis, bascule avant à l'accélération, inclinaison dans les virages ;
 * - coups d'œil vers le coureur ou la caméra, petits sauts au repos, joie à l'arrivée (sauts + pirouette).
 *
 * Coordonnées : plan (x, z), y vers le haut. Avant du modèle = +z local, comme [PropSlot].
 */
internal class PetBody(private val seed: Int = 1) {
    private enum class Kind { TROT, GALLOP, HOP, BOUNCE, WADDLE, STOMP, SCURRY, SIDEWAYS, SLITHER, INSECT, FLAP, FLOAT }

    /**
     * hop : hauteur des bonds (en hauteurs de familier) ; stride : longueur d'un bond (en hauteurs) ;
     * maxRate : bonds par seconde au plus ; pitch / roll : bascule avant-arrière et roulis de l'allure ;
     * squash : écrasement à l'appui ; wander : amplitude de promenade ; omega : vivacité du suivi.
     */
    private class Gait(
        val hop: Float, val stride: Float, val maxRate: Float, val pitch: Float, val roll: Float,
        val squash: Float, val wander: Float, val omega: Float, val zeta: Float = 0.7f,
    )

    private fun kindOf(id: String?, fly: Boolean): Kind = when (id) {
        "pet_abeille", "pet_guepe" -> Kind.INSECT
        "pet_chauvesouris", "pet_dragon", "pet_dragon_or" -> Kind.FLAP
        "pet_fantome", "pet_baleine", "pet_poisson_globe" -> Kind.FLOAT
        "pet_cheval", "pet_cheval_blanc", "pet_cerf", "pet_zebre", "pet_loup", "pet_husky", "pet_chien", "pet_biche" -> Kind.GALLOP
        "pet_poussin", "pet_poule", "pet_chat", "pet_raton" -> Kind.HOP
        "pet_slime", "pet_alien" -> Kind.BOUNCE
        "pet_manchot" -> Kind.WADDLE
        "pet_trex", "pet_tricera", "pet_stego", "pet_yeti", "pet_vache" -> Kind.STOMP
        "pet_araignee" -> Kind.SCURRY
        "pet_crabe" -> Kind.SIDEWAYS
        "pet_serpent" -> Kind.SLITHER
        else -> if (fly) Kind.FLAP else Kind.TROT
    }

    private fun gaitOf(k: Kind) = when (k) {
        Kind.TROT -> Gait(0.12f, 1.6f, 3.6f, 0.07f, 0.06f, 0.08f, 0.55f, 4.5f)
        Kind.GALLOP -> Gait(0.16f, 2.4f, 3.0f, 0.2f, 0.03f, 0.06f, 0.7f, 4.0f, 0.62f)
        Kind.HOP -> Gait(0.32f, 1.5f, 4.2f, 0.12f, 0.04f, 0.14f, 0.6f, 5.0f)
        Kind.BOUNCE -> Gait(0.42f, 1.8f, 3.2f, 0.06f, 0.03f, 0.3f, 0.5f, 4.2f, 0.6f)
        Kind.WADDLE -> Gait(0.05f, 0.9f, 4.4f, 0.03f, 0.2f, 0.05f, 0.4f, 4.5f)
        Kind.STOMP -> Gait(0.06f, 1.4f, 2.6f, 0.06f, 0.08f, 0.1f, 0.4f, 3.4f, 0.75f)
        Kind.SCURRY -> Gait(0.05f, 0.9f, 7f, 0.04f, 0.05f, 0.04f, 0.8f, 6.5f)
        Kind.SIDEWAYS -> Gait(0.06f, 0.9f, 6f, 0.03f, 0.08f, 0.05f, 0.7f, 6f)
        Kind.SLITHER -> Gait(0f, 2f, 2.4f, 0f, 0.12f, 0f, 0.6f, 4f)
        Kind.INSECT -> Gait(0f, 3f, 3f, 0f, 0f, 0f, 1.2f, 6.5f, 0.55f)
        Kind.FLAP -> Gait(0f, 3f, 3f, 0f, 0f, 0f, 1.0f, 3.6f, 0.6f)
        Kind.FLOAT -> Gait(0f, 3f, 3f, 0f, 0f, 0f, 0.8f, 2.4f, 0.8f)
    }

    // Pose calculée (lue par la scène après update).
    var x = 0f; private set
    var y = 0f; private set
    var z = 0f; private set
    var yaw = 0f; private set
    var pitch = 0f; private set
    var roll = 0f; private set
    var sx = 1f; private set
    var sy = 1f; private set
    var sz = 1f; private set

    private var built: String? = "\u0000"
    private var kind = Kind.TROT
    private var gait = gaitOf(Kind.TROT)
    private var fly = false
    private var ready = false
    private var vx = 0f; private var vz = 0f
    private var prevTx = 0f; private var prevTz = 0f
    private var tvx = 0f; private var tvz = 0f
    private var ax = 0f; private var az = 0f
    private var heading = 0f; private var headingVel = 0f
    private var phase = 0f
    private var gaitAmt = 0f
    private var wigglePhase = 0f
    private var glanceOff = 0f
    private var nextGlance = 2f
    private var glanceUntil = -1f
    private var glanceAtCam = false
    private var nextIdleHop = 1.5f
    private var idleHopT = -1f
    private var excitedSince = -1f
    private var nextDash = 5f
    private var dashT = -1f

    private fun rnd(n: Int): Float {
        val v = sin(n * 12.9898f + seed * 78.233f) * 43758.547f
        return v - kotlin.math.floor(v)
    }
    private var draws = 0
    private var animated = false
    private var lastDt = 0f
    private var speedN = 0f
    private var partying = false
    private var cIdle = 0f
    private var cWalk = 0f
    private var cRun = 0f
    private var cFly = 0f

    private fun smooth(a: Float, b: Float, v: Float): Float {
        val u = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }

    /**
     * Pose du squelette (familiers animés) : repos, marche et course mélangés selon la vitesse,
     * cadence accélérée quand il file ; battements d'ailes plus rapides en vol rapide.
     * Écrit les matrices de peau dans [out] (3 lignes de 4 par os).
     */
    fun pose(an: PetAnim, out: FloatArray) {
        animated = true
        val n = an.bones * 12
        java.util.Arrays.fill(out, 0, n, 0f)
        val dt = lastDt
        val sN = speedN
        val fly = an.fly
        if (fly != null) {
            val rate = 1f + 0.7f * (sN / 6f).coerceIn(0f, 1f) + if (partying) 0.5f else 0f
            cFly += dt * rate / fly.duration
            an.accumulate(fly, cFly, 1f, out)
            return
        }
        val idle = an.idle
        val walk = an.walk
        val run = an.run
        if (walk == null || run == null) {
            if (idle != null) { cIdle += dt / idle.duration; an.accumulate(idle, cIdle, 1f, out) }
            return
        }
        val move = if (idle == null) 1f else smooth(0.12f, 0.9f, sN)
        val r = smooth(2.2f, 4.5f, sN)
        val walkRate = (sN / 1.6f).coerceIn(0.45f, 1.5f)
        val runRate = (sN / 5f).coerceIn(0.8f, 1.7f)
        if (idle != null && move < 1f) {
            cIdle += dt / idle.duration
            an.accumulate(idle, cIdle, 1f - move, out)
        }
        if (walk === run) {
            cWalk += dt * (walkRate * (1f - r) + runRate * r) / walk.duration
            an.accumulate(walk, cWalk, move, out)
        } else {
            cWalk += dt * walkRate / walk.duration
            cRun += dt * runRate / run.duration
            an.accumulate(walk, cWalk, move * (1f - r), out)
            an.accumulate(run, cRun, move * r, out)
        }
    }

    private fun wrap(a: Float): Float {
        var r = a % TAU
        if (r > PIF) r -= TAU
        if (r < -PIF) r += TAU
        return r
    }

    /**
     * Fait avancer le familier [id] d'un pas de temps [dt] (secondes, horloge [t]).
     * [tx], [tz] : sa place idéale ; [ground] : hauteur du sol ; ([fx], [fz]) : direction « avant »
     * de la scène (pour orienter la promenade) ; ([friendX], [friendZ]) : le coureur ;
     * ([camX], [camZ]) : la caméra ; [height] : hauteur du familier à l'écran ; [reach] : unité de
     * distance de la scène (taille du coureur) ; [flyAlt] : altitude de vol ; [roam] : 0 à 1, liberté
     * de promenade ; [excited] : fête l'arrivée.
     */
    fun update(
        id: String?, t: Float, dt: Float,
        tx: Float, tz: Float, ground: Float, fx: Float, fz: Float,
        friendX: Float, friendZ: Float, camX: Float, camZ: Float,
        height: Float, reach: Float, flyAlt: Float, roam: Float, excited: Boolean,
    ) {
        if (id != built) {
            built = id
            fly = Cosmetics.byId(id)?.fly ?: false
            kind = kindOf(id, fly)
            gait = gaitOf(kind)
            ready = false
            animated = false
        }
        val h = max(height, 1e-3f)
        val g = gait
        // Promenade : dérive lente autour de la place, petites échappées en avant de temps en temps.
        if (t > nextDash && dashT < 0f && !excited) {
            dashT = 0f
            nextDash = t + 6f + 7f * rnd(draws++)
        }
        var dash = 0f
        if (dashT >= 0f) {
            dashT += dt
            val u = dashT / 2.2f
            dash = if (u < 1f) sin(u * PIF).pow(2) else { dashT = -1f; 0f }
        }
        val w = g.wander * reach * roam * 0.35f
        val s0 = seed * 1.7f
        val along = w * (0.6f * sin(t * 0.53f + s0) + 0.4f * sin(t * 1.31f + 2f * s0)) + dash * 0.9f * reach * roam
        val lat = w * 0.8f * (0.6f * sin(t * 0.41f + 3f * s0) + 0.4f * sin(t * 0.97f + 4f * s0)) +
            if (kind == Kind.INSECT) 0.12f * reach * roam * sin(t * 3.1f + s0) else 0f
        val rx = -fz; val rz = fx
        val gx = tx + fx * along + rx * lat
        val gz = tz + fz * along + rz * lat

        if (!ready) {
            x = gx; z = gz; vx = 0f; vz = 0f; ax = 0f; az = 0f
            prevTx = tx; prevTz = tz; tvx = 0f; tvz = 0f
            heading = atan2(camX - x, camZ - z); headingVel = 0f
            ready = true
        }
        // Vitesse de la cible (lissée) : le familier l'anticipe, sinon il traînerait loin derrière.
        if (dt > 1e-4f) {
            val k = 1f - exp(-dt * 25f)
            tvx += ((tx - prevTx) / dt - tvx) * k
            tvz += ((tz - prevTz) / dt - tvz) * k
        }
        prevTx = tx; prevTz = tz

        // Ressort amorti (pas fins pour rester stable).
        val om = g.omega
        val ze = g.zeta
        val n = max(1, ceil(dt * 240f).toInt())
        val hs = dt / n
        val ovx = vx; val ovz = vz
        repeat(n) {
            val accX = om * om * (gx - x) + 2f * ze * om * (tvx - vx)
            val accZ = om * om * (gz - z) + 2f * ze * om * (tvz - vz)
            vx += accX * hs; vz += accZ * hs
            x += vx * hs; z += vz * hs
        }
        // Laisse : le coureur file très vite (une course en ~11 s) ; dans les virages, l'inertie
        // l'enverrait loin du chemin. Il ne s'écarte jamais de plus d'une demi-taille de coureur.
        val maxDev = (if (fly) 0.7f else 0.5f) * reach
        val dx = x - gx; val dz = z - gz
        val dev = hypot(dx, dz)
        if (dev > maxDev) {
            val ux = dx / dev; val uz = dz / dev
            x = gx + ux * maxDev; z = gz + uz * maxDev
            val out = (vx - tvx) * ux + (vz - tvz) * uz
            if (out > 0f) { vx -= out * ux; vz -= out * uz }
        }
        if (dt > 1e-4f) {
            val k = 1f - exp(-dt * 6f)
            ax += ((vx - ovx) / dt - ax) * k
            az += ((vz - ovz) / dt - az) * k
        }
        val speed = hypot(vx, vz)
        lastDt = dt
        speedN = speed / h

        // Allure : les bonds suivent la vitesse, avec une cadence plafonnée par espèce.
        val moving = (speed / (0.6f * h)).coerceIn(0f, 1f)
        gaitAmt += (moving - gaitAmt) * (1f - exp(-dt * 4f))
        val rate = min(speed / (g.stride * h), g.maxRate)
        phase += PIF * rate * dt
        wigglePhase += dt * (1.2f + 2.4f * gaitAmt)

        // Joie à l'arrivée.
        if (excited && excitedSince < 0f) excitedSince = t
        if (!excited) excitedSince = -1f
        val ex = if (excitedSince >= 0f) t - excitedSince else -1f
        var party = 0f
        var spin = 0f
        partying = false
        if (ex >= 0f) {
            if (ex in 0.3f..3.3f) { party = 1f; partying = true }
            val u = ((ex - 1.1f) / 0.9f).coerceIn(0f, 1f)
            spin = TAU * (u * u * (3f - 2f * u))
        }

        // Petit saut de temps en temps quand il est au repos (ou pour attirer l'attention).
        if (!fly && gaitAmt < 0.3f && idleHopT < 0f && t > nextIdleHop) {
            idleHopT = 0f
            nextIdleHop = t + 1.8f + 2.5f * rnd(draws++)
        }
        var idleLift = 0f
        var idleU = -1f
        if (idleHopT >= 0f) {
            idleHopT += dt
            idleU = idleHopT / 0.36f
            if (idleU >= 1f) { idleHopT = -1f; idleU = -1f } else idleLift = sin(idleU * PIF)
        }
        // Sauts de joie enchaînés.
        var partyLift = 0f
        var partyU = 0f
        if (party > 0f && !fly) {
            partyU = ((ex - 0.3f) / 0.42f) % 1f
            partyLift = sin(partyU * PIF)
        }

        // Hauteur, écrasement / étirement.
        val b = abs(sin(phase))
        // Avec un squelette animé (pattes, ailes), le corps rebondit déjà : on garde peu de rebond procédural.
        val proc = if (animated) 0.2f else 1f
        val gaitLift = g.hop * b * gaitAmt * proc
        val lift: Float
        val squashNow: Float
        if (fly) {
            val bob = when (kind) {
                Kind.INSECT -> 0.06f * sin(t * 2.6f + s0) + 0.015f * sin(t * 23f)
                Kind.FLOAT -> 0.12f * sin(t * 1.1f + s0) + 0.04f * sin(t * 0.43f)
                else -> {
                    // Battements d'ailes : remonte vite, redescend en planant.
                    val fp = (t * (2.2f + 1.2f * gaitAmt) + s0) % 1f
                    0.07f * (if (fp < 0.35f) sin(fp / 0.35f * PIF / 2f) else cos((fp - 0.35f) / 0.65f * PIF / 2f))
                }
            }
            // Pique un peu quand il accélère, remonte quand il freine.
            val fwdAcc = (ax * sin(heading) + az * cos(heading)) / (9f * max(reach, 0.3f))
            val swoop = (-fwdAcc * 0.15f).coerceIn(-0.12f, 0.12f)
            lift = flyAlt + (bob + swoop + (if (ex >= 0f) 0.15f * sin(ex * 4f).coerceAtLeast(0f) * party else 0f)) * h * 1.6f
            squashNow = 0f
        } else {
            lift = (gaitLift + 0.18f * idleLift + 0.45f * partyLift) * h
            val contact = (1f - b).pow(6) * gaitAmt * proc
            val landing = if (idleU >= 0f) (1f - idleLift).pow(6) * 0.6f else 0f
            val partyLand = if (party > 0f) (1f - partyLift).pow(6) else 0f
            val air = b * gaitAmt * proc
            squashNow = -g.squash * (contact + landing + partyLand) + g.squash * 0.45f * (air + 0.6f * partyLift)
        }
        y = ground + lift
        sy = (1f + squashNow).coerceIn(0.6f, 1.4f)
        sx = 1f / sqrt(sy); sz = sx

        // Direction : il regarde où il va ; à l'arrêt, vers la caméra. Coups d'œil de temps en temps.
        val moveDir = if (speed > 0.25f * h) atan2(vx, vz) else heading - glanceOff
        val idleDir = atan2(camX - x, camZ - z)
        var want = if (gaitAmt > 0.35f || speed > 0.25f * h) moveDir else idleDir
        if (ex >= 0f) want = idleDir
        if (kind == Kind.SIDEWAYS && gaitAmt > 0.35f) want += PIF / 2f
        if (t > nextGlance && glanceUntil < t) {
            glanceUntil = t + 0.7f + 0.6f * rnd(draws++)
            glanceAtCam = rnd(draws++) < 0.4f
            nextGlance = glanceUntil + 1.8f + 3f * rnd(draws++)
        }
        val glanceWant = if (t < glanceUntil && ex < 0f) {
            val dir = if (glanceAtCam) atan2(camX - x, camZ - z) else atan2(friendX - x, friendZ - z)
            wrap(dir - want).coerceIn(-0.9f, 0.9f)
        } else 0f
        glanceOff += (glanceWant - glanceOff) * (1f - exp(-dt * 7f))
        val wiggle = when (kind) {
            Kind.SLITHER -> 0.45f * proc * sin(wigglePhase * 3f)
            Kind.SCURRY, Kind.INSECT -> 0.12f * sin(wigglePhase * 5f + 1f)
            Kind.WADDLE -> 0.12f * sin(phase)
            else -> 0.05f * sin(wigglePhase * 0.9f)
        }
        val target = want + glanceOff + wiggle
        val ho = if (fly) 6f else 9f
        val nh = max(1, ceil(dt * 240f).toInt())
        val hh = dt / nh
        repeat(nh) {
            val err = wrap(target - heading)
            headingVel += (ho * ho * err - 2f * 0.75f * ho * headingVel) * hh
            heading += headingVel * hh
        }
        heading = wrap(heading)
        yaw = heading + spin

        // Bascule : nez en l'air à l'appel, piqué à la réception ; penche en avant quand il accélère.
        val fwdX = sin(heading); val fwdZ = cos(heading)
        val rightX = -cos(heading); val rightZ = sin(heading)
        val gEff = 9f * max(reach, 0.3f)
        val aFwd = (ax * fwdX + az * fwdZ) / gEff
        val aRight = (ax * rightX + az * rightZ) / gEff
        val hopPh = phase % PIF
        if (fly) {
            val cruise = (speed / (6f * max(reach, 0.3f))).coerceIn(0f, 1f)
            val floaty = if (kind == Kind.FLOAT) 0.08f * sin(t * 1.1f + s0 + 1f) else 0f
            pitch = (0.22f * cruise + 0.25f * aFwd).coerceIn(-0.35f, 0.45f) + floaty
            roll = (0.9f * aRight).coerceIn(-0.6f, 0.6f) + (if (kind == Kind.FLAP) 0.06f * sin(t * 2.7f) else 0f)
        } else {
            val hopPitch = -g.pitch * cos(hopPh) * gaitAmt * proc
            val partyPitch = if (party > 0f) -0.18f * cos(partyU * PIF) * partyLift else 0f
            pitch = (hopPitch + partyPitch + 0.5f * aFwd).coerceIn(-0.4f, 0.4f)
            val sway = g.roll * sin(phase) * gaitAmt * proc
            roll = (sway + 0.6f * aRight).coerceIn(-0.35f, 0.35f)
        }
    }
}

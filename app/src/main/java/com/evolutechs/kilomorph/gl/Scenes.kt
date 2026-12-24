package com.evolutechs.kilomorph.gl

import android.opengl.Matrix
import com.evolutechs.kilomorph.data.Cosmetics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val DEG = (180.0 / PI).toFloat()

/**
 * Compagnon vivant sur son île : il respire, cligne des yeux, regarde autour de lui,
 * change d'humeur, et se retourne de temps en temps en marchant sur place.
 * [drag] fait tourner l'île au doigt ; [poke] déclenche une réaction (appui).
 */
class CompanionScene(
    private val model: KmmModel,
    seed: Int,
    speciesId: String = "",
) : GlScene {
    /** Cosmétiques portés (changés depuis l'interface, appliqués à l'image suivante). */
    @Volatile var look = Look()
    /**
     * Cadrage « vedette » (accueil) : caméra plus basse et plus proche, le compagnon remplit
     * l'essentiel de la hauteur de la vue et son île lui sert de socle.
     */
    @Volatile var hero = false
    /** Recul de la caméra, pour voir l'île entière, falaise comprise (widget) ; 1 : cadrage habituel. */
    var stepBack = 1f
    /** Rayon horizontal du compagnon au repos (pour qu'il ne sorte pas de la vue en se tournant). */
    private val reach: Float = run {
        val v = model.vertices.duplicate().order(java.nio.ByteOrder.nativeOrder())
        var r = 0f
        for (i in 0 until model.creatureCount) {
            val x = v.getFloat(i * model.stride); val z = v.getFloat(i * model.stride + 8)
            r = max(r, x * x + z * z)
        }
        sqrt(r).coerceAtLeast(model.height * 0.25f)
    }
    private val hats = HatSlot(model, speciesId)
    private val pet = PropSlot()
    private val petBody = PetBody(seed + 3)
    private var poked = 0f
    private val deco = PropSlot()
    private val isle = IsleSlot()
    private var isleShown: String? = null
    private var isleAge = 9f
    private lateinit var program: GlProgram
    private lateinit var mesh: GlMesh
    private val skeleton = Skeleton(model)
    private val life = Life(skeleton, model.height, model.eyeR, seed).also { it.strideScale = 0.35f }
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val m = FloatArray(16)
    private val rnd = kotlin.random.Random(seed * 31 + 7)
    private var angle = 0f
    private var velocity = 0f
    private var yaw = -1.0f
    private var yawTarget = -1.0f
    private var yawVel = 0f
    private var nextTurn = 4f
    private var phase = 0f
    private var last = 0L
    private var start = 0L
    private val lock = Any()
    private var pendingDrag = 0f
    @Volatile private var pendingPoke = false

    /** Humeur de fond du compagnon. */
    var mood: Expression
        get() = life.mood
        set(v) { life.mood = v }

    /** Rotation demandée au doigt, en radians (appelé depuis le fil principal). */
    fun drag(radians: Float) = synchronized(lock) { pendingDrag += radians }

    /** Le compagnon réagit à un appui. */
    fun poke() { pendingPoke = true }

    @Volatile private var pendingCheer = -1

    /** Joue la célébration [emoteId] (null : la classique), pour la montrer dans la boutique. */
    fun celebrate(emoteId: String?) { pendingCheer = Accessories.emote(emoteId) }

    // Un familier ou une déco qui vient d'être posé grandit d'un coup, en dépassant un peu sa taille.
    private var petShown: String? = null
    private var petAge = 9f
    private var decoShown: String? = null
    private var decoAge = 9f

    private fun pop(age: Float): Float {
        if (age >= 0.6f) return 1f
        val x = age / 0.6f - 1f
        return (1f + 2.7f * x * x * x + 1.7f * x * x).coerceAtLeast(0.01f)
    }

    override fun onCreated(program: GlProgram) {
        this.program = program
        mesh = GlMesh(model)
    }

    override fun onDraw(timeNanos: Long, width: Int, height: Int) {
        if (start == 0L) { start = timeNanos; last = timeNanos }
        val dt = ((timeNanos - last) / 1e9f).coerceIn(0f, 0.1f)
        last = timeNanos
        val t = (timeNanos - start) / 1e9f
        val d = synchronized(lock) { pendingDrag.also { pendingDrag = 0f } }
        if (d != 0f) velocity = if (dt > 0f) d / dt * 0.35f else velocity
        angle += d
        if (d == 0f) angle += velocity * dt
        velocity *= exp(-dt * 3.5f)

        if (pendingPoke) {
            pendingPoke = false
            life.react(listOf(Expression.JOIE, Expression.SURPRISE, Expression.FIER, Expression.JOIE)[rnd.nextInt(4)], 2.2f)
            yawTarget = -1.05f // se tourne vers toi
            poked = 3.5f // le familier fait la fête aussi
        }
        if (pendingCheer >= 0) {
            life.celebrate(pendingCheer)
            pendingCheer = -1
            yawTarget = -1.05f
            nextTurn = 5f
            poked = 3.5f
        }
        // De temps en temps, il se retourne pour montrer un autre côté.
        nextTurn -= dt
        if (nextTurn <= 0f) {
            nextTurn = 5f + rnd.nextFloat() * 5f
            val options = floatArrayOf(-1.05f, -0.45f, 0.35f, -1.6f, -2.3f, 0.9f)
            var i = rnd.nextInt(options.size)
            if (abs(options[i] - yawTarget) < 0.3f) i = (i + 2) % options.size
            val pick = options[i]
            yawTarget = pick
        }
        // Demi-tour souple (ressort amorti) : il accélère puis ralentit en douceur.
        val w = 2.4f
        yawVel += ((yawTarget - yaw) * w * w - 2f * w * yawVel) * dt
        yawVel = yawVel.coerceIn(-1.6f, 1.6f)
        yaw += yawVel * dt
        val walk = (abs(yawVel) / 0.9f).coerceIn(0f, 1f)
        phase += dt * (3f + 6f * walk) * (if (walk > 0.02f) 1f else 0f)
        life.update(t, dt, walk, phase)

        program.begin(width, height)
        val aspect = width.toFloat() / max(1, height)
        Matrix.perspectiveM(proj, 0, 30f, aspect, 0.1f, 100f)
        val camDist: Float
        if (hero) {
            // Le compagnon occupe ~60 % de la hauteur, pieds aux ~3/4 : le bas montre l'île en socle.
            val tanH = 0.2679f // tan(15°)
            val h = model.height
            val dist = max(h / (0.6f * 2f * tanH), 2f * reach / (0.9f * 2f * tanH * aspect))
            camDist = dist
            val targetY = h * 0.5f - 0.1f * dist * tanH
            val l = sqrt(0.1f * 0.1f + 0.24f * 0.24f + 1f)
            Matrix.setLookAtM(
                view, 0,
                0.1f / l * dist, targetY + 0.24f / l * dist, 1f / l * dist,
                0f, targetY, 0f,
                0f, 1f, 0f,
            )
        } else {
            val l = sqrt(0.12f * 0.12f + 0.38f * 0.38f + 1f)
            val dist = model.dist * stepBack
            camDist = dist
            val targetY = model.lookY - (stepBack - 1f) * model.dist * 0.12f
            Matrix.setLookAtM(
                view, 0,
                0.12f / l * dist, targetY + 0.38f / l * dist, 1f / l * dist,
                0f, targetY, 0f,
                0f, 1f, 0f,
            )
        }
        program.camera(proj, view)
        program.fog(0f, 0f, 0f)
        mesh.bind()
        // Compagnon animé.
        Matrix.setIdentityM(m, 0)
        Matrix.rotateM(m, 0, angle * DEG, 0f, 1f, 0f)
        Matrix.rotateM(m, 0, yaw * DEG, 0f, 1f, 0f)
        program.model(m)
        program.bones(skeleton.rows)
        mesh.draw(0, model.creatureCount)
        val lk = look
        hats.draw(lk.hat)
        // Île et ombre, immobiles. L'île tient dans la largeur de la vue, sans devenir plus étroite que le
        // compagnon (0,2679 : tan 15°, demi-champ de la caméra).
        program.bones(skeleton.identityRows)
        Matrix.setIdentityM(m, 0)
        Matrix.rotateM(m, 0, angle * DEG, 0f, 1f, 0f)
        program.model(m)
        val fit = (camDist * 0.2679f * aspect / Isles.REACH).coerceIn(max(0.74f, min(1f, reach + 0.25f)), 1f)
        isleAge += dt
        if (lk.island != isleShown) { isleAge = if (last == start) 9f else 0f; isleShown = lk.island }
        val drawn = isle.draw(program, lk.island, m, fit * (0.82f + 0.18f * pop(isleAge)), t)
        mesh.bind()
        program.model(m)
        if (!drawn) mesh.draw(model.decorStart, model.decorCount)
        mesh.draw(model.shadowStart, model.shadowCount)
        petAge += dt
        decoAge += dt
        if (lk.pet != petShown) { petAge = if (last == start) 9f else 0f; petShown = lk.pet }
        if (lk.deco != decoShown) { decoAge = if (last == start) 9f else 0f; decoShown = lk.deco }
        // Familier (devant, à droite) et déco (derrière, à gauche), posés sur l'île.
        // Un peu plus grand que dans la balade, et rapproché de la caméra pour rester dans le cadre.
        val petScale = pet.scale(lk.pet, (Cosmetics.byId(lk.pet)?.size ?: 0f) * 1.25f, 0.5f)
        if (petScale > 0f) {
            // Il flâne autour de sa place, regarde son compagnon ou la caméra, sautille de temps en temps.
            val c = Cosmetics.byId(lk.pet)
            val flyAlt = c?.let { if (it.fly) it.size * 1.1f * 1.25f else 0f } ?: 0f
            // Caméra ramenée dans le repère de l'île (qui tourne au doigt).
            val ca = cos(angle * 1f); val sa = sin(angle * 1f)
            val camX = 0.4f * ca - 4f * sa
            val camZ = 0.4f * sa + 4f * ca
            poked = max(0f, poked - dt)
            petBody.update(
                lk.pet, t, dt, 0.3f * fit, 0.5f * fit, 0f, -0.6f, -0.8f, 0f, 0f, camX, camZ,
                petScale, 0.22f, flyAlt, 1f, poked > 0f,
            )
            pet.draw(program, lk.pet, m, petBody, petScale * pop(petAge))
        }
        val decoScale = deco.scale(lk.deco, Cosmetics.byId(lk.deco)?.size ?: 0f, 0.5f)
        if (decoScale > 0f) deco.draw(program, lk.deco, m, -0.5f * fit, 0f, -0.32f * fit, 0.35f, decoScale * pop(decoAge))
    }
}

/**
 * Balade : le compagnon avance sur le chemin, dans le paysage naturel.
 * L'avancement suit l'horloge de l'écran (aucun à-coup) ; à l'arrivée, la caméra tourne
 * doucement pour montrer le compagnon de face, qui fête son arrivée.
 */
/**
 * Ce que montre une balade : les étapes de paysage qui se suivent (modèle, décalage en z),
 * le décor lointain (suit la caméra), la borne et l'arche (placées selon la vraie position),
 * le départ et l'arrivée (z dans le repère de la première étape) et les bornes km traversées.
 */
class TrailRoute(
    val stages: List<Pair<KmmModel, Float>>,
    val horizon: KmmModel?,
    val common: KmmModel?,
    val startZ: Float,
    val endZ: Float,
    val markerZ: FloatArray,
    val markerKm: IntArray,
)

class TrailScene(
    private val route: TrailRoute,
    private val walker: KmmModel,
    speciesId: String = "",
    private val style: Look = Look(),
    /** Couleur de l'horizon du biome (r, g, b de 0 à 1) : le brouillard s'y fond. */
    private val fog: FloatArray = floatArrayOf(0.83f, 0.906f, 0.933f),
    private val durationSec: Float = 11f,
    private val delaySec: Float = 0.6f,
) : GlScene {
    /** Avancement de la balade (0 à 1), calculé à chaque image de l'écran ; lu par l'interface. */
    @Volatile var progress = 0f
        private set
    private val easing = androidx.compose.animation.core.CubicBezierEasing(0.35f, 0f, 0.65f, 1f)
    private val skeleton = Skeleton(walker)
    private val life = Life(skeleton, walker.height, walker.eyeR, 11).also { it.mood = Expression.JOIE }
    private val hats = HatSlot(walker, speciesId)
    private val pet = PropSlot()
    private val petBody = PetBody(5)
    private val ident = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private var phase = 0f
    private var lastS = 0f
    private var celebrated = false

    private lateinit var program: GlProgram
    private lateinit var stageMeshes: List<GlMesh>
    private var horizonMesh: GlMesh? = null
    private var commonMesh: GlMesh? = null
    private lateinit var walkerMesh: GlMesh
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val m = FloatArray(16)
    /** Chemin continu de toutes les étapes affichées (x, y, z). */
    private val path: FloatArray
    private val lens: FloatArray
    private val startS: Float
    private val endS: Float
    /** Bornes km : position (x, y, z) et orientation. */
    private val markers: FloatArray
    private var start = 0L
    private var last = 0L
    private var finishedAt = -1f
    private var orbit = 0f
    private var zoom = 0f
    private var drift = 0f
    private var shake = 0f
    private val eye = FloatArray(3)
    private val look = FloatArray(3)
    private var camReady = false

    init {
        // Les étapes se raccordent : on met leurs chemins bout à bout (sans répéter le point commun).
        val pts = ArrayList<Float>()
        route.stages.forEach { (model, dz) ->
            val sp = model.path
            for (i in 0 until sp.size / 3) {
                val z = sp[i * 3 + 2] + dz
                if (pts.isNotEmpty() && z >= pts[pts.size - 1] - 1e-3f) continue
                pts.add(sp[i * 3]); pts.add(sp[i * 3 + 1]); pts.add(z)
            }
        }
        path = pts.toFloatArray()
        val n = path.size / 3
        lens = FloatArray(n)
        for (i in 1 until n) {
            lens[i] = lens[i - 1] + sqrt(sq(path[i * 3] - path[i * 3 - 3]) + sq(path[i * 3 + 1] - path[i * 3 - 2]) + sq(path[i * 3 + 2] - path[i * 3 - 1]))
        }
        startS = sAtZ(route.startZ)
        endS = sAtZ(route.endZ)
        markers = FloatArray(route.markerZ.size * 4)
        route.markerZ.forEachIndexed { k, z ->
            val s = sAtZ(z)
            val a = at(s)
            val b = at(s + 0.75f)
            var tx = b[0] - a[0]
            var tz = b[2] - a[2]
            val l = max(1e-4f, hypot(tx, tz))
            tx /= l; tz /= l
            // Comme dans trail.js : côté alterné selon le km, borne tournée vers le chemin.
            val side = if (route.markerKm[k] % 2 != 0) 1f else -1f
            val nx = -tz * side
            val nz = tx * side
            markers[k * 4] = a[0] + nx * 1.35f
            markers[k * 4 + 1] = a[1] - 0.08f
            markers[k * 4 + 2] = a[2] + nz * 1.35f
            markers[k * 4 + 3] = atan2(-nx, -nz)
        }
    }

    /** Distance le long du chemin du point de profondeur [z] (le chemin avance vers -z). */
    private fun sAtZ(z: Float): Float {
        val n = lens.size
        if (n == 0) return 0f
        if (z >= path[2]) return 0f
        for (i in 1 until n) {
            val z1 = path[i * 3 + 2]
            if (z1 <= z) {
                val z0 = path[i * 3 - 1]
                val f = if (z0 > z1) ((z0 - z) / (z0 - z1)).coerceIn(0f, 1f) else 0f
                return lens[i - 1] + (lens[i] - lens[i - 1]) * f
            }
        }
        return lens[n - 1]
    }

    override fun onCreated(program: GlProgram) {
        this.program = program
        stageMeshes = route.stages.map { GlMesh(it.first) }
        horizonMesh = route.horizon?.let { GlMesh(it) }
        commonMesh = route.common?.let { GlMesh(it) }
        walkerMesh = GlMesh(walker)
    }

    override fun onDraw(timeNanos: Long, width: Int, height: Int) {
        if (start == 0L) { start = timeNanos; last = timeNanos }
        val t = (timeNanos - start) / 1e9f
        val dt = ((timeNanos - last) / 1e9f).coerceIn(0f, 0.1f)
        last = timeNanos
        val prog = easing.transform(((t - delaySec) / durationSec).coerceIn(0f, 1f))
        progress = prog
        val walking = prog < 1f
        if (!walking && finishedAt < 0f) finishedAt = t
        if (walking) finishedAt = -1f
        // Humeur : contente au départ, concentrée pendant l'effort, fière à l'arrivée.
        if (walking) {
            celebrated = false
            life.mood = if (prog < 0.04f) Expression.JOIE else if (prog > 0.88f) Expression.FATIGUE else Expression.EFFORT
        } else if (!celebrated) {
            celebrated = true
            life.mood = Expression.JOIE
            life.celebrate(Accessories.emote(style.emote))
        }
        val orbitTarget = if (walking) 0f else 1f
        orbit += (orbitTarget - orbit) * (1f - exp(-dt * 1.2f))
        // Plan rapproché à l'arrivée, puis lent travelling circulaire autour du compagnon.
        zoom += (orbitTarget - zoom) * (1f - exp(-dt * 0.35f))
        if (finishedAt >= 0f) drift += dt * 0.5f * ((t - finishedAt - 2.2f) / 2f).coerceIn(0f, 1f)
        shake *= exp(-dt * 2.5f)

        val s = startS + prog * (endS - startS)
        val p = at(s)
        val ahead = at(s + 2.5f)
        val behind = at(s - 1f)
        var tx = ahead[0] - behind[0]
        var tz = ahead[2] - behind[2]
        val tl = max(1e-4f, hypot(tx, tz))
        tx /= tl; tz /= tl

        // Pas : la phase avance avec la distance parcourue (pattes synchronisées au sol).
        val scale = 1.4f / max(walker.height, 0.7f)
        val ds = abs(s - lastS)
        lastS = s
        val speed = if (dt > 0f) ds / dt else 0f
        // Un demi-cycle de pas = la distance d'appui d'un pied : les pieds ne glissent pas.
        // Le compagnon file bien plus vite qu'il ne marcherait (une course entière en 11 s) :
        // sans plafond, ses pattes feraient 30 à 60 pas par seconde et sembleraient bugger.
        // On plafonne la cadence ; l'excédent de vitesse passe en allure de course.
        val want = ds / scale * PI.toFloat() / life.stride
        val cap = life.maxCadence * 2f * PI.toFloat() * dt
        phase += min(want, cap)
        life.run = if (cap > 0f) ((want / cap - 1f) / 1.5f).coerceIn(0f, 1f) else 0f
        life.update(t, dt, if (walking && t > delaySec && speed > 0.05f) 1f else 0f, phase)

        // Caméra : derrière et un peu sur le côté, puis vient de face à l'arrivée.
        // À l'arrivée, la caméra passe devant, dans l'axe du chemin : l'arche encadre le
        // compagnon (sans montant ni arbre entre lui et l'écran), puis se rapproche un peu.
        val back = 5.2f + orbit * 1.6f - zoom * 0.9f
        val side = 2.4f * (1f - orbit)
        val ox = -tx * back - tz * side
        val oz = -tz * back + tx * side
        val a = orbit * PI.toFloat() + sin(drift) * 0.12f * orbit
        val ca = cos(a)
        val sa = sin(a)
        val ex = p[0] + ox * ca - oz * sa
        val ez = p[2] + ox * sa + oz * ca
        val ey = p[1] + 2.6f - orbit * 0.9f
        val jit = shake * 0.06f
        val lx = p[0] + tx * 3f * (1f - orbit) + sin(t * 37f) * jit
        val ly = p[1] + 0.9f - 1.3f * orbit + sin(t * 41f + 1f) * jit
        val lz = p[2] + tz * 3f * (1f - orbit) + cos(t * 33f) * jit
        if (!camReady) {
            eye[0] = ex; eye[1] = ey; eye[2] = ez; look[0] = lx; look[1] = ly; look[2] = lz
            camReady = true
        } else {
            val k = 1f - exp(-dt * 6f)
            eye[0] += (ex - eye[0]) * k; eye[1] += (ey - eye[1]) * k; eye[2] += (ez - eye[2]) * k
            look[0] += (lx - look[0]) * k; look[1] += (ly - look[1]) * k; look[2] += (lz - look[2]) * k
        }

        program.begin(width, height)
        Matrix.perspectiveM(proj, 0, 50f - 3f * zoom, width.toFloat() / max(1, height), 0.3f, 600f)
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], look[0], look[1], look[2], 0f, 1f, 0f)
        program.camera(proj, view)
        program.fog(20f, 260f, 0.72f, fog[0], fog[1], fog[2])

        program.bones(skeleton.identityRows)
        // Décor lointain : suit la caméra, il paraît infiniment loin.
        route.horizon?.let { hz ->
            horizonMesh?.let { mh ->
                mh.bind()
                Matrix.setIdentityM(m, 0)
                Matrix.translateM(m, 0, eye[0], 0f, eye[2])
                program.model(m)
                mh.draw(0, hz.count)
            }
        }
        // Étapes du chemin, bout à bout.
        route.stages.forEachIndexed { i, (model, dz) ->
            val mesh = stageMeshes[i]
            mesh.bind()
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, 0f, 0f, dz)
            program.model(m)
            mesh.draw(0, model.count)
        }
        // Bornes des km ronds traversés, puis l'arche à l'arrivée.
        route.common?.let { cm ->
            val mesh = commonMesh ?: return@let
            mesh.bind()
            for (k in 0 until markers.size / 4) {
                Matrix.setIdentityM(m, 0)
                Matrix.translateM(m, 0, markers[k * 4], markers[k * 4 + 1], markers[k * 4 + 2])
                Matrix.rotateM(m, 0, markers[k * 4 + 3] * DEG, 0f, 1f, 0f)
                program.model(m)
                mesh.draw(0, cm.creatureCount)
            }
            val e = at(endS)
            val e2 = at(endS + 1f)
            val e0 = at(endS - 1f)
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, e[0], e[1], e[2])
            Matrix.rotateM(m, 0, atan2(-(e2[0] - e0[0]), -(e2[2] - e0[2])) * DEG, 0f, 1f, 0f)
            program.model(m)
            mesh.draw(cm.decorStart, cm.decorCount)
        }

        val mesh = walkerMesh
        val model = walker
        val sc = scale
        mesh.bind()
        val yaw = atan2(-tz, tx)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, p[0], p[1] + 0.12f, p[2])
        Matrix.rotateM(m, 0, yaw * DEG, 0f, 1f, 0f)
        Matrix.scaleM(m, 0, sc, sc, sc)
        program.model(m)
        program.bones(skeleton.rows)
        mesh.draw(0, model.creatureCount)
        hats.draw(style.hat)
        mesh.bind()
        program.bones(skeleton.identityRows)
        // Ombre posée au sol, sans le rebond.
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, p[0], p[1] + 0.12f, p[2])
        Matrix.scaleM(m, 0, sc, sc, sc)
        program.model(m)
        mesh.draw(model.shadowStart, model.shadowCount)
        // Familier : il trottine à côté du compagnon, un peu en retrait.
        val petId = style.pet
        val ps = pet.scale(petId, (Cosmetics.byId(petId)?.size ?: 0f) * sc, 0.42f * sc)
        if (ps > 0f) {
            // Pendant la course : un peu en retrait, sur la droite, avec inertie et promenade.
            // À l'arrivée : il vient se placer devant, à côté du compagnon, et fait la fête.
            val nx = -tz; val nz = tx
            val arrived = finishedAt >= 0f
            val q = if (arrived) at(s + 0.35f * sc) else at(s - 0.45f * sc)
            val side = if (arrived) 0.62f else 0.42f
            val c = Cosmetics.byId(petId)
            val flyAlt = c?.let { if (it.fly) it.size * 1.1f * sc else 0f } ?: 0f
            petBody.update(
                petId, t, dt,
                q[0] + nx * side * sc, q[2] + nz * side * sc, q[1] + 0.12f, tx, tz,
                p[0], p[2], eye[0], eye[2],
                ps, sc, flyAlt, if (arrived) 0.35f else 1f, arrived && t - finishedAt > 0.8f,
            )
            pet.draw(program, petId, ident, petBody, ps)
        }
    }

    private fun at(dist: Float): FloatArray {
        val p = path
        val n = lens.size
        if (n == 0) return floatArrayOf(0f, 0f, 0f)
        val d = dist.coerceIn(0f, lens[n - 1])
        var i = 1
        while (i < n - 1 && lens[i] < d) i++
        val f = if (lens[i] > lens[i - 1]) ((d - lens[i - 1]) / (lens[i] - lens[i - 1])).coerceIn(0f, 1f) else 0f
        return FloatArray(3) { k -> p[(i - 1) * 3 + k] + (p[i * 3 + k] - p[(i - 1) * 3 + k]) * f }
    }

    private fun sq(v: Float) = v * v
}

/**
 * Chapeau porté par le compagnon : maillage construit à la demande (sur le fil OpenGL),
 * lié à l'os de la tête, dessiné avec les mêmes matrices que le compagnon.
 */
private class HatSlot(private val model: KmmModel, private val speciesId: String) {
    private val head = (0 until model.boneCount).firstOrNull { model.boneRole[it] == Role.HEAD } ?: 0
    private var built: String? = null
    private var mesh: GlMesh? = null
    private var count = 0

    fun draw(id: String?) {
        if (id != built) {
            mesh?.release()
            mesh = null
            built = id
            Accessories.hat(id, Accessories.anchor(speciesId), head)?.let { mesh = GlMesh(it); count = it.count }
        }
        val m = mesh ?: return
        m.bind()
        m.draw(0, count)
    }
}


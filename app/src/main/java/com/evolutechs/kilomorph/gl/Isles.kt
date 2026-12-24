package com.evolutechs.kilomorph.gl

import android.opengl.Matrix
import kotlin.math.sin

/**
 * Îles flottantes : assets/models/isles/<id>.kmm, modélisées par tools/isles (rayon ~0,88, sol à y = 0,
 * centre dégagé pour le compagnon). Dans le fichier, la partie « compagnon » est l'île elle-même et la
 * partie « décor » ce qui flotte autour (rochers, pétales, lucioles…).
 */
object Isles {
    /** Île de départ, quand aucune île de la boutique n'est portée. */
    const val BASE = "ile_base"
    /** Demi-largeur à garder dans la vue, éléments en suspension compris. */
    const val REACH = 0.95f

    fun load(id: String?): KmmModel? = ShopModels.isle(id ?: BASE) ?: ShopModels.isle(BASE)
}

/** Île d'une scène, chargée à la demande sur le fil OpenGL. Les os doivent être à l'identité. */
internal class IsleSlot {
    private var built: String? = null
    private var mesh: GlMesh? = null
    private val m = FloatArray(16)

    /**
     * Dessine l'île [id] (null : celle de départ) dans le repère [parent] à l'échelle [scale] ; ce qui
     * flotte autour monte, descend et dérive doucement avec le temps [t]. Faux si le modèle manque.
     */
    fun draw(program: GlProgram, id: String?, parent: FloatArray, scale: Float, t: Float): Boolean {
        val want = id ?: Isles.BASE
        if (want != built) {
            mesh?.release()
            mesh = Isles.load(id)?.let { GlMesh(it) }
            built = want
        }
        val mm = mesh ?: return false
        mm.bind()
        parent.copyInto(m)
        Matrix.scaleM(m, 0, scale, scale, scale)
        program.model(m)
        mm.draw(0, mm.model.creatureCount)
        Matrix.translateM(m, 0, 0f, 0.022f * sin(t * 1.1f), 0f)
        Matrix.rotateM(m, 0, 4.5f * sin(t * 0.31f), 0f, 1f, 0f)
        program.model(m)
        mm.draw(mm.model.decorStart, mm.model.decorCount)
        return true
    }
}

package com.evolutechs.kilomorph.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/**
 * Musique et sons de Kilomorph :
 * - musique d'accueil en boucle, partout sauf pendant la balade ;
 * - pendant la balade, l'ambiance du biome (sounds/nature_<biome>.ogg, si présente) et le bruit
 *   de pas tant que le compagnon avance (pas de pas pour les compagnons qui flottent).
 * Tout se coupe quand l'app passe en arrière-plan, et depuis le Profil (« Musique et sons »).
 */
object Sounds {
    private const val MUSIC = "sounds/musique_accueil.ogg"
    private const val STEPS = "sounds/pas_course.ogg"
    private const val MUSIC_VOLUME = 0.45f
    private const val NATURE_VOLUME = 0.5f
    private const val STEPS_VOLUME = 0.7f
    /** Compagnons qui flottent : pas de bruit de pas. */
    private val FLOATING = setOf("fantome", "faucheuse", "dragonnet")

    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    private var music: MediaPlayer? = null
    private var nature: MediaPlayer? = null
    private var steps: MediaPlayer? = null

    var enabled = true
        private set
    private var foreground = false
    private var inWalk = false
    private var walking = false
    private var musicLevel = 0f

    fun init(ctx: Context) {
        app = ctx.applicationContext
        enabled = prefs().getBoolean("sound_on", true)
    }

    private fun prefs() = app.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)

    fun setEnabled(on: Boolean) {
        enabled = on
        prefs().edit().putBoolean("sound_on", on).apply()
        update()
    }

    fun setForeground(on: Boolean) {
        foreground = on
        update()
    }

    /** Début de la balade : la musique s'efface, l'ambiance du biome commence. */
    fun enterWalk(biomeId: String, speciesId: String) {
        inWalk = true
        release(nature)
        nature = player("sounds/nature_$biomeId.ogg", NATURE_VOLUME)
        release(steps)
        steps = if (speciesId in FLOATING) null else player(STEPS, STEPS_VOLUME)
        walking = false
        update()
    }

    /** Le compagnon avance (true) ou s'est arrêté (false). */
    fun setWalking(on: Boolean) {
        walking = on
        update()
    }

    fun leaveWalk() {
        inWalk = false
        walking = false
        release(nature); nature = null
        release(steps); steps = null
        update()
    }

    private fun update() {
        if (!::app.isInitialized) return
        val play = enabled && foreground
        // Musique d'accueil : fondu entrant ou sortant.
        if (play && !inWalk) {
            if (music == null) music = player(MUSIC, 0f)
            music?.let { if (!it.isPlaying) it.start() }
            fadeMusic(MUSIC_VOLUME)
        } else {
            fadeMusic(0f)
        }
        nature?.let { if (play && inWalk) { if (!it.isPlaying) it.start() } else if (it.isPlaying) it.pause() }
        steps?.let { if (play && inWalk && walking) { if (!it.isPlaying) it.start() } else if (it.isPlaying) it.pause() }
    }

    private var fadeTarget = -1f

    private fun fadeMusic(target: Float) {
        if (fadeTarget == target) return
        fadeTarget = target
        main.removeCallbacksAndMessages(FADE)
        val step = object : Runnable {
            override fun run() {
                val m = music ?: return
                musicLevel += if (target > musicLevel) 0.05f else -0.05f
                if (kotlin.math.abs(target - musicLevel) < 0.05f) musicLevel = target
                runCatching { m.setVolume(musicLevel, musicLevel) }
                if (musicLevel != target) {
                    main.postAtTime(this, FADE, android.os.SystemClock.uptimeMillis() + 50)
                } else if (target == 0f && m.isPlaying) {
                    m.pause()
                }
            }
        }
        main.postAtTime(step, FADE, android.os.SystemClock.uptimeMillis())
    }

    private val FADE = Any()

    /** Lecteur en boucle d'un son des assets ; null si le fichier n'existe pas (encore). */
    private fun player(asset: String, volume: Float): MediaPlayer? = runCatching {
        app.assets.openFd(asset).use { fd ->
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                isLooping = true
                setVolume(volume, volume)
                prepare()
            }
        }
    }.getOrNull()

    private fun release(p: MediaPlayer?) {
        runCatching { p?.stop() }
        runCatching { p?.release() }
    }
}

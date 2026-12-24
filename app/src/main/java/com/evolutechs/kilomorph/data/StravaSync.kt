package com.evolutechs.kilomorph.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.WorkerThread
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Une sortie Strava retenue pour le jeu, gardée sur le téléphone seulement (rien côté serveur) :
 * identifiant, début (secondes epoch), sport, distance, D+, temps en mouvement, saisie manuelle.
 */
data class StravaRun(
    val id: Long,
    val start: Long,
    val sport: String,
    val km: Double,
    val elevation: Int,
    val movingSec: Int,
    val manual: Boolean,
) {
    val running: Boolean get() = sport in RUN_SPORTS
    val walking: Boolean get() = sport in WALK_SPORTS

    /** Compte pour le jeu : course, marche ou rando enregistrée (les saisies manuelles ne comptent pas). */
    val counted: Boolean get() = !manual && (running || walking) && km >= 0.2

    /** km de jeu : la marche et la rando comptent pour moitié, comme l'XP. */
    val gameKm: Double get() = when {
        !counted -> 0.0
        running -> km
        else -> km * 0.5
    }

    val xp: Int get() = Activity("", km, if (running) "Run" else sport, "", manual).xp

    val metrics: RunMetrics
        get() = RunMetrics(km, elevation, if (km > 0) (movingSec / km).toInt().coerceIn(120, 1800) else 600)

    fun encode(): String =
        String.format(Locale.ROOT, "%d;%d;%s;%.2f;%d;%d;%d", id, start, sport, km, elevation, movingSec, if (manual) 1 else 0)

    companion object {
        val RUN_SPORTS = setOf("Run", "TrailRun", "VirtualRun")
        val WALK_SPORTS = setOf("Walk", "Hike")

        fun decode(s: String): StravaRun? {
            val p = s.split(';')
            if (p.size != 7) return null
            return StravaRun(
                p[0].toLongOrNull() ?: return null, p[1].toLongOrNull() ?: return null, p[2],
                p[3].toDoubleOrNull() ?: return null, p[4].toIntOrNull() ?: return null,
                p[5].toIntOrNull() ?: return null, p[6] == "1",
            )
        }

        fun fromJson(o: JSONObject): StravaRun? {
            val id = o.optLong("id", -1L).takeIf { it > 0 } ?: return null
            val start = runCatching { Instant.parse(o.getString("start_date")).epochSecond }.getOrNull() ?: return null
            val sport = o.optString("sport_type").ifBlank { o.optString("type") }.replace(";", "")
            return StravaRun(
                id, start, sport,
                o.optDouble("distance", 0.0) / 1000.0,
                o.optDouble("total_elevation_gain", 0.0).toInt(),
                o.optInt("moving_time", 0),
                o.optBoolean("manual", false),
            )
        }
    }
}

/** Ce que le téléphone garde de la connexion Strava (préférences « kilomorph »). */
object StravaStore {
    const val ACCESS = "strava_access"
    const val REFRESH = "strava_refresh"
    const val EXPIRES = "strava_expires"
    const val ATHLETE = "strava_athlete"
    const val NAME = "strava_name"
    const val RUNS = "strava_runs"
    const val SEEN = "strava_seen"
    const val LAST_TITLE = "strava_last_title"
    /** Noms des dernières sorties (« id<TAB>nom » par ligne), pour le récap du Profil. */
    const val NAMES = "strava_names"
    private const val KEEP_NAMES = 30
    const val LAST_SYNC = "strava_last_sync"
    /** Toutes les sorties depuis [Progress.SINCE] sont à relire (progression restaurée). */
    const val FULL_IMPORT = "strava_full_import"
    /** Connexion perdue (accès retiré depuis Strava) : message à afficher. */
    const val LOST = "strava_lost"

    fun connected(p: SharedPreferences): Boolean = !p.getString(REFRESH, null).isNullOrBlank()

    fun runs(p: SharedPreferences): List<StravaRun> =
        p.getString(RUNS, "")!!.split('\n').filter { it.isNotBlank() }.mapNotNull { StravaRun.decode(it) }

    fun clear(e: SharedPreferences.Editor): SharedPreferences.Editor =
        e.remove(ACCESS).remove(REFRESH).remove(EXPIRES).remove(ATHLETE).remove(NAME)
            .remove(RUNS).remove(SEEN).remove(LAST_TITLE).remove(LAST_SYNC).remove(NAMES).remove(FULL_IMPORT)

    fun names(p: SharedPreferences): Map<Long, String> =
        p.getString(NAMES, "")!!.split('\n').mapNotNull { l ->
            val i = l.indexOf('\t')
            if (i <= 0) null else l.substring(0, i).toLongOrNull()?.let { it to l.substring(i + 1) }
        }.toMap()

    /** Garde les noms des [KEEP_NAMES] dernières sorties comptées. */
    fun withNames(p: SharedPreferences, e: SharedPreferences.Editor, runs: List<StravaRun>, fresh: Map<Long, String>) {
        val all = names(p) + fresh
        val keep = runs.takeLast(KEEP_NAMES).mapNotNull { r ->
            all[r.id]?.replace('\n', ' ')?.replace('\t', ' ')?.take(60)?.let { "${r.id}\t$it" }
        }
        e.putString(NAMES, keep.joinToString("\n"))
    }
}

/** Semaines (lundi-dimanche) et dates pour l'affichage. */
object Weeks {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun mondayEpoch(): Long =
        LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toEpochSecond()

    /** Semaines consécutives avec au moins une sortie, en comptant la semaine en cours si elle en a une. */
    fun streak(starts: List<Long>, jokers: Set<Long> = emptySet()): Int {
        if (starts.isEmpty()) return 0
        val weeks = starts.map { weekIndex(it) }.toSet()
        var w = weekIndex(Instant.now().epochSecond)
        if (w !in weeks) w -= 1
        var n = 0
        // Une semaine pardonnée par un joker ne casse pas la série, mais ne l'allonge pas.
        while (w in weeks || w in jokers) { if (w in weeks) n++; w-- }
        return n
    }

    /** Lundi de la semaine [index]. */
    fun monday(index: Long): LocalDate = LocalDate.of(2000, 1, 3).plusWeeks(index)

    /** Numéro de la semaine (lundi-dimanche) d'une date. */
    fun weekIndex(epoch: Long): Long {
        val d = Instant.ofEpochSecond(epoch).atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return ChronoUnit.WEEKS.between(LocalDate.of(2000, 1, 3), d)
    }

    fun whenLabel(epoch: Long): String {
        val d = Instant.ofEpochSecond(epoch).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(d, LocalDate.now(zone))
        return when {
            days <= 0 -> "aujourd’hui"
            days == 1L -> "hier"
            days < 7 -> "il y a $days jours"
            else -> "le " + d.format(DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE))
        }
    }
}

/**
 * Connexion et synchronisation Strava. Le serveur Kilomorph (server/kilomorph/strava.php) garde le
 * Client Secret : il échange le code contre les jetons et les rafraîchit. Les sorties sont lues
 * directement chez Strava avec le jeton de l'athlète. Appels bloquants : jamais sur le fil principal.
 */
object StravaSync {
    /** Première connexion : on reprend les sorties des 30 derniers jours. */
    private const val IMPORT_DAYS = 30L
    /** Relecture depuis le début de la partie : 100 sorties par page, 5 000 au plus. */
    private const val IMPORT_PAGES = 50
    /** Ensuite, on relit les 7 derniers jours (sorties envoyées en retard), sans doublon. */
    private const val RECHECK_DAYS = 7L

    private const val TAG = "StravaSync"

    /** [initial] : import (connexion ou progression restaurée), pas de nouvelle course à annoncer. */
    data class Result(
        val added: List<StravaRun> = emptyList(), val initial: Boolean = false, val error: String? = null, val restored: Boolean = false,
    )

    /** Début des sorties comptées pour une première connexion (secondes epoch). */
    fun firstImport(): Long = System.currentTimeMillis() / 1000 - IMPORT_DAYS * 86_400

    private class Http(val code: Int, val body: String)
    private class Lost : Exception()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("kilomorph", Context.MODE_PRIVATE).also { Strava.loadDebug(it) }

    private fun http(url: String, json: JSONObject? = null, bearer: String? = null): Http {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/json")
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
            if (json != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(json.toString().toByteArray()) }
            }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return Http(code, body)
        } finally {
            c.disconnect()
        }
    }

    /** Route du serveur en paramètre (?r=token) : marche sur tout hébergement PHP, même sans PATH_INFO. */
    internal fun server(route: String) = Strava.serverUrl + (if ('?' in Strava.serverUrl) "&r=" else "?r=") + route

    private fun saveTokens(p: SharedPreferences, o: JSONObject) {
        val e = p.edit()
            .putString(StravaStore.ACCESS, o.getString("access_token"))
            .putLong(StravaStore.EXPIRES, o.optLong("expires_at"))
        o.optString("refresh_token").takeIf { it.isNotBlank() && it != "null" }?.let { e.putString(StravaStore.REFRESH, it) }
        o.optJSONObject("athlete")?.let { a ->
            e.putLong(StravaStore.ATHLETE, a.optLong("id")).putString(StravaStore.NAME, a.optString("firstname"))
        }
        e.commit()
    }

    /** Jeton d'accès valide, rafraîchi par le serveur s'il expire dans moins de 5 minutes. */
    private fun accessToken(p: SharedPreferences, force: Boolean = false): String {
        val access = p.getString(StravaStore.ACCESS, null)
        val now = System.currentTimeMillis() / 1000
        if (!force && access != null && p.getLong(StravaStore.EXPIRES, 0) - now > 300) return access
        val refresh = p.getString(StravaStore.REFRESH, null) ?: throw Lost()
        val r = http(server("refresh"), JSONObject().put("refresh_token", refresh))
        if (r.code == 400 || r.code == 401) throw Lost()
        if (r.code != 200) throw IOException("serveur ${r.code}")
        saveTokens(p, JSONObject(r.body))
        return p.getString(StravaStore.ACCESS, null)!!
    }

    /** Jeton d'accès valide pour le serveur Kilomorph (codes, parrainage), null si Strava n'est pas relié. */
    @WorkerThread
    fun freshToken(ctx: Context): String? {
        val p = prefs(ctx)
        if (!StravaStore.connected(p) || Strava.serverUrl.isBlank()) return null
        return try { accessToken(p) } catch (e: Lost) { null }
    }

    /**
     * Retour de l'autorisation : échange du code, progression sauvegardée s'il y en a une, puis
     * import des sorties depuis le début de la partie (30 derniers jours pour un nouveau joueur).
     */
    @WorkerThread
    fun connect(ctx: Context, code: String, scope: String?): Result {
        if (scope != null && !scope.contains("activity:read")) {
            return Result(error = "Strava n’a pas donné accès à tes activités : coche « Voir les données de tes activités » en te reconnectant.")
        }
        val p = prefs(ctx)
        return try {
            val r = http(server("token"), JSONObject().put("code", code))
            if (r.code != 200) return Result(error = "La connexion Strava a échoué (${r.code}). Réessaie dans un instant.")
            StravaStore.clear(p.edit()).remove(StravaStore.LOST).commit()
            saveTokens(p, JSONObject(r.body))
            val restored = Progress.link(ctx)
            schedule(ctx)
            sync(ctx, initial = true).copy(restored = restored)
        } catch (e: Exception) {
            Log.w(TAG, "connexion", e)
            Result(error = "Pas de réseau : la connexion Strava n’a pas abouti.")
        }
    }

    /** Lit les sorties récentes et ajoute les nouvelles. Notifie la dernière course si [notify]. */
    @WorkerThread
    fun sync(ctx: Context, initial: Boolean = false, notify: Boolean = !initial): Result {
        val p = prefs(ctx)
        if (!StravaStore.connected(p) || Strava.serverUrl.isBlank()) return Result(error = "Strava n’est pas relié.")
        val full = initial || p.getBoolean(StravaStore.FULL_IMPORT, false)
        val after = if (full) p.getLong(Progress.SINCE, firstImport()) else System.currentTimeMillis() / 1000 - RECHECK_DAYS * 86_400
        return try {
            var token = accessToken(p)
            val fetched = ArrayList<StravaRun>()
            val names = HashMap<Long, String>()
            for (page in 1..(if (full) IMPORT_PAGES else 1)) {
                var r = http("${Strava.apiBase}/athlete/activities?after=$after&per_page=100&page=$page", bearer = token)
                if (r.code == 401) {
                    token = accessToken(p, force = true)
                    r = http("${Strava.apiBase}/athlete/activities?after=$after&per_page=100&page=$page", bearer = token)
                    if (r.code == 401) throw Lost()
                }
                if (r.code == 429) return Result(error = "Strava est très demandé : nouvel essai dans un moment.")
                if (r.code != 200) return Result(error = "Strava ne répond pas (${r.code}).")
                val arr = JSONArray(r.body)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    StravaRun.fromJson(o)?.let { fetched += it; names[it.id] = o.optString("name") }
                }
                if (arr.length() < 100) break
            }
            merge(ctx, p, fetched.distinctBy { it.id }, names, full, notify && !full)
        } catch (e: Lost) {
            Log.w(TAG, "accès retiré")
            StravaStore.clear(p.edit()).putBoolean(StravaStore.LOST, true).putString("strava", StravaStatus.NONE.name).commit()
            cancel(ctx)
            Result(error = "L’accès à Strava a été retiré : reconnecte-toi depuis le Profil.")
        } catch (e: Exception) {
            Log.w(TAG, "synchronisation", e)
            Result(error = "Synchronisation impossible pour l’instant (réseau).")
        }
    }

    @Synchronized
    private fun merge(ctx: Context, p: SharedPreferences, fetched: List<StravaRun>, names: Map<Long, String>, initial: Boolean, notify: Boolean): Result {
        val known = StravaStore.runs(p)
        val seen = p.getString(StravaStore.SEEN, "")!!.split(',').mapNotNull { it.toLongOrNull() }.toMutableSet()
        known.forEach { seen += it.id }
        val added = fetched.filter { it.id !in seen }.sortedBy { it.start }
        val counted = added.filter { it.counted }
        val all = (known + counted).sortedBy { it.start }
        // On garde les identifiants vus des 10 derniers jours pour ne rien compter deux fois.
        val cutoff = System.currentTimeMillis() / 1000 - 10 * 86_400
        val recentSeen = (fetched.filter { it.start >= cutoff }.map { it.id } + all.filter { it.start >= cutoff }.map { it.id }).toSet()
        var rec = Records.read(p) ?: Records()
        val recordsFrom = p.getLong(Progress.RECORDS_FROM, 0L)
        counted.filter { it.running && it.start >= recordsFrom }.forEach { rec = rec.with(it.metrics) }
        val e = p.edit()
            .putString(StravaStore.RUNS, all.joinToString("\n") { it.encode() })
            .putString(StravaStore.SEEN, recentSeen.joinToString(","))
            .putLong(StravaStore.LAST_SYNC, System.currentTimeMillis())
        // Demandée pendant une vérification simple, la relecture complète reste à faire.
        if (initial) e.remove(StravaStore.FULL_IMPORT)
        Records.write(e, rec)
        val newest = counted.lastOrNull()
        newest?.let { names[it.id] }?.let { e.putString(StravaStore.LAST_TITLE, it.take(60)) }
        StravaStore.withNames(p, e, all, names)
        e.commit()
        if (notify && newest != null && p.getBoolean("notif_on", true)) {
            Species.fromId(p.getString("species", null))?.let { sp ->
                RunNotifier.notifyRun(ctx, sp, newest.km, newest.xp)
            }
        }
        return Result(added = counted, initial = initial)
    }

    /** Déconnexion : le serveur révoque l'accès chez Strava, puis on oublie tout. */
    @WorkerThread
    fun disconnect(ctx: Context) {
        val p = prefs(ctx)
        val token = p.getString(StravaStore.ACCESS, null) ?: p.getString(StravaStore.REFRESH, null)
        if (token != null && Strava.serverUrl.isNotBlank()) {
            runCatching { http(server("revoke"), JSONObject().put("token", token).put("athlete_id", p.getLong(StravaStore.ATHLETE, 0))) }
        }
        cancel(ctx)
        StravaStore.clear(p.edit()).commit()
    }

    /** Connexion Strava à fermer après « Recommencer », quand les préférences sont déjà effacées. */
    class Session(p: SharedPreferences) {
        val athlete: Long = p.getLong(StravaStore.ATHLETE, 0)
        val access: String? = p.getString(StravaStore.ACCESS, null)
        val refresh: String? = p.getString(StravaStore.REFRESH, null)
        val fresh: Boolean = p.getLong(StravaStore.EXPIRES, 0) - System.currentTimeMillis() / 1000 > 300
    }

    /** « Recommencer » : efface la progression du serveur, puis révoque l'accès chez Strava. */
    @WorkerThread
    fun close(ctx: Context, s: Session) {
        cancel(ctx)
        if (Strava.serverUrl.isBlank()) return
        runCatching {
            val token = if (s.fresh && s.access != null) s.access else {
                val r = http(server("refresh"), JSONObject().put("refresh_token", s.refresh))
                if (r.code != 200) return
                JSONObject(r.body).getString("access_token")
            }
            Progress.wipe(ctx, token)
            http(server("revoke"), JSONObject().put("token", token).put("athlete_id", s.athlete))
        }.onFailure { Log.w(TAG, "fermeture", it) }
    }

    private const val JOB_ID = 4201

    /** Vérification en arrière-plan toutes les 30 minutes environ (réseau requis). */
    fun schedule(ctx: Context) = runCatching {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return@runCatching
        if (js.getPendingJob(JOB_ID) != null) return@runCatching
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(ctx, StravaSyncJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(30 * 60 * 1000L)
                .setPersisted(true)
                .build(),
        )
    }.onFailure { Log.w(TAG, "planification", it) }

    fun cancel(ctx: Context) {
        ctx.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
    }
}

/** Tâche de fond : cherche les nouvelles sorties et envoie la notification « nouvelle course ». */
class StravaSyncJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            StravaSync.sync(applicationContext)
            com.evolutechs.kilomorph.widget.KilomorphWidget.refreshNow(applicationContext)
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}

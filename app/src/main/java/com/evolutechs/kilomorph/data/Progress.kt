package com.evolutechs.kilomorph.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.annotation.WorkerThread
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Sauvegarde de la progression sur le serveur Kilomorph (server/kilomorph/progress.php), rattachée
 * au compte Strava : après une réinstallation, se reconnecter avec Strava rend le pseudo, les amis,
 * le compagnon, les éclats, les objets et les défis récupérés.
 *
 * Aucune sortie, distance ni record Strava n'est envoyé : seulement [SINCE], la date à partir de
 * laquelle les sorties comptent. Les km, le niveau, les badges et les records sont recalculés en
 * relisant ces sorties chez Strava. Appels bloquants : jamais sur le fil principal.
 */
object Progress {
    private const val TAG = "Progress"

    /** Athlète dont la progression est sur ce téléphone, une fois la sauvegarde du serveur consultée. */
    private const val LINKED = "progress_athlete"
    /** Début (secondes epoch) des sorties comptées. */
    const val SINCE = "progress_since"
    /** Dernière progression reçue par le serveur, pour n'envoyer que les changements. */
    private const val SENT = "progress_sent"
    /** Athlète qui a « recommencé » : sa sauvegarde doit être effacée, pas restaurée. */
    const val WIPE = "progress_wipe"
    /** Dernier compagnon vraiment possédé, quand le GOD mode en prête un autre. */
    const val OWN_SPECIES = "species_own"
    /** Records remis à zéro : seules les courses à partir de cette date (secondes epoch) comptent. */
    const val RECORDS_FROM = "records_from"

    private const val EQUIPPED = "eq_"
    private val WATCHED = setOf(
        "species", "shards", "owned", "owned_species", "challenges_claimed", Bonus.CREDITED, "perf", RECORDS_FROM, Players.TAG_CODE,
    )

    /** Vrai si la préférence [key] fait partie de la progression sauvegardée (null : tout a été effacé). */
    fun watches(key: String?): Boolean = key != null && (key in WATCHED || key.startsWith(EQUIPPED))

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)

    private fun linked(p: SharedPreferences): Boolean =
        p.getLong(StravaStore.ATHLETE, 0L).let { it > 0 && it == p.getLong(LINKED, 0L) }

    private fun call(route: String, token: String, body: JSONObject = JSONObject()): JSONObject? {
        val c = URL(StravaSync.server(route)).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.put("access_token", token).toString().toByteArray()) }
            val code = c.responseCode
            if (code != 200) {
                Log.w(TAG, "$route : $code")
                return null
            }
            return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    /**
     * Consulte la sauvegarde de l'athlète relié et la restaure s'il y en a une. Tant que le serveur
     * n'a pas répondu, rien n'est envoyé : une installation neuve n'écrase jamais une sauvegarde.
     * Renvoie vrai si une progression a été restaurée.
     */
    @WorkerThread
    @Synchronized
    fun link(ctx: Context): Boolean {
        val p = prefs(ctx)
        if (linked(p)) return false
        return try {
            val athlete = p.getLong(StravaStore.ATHLETE, 0L)
            val token = StravaSync.freshToken(ctx) ?: return false
            if (athlete <= 0) return false
            if (p.getLong(WIPE, 0L) == athlete) {
                call("progress_delete", token) ?: return false
                p.edit().remove(WIPE).commit()
            }
            val r = call("progress_get", token, JSONObject().put("key", Players.key(ctx))) ?: return false
            val data = if (r.optBoolean("found")) r.optJSONObject("data") else null
            // Mise à jour d'une ancienne version : les sorties déjà comptées gardent leur place.
            val localSince = StravaStore.runs(p).minOfOrNull { it.start }?.minus(60) ?: StravaSync.firstImport()
            val e = p.edit().putLong(LINKED, athlete).remove(SENT)
            if (data == null) e.putLong(SINCE, localSince) else restore(p, e, data, r.optJSONObject("player"), localSince)
            e.commit()
            data != null
        } catch (e: Exception) {
            Log.w(TAG, "restauration", e)
            false
        }
    }

    private fun restore(p: SharedPreferences, e: SharedPreferences.Editor, d: JSONObject, player: JSONObject?, localSince: Long) {
        // Autre athlète avant celui-ci : sa progression laisse la place. Sinon (installation neuve ou
        // ancienne version, jamais sauvegardée) on réunit les deux, pour ne rien perdre.
        val replace = p.getLong(LINKED, 0L) != 0L
        fun set(pref: String, field: String) {
            val saved = d.optJSONArray(field).strings()
            e.putStringSet(pref, if (replace) saved else saved + p.getStringSet(pref, emptySet())!!)
        }
        set("owned", "owned")
        set("owned_species", "owned_species")
        set("challenges_claimed", "claimed")
        set(Bonus.CREDITED, "credited")
        val shards = d.optInt("shards", Cosmetics.DEMO_SHARDS)
        e.putInt("shards", if (replace || !p.contains("shards")) shards else maxOf(shards, p.getInt("shards", 0)))
        Species.fromId(d.optString("species"))?.let { e.putString("species", it.id) }
        d.optJSONObject("equipped")?.let { worn ->
            CosmeticSlot.entries.forEach { s ->
                val id = worn.optString(s.name)
                if (id.isNotBlank()) e.putString(EQUIPPED + s.name, id) else e.remove(EQUIPPED + s.name)
            }
        }
        e.putBoolean("perf", d.optBoolean("performance", p.getBoolean("perf", false)))
        e.putLong(RECORDS_FROM, d.optLong("records_from", 0L))
        if (replace) e.remove("rec_km").remove("rec_dplus").remove("rec_pace")
        if (player != null) {
            e.putString(Players.PSEUDO, player.optString("pseudo")).putString(Players.TAG_CODE, player.optString("tag"))
                .putBoolean("player_dirty", false)
        }
        // Joueur de retour : il connaît déjà l'app.
        e.remove(Guide.STEP)
        e.putLong(SINCE, minOf(localSince, d.optLong("since", localSince)))
        // Les sorties d'avant sont relues chez Strava à la prochaine synchronisation.
        e.putBoolean(StravaStore.FULL_IMPORT, true)
    }

    /** Envoie la progression si elle a changé depuis le dernier envoi. */
    @WorkerThread
    @Synchronized
    fun upload(ctx: Context) {
        val p = prefs(ctx)
        if (!linked(p)) return
        try {
            val data = snapshot(p)
            // Le pseudo#code compte aussi : c'est à ce joueur que la sauvegarde est rattachée.
            val mark = data.toString() + p.getString(Players.TAG_CODE, "")
            if (mark == p.getString(SENT, null)) return
            val token = StravaSync.freshToken(ctx) ?: return
            call("progress_save", token, JSONObject().put("key", Players.key(ctx)).put("data", data)) ?: return
            p.edit().putString(SENT, mark).commit()
        } catch (e: Exception) {
            Log.w(TAG, "sauvegarde", e)
        }
    }

    private fun snapshot(p: SharedPreferences): JSONObject {
        fun list(pref: String) = p.getStringSet(pref, emptySet())!!.sorted()
        val worn = JSONObject()
        CosmeticSlot.entries.forEach { s -> p.getString(EQUIPPED + s.name, null)?.let { worn.put(s.name, it) } }
        return JSONObject()
            .put("species", p.getString(OWN_SPECIES, null)?.takeIf { p.getBoolean("god_mode", false) } ?: p.getString("species", null))
            .put("shards", p.getInt("shards", Cosmetics.DEMO_SHARDS))
            .put("owned", JSONArray(list("owned")))
            .put("owned_species", JSONArray(list("owned_species")))
            .put("equipped", worn)
            .put("claimed", JSONArray(list("challenges_claimed").filter { stillUseful(it) }))
            .put("credited", JSONArray(list(Bonus.CREDITED)))
            .put("performance", p.getBoolean("perf", false))
            .put("since", p.getLong(SINCE, StravaSync.firstImport()))
            .put("records_from", p.getLong(RECORDS_FROM, 0L))
    }

    /** Défi d'une période finie, plus récupérable (les journées spéciales le restent tout le mois) : clé inutile. */
    private fun stillUseful(key: String): Boolean {
        val period = key.substringAfterLast(':')
        val day = runCatching { LocalDate.parse(period) }.getOrNull()
        if (day != null) return day >= LocalDate.now().minusDays(40)
        return (period.take(4).toIntOrNull() ?: return true) >= LocalDate.now().year - 1
    }

    /** « Recommencer » : efface la sauvegarde avec le jeton de l'ancienne connexion. Sinon ce sera fait à la suivante. */
    @WorkerThread
    @Synchronized
    fun wipe(ctx: Context, token: String) {
        try {
            if (call("progress_delete", token) != null) prefs(ctx).edit().remove(WIPE).commit()
        } catch (e: Exception) {
            Log.w(TAG, "effacement", e)
        }
    }

    private fun JSONArray?.strings(): Set<String> =
        if (this == null) emptySet() else (0 until length()).map { getString(it) }.toSet()
}

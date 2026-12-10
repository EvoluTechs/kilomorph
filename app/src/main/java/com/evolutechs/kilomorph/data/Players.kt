package com.evolutechs.kilomorph.data

import android.content.Context
import android.util.Log
import androidx.annotation.WorkerThread
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/** Un joueur vu par les autres : pseudo, code (#7K2Q) et compagnon. Jamais de donnée Strava. */
data class Player(val pseudo: String, val tag: String, val species: Species?, val friend: Boolean) {
    val handle: String get() = "$pseudo#$tag"

    companion object {
        fun fromJson(o: JSONObject) = Player(
            o.optString("pseudo"), o.optString("tag"),
            Species.fromId(o.optString("species").takeIf { it.isNotBlank() && it != "null" }), o.optBoolean("friend"),
        )
    }
}

/**
 * Pseudos et amis, gérés par le serveur Kilomorph (server/kilomorph/social.php). Le compte du
 * joueur est une clé secrète tirée au hasard à l'installation (le serveur n'en garde que
 * l'empreinte) : pas besoin de Strava pour avoir un pseudo. Appels bloquants.
 */
object Players {
    private const val TAG = "Players"
    const val KEY = "player_key"
    const val PSEUDO = "player_pseudo"
    const val TAG_CODE = "player_tag"

    /** Pseudo valide : 3 à 16 lettres, chiffres, « _ », « - » ou « . ». */
    private val PSEUDO_RE = Regex("^[\\p{L}\\p{N}_.\\-]{3,16}$")
    fun valid(pseudo: String) = PSEUDO_RE.matches(pseudo.trim())

    class Result<T>(val value: T?, val error: String? = null)
    private class Http(val code: Int, val json: JSONObject)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)

    fun key(ctx: Context): String {
        val p = prefs(ctx)
        p.getString(KEY, null)?.let { return it }
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val k = bytes.joinToString("") { "%02x".format(it) }
        p.edit().putString(KEY, k).commit()
        return k
    }

    private fun call(ctx: Context, route: String, body: JSONObject = JSONObject()): Http {
        if (Strava.serverUrl.isBlank()) throw IllegalStateException("serveur")
        val c = URL(StravaSync.server(route)).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.put("key", key(ctx)).toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return Http(code, runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
        } finally {
            c.disconnect()
        }
    }

    private fun errorText(h: Http): String = when (h.code) {
        503 -> "Les amis ne sont pas encore activés sur le serveur."
        404 -> h.json.optString("message").ifBlank { "Le serveur n’est pas à jour (404)." }
        else -> h.json.optString("message").ifBlank { "Le serveur ne répond pas (${h.code}). Réessaie plus tard." }
    }

    private fun <T> guard(what: String, block: () -> Result<T>): Result<T> = try {
        block()
    } catch (e: Exception) {
        Log.w(TAG, what, e)
        Result(null, if (e is IllegalStateException) "Serveur Kilomorph pas encore configuré." else "Pas de réseau : réessaie dans un instant.")
    }

    /** Crée ou met à jour le joueur ; garde pseudo et code sur le téléphone. */
    @WorkerThread
    fun save(ctx: Context, pseudo: String?, species: Species?): Result<Player> = guard("joueur") {
        val body = JSONObject()
        pseudo?.let { body.put("pseudo", it.trim()) }
        species?.let { body.put("species", it.id) }
        val h = call(ctx, "player", body)
        if (h.code != 200) Result(null, errorText(h))
        else Player.fromJson(h.json).also {
            prefs(ctx).edit().putString(PSEUDO, it.pseudo).putString(TAG_CODE, it.tag).commit()
        }.let { Result(it) }
    }

    @WorkerThread
    fun search(ctx: Context, q: String): Result<List<Player>> = guard("recherche") {
        val h = call(ctx, "search", JSONObject().put("q", q.trim()))
        if (h.code != 200) Result(null, errorText(h)) else Result(list(h.json.optJSONArray("players")))
    }

    @WorkerThread
    fun friends(ctx: Context): Result<List<Player>> = guard("amis") {
        val h = call(ctx, "friends")
        if (h.code != 200) Result(null, errorText(h)) else Result(list(h.json.optJSONArray("friends")))
    }

    @WorkerThread
    fun setFriend(ctx: Context, p: Player, add: Boolean): Result<Boolean> = guard("ami") {
        val h = call(ctx, if (add) "friend_add" else "friend_remove", JSONObject().put("pseudo", p.pseudo).put("tag", p.tag))
        if (h.code != 200) Result(null, errorText(h)) else Result(true)
    }

    private fun list(a: JSONArray?): List<Player> =
        if (a == null) emptyList() else (0 until a.length()).map { Player.fromJson(a.getJSONObject(it)) }
}

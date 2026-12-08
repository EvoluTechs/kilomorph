package com.evolutechs.kilomorph.data

import android.content.Context
import android.util.Log
import androidx.annotation.WorkerThread
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Parrainage vu par le joueur : son code à partager, ses filleuls, s'il peut encore entrer le code d'un parrain. */
data class Referral(
    val code: String,
    val count: Int,
    val max: Int,
    val canBeReferred: Boolean,
    val days: Int,
    val rewardReferee: Int,
    val rewardReferrer: Int,
)

/**
 * Codes promo et parrainage, validés par le serveur Kilomorph (server/kilomorph/bonus.php) :
 * le compte du joueur est son compte Strava, prouvé par son jeton d'accès. Les éclats gagnés
 * attendent sur le serveur ; l'app les ajoute à son solde puis confirme leur réception.
 * Appels bloquants : jamais sur le fil principal.
 */
object Bonus {
    private const val TAG = "Bonus"
    /** Récompenses déjà ajoutées au solde (au cas où la confirmation au serveur se perd). */
    private const val CREDITED = "bonus_credited"
    const val REFERRAL = "bonus_referral"

    class Reward(val id: Long, val amount: Int, val reason: String)
    class Status(val referral: Referral?, val rewards: List<Reward>, val error: String? = null)
    class Redeem(val ok: Boolean, val message: String)

    private class Http(val code: Int, val json: JSONObject)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("kilomorph", Context.MODE_PRIVATE)

    private fun call(ctx: Context, route: String, body: JSONObject = JSONObject()): Http {
        val token = StravaSync.freshToken(ctx) ?: throw IllegalStateException("strava")
        val c = URL(Strava.serverUrl + "/" + route).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.outputStream.use { it.write(body.put("access_token", token).toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            return Http(code, runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
        } finally {
            c.disconnect()
        }
    }

    private fun errorText(h: Http): String = when (h.code) {
        503 -> "Les codes ne sont pas encore activés sur le serveur."
        401 -> "Ta connexion Strava a expiré : reconnecte-toi depuis le Profil."
        else -> h.json.optString("message").ifBlank { "Le serveur ne répond pas (${h.code}). Réessaie plus tard." }
    }

    /** Code de parrainage, filleuls et éclats en attente. */
    @WorkerThread
    fun status(ctx: Context): Status = try {
        val h = call(ctx, "bonus")
        if (h.code != 200) Status(null, emptyList(), errorText(h))
        else {
            val o = h.json
            val ref = Referral(
                o.optString("referral_code"), o.optInt("referrals"), o.optInt("referrals_max", 20),
                o.optBoolean("can_be_referred"), o.optInt("referral_days", 30),
                o.optInt("reward_referee", 300), o.optInt("reward_referrer", 300),
            )
            prefs(ctx).edit().putString(REFERRAL, ref.code).apply()
            val arr = o.optJSONArray("rewards") ?: JSONArray()
            Status(ref, (0 until arr.length()).map { arr.getJSONObject(it) }.map { Reward(it.optLong("id"), it.optInt("amount"), it.optString("reason")) })
        }
    } catch (e: Exception) {
        Log.w(TAG, "état", e)
        Status(null, emptyList(), if (e is IllegalStateException) "Relie ton compte Strava pour utiliser les codes." else "Pas de réseau : réessaie dans un instant.")
    }

    @WorkerThread
    fun redeem(ctx: Context, code: String): Redeem = try {
        val h = call(ctx, "redeem", JSONObject().put("code", code))
        if (h.code == 200) Redeem(true, h.json.optString("message", "Code accepté !")) else Redeem(false, errorText(h))
    } catch (e: Exception) {
        Log.w(TAG, "code", e)
        Redeem(false, if (e is IllegalStateException) "Relie ton compte Strava pour utiliser un code." else "Pas de réseau : réessaie dans un instant.")
    }

    /**
     * Ajoute au solde enregistré (préférence « shards ») les récompenses pas encore créditées, en
     * une seule écriture avec leur liste, puis confirme au serveur. Renvoie les éclats ajoutés.
     */
    @WorkerThread
    @Synchronized
    fun collect(ctx: Context, rewards: List<Reward>): Int {
        val p = prefs(ctx)
        val done = p.getStringSet(CREDITED, emptySet())!!.toMutableSet()
        val fresh = rewards.filter { it.id.toString() !in done && it.amount > 0 }
        val added = fresh.sumOf { it.amount }
        if (fresh.isNotEmpty()) {
            done += fresh.map { it.id.toString() }
            p.edit().putInt("shards", p.getInt("shards", Cosmetics.DEMO_SHARDS) + added).putStringSet(CREDITED, done).commit()
        }
        if (rewards.isNotEmpty()) {
            runCatching { call(ctx, "claim", JSONObject().put("ids", JSONArray(rewards.map { it.id }))) }
                .onFailure { Log.w(TAG, "confirmation", it) }
        }
        return added
    }
}

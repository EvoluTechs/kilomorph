package com.evolutechs.kilomorph.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.evolutechs.kilomorph.MainActivity
import com.evolutechs.kilomorph.R

/**
 * Notification « nouvelle course détectée ». Un appui ouvre la balade 3D :
 * le compagnon avance sur le chemin. Pour l'instant déclenchée par le bouton
 * de démo ; ensuite par le serveur, à chaque nouvelle activité Strava (webhook).
 */
object RunNotifier {
    const val EXTRA_WALK_KM = "kilomorph.walk_km"
    const val EXTRA_WALK_XP = "kilomorph.walk_xp"
    private const val CHANNEL = "courses"

    fun needsPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    /** Affiche la notification ; renvoie false si le téléphone les bloque. */
    fun notifyRun(ctx: Context, species: Species, km: Double, xp: Int, badge: String? = null): Boolean {
        val manager = NotificationManagerCompat.from(ctx)
        if (needsPermission(ctx) || !manager.areNotificationsEnabled()) return false
        val sys = ctx.getSystemService(NotificationManager::class.java)
        sys.createNotificationChannel(
            NotificationChannel(CHANNEL, "Nouvelles courses", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Une notification à chaque nouvelle course détectée sur Strava"
            },
        )
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_WALK_KM, km)
            .putExtra(EXTRA_WALK_XP, xp)
        val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val pending = PendingIntent.getActivity(ctx, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setColor(0xFFC6F432.toInt())
            .setContentTitle("Nouvelle course détectée : +${Fmt.km(km)}")
            .setContentText("+${Fmt.int(xp)} XP pour ${species.label}. Touche pour le voir avancer sur le chemin.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(
                        "+${Fmt.int(xp)} XP pour ${species.label}." +
                            (if (badge != null) " Nouveau badge : « $badge » !" else "") +
                            " Touche pour le voir avancer sur le chemin, en 3D.",
                    ),
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        return runCatching { manager.notify(id, n); true }.getOrDefault(false)
    }
}

package com.evolutechs.kilomorph.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.WorkerThread
import com.evolutechs.kilomorph.MainActivity
import com.evolutechs.kilomorph.R
import com.evolutechs.kilomorph.data.Daylight
import com.evolutechs.kilomorph.data.EXTRA_TAB
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Widget de l'écran d'accueil du téléphone : le compagnon sur son île, dans le paysage de l'heure,
 * et l'avancement du défi de la semaine. Trois mises en page selon la taille choisie : carrée,
 * large (compagnon à gauche, défi à droite) et grande.
 *
 * Mis à jour en quittant l'app, après chaque vérification Strava de fond, à minuit (les défis changent) et
 * au lever et au coucher du soleil (le paysage aussi).
 */
class KilomorphWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE, AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
            ACTION_REFRESH, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending: PendingResult? = goAsync()
                refresh(ctx) { pending?.finish() }
            }
            AppWidgetManager.ACTION_APPWIDGET_DISABLED -> ctx.getSystemService(AlarmManager::class.java)?.cancel(refreshIntent(ctx))
        }
    }

    private enum class Shape { SQUARE, WIDE, TALL }

    companion object {
        private const val TAG = "KilomorphWidget"
        private const val ACTION_REFRESH = "com.evolutechs.kilomorph.WIDGET_REFRESH"
        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, TAG) }
        private val requests = AtomicInteger()

        /** Redessine les widgets posés, en arrière-plan. Ne fait rien s'il n'y en a pas. */
        fun refresh(ctx: Context, done: () -> Unit = {}) {
            val app = ctx.applicationContext
            val mine = requests.incrementAndGet()
            worker.execute {
                // Une demande plus récente attend (widget en cours d'agrandissement) : elle suffira.
                if (mine == requests.get()) refreshNow(app)
                done()
            }
        }

        @WorkerThread
        @Synchronized
        fun refreshNow(ctx: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(ctx) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(ctx, KilomorphWidget::class.java))
                if (ids.isEmpty()) return
                val game = WidgetGame.read(ctx)
                val companion = WidgetArt.companion(ctx, game)
                ids.forEach { id -> manager.updateAppWidget(id, views(ctx, sizes(manager.getAppWidgetOptions(id)), game, companion)) }
                scheduleNext(ctx)
            }.onFailure { Log.w(TAG, "Mise à jour du widget", it) }
        }

        /** Peut-on proposer d'ajouter le widget depuis l'app ? */
        fun canPin(ctx: Context): Boolean = AppWidgetManager.getInstance(ctx)?.isRequestPinAppWidgetSupported == true

        /** Demande au téléphone d'ajouter le widget ; il affiche sa propre confirmation. */
        fun pin(ctx: Context): Boolean =
            AppWidgetManager.getInstance(ctx)?.requestPinAppWidget(ComponentName(ctx, KilomorphWidget::class.java), null, null) == true

        /** Tailles du widget en dp : portrait et paysage, ou celles que donne le lanceur (Android 12 et plus). */
        @Suppress("DEPRECATION")
        private fun sizes(o: Bundle): List<SizeF> {
            if (Build.VERSION.SDK_INT >= 31) {
                o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    ?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(4)?.takeIf { it.isNotEmpty() }?.let { return it }
            }
            fun dp(key: String, default: Int) = o.getInt(key, 0).let { if (it > 0) it else default }.toFloat()
            val portrait = SizeF(dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300), dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150))
            val landscape = SizeF(dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300), dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150))
            return listOf(portrait, landscape)
        }

        /** Le widget dessiné pour chacune des tailles [sizes] (la première : portrait). */
        @WorkerThread
        fun views(ctx: Context, sizes: List<SizeF>, game: WidgetGame, companion: Bitmap?): RemoteViews {
            // Android limite les images d'un widget à 1,5 fois l'écran : on reste sous une fois.
            val dm = ctx.resources.displayMetrics
            val wanted = sizes.sumOf { (it.width * it.height).toDouble() } * dm.density * dm.density
            val scale = dm.density * min(1.0, sqrt(dm.widthPixels.toDouble() * dm.heightPixels / wanted)).toFloat()
            val day = Daylight.isDay(ZonedDateTime.now())
            val made = sizes.map { it to one(ctx, it, game, companion, day, scale) }
            return when {
                made.size == 1 -> made[0].second
                Build.VERSION.SDK_INT >= 31 -> RemoteViews(made.toMap())
                else -> RemoteViews(made[1].second, made[0].second)
            }
        }

        private fun one(ctx: Context, size: SizeF, game: WidgetGame, companion: Bitmap?, day: Boolean, scale: Float): RemoteViews {
            val w = size.width; val h = size.height
            val shape = when {
                w < 240 -> Shape.SQUARE
                h < 280 -> Shape.WIDE
                else -> Shape.TALL
            }
            val v = RemoteViews(
                ctx.packageName,
                when (shape) { Shape.SQUARE -> R.layout.widget_square; Shape.WIDE -> R.layout.widget_wide; Shape.TALL -> R.layout.widget_tall },
            )
            // Place du compagnon (dp), à côté ou au-dessus du panneau du défi. Seul le dessous de l'île
            // passe derrière le panneau, ou sous le bord d'un widget très plat : le compagnon reste grand.
            val place = when (shape) {
                Shape.SQUARE -> RectF(8f, 8f, w - 8f, h - 58f)
                Shape.WIDE -> RectF(6f, 8f, w * 0.44f - 2f, if (h < 150) h + 14f else h - 8f)
                Shape.TALL -> RectF(12f, 12f, w - 12f, h - 112f)
            }
            val radius = if (Build.VERSION.SDK_INT >= 31) {
                ctx.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / ctx.resources.displayMetrics.density
            } else 22f
            val art = WidgetArt.scene(
                ctx, companion, day, WidgetArt.px(w, scale), WidgetArt.px(h, scale),
                RectF(place.left * scale, place.top * scale, place.right * scale, place.bottom * scale), radius * scale,
            )
            v.setImageViewBitmap(R.id.widget_scene, art)

            val t = game.text
            v.setTextViewText(R.id.widget_label, t.label)
            v.setTextViewText(R.id.widget_title, t.title)
            v.setTextViewText(R.id.widget_meta, t.meta)
            // Un widget très plat, ou des textes agrandis dans les réglages : une seule ligne de titre.
            val room = h / ctx.resources.configuration.fontScale
            if (shape == Shape.WIDE) v.setInt(R.id.widget_title, "setMaxLines", if (room < 135) 1 else 2)
            v.setViewVisibility(R.id.widget_bar, if (t.pct == null) View.GONE else View.VISIBLE)
            v.setProgressBar(R.id.widget_bar, 100, t.pct ?: 0, false)
            if (shape == Shape.TALL) {
                v.setTextViewText(R.id.widget_name, game.species.label)
                v.setTextViewText(R.id.widget_level, game.level?.let { "Niveau $it" } ?: "")
            }
            if (shape != Shape.SQUARE) {
                val logo = if (game.strava && (shape == Shape.TALL || room >= 150)) WidgetArt.stravaLogo(ctx) else null
                v.setViewVisibility(R.id.widget_strava, if (logo == null) View.GONE else View.VISIBLE)
                if (logo != null) v.setImageViewBitmap(R.id.widget_strava, logo)
            }
            v.setContentDescription(R.id.widget_scene, "${game.species.label} sur son île")
            // Le compagnon ouvre l'accueil, le panneau ouvre les défis (l'app elle-même si la partie n'est pas commencée).
            v.setOnClickPendingIntent(R.id.widget_scene, open(ctx, 0.takeIf { game.level != null }))
            v.setOnClickPendingIntent(R.id.widget_panel, open(ctx, 1.takeIf { game.level != null }))
            return v
        }

        private fun open(ctx: Context, tab: Int?): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (tab != null) i.putExtra(EXTRA_TAB, tab)
            return PendingIntent.getActivity(ctx, 7100 + (tab ?: 9), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        private fun refreshIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
            ctx, 7200, Intent(ctx, KilomorphWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Prochain changement connu : minuit, lever ou coucher du soleil. Ne réveille pas le téléphone. */
        private fun scheduleNext(ctx: Context) {
            val now = ZonedDateTime.now()
            val midnight = now.toLocalDate().atStartOfDay(now.zone)
            val (rise, set) = Daylight.sunHours(now)
            val next = listOf(midnight.plusSeconds((rise * 3600).toLong()), midnight.plusSeconds((set * 3600).toLong()), midnight.plusDays(1))
                .filter { it.isAfter(now) }.minBy { it.toEpochSecond() }
            ctx.getSystemService(AlarmManager::class.java)?.set(AlarmManager.RTC, next.toInstant().toEpochMilli() + 60_000, refreshIntent(ctx))
        }
    }
}

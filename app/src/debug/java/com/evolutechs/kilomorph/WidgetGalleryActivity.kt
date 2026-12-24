package com.evolutechs.kilomorph

import android.app.Activity
import android.os.Bundle
import android.util.SizeF
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.evolutechs.kilomorph.widget.KilomorphWidget
import com.evolutechs.kilomorph.widget.WidgetArt
import com.evolutechs.kilomorph.widget.WidgetGame
import kotlin.concurrent.thread

/** Le widget à plusieurs tailles, dessiné par le vrai code (vérifications sur émulateur). */
class WidgetGalleryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // « Ajouter le widget », sans avoir à trouver le bouton dans le Profil.
        if (intent.getBooleanExtra("pin", false)) KilomorphWidget.pin(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 120, 40, 60) }
        setContentView(ScrollView(this).apply { addView(column) })
        thread {
            val game = WidgetGame.read(this)
            val companion = WidgetArt.companion(this, game)
            val all = listOf(SizeF(160f, 170f), SizeF(350f, 112f), SizeF(350f, 180f), SizeF(368f, 223f), SizeF(350f, 380f)).map { s ->
                s to KilomorphWidget.views(this, listOf(s), game, companion)
            }
            runOnUiThread {
                val d = resources.displayMetrics.density
                all.forEach { (s, v) ->
                    val box = FrameLayout(this)
                    column.addView(box, LinearLayout.LayoutParams((s.width * d).toInt(), (s.height * d).toInt()).apply { bottomMargin = 40 })
                    box.addView(v.apply(applicationContext, box), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            }
        }
    }
}

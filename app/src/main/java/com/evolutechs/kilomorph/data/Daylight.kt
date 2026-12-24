package com.evolutechs.kilomorph.data

import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Jour ou nuit, selon l'heure du téléphone et la saison, sans demander la position :
 * lever et coucher du soleil calculés pour le centre de la France (ou, hors de son fuseau,
 * pour le milieu du fuseau du téléphone à la même latitude).
 */
object Daylight {
    private const val LATITUDE = 46.5
    private const val FRANCE_LONGITUDE = 2.5
    /** Hauteur du soleil au lever et au coucher (réfraction comprise). */
    private const val HORIZON = -0.833

    fun isDay(now: ZonedDateTime): Boolean {
        val (rise, set) = sunHours(now)
        val hour = now.hour + now.minute / 60.0
        return hour >= rise && hour < set
    }

    /** Heures locales (décimales) du lever et du coucher du soleil. */
    fun sunHours(now: ZonedDateTime): Pair<Double, Double> {
        val rad = PI / 180
        val standard = now.zone.rules.getStandardOffset(now.toInstant()).totalSeconds / 3600.0
        val longitude = if (standard == 1.0) FRANCE_LONGITUDE else standard * 15
        val year = 2 * PI * (now.dayOfYear - 81) / 365
        val tilt = 23.44 * sin(year) * rad
        val equationOfTime = (9.87 * sin(2 * year) - 7.53 * cos(year) - 1.5 * sin(year)) / 60
        val noon = 12 + now.offset.totalSeconds / 3600.0 - longitude / 15 - equationOfTime
        val lat = LATITUDE * rad
        val half = acos((sin(HORIZON * rad) - sin(lat) * sin(tilt)) / (cos(lat) * cos(tilt))) / rad / 15
        return noon - half to noon + half
    }
}

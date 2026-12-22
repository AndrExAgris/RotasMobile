package io.github.andrexagris.rotas.nucleo

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Um ponto em graus decimais. */
data class Ponto(val lat: Double, val lon: Double)

object Geo {
    const val RAIO_TERRA = 6_371_008.8

    /** Distância em metros entre dois pontos (fórmula de haversine). */
    fun distancia(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = PI / 180
        val dLat = (lat2 - lat1) * r
        val dLon = (lon2 - lon1) * r
        val a = sin(dLat / 2).let { it * it } + cos(lat1 * r) * cos(lat2 * r) * sin(dLon / 2).let { it * it }
        return 2 * RAIO_TERRA * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun distancia(a: Ponto, b: Ponto) = distancia(a.lat, a.lon, b.lat, b.lon)
}

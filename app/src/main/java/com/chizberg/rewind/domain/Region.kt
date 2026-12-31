package com.chizberg.rewind.domain

import kotlin.math.abs

/** Latitude/longitude deltas of a [Region]. Port of iOS MKCoordinateSpan. */
data class Span(
    val latitudeDelta: Double,
    val longitudeDelta: Double,
)

/**
 * A rectangular map region (center + span). Port of iOS `Region` (MKCoordinateRegion).
 * JVM-only; converted to the Google Maps types at the UI boundary.
 */
data class Region(
    val center: Coordinate,
    val span: Span,
) {
    private val geoJsonPoints: List<Coordinate>
        get() {
            val halfLat = span.latitudeDelta / 2
            val halfLon = span.longitudeDelta / 2
            return listOf(
                Coordinate(center.latitude - halfLat, center.longitude - halfLon),
                Coordinate(center.latitude - halfLat, center.longitude + halfLon),
                Coordinate(center.latitude + halfLat, center.longitude + halfLon),
                Coordinate(center.latitude + halfLat, center.longitude - halfLon),
                Coordinate(center.latitude - halfLat, center.longitude - halfLon),
            ).map { it.wrap() }
        }

    /** Closed 5-point ring, each point `[longitude, latitude]` — the order PastVu requires. */
    val geoJsonCoordinates: List<List<Double>>
        get() = geoJsonPoints.map { listOf(it.longitude, it.latitude) }

    /** How far [coordinate] lies from the center, in spans along the farther axis. */
    fun spansTo(coordinate: Coordinate): Double {
        // Wrapped longitude distance: |Δlon| folded into [0, 180] (the +540 keeps `%` positive).
        val lonDistance = abs((coordinate.longitude - center.longitude + 540.0) % 360.0 - 180.0)
        return maxOf(
            abs(coordinate.latitude - center.latitude) / span.latitudeDelta,
            lonDistance / span.longitudeDelta,
        )
    }

    /** Whether [coordinate] lies inside, with longitude measured across the antimeridian. */
    fun contains(coordinate: Coordinate): Boolean = spansTo(coordinate) <= 0.5
}

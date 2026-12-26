package com.chizberg.rewind.network

import com.chizberg.rewind.domain.Coordinate
import com.chizberg.rewind.domain.ImageRequestFilters
import com.chizberg.rewind.domain.Region
import com.chizberg.rewind.domain.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterGridPaddingTest {
    private val serverCellAtZoom12 = 0.036

    @Test
    fun padsLeftAndTopByServerCellBelowZoom17() {
        val visible = region(44.8, 20.46, latitudeDelta = 0.06, 0.05)
        val request = Bounds(params(visible, zoom = 12).coordinates)
        val shown = Bounds(visible.geoJsonCoordinates)
        assertEquals(shown.right, request.right, EPSILON)
        assertEquals(shown.bottom, request.bottom, EPSILON)
        assertTrue(shown.left - request.left >= serverCellAtZoom12)
        assertTrue(request.top - shown.top >= serverCellAtZoom12)
    }

    @Test
    fun keepsVisibleAreaFromZoom17() {
        val visible = region(44.8, 20.46, latitudeDelta = 0.004, 0.003)
        assertEquals(visible.geoJsonCoordinates, params(visible, zoom = 17).coordinates)
    }

    @Test
    fun paddingStopsAtAntimeridian() {
        val visible = region(60.0, -165.0, latitudeDelta = 10.0, 25.0)
        val request = Bounds(params(visible, zoom = 5).coordinates)
        val shown = Bounds(visible.geoJsonCoordinates)
        assertEquals(-180.0, request.left, EPSILON)
        assertEquals(shown.right, request.right, EPSILON)
    }

    @Test
    fun paddingStaysBelowPole() {
        val visible = region(60.0, 0.0, latitudeDelta = 50.0, 60.0)
        val request = Bounds(params(visible, zoom = 3).coordinates)
        val shown = Bounds(visible.geoJsonCoordinates)
        assertTrue(request.top >= shown.top && request.top < 90)
    }

    private fun region(
        latitude: Double,
        longitude: Double,
        latitudeDelta: Double,
        longitudeDelta: Double,
    ) = Region(Coordinate(latitude, longitude), Span(latitudeDelta, longitudeDelta))

    private fun params(
        region: Region,
        zoom: Int,
    ) = AnnotationLoadingParams(region, zoom, startAt = 0.0, filters = ImageRequestFilters.default)
}

private const val EPSILON = 1e-9

private class Bounds(
    coordinates: List<List<Double>>,
) {
    val left = coordinates.minOf { it[0] }
    val right = coordinates.maxOf { it[0] }
    val bottom = coordinates.minOf { it[1] }
    val top = coordinates.maxOf { it[1] }
}

package com.israel.cowboyfriend.classes

import kotlinx.serialization.Serializable

/**
 * A grazing area (pasture) drawn on the map: a name, a color, and the corners of the area in order (a polygon). the areas of a ranch must not overlap
 * (see [PastureGeometry]). kept on the phone as a json list and in the table pastures of the server (supabase/pastures.sql).
 * [points] are pairs of [latitude, longitude] as in the column of the table
 */
@Serializable
data class Pasture(
    val id: String,
    val name: String,
    val color: String = DEFAULT_COLOR,
    val points: List<List<Double>> = emptyList(),
    val notes: String? = null,
    val archived: Boolean = false
) {
    /** the corners as [PastureGeometry.Pt] */
    fun corners(): List<PastureGeometry.Pt> = points.filter { it.size >= 2 }.map { PastureGeometry.Pt(it[0], it[1]) }

    companion object {
        const val DEFAULT_COLOR = "#3F7C74"

        /** the colors the user chooses from when an area is saved (soft earth and meadow colors that stay readable on the map) */
        val COLORS = listOf("#3F7C74", "#C9A94E", "#B5451D", "#6B8E3A", "#5B7FA6", "#8B5A2B")

        fun pointsOf(corners: List<PastureGeometry.Pt>): List<List<Double>> = corners.map { listOf(it.lat, it.lng) }
    }
}

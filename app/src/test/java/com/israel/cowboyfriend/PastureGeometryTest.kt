package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.PastureGeometry
import com.israel.cowboyfriend.classes.PastureGeometry.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

//the geometry of the grazing areas: size, inside, a polygon that crosses itself, overlapping areas
class PastureGeometryTest {

    //a square of [meters] on a side whose corner is at lat0, lng0 (a degree of latitude is about 111320 m, a degree of longitude is smaller at this latitude)
    private fun square(lat0: Double, lng0: Double, meters: Double): List<Pt> {
        val dLat = meters / 111_320.0
        val dLng = meters / (111_320.0 * Math.cos(Math.toRadians(lat0)))
        return listOf(Pt(lat0, lng0), Pt(lat0 + dLat, lng0), Pt(lat0 + dLat, lng0 + dLng), Pt(lat0, lng0 + dLng))
    }

    @Test
    fun theAreaOfASquare() {
        //100 x 100 meters is 10000 square meters (10 dunams)
        assertEquals(10_000.0, PastureGeometry.areaSquareMeters(square(32.94, 35.79, 100.0)), 100.0)
        assertEquals(0.0, PastureGeometry.areaSquareMeters(listOf(Pt(32.0, 35.0), Pt(32.1, 35.1))), 0.0)
    }

    @Test
    fun aPointInsideOrOutside() {
        val area = square(32.94, 35.79, 200.0)
        assertTrue(PastureGeometry.contains(area, Pt(32.9409, 35.7911)))
        assertFalse(PastureGeometry.contains(area, Pt(32.95, 35.80)))
    }

    @Test
    fun aBowTieCrossesItself() {
        val bowTie = listOf(Pt(32.94, 35.79), Pt(32.941, 35.791), Pt(32.941, 35.79), Pt(32.94, 35.791))
        assertTrue(PastureGeometry.crossesItself(bowTie))
        assertFalse(PastureGeometry.crossesItself(square(32.94, 35.79, 100.0)))
    }

    @Test
    fun areasThatCrossOverlap() {
        val a = square(32.94, 35.79, 200.0)
        //moved by half a side: they cross
        val b = square(32.9409, 35.7911, 200.0)
        assertTrue(PastureGeometry.overlap(a, b))
        assertTrue(PastureGeometry.overlap(b, a))
    }

    @Test
    fun anAreaInsideAnotherOverlaps() {
        val big = square(32.94, 35.79, 400.0)
        val small = square(32.9415, 35.7915, 50.0)
        assertTrue(PastureGeometry.overlap(big, small))
        assertTrue(PastureGeometry.overlap(small, big))
    }

    @Test
    fun separateAreasDoNotOverlap() {
        val a = square(32.94, 35.79, 100.0)
        val b = square(32.95, 35.80, 100.0)
        assertFalse(PastureGeometry.overlap(a, b))
    }

    @Test
    fun areasThatShareAnEdgeDoNotOverlap() {
        val a = square(32.94, 35.79, 100.0)
        //the same size, right next to the first one (it starts where the first one ends in longitude)
        val b = listOf(a[3], a[2], Pt(a[2].lat, a[2].lng + (a[2].lng - a[0].lng)), Pt(a[3].lat, a[3].lng + (a[2].lng - a[0].lng)))
        assertFalse(PastureGeometry.overlap(a, b))
    }

    @Test
    fun aNewCornerGoesAfterTheClosestEdge() {
        val area = square(32.94, 35.79, 100.0)
        //next to the middle of the edge between corner 1 and corner 2 (the north edge)
        val point = Pt(area[1].lat + 0.0002, (area[1].lng + area[2].lng) / 2)
        assertEquals(1, PastureGeometry.nearestEdgeIndex(area, point))
    }
}

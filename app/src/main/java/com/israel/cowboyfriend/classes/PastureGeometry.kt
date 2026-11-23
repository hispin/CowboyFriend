package com.israel.cowboyfriend.classes

import kotlin.math.abs
import kotlin.math.cos

/**
 * The geometry of the grazing areas, for the small distances of a ranch (the earth is taken as flat around the area, which is exact enough for areas of a few
 * kilometers): the size of an area, whether a point is inside it, whether a polygon crosses itself, and whether two areas overlap. no map library is
 * needed, so it is the same everywhere and is tested
 */
object PastureGeometry {

    /** a corner: latitude and longitude in degrees */
    data class Pt(val lat: Double, val lng: Double)

    private const val METERS_PER_DEGREE = 111_320.0

    //the corners in meters (x east, y north) around [origin], for the flat calculations
    private fun toMeters(points: List<Pt>, origin: Pt): List<Pair<Double, Double>> {
        val scale = cos(Math.toRadians(origin.lat))
        return points.map { Pair((it.lng - origin.lng) * METERS_PER_DEGREE * scale, (it.lat - origin.lat) * METERS_PER_DEGREE) }
    }

    private fun originOf(points: List<Pt>): Pt = Pt(points.map { it.lat }.average(), points.map { it.lng }.average())

    /** the size of the area in square meters (0 for fewer than three corners) */
    fun areaSquareMeters(points: List<Pt>): Double {
        if (points.size < 3) return 0.0
        val m = toMeters(points, originOf(points))
        var sum = 0.0
        for (i in m.indices) {
            val a = m[i]
            val b = m[(i + 1) % m.size]
            sum += a.first * b.second - b.first * a.second
        }
        return abs(sum) / 2.0
    }

    /** the middle of the area, for the name that is written on it */
    fun centerOf(points: List<Pt>): Pt = if (points.isEmpty()) Pt(0.0, 0.0) else originOf(points)

    /** true when [point] is inside the polygon (also a point on its edge counts as inside) */
    fun contains(points: List<Pt>, point: Pt): Boolean {
        if (points.size < 3) return false
        val m = toMeters(points + point, originOf(points))
        val p = m.last()
        val poly = m.dropLast(1)
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val (xi, yi) = poly[i]
            val (xj, yj) = poly[j]
            if (((yi > p.second) != (yj > p.second)) && (p.first < (xj - xi) * (p.second - yi) / (yj - yi) + xi)) inside = !inside
            j = i
        }
        return inside
    }

    //the sign of the turn a -> b -> c (positive = left, negative = right, 0 = on a line)
    private fun turn(a: Pair<Double, Double>, b: Pair<Double, Double>, c: Pair<Double, Double>): Double =
        (b.first - a.first) * (c.second - a.second) - (b.second - a.second) * (c.first - a.first)

    //true when the segments p1-p2 and p3-p4 cross each other in a point that is inside both of them (touching ends and a shared end do not count)
    private fun cross(p1: Pair<Double, Double>, p2: Pair<Double, Double>, p3: Pair<Double, Double>, p4: Pair<Double, Double>): Boolean {
        val d1 = turn(p3, p4, p1)
        val d2 = turn(p3, p4, p2)
        val d3 = turn(p1, p2, p3)
        val d4 = turn(p1, p2, p4)
        return d1 * d2 < 0 && d3 * d4 < 0
    }

    /** true when the polygon crosses itself (a bow tie): it is not a usable area */
    fun crossesItself(points: List<Pt>): Boolean {
        if (points.size < 4) return false
        val m = toMeters(points, originOf(points))
        val n = m.size
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                //edges that share a corner (the neighbors, and the last with the first) cannot cross
                if (j == i + 1 || (i == 0 && j == n - 1)) continue
                if (cross(m[i], m[(i + 1) % n], m[j], m[(j + 1) % n])) return true
            }
        }
        return false
    }

    /** true when the two areas overlap: their edges cross, or one of them is inside the other (areas that only touch at an edge do not overlap) */
    fun overlap(a: List<Pt>, b: List<Pt>): Boolean {
        if (a.size < 3 || b.size < 3) return false
        val origin = originOf(a + b)
        val ma = toMeters(a, origin)
        val mb = toMeters(b, origin)
        for (i in ma.indices) {
            for (j in mb.indices) {
                if (cross(ma[i], ma[(i + 1) % ma.size], mb[j], mb[(j + 1) % mb.size])) return true
            }
        }
        //no crossing edges: one is inside the other (the middle of an area is not always inside it, so a corner of the other is tested)
        return strictlyInside(a, b.first()) || strictlyInside(b, a.first())
    }

    //a point that is inside the polygon and not on its border (a shared corner must not count as an overlap)
    private fun strictlyInside(polygon: List<Pt>, point: Pt): Boolean {
        if (polygon.any { abs(it.lat - point.lat) < 1e-9 && abs(it.lng - point.lng) < 1e-9 }) return false
        return contains(polygon, point)
    }

    /** the index of the corner of [points] whose edge to the next corner is the closest to [point]: a new corner goes after it (an area is edited by adding corners) */
    fun nearestEdgeIndex(points: List<Pt>, point: Pt): Int {
        if (points.size < 2) return points.size - 1
        val m = toMeters(points + point, originOf(points))
        val p = m.last()
        var best = 0
        var bestDistance = Double.MAX_VALUE
        for (i in 0 until points.size) {
            val a = m[i]
            val b = m[(i + 1) % points.size]
            val dx = b.first - a.first
            val dy = b.second - a.second
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else (((p.first - a.first) * dx + (p.second - a.second) * dy) / lengthSquared).coerceIn(0.0, 1.0)
            val ex = a.first + t * dx - p.first
            val ey = a.second + t * dy - p.second
            val d = ex * ex + ey * ey
            if (d < bestDistance) {
                bestDistance = d
                best = i
            }
        }
        return best
    }
}

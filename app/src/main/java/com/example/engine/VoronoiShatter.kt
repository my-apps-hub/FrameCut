package com.example.engine

import android.graphics.Path
import java.util.Random
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class Point2D(val x: Float, val y: Float)

data class VoronoiShard(
    val index: Int,
    val polygon: List<Point2D>,
    val centroidX: Float,
    val centroidY: Float,
    val radialDirX: Float,
    val radialDirY: Float,
    val speedFactor: Float,
    val spinFactor: Float
) {
    fun toAndroidPath(): Path {
        val path = Path()
        if (polygon.isEmpty()) return path
        path.moveTo(polygon[0].x, polygon[0].y)
        for (i in 1 until polygon.size) {
            path.lineTo(polygon[i].x, polygon[i].y)
        }
        path.close()
        return path
    }
}

/**
 * Generates deterministic, mathematically watertight Voronoi polygon shards covering
 * [0..width, 0..height] using Sutherland-Hodgman half-plane clipping.
 */
object VoronoiShatter {

    private data class CacheKey(val width: Int, val height: Int, val shardCount: Int, val seed: Int)
    private val cache = LinkedHashMap<CacheKey, List<VoronoiShard>>(16, 0.75f, true)

    fun getShards(width: Int, height: Int, shardCount: Int, seed: Int): List<VoronoiShard> {
        val count = shardCount.coerceIn(4, 36)
        val key = CacheKey(width, height, count, seed)
        synchronized(cache) {
            cache[key]?.let { return it }
        }
        val computed = computeVoronoiShards(width.toFloat(), height.toFloat(), count, seed)
        synchronized(cache) {
            if (cache.size >= 24) {
                val eldest = cache.entries.iterator().next().key
                cache.remove(eldest)
            }
            cache[key] = computed
        }
        return computed
    }

    fun computeVoronoiShards(width: Float, height: Float, shardCount: Int, seed: Int): List<VoronoiShard> {
        val rng = Random(seed.toLong() * 2654435761L + shardCount * 31L)
        val aspect = (width / max(1f, height)).coerceIn(0.25f, 4f)
        val cols = max(2, ceil(sqrt(shardCount * aspect)).toInt())
        val rows = max(2, ceil(shardCount.toFloat() / cols).toInt())

        // Jittered grid sites produce natural shard proportions across wide Arabic/English words
        val candidateSites = mutableListOf<Point2D>()
        val cellW = width / cols
        val cellH = height / rows
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val jx = (0.18f + rng.nextFloat() * 0.64f) * cellW
                val jy = (0.18f + rng.nextFloat() * 0.64f) * cellH
                candidateSites.add(Point2D(c * cellW + jx, r * cellH + jy))
            }
        }
        // Deterministically pick exact shardCount sites
        for (i in candidateSites.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = candidateSites[i]
            candidateSites[i] = candidateSites[j]
            candidateSites[j] = tmp
        }
        val sites = candidateSites.take(shardCount)

        val baseRect = listOf(
            Point2D(0f, 0f),
            Point2D(width, 0f),
            Point2D(width, height),
            Point2D(0f, height)
        )

        val cxAll = width * 0.5f
        val cyAll = height * 0.5f
        val shards = mutableListOf<VoronoiShard>()

        for (i in sites.indices) {
            val si = sites[i]
            var poly = baseRect
            for (j in sites.indices) {
                if (i == j) continue
                val sj = sites[j]
                // Half-plane closer to si than sj: (p - mid) . (si - sj) >= 0
                val midX = (si.x + sj.x) * 0.5f
                val midY = (si.y + sj.y) * 0.5f
                val nx = si.x - sj.x
                val ny = si.y - sj.y
                poly = clipPolygonHalfPlane(poly, midX, midY, nx, ny)
                if (poly.size < 3) break
            }
            if (poly.size < 3) continue

            val (centX, centY) = polygonCentroid(poly)
            val dx = centX - cxAll
            val dy = centY - cyAll
            val len = sqrt(dx * dx + dy * dy)
            val rx: Float
            val ry: Float
            if (len > 1e-3f) {
                rx = dx / len
                ry = dy / len
            } else {
                val angle = rng.nextFloat() * (Math.PI * 2.0)
                rx = cos(angle).toFloat()
                ry = sin(angle).toFloat()
            }

            val speedFactor = 0.55f + rng.nextFloat() * 0.9f
            val spinFactor = (rng.nextFloat() * 2f - 1f) * (0.4f + rng.nextFloat() * 0.8f)

            shards.add(
                VoronoiShard(
                    index = i,
                    polygon = poly,
                    centroidX = centX,
                    centroidY = centY,
                    radialDirX = rx,
                    radialDirY = ry,
                    speedFactor = speedFactor,
                    spinFactor = spinFactor
                )
            )
        }
        return shards
    }

    private fun clipPolygonHalfPlane(
        polygon: List<Point2D>,
        px: Float,
        py: Float,
        nx: Float,
        ny: Float
    ): List<Point2D> {
        if (polygon.isEmpty()) return emptyList()
        val output = ArrayList<Point2D>(polygon.size + 1)

        fun dist(pt: Point2D): Float = (pt.x - px) * nx + (pt.y - py) * ny

        var prev = polygon.last()
        var prevDist = dist(prev)

        for (curr in polygon) {
            val currDist = dist(curr)
            val prevIn = prevDist >= -1e-4f
            val currIn = currDist >= -1e-4f

            if (currIn) {
                if (!prevIn) {
                    val denom = prevDist - currDist
                    if (kotlin.math.abs(denom) > 1e-6f) {
                        val t = prevDist / denom
                        output.add(Point2D(prev.x + t * (curr.x - prev.x), prev.y + t * (curr.y - prev.y)))
                    }
                }
                output.add(curr)
            } else if (prevIn) {
                val denom = prevDist - currDist
                if (kotlin.math.abs(denom) > 1e-6f) {
                    val t = prevDist / denom
                    output.add(Point2D(prev.x + t * (curr.x - prev.x), prev.y + t * (curr.y - prev.y)))
                }
            }
            prev = curr
            prevDist = currDist
        }
        return output
    }

    private fun polygonCentroid(poly: List<Point2D>): Pair<Float, Float> {
        var area2 = 0f
        var cx = 0f
        var cy = 0f
        for (i in poly.indices) {
            val p0 = poly[i]
            val p1 = poly[(i + 1) % poly.size]
            val cross = p0.x * p1.y - p1.x * p0.y
            area2 += cross
            cx += (p0.x + p1.x) * cross
            cy += (p0.y + p1.y) * cross
        }
        if (kotlin.math.abs(area2) < 1e-4f) {
            val ax = poly.map { it.x }.average().toFloat()
            val ay = poly.map { it.y }.average().toFloat()
            return ax to ay
        }
        val inv = 1f / (3f * area2)
        return (cx * inv) to (cy * inv)
    }
}

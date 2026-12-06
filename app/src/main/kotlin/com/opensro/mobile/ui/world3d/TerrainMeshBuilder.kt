package com.opensro.mobile.ui.world3d

import com.opensro.core.nav.NavGraph
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class TerrainMeshData(
    val centerWx: Double,
    val centerWz: Double,
    val baseWorldY: Float,
    val triangleVertices: FloatArray, // stride 9: x, y, z, nx, ny, nz, r, g, b
    val triangleVertexCount: Int,
    val gridLineVertices: FloatArray, // stride 3: x, y, z
    val gridLineVertexCount: Int,
)

object TerrainMeshBuilder {
    fun buildLocalTerrain(
        graph: NavGraph?,
        centerWx: Double,
        centerWz: Double,
        fallbackWorldY: Float,
        halfExtentMeters: Float = 120f,
        gridCells: Int = 28,
    ): TerrainMeshData {
        val vertsPerSide = gridCells + 1
        val heightsM = FloatArray(vertsPerSide * vertsPerSide)
        val walkable = BooleanArray(vertsPerSide * vertsPerSide)

        val cellMeters = (halfExtentMeters * 2f) / gridCells
        val cellUnits = cellMeters * 10.0

        if (graph != null && !graph.dungeon && graph.count > 0) {
            val bucketDim = gridCells
            val halfUnits = halfExtentMeters * 10.0
            val minWx = centerWx - halfUnits - cellUnits * 1.5
            val minWz = centerWz - halfUnits - cellUnits * 1.5
            val spanUnits = halfExtentMeters * 20.0 + cellUnits * 3.0
            val bucketStep = spanUnits / bucketDim

            @Suppress("UNCHECKED_CAST")
            val buckets = arrayOfNulls<MutableList<Int>>(bucketDim * bucketDim)
            val maxWx = minWx + spanUnits
            val maxWz = minWz + spanUnits
            for (i in 0 until graph.count) {
                val nx = graph.x[i].toDouble()
                val nz = graph.z[i].toDouble()
                if (nx < minWx || nx >= maxWx || nz < minWz || nz >= maxWz) continue
                val bx = floor((nx - minWx) / bucketStep).toInt().coerceIn(0, bucketDim - 1)
                val bz = floor((nz - minWz) / bucketStep).toInt().coerceIn(0, bucketDim - 1)
                val key = bz * bucketDim + bx
                val list = buckets[key] ?: ArrayList<Int>(4).also { buckets[key] = it }
                list.add(i)
            }

            val searchRadiusSq = (cellUnits * 2.2) * (cellUnits * 2.2)
            for (iz in 0..gridCells) {
                val wz = centerWz + (-halfExtentMeters + iz * cellMeters) * 10.0
                val cbz = floor((wz - minWz) / bucketStep).toInt().coerceIn(0, bucketDim - 1)
                for (ix in 0..gridCells) {
                    val wx = centerWx + (-halfExtentMeters + ix * cellMeters) * 10.0
                    val cbx = floor((wx - minWx) / bucketStep).toInt().coerceIn(0, bucketDim - 1)
                    var weightSum = 0.0
                    var ySum = 0.0
                    var minDistSq = Double.POSITIVE_INFINITY

                    for (dz in max(0, cbz - 2)..min(bucketDim - 1, cbz + 2)) {
                        for (dx in max(0, cbx - 2)..min(bucketDim - 1, cbx + 2)) {
                            val list = buckets[dz * bucketDim + dx] ?: continue
                            for (idx in list) {
                                val ddx = graph.x[idx].toDouble() - wx
                                val ddz = graph.z[idx].toDouble() - wz
                                val dSq = ddx * ddx + ddz * ddz
                                if (dSq < minDistSq) minDistSq = dSq
                                if (dSq <= searchRadiusSq) {
                                    val w = 1.0 / (dSq + 400.0)
                                    weightSum += w
                                    ySum += w * graph.y[idx].toDouble()
                                }
                            }
                        }
                    }

                    val vIdx = iz * vertsPerSide + ix
                    if (weightSum > 0.0) {
                        val worldY = (ySum / weightSum).toFloat()
                        heightsM[vIdx] = ((worldY - fallbackWorldY) / 10f).coerceIn(-45f, 45f)
                        walkable[vIdx] = minDistSq <= (cellUnits * 1.65) * (cellUnits * 1.65)
                    } else {
                        heightsM[vIdx] = 0f
                        walkable[vIdx] = false
                    }
                }
            }
        }

        // Compute smooth vertex normals
        val normals = FloatArray(vertsPerSide * vertsPerSide * 3)
        for (iz in 0..gridCells) {
            for (ix in 0..gridCells) {
                val hL = heightsM[iz * vertsPerSide + max(0, ix - 1)]
                val hR = heightsM[iz * vertsPerSide + min(gridCells, ix + 1)]
                val hD = heightsM[max(0, iz - 1) * vertsPerSide + ix]
                val hU = heightsM[min(gridCells, iz + 1) * vertsPerSide + ix]
                var nx = hL - hR
                var ny = cellMeters * 2f
                var nz = -(hD - hU)
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                nx /= len; ny /= len; nz /= len
                val nOff = (iz * vertsPerSide + ix) * 3
                normals[nOff] = nx
                normals[nOff + 1] = ny
                normals[nOff + 2] = nz
            }
        }

        val triVertCount = gridCells * gridCells * 6
        val triData = FloatArray(triVertCount * 9)
        var tPtr = 0

        fun writeTriVert(ix: Int, iz: Int, cellWalkable: Boolean) {
            val vIdx = iz * vertsPerSide + ix
            val x = -halfExtentMeters + ix * cellMeters
            val y = heightsM[vIdx]
            // Silkroad +Z is North -> OpenGL -Z
            val z = -(-halfExtentMeters + iz * cellMeters)
            val nOff = vIdx * 3
            val nx = normals[nOff]
            val ny = normals[nOff + 1]
            val nz = normals[nOff + 2]

            val (r, g, b) = if (cellWalkable) {
                val hNorm = ((y + 12f) / 28f).coerceIn(0f, 1f)
                val slopeShade = ny.coerceIn(0.65f, 1f)
                Triple(
                    (0.11f + hNorm * 0.12f) * slopeShade,
                    (0.19f + hNorm * 0.14f) * slopeShade,
                    (0.16f + hNorm * 0.06f) * slopeShade,
                )
            } else {
                Triple(0.06f, 0.09f, 0.13f)
            }

            triData[tPtr++] = x
            triData[tPtr++] = y
            triData[tPtr++] = z
            triData[tPtr++] = nx
            triData[tPtr++] = ny
            triData[tPtr++] = nz
            triData[tPtr++] = r
            triData[tPtr++] = g
            triData[tPtr++] = b
        }

        for (iz in 0 until gridCells) {
            for (ix in 0 until gridCells) {
                val w00 = walkable[iz * vertsPerSide + ix]
                val w10 = walkable[iz * vertsPerSide + ix + 1]
                val w01 = walkable[(iz + 1) * vertsPerSide + ix]
                val w11 = walkable[(iz + 1) * vertsPerSide + ix + 1]
                val anyWalk = w00 || w10 || w01 || w11

                // Triangle 1: (ix, iz), (ix+1, iz), (ix+1, iz+1)
                writeTriVert(ix, iz, anyWalk)
                writeTriVert(ix + 1, iz, anyWalk)
                writeTriVert(ix + 1, iz + 1, anyWalk)

                // Triangle 2: (ix, iz), (ix+1, iz+1), (ix, iz+1)
                writeTriVert(ix, iz, anyWalk)
                writeTriVert(ix + 1, iz + 1, anyWalk)
                writeTriVert(ix, iz + 1, anyWalk)
            }
        }

        // Subtle grid lines every 2 cells
        val lineIndices = (0..gridCells step 2).toList()
        val lineSegs = lineIndices.size * gridCells * 2
        val lineVertCount = lineSegs * 2
        val lineData = FloatArray(lineVertCount * 3)
        var lPtr = 0

        fun emitLineVertex(ix: Int, iz: Int) {
            val vIdx = iz * vertsPerSide + ix
            lineData[lPtr++] = -halfExtentMeters + ix * cellMeters
            lineData[lPtr++] = heightsM[vIdx] + 0.06f
            lineData[lPtr++] = -(-halfExtentMeters + iz * cellMeters)
        }

        for (iz in lineIndices) {
            for (ix in 0 until gridCells) {
                emitLineVertex(ix, iz)
                emitLineVertex(ix + 1, iz)
            }
        }
        for (ix in lineIndices) {
            for (iz in 0 until gridCells) {
                emitLineVertex(ix, iz)
                emitLineVertex(ix, iz + 1)
            }
        }

        return TerrainMeshData(
            centerWx = centerWx,
            centerWz = centerWz,
            baseWorldY = fallbackWorldY,
            triangleVertices = triData,
            triangleVertexCount = triVertCount,
            gridLineVertices = lineData,
            gridLineVertexCount = lPtr / 3,
        )
    }
}
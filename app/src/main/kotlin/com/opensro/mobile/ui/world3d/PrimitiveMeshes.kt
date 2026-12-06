package com.opensro.mobile.ui.world3d

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MeshData(
    val buffer: FloatBuffer,
    val vertexCount: Int,
)

class PrimitiveMeshes {
    val unitCylinder: MeshData = buildCylinder(sides = 12)
    val unitCone: MeshData = buildCone(sides = 12)
    val unitOctahedron: MeshData = buildOctahedron()
    val unitArch: MeshData = buildArch()
    val unitRingLine: MeshData = buildRing(segments = 48)
    val unitFilledDisc: MeshData = buildDisc(segments = 24)

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    private fun emitVertex(out: MutableList<Float>, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
        out.add(x); out.add(y); out.add(z)
        out.add(nx); out.add(ny); out.add(nz)
    }

    private fun buildCylinder(sides: Int): MeshData {
        val out = ArrayList<Float>(sides * 12 * 6)
        val r = 0.5f
        for (i in 0 until sides) {
            val a0 = (2.0 * PI * i / sides)
            val a1 = (2.0 * PI * (i + 1) / sides)
            val c0 = cos(a0).toFloat(); val s0 = sin(a0).toFloat()
            val c1 = cos(a1).toFloat(); val s1 = sin(a1).toFloat()
            val x0 = r * c0; val z0 = r * s0
            val x1 = r * c1; val z1 = r * s1

            // Side quad (2 tris)
            emitVertex(out, x0, 0f, z0, c0, 0f, s0)
            emitVertex(out, x1, 0f, z1, c1, 0f, s1)
            emitVertex(out, x1, 1f, z1, c1, 0f, s1)

            emitVertex(out, x0, 0f, z0, c0, 0f, s0)
            emitVertex(out, x1, 1f, z1, c1, 0f, s1)
            emitVertex(out, x0, 1f, z0, c0, 0f, s0)

            // Top cap
            emitVertex(out, 0f, 1f, 0f, 0f, 1f, 0f)
            emitVertex(out, x0, 1f, z0, 0f, 1f, 0f)
            emitVertex(out, x1, 1f, z1, 0f, 1f, 0f)
        }
        return MeshData(toFloatBuffer(out.toFloatArray()), out.size / 6)
    }

    private fun buildCone(sides: Int): MeshData {
        val out = ArrayList<Float>(sides * 6 * 6)
        val r = 0.5f
        for (i in 0 until sides) {
            val a0 = (2.0 * PI * i / sides)
            val a1 = (2.0 * PI * (i + 1) / sides)
            val aMid = (a0 + a1) * 0.5
            val x0 = r * cos(a0).toFloat(); val z0 = r * sin(a0).toFloat()
            val x1 = r * cos(a1).toFloat(); val z1 = r * sin(a1).toFloat()
            val nx = cos(aMid).toFloat() * 0.894f
            val nz = sin(aMid).toFloat() * 0.894f
            val ny = 0.447f

            emitVertex(out, x0, 0f, z0, nx, ny, nz)
            emitVertex(out, x1, 0f, z1, nx, ny, nz)
            emitVertex(out, 0f, 1f, 0f, nx, ny, nz)

            emitVertex(out, 0f, 0f, 0f, 0f, -1f, 0f)
            emitVertex(out, x1, 0f, z1, 0f, -1f, 0f)
            emitVertex(out, x0, 0f, z0, 0f, -1f, 0f)
        }
        return MeshData(toFloatBuffer(out.toFloatArray()), out.size / 6)
    }

    private fun buildOctahedron(): MeshData {
        val out = ArrayList<Float>(8 * 3 * 6)
        val top = floatArrayOf(0f, 0.5f, 0f)
        val bot = floatArrayOf(0f, -0.5f, 0f)
        val ring = arrayOf(
            floatArrayOf(0.5f, 0f, 0f),
            floatArrayOf(0f, 0f, 0.5f),
            floatArrayOf(-0.5f, 0f, 0f),
            floatArrayOf(0f, 0f, -0.5f),
        )
        fun emitTri(a: FloatArray, b: FloatArray, c: FloatArray) {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            emitVertex(out, a[0], a[1], a[2], nx, ny, nz)
            emitVertex(out, b[0], b[1], b[2], nx, ny, nz)
            emitVertex(out, c[0], c[1], c[2], nx, ny, nz)
        }
        for (i in 0..3) {
            val cur = ring[i]
            val nxt = ring[(i + 1) % 4]
            emitTri(top, nxt, cur)
            emitTri(bot, cur, nxt)
        }
        return MeshData(toFloatBuffer(out.toFloatArray()), out.size / 6)
    }

    private fun buildArch(): MeshData {
        val out = ArrayList<Float>(36 * 3 * 6)
        fun addBox(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float) {
            val x0 = cx - hx; val x1 = cx + hx
            val y0 = cy - hy; val y1 = cy + hy
            val z0 = cz - hz; val z1 = cz + hz
            fun quad(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray, nx: Float, ny: Float, nz: Float) {
                emitVertex(out, p0[0], p0[1], p0[2], nx, ny, nz)
                emitVertex(out, p1[0], p1[1], p1[2], nx, ny, nz)
                emitVertex(out, p2[0], p2[1], p2[2], nx, ny, nz)
                emitVertex(out, p0[0], p0[1], p0[2], nx, ny, nz)
                emitVertex(out, p2[0], p2[1], p2[2], nx, ny, nz)
                emitVertex(out, p3[0], p3[1], p3[2], nx, ny, nz)
            }
            quad(floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1), 0f, 0f, 1f)
            quad(floatArrayOf(x1, y0, z0), floatArrayOf(x0, y0, z0), floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0), 0f, 0f, -1f)
            quad(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1), floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0), -1f, 0f, 0f)
            quad(floatArrayOf(x1, y0, z1), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1), 1f, 0f, 0f)
            quad(floatArrayOf(x0, y1, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y1, z0), floatArrayOf(x0, y1, z0), 0f, 1f, 0f)
        }
        addBox(-0.42f, 0.5f, 0f, 0.12f, 0.5f, 0.14f)
        addBox(0.42f, 0.5f, 0f, 0.12f, 0.5f, 0.14f)
        addBox(0f, 1.04f, 0f, 0.58f, 0.12f, 0.16f)
        return MeshData(toFloatBuffer(out.toFloatArray()), out.size / 6)
    }

    private fun buildRing(segments: Int): MeshData {
        val data = FloatArray(segments * 3)
        var ptr = 0
        for (i in 0 until segments) {
            val a = 2.0 * PI * i / segments
            data[ptr++] = cos(a).toFloat()
            data[ptr++] = 0f
            data[ptr++] = sin(a).toFloat()
        }
        return MeshData(toFloatBuffer(data), segments)
    }

    private fun buildDisc(segments: Int): MeshData {
        val data = FloatArray((segments + 2) * 3)
        var ptr = 0
        data[ptr++] = 0f; data[ptr++] = 0f; data[ptr++] = 0f
        for (i in 0..segments) {
            val a = 2.0 * PI * i / segments
            data[ptr++] = cos(a).toFloat()
            data[ptr++] = 0f
            data[ptr++] = sin(a).toFloat()
        }
        return MeshData(toFloatBuffer(data), segments + 2)
    }
}
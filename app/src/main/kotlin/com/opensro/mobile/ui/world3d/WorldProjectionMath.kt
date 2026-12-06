package com.opensro.mobile.ui.world3d

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class WorldCameraState(
    val yawDeg: Float = 0f,
    val pitchDeg: Float = 44f,
    val distanceMeters: Float = 40f,
) {
    fun clamped(): WorldCameraState {
        var wrappedYaw = yawDeg % 360f
        if (wrappedYaw > 180f) wrappedYaw -= 360f
        if (wrappedYaw < -180f) wrappedYaw += 360f
        return WorldCameraState(
            yawDeg = wrappedYaw,
            pitchDeg = pitchDeg.coerceIn(15f, 89.5f),
            distanceMeters = distanceMeters.coerceIn(14f, 190f),
        )
    }

    val isTopDown2D: Boolean
        get() = pitchDeg >= 80f

    fun buildViewMatrix(): FloatArray {
        val c = clamped()
        val yawRad = Math.toRadians(c.yawDeg.toDouble())
        val pitchRad = Math.toRadians(c.pitchDeg.toDouble())
        val cosP = cos(pitchRad)
        val sinP = sin(pitchRad)
        val sinY = sin(yawRad)
        val cosY = cos(yawRad)

        val targetY = 0.85f * ((80f - c.pitchDeg) / 65f).coerceIn(0f, 1f)
        val eyeX = (c.distanceMeters * cosP * sinY).toFloat()
        val eyeY = (c.distanceMeters * sinP).toFloat() + targetY
        val eyeZ = (c.distanceMeters * cosP * cosY).toFloat()

        // Analytical orthogonal up vector prevents gimbal flip up to 89.5 deg
        val upX = (-sinP * sinY).toFloat()
        val upY = cosP.toFloat()
        val upZ = (-sinP * cosY).toFloat()

        return WorldProjectionMath.lookAt(
            eyeX = eyeX,
            eyeY = eyeY,
            eyeZ = eyeZ,
            centerX = 0f,
            centerY = targetY,
            centerZ = 0f,
            upX = upX,
            upY = upY,
            upZ = upZ,
        )
    }

    companion object {
        val PRESET_3D = WorldCameraState(yawDeg = 0f, pitchDeg = 42f, distanceMeters = 36f)
        val PRESET_ISO = WorldCameraState(yawDeg = 0f, pitchDeg = 64f, distanceMeters = 70f)
        val PRESET_2D = WorldCameraState(yawDeg = 0f, pitchDeg = 89.5f, distanceMeters = 115f)
    }
}

data class ProjectedPoint(
    val screenX: Float,
    val screenY: Float,
    val ndcZ: Float,
)

object WorldProjectionMath {
    fun sroDeltaToGl(dxUnits: Double, dyUnits: Double, dzUnits: Double): Triple<Float, Float, Float> =
        Triple(
            (dxUnits / 10.0).toFloat(),
            (dyUnits / 10.0).toFloat(),
            (-dzUnits / 10.0).toFloat(),
        )

    fun perspective(
        fovYDeg: Float,
        aspect: Float,
        near: Float,
        far: Float,
    ): FloatArray {
        val f = 1f / tan(Math.toRadians(fovYDeg / 2.0)).toFloat()
        val safeAspect = aspect.coerceAtLeast(0.1f)
        val rangeInv = 1f / (near - far)
        return floatArrayOf(
            f / safeAspect, 0f, 0f, 0f,
            0f, f, 0f, 0f,
            0f, 0f, (far + near) * rangeInv, -1f,
            0f, 0f, 2f * far * near * rangeInv, 0f,
        )
    }

    fun lookAt(
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        centerX: Float,
        centerY: Float,
        centerZ: Float,
        upX: Float,
        upY: Float,
        upZ: Float,
    ): FloatArray {
        var fx = centerX - eyeX
        var fy = centerY - eyeY
        var fz = centerZ - eyeZ
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
        fx /= fLen; fy /= fLen; fz /= fLen

        var sx = fy * upZ - fz * upY
        var sy = fz * upX - fx * upZ
        var sz = fx * upY - fy * upX
        val sLen = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
        sx /= sLen; sy /= sLen; sz /= sLen

        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        val out = FloatArray(16)
        out[0] = sx; out[4] = sy; out[8] = sz; out[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
        out[1] = ux; out[5] = uy; out[9] = uz; out[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
        out[2] = -fx; out[6] = -fy; out[10] = -fz; out[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
        out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f
        return out
    }

    fun translationRotationScale(
        tx: Float,
        ty: Float,
        tz: Float,
        yawRad: Float,
        sx: Float,
        sy: Float,
        sz: Float,
    ): FloatArray {
        val c = cos(yawRad.toDouble()).toFloat()
        val s = sin(yawRad.toDouble()).toFloat()
        return floatArrayOf(
            c * sx, 0f, -s * sx, 0f,
            0f, sy, 0f, 0f,
            s * sz, 0f, c * sz, 0f,
            tx, ty, tz, 1f,
        )
    }

    fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0..3) {
            val b0 = b[col * 4]
            val b1 = b[col * 4 + 1]
            val b2 = b[col * 4 + 2]
            val b3 = b[col * 4 + 3]
            out[col * 4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            out[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            out[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
        return out
    }

    fun invert(m: FloatArray): FloatArray? {
        val inv = FloatArray(16)
        inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
        inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
        inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
        inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]

        inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
        inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
        inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
        inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]

        inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
        inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
        inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
        inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]

        inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
        inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
        inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
        inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

        val det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
        if (abs(det) < 1e-8f) return null
        val invDet = 1f / det
        for (i in 0..15) inv[i] *= invDet
        return inv
    }

    fun projectToScreen(
        x: Float,
        y: Float,
        z: Float,
        vpMatrix: FloatArray,
        width: Int,
        height: Int,
    ): ProjectedPoint? {
        if (width <= 0 || height <= 0) return null
        val cx = vpMatrix[0] * x + vpMatrix[4] * y + vpMatrix[8] * z + vpMatrix[12]
        val cy = vpMatrix[1] * x + vpMatrix[5] * y + vpMatrix[9] * z + vpMatrix[13]
        val cz = vpMatrix[2] * x + vpMatrix[6] * y + vpMatrix[10] * z + vpMatrix[14]
        val cw = vpMatrix[3] * x + vpMatrix[7] * y + vpMatrix[11] * z + vpMatrix[15]
        if (cw <= 0.001f) return null
        val ndcX = cx / cw
        val ndcY = cy / cw
        val ndcZ = cz / cw
        if (ndcZ < -1f || ndcZ > 1f) return null
        val screenX = (ndcX * 0.5f + 0.5f) * width
        val screenY = (0.5f - ndcY * 0.5f) * height
        return ProjectedPoint(screenX, screenY, ndcZ)
    }

    fun unprojectToGroundPlane(
        tapX: Float,
        tapY: Float,
        invVpMatrix: FloatArray,
        width: Int,
        height: Int,
        planeY: Float = 0f,
    ): Pair<Float, Float>? {
        if (width <= 0 || height <= 0) return null
        val ndcX = (tapX / width) * 2f - 1f
        val ndcY = 1f - (tapY / height) * 2f

        val nw = invVpMatrix[3] * ndcX + invVpMatrix[7] * ndcY + invVpMatrix[11] * -1f + invVpMatrix[15]
        val fw = invVpMatrix[3] * ndcX + invVpMatrix[7] * ndcY + invVpMatrix[11] * 1f + invVpMatrix[15]
        if (abs(nw) < 1e-6f || abs(fw) < 1e-6f) return null

        val nearX = (invVpMatrix[0] * ndcX + invVpMatrix[4] * ndcY + invVpMatrix[8] * -1f + invVpMatrix[12]) / nw
        val nearY = (invVpMatrix[1] * ndcX + invVpMatrix[5] * ndcY + invVpMatrix[9] * -1f + invVpMatrix[13]) / nw
        val nearZ = (invVpMatrix[2] * ndcX + invVpMatrix[6] * ndcY + invVpMatrix[10] * -1f + invVpMatrix[14]) / nw

        val farX = (invVpMatrix[0] * ndcX + invVpMatrix[4] * ndcY + invVpMatrix[8] * 1f + invVpMatrix[12]) / fw
        val farY = (invVpMatrix[1] * ndcX + invVpMatrix[5] * ndcY + invVpMatrix[9] * 1f + invVpMatrix[13]) / fw
        val farZ = (invVpMatrix[2] * ndcX + invVpMatrix[6] * ndcY + invVpMatrix[10] * 1f + invVpMatrix[14]) / fw

        val dirY = farY - nearY
        if (abs(dirY) < 1e-5f) return null
        val t = (planeY - nearY) / dirY
        if (t < 0f) return null

        val hitX = nearX + t * (farX - nearX)
        val hitZ = nearZ + t * (farZ - nearZ)
        if (hypot(hitX.toDouble(), hitZ.toDouble()) > 220.0) return null
        return hitX to hitZ
    }
}
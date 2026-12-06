package com.opensro.mobile.ui.world3d

import com.opensro.core.nav.NavBinaryDecoder
import com.opensro.core.world.WorldCoordinateMath
import java.io.File
import kotlin.math.abs
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class World3DMathTest {
    private fun resolveAssetFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/assets/$relativePath"),
            File("app/src/main/assets/$relativePath"),
            File("../app/src/main/assets/$relativePath"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate asset $relativePath from ${File(".").absolutePath}")
    }

    @Test
    fun `camera project and unproject round-trips cleanly in both 3D and top-down 2D`() {
        val width = 1080
        val height = 1920
        val proj = WorldProjectionMath.perspective(
            fovYDeg = 52f,
            aspect = width.toFloat() / height.toFloat(),
            near = 0.8f,
            far = 420f,
        )

        val cameras = listOf(
            WorldCameraState(yawDeg = 0f, pitchDeg = 42f, distanceMeters = 36f),
            WorldCameraState(yawDeg = 0f, pitchDeg = 89.5f, distanceMeters = 115f),
        )

        for (cam in cameras) {
            val view = cam.buildViewMatrix()
            val vp = WorldProjectionMath.multiply(proj, view)
            val invVp = WorldProjectionMath.invert(vp)
            assertNotNull(invVp)

            val projected = WorldProjectionMath.projectToScreen(15f, 0f, -25f, vp, width, height)
            assertNotNull(projected)

            if (cam.isTopDown2D) {
                // +glX (East) is right of screen center; -glZ (North) is above screen center
                assertTrue(projected.screenX > width * 0.5f, "Expected East point right of center")
                assertTrue(projected.screenY < height * 0.5f, "Expected North point above center")
            }

            val hit = WorldProjectionMath.unprojectToGroundPlane(
                tapX = projected.screenX,
                tapY = projected.screenY,
                invVpMatrix = invVp,
                width = width,
                height = height,
                planeY = 0f,
            )
            assertNotNull(hit)
            assertTrue(abs(hit.first - 15f) < 0.15f, "X mismatch: ${hit.first}")
            assertTrue(abs(hit.second - (-25f)) < 0.15f, "Z mismatch: ${hit.second}")
        }
    }

    @Test
    fun `terrain mesh builder samples nav01 heightmap and builds flat fallback cleanly`() {
        val nav01Bytes = resolveAssetFile("worlddata/nav/nav01.bin").readBytes()
        val graph = NavBinaryDecoder.decode("nav01", nav01Bytes)

        val janganWx = WorldCoordinateMath.toWorldX(25000, 969f)
        val janganWz = WorldCoordinateMath.toWorldZ(25000, 1369f)
        val mesh = TerrainMeshBuilder.buildLocalTerrain(
            graph = graph,
            centerWx = janganWx,
            centerWz = janganWz,
            fallbackWorldY = 0f,
            halfExtentMeters = 120f,
            gridCells = 28,
        )

        assertEquals(28 * 28 * 6, mesh.triangleVertexCount)
        assertEquals(mesh.triangleVertexCount * 9, mesh.triangleVertices.size)
        assertTrue(mesh.gridLineVertexCount > 0)
        assertTrue(mesh.triangleVertices.all { it.isFinite() })

        val flat = TerrainMeshBuilder.buildLocalTerrain(
            graph = null,
            centerWx = janganWx,
            centerWz = janganWz,
            fallbackWorldY = 0f,
            halfExtentMeters = 90f,
            gridCells = 16,
        )
        assertEquals(16 * 16 * 6, flat.triangleVertexCount)
        assertTrue(flat.triangleVertices.all { it.isFinite() })
    }
}
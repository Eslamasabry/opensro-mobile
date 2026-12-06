package com.opensro.mobile.ui.world3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import com.opensro.core.bot.BotRuntimeState
import com.opensro.core.protocol.WorldPoint
import com.opensro.core.world.EntityKind
import com.opensro.core.world.MonsterRarity
import com.opensro.core.world.WorldCoordinateMath
import com.opensro.core.world.WorldEntity
import com.opensro.core.world.WorldState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

data class ProjectedEntityLabel(
    val gid: Long,
    val name: String,
    val level: Int,
    val kind: EntityKind,
    val rarity: MonsterRarity,
    val hpFraction: Float,
    val alive: Boolean,
    val screenX: Float,
    val screenY: Float,
    val distMeters: Double,
    val isSelected: Boolean,
    val isOnly: Boolean,
    val isSkip: Boolean,
)

data class ViewportSnapshot(
    val vpMatrix: FloatArray,
    val invVpMatrix: FloatArray,
    val width: Int,
    val height: Int,
    val playerPoint: WorldPoint,
    val camera: WorldCameraState,
    val labels: List<ProjectedEntityLabel>,
)

class OpenSroGlRenderer : GLSurfaceView.Renderer {
    @Volatile
    private var sceneWorld: WorldState = WorldState()

    @Volatile
    private var sceneBot: BotRuntimeState = BotRuntimeState()

    @Volatile
    private var sceneTerrain: TerrainMeshData? = null

    private val cameraLock = Any()
    private var currentCam = WorldCameraState.PRESET_3D
    private var targetCam = WorldCameraState.PRESET_3D

    private val _liveCamera = MutableStateFlow(WorldCameraState.PRESET_3D)
    val liveCamera: StateFlow<WorldCameraState> = _liveCamera.asStateFlow()

    private val _viewportSnapshot = MutableStateFlow<ViewportSnapshot?>(null)
    val viewportSnapshot: StateFlow<ViewportSnapshot?> = _viewportSnapshot.asStateFlow()

    private var surfaceWidth = 1
    private var surfaceHeight = 1
    private var projMatrix = WorldProjectionMath.perspective(52f, 1f, 0.8f, 420f)
    private var lastFrameMs = 0L
    private var lastSnapshotEmitMs = 0L

    private var meshes: PrimitiveMeshes? = null
    private var uploadedTerrainRef: TerrainMeshData? = null
    private var terrainTriBuffer: FloatBuffer? = null
    private var terrainGridBuffer: FloatBuffer? = null
    private val lineScratchBuffer: FloatBuffer = ByteBuffer.allocateDirect(512 * 3 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    // Shader handles
    private var terrainProgram = 0
    private var tAttrPos = 0
    private var tAttrNorm = 0
    private var tAttrColor = 0
    private var tUniMvp = 0
    private var tUniOffset = 0
    private var tUniFogColor = 0
    private var tUniFogEnd = 0

    private var entityProgram = 0
    private var eAttrPos = 0
    private var eAttrNorm = 0
    private var eUniMvp = 0
    private var eUniModel = 0
    private var eUniColor = 0
    private var eUniFogColor = 0
    private var eUniFogEnd = 0

    private var lineProgram = 0
    private var lAttrPos = 0
    private var lUniMvp = 0
    private var lUniColor = 0

    fun updateScene(world: WorldState, bot: BotRuntimeState, terrain: TerrainMeshData?) {
        sceneWorld = world
        sceneBot = bot
        if (terrain != null) sceneTerrain = terrain
    }

    fun orbitBy(deltaYawDeg: Float, deltaPitchDeg: Float) {
        synchronized(cameraLock) {
            val next = WorldCameraState(
                yawDeg = currentCam.yawDeg + deltaYawDeg,
                pitchDeg = currentCam.pitchDeg + deltaPitchDeg,
                distanceMeters = currentCam.distanceMeters,
            ).clamped()
            currentCam = next
            targetCam = next
            _liveCamera.value = next
        }
    }

    fun zoomBy(scaleFactor: Float) {
        if (scaleFactor <= 0.1f) return
        synchronized(cameraLock) {
            val next = WorldCameraState(
                yawDeg = currentCam.yawDeg,
                pitchDeg = currentCam.pitchDeg,
                distanceMeters = currentCam.distanceMeters / scaleFactor,
            ).clamped()
            currentCam = next
            targetCam = next
            _liveCamera.value = next
        }
    }

    fun animateCameraTo(target: WorldCameraState) {
        synchronized(cameraLock) {
            targetCam = target.clamped()
        }
    }

    fun resetNorth() {
        synchronized(cameraLock) {
            targetCam = targetCam.copy(yawDeg = 0f).clamped()
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.039f, 0.063f, 0.086f, 1.0f) // #0A1016
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        meshes = PrimitiveMeshes()
        uploadedTerrainRef = null
        compilePrograms()
        lastFrameMs = System.currentTimeMillis()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        val aspect = surfaceWidth.toFloat() / surfaceHeight.toFloat()
        projMatrix = WorldProjectionMath.perspective(52f, aspect, 0.8f, 420f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowMs = System.currentTimeMillis()
        val dtSec = ((nowMs - lastFrameMs).coerceIn(1L, 100L)) / 1000f
        lastFrameMs = nowMs

        val cam = stepCamera(dtSec)
        val viewMatrix = cam.buildViewMatrix()
        val vpMatrix = WorldProjectionMath.multiply(projMatrix, viewMatrix)
        val invVpMatrix = WorldProjectionMath.invert(vpMatrix)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val world = sceneWorld
        val bot = sceneBot
        val terrain = sceneTerrain
        val playerPt = world.local.currentPoint(nowMs)
        val meshSet = meshes ?: return

        // 1. Render Terrain Heightmap + Tactical Grid
        if (terrain != null) {
            if (terrain !== uploadedTerrainRef) {
                terrainTriBuffer = allocateBuffer(terrain.triangleVertices)
                terrainGridBuffer = allocateBuffer(terrain.gridLineVertices)
                uploadedTerrainRef = terrain
            }
            val offX: Float
            val offY: Float
            val offZ: Float
            if (!WorldCoordinateMath.isDungeon(playerPt.regionId)) {
                val pwx = WorldCoordinateMath.toWorldX(playerPt.regionId, playerPt.x)
                val pwz = WorldCoordinateMath.toWorldZ(playerPt.regionId, playerPt.z)
                offX = ((terrain.centerWx - pwx) / 10.0).toFloat()
                offY = ((terrain.baseWorldY - playerPt.y) / 10f).coerceIn(-25f, 25f)
                offZ = (-(terrain.centerWz - pwz) / 10.0).toFloat()
            } else {
                offX = 0f
                offY = 0f
                offZ = 0f
            }
            drawTerrain(terrain, offX, offY, offZ, vpMatrix)
        }

        // 2. Render Concentric Range Rings & Hunt Spot Circle
        GLES20.glDepthMask(false)
        listOf(25f, 55f, 95f).forEach { r ->
            drawRing(meshSet.unitRingLine, 0f, 0.05f, 0f, r, vpMatrix, 0.14f, 0.22f, 0.30f, 0.55f)
        }

        val huntCenter = bot.config.huntCenterPoint()
        if (huntCenter != null) {
            val (hdx, hdz) = WorldCoordinateMath.worldDelta(playerPt, huntCenter)
            if (!hdx.isNaN() && !hdz.isNaN()) {
                val (gx, gy, gz) = WorldProjectionMath.sroDeltaToGl(hdx, (huntCenter.y - playerPt.y).toDouble(), hdz)
                if (hypot(gx.toDouble(), gz.toDouble()) <= 260.0) {
                    val hr = bot.config.huntRadiusMeters.toFloat()
                    drawFilledDisc(meshSet.unitFilledDisc, gx, gy + 0.06f, gz, hr, vpMatrix, 0.89f, 0.70f, 0.25f, 0.11f)
                    drawRing(meshSet.unitRingLine, gx, gy + 0.09f, gz, hr, vpMatrix, 0.89f, 0.70f, 0.25f, 0.85f)
                }
            }
        }

        // 3. Render Cyan Route Preview Polyline
        val route = bot.activeRoutePreview
        if (route.isNotEmpty()) {
            drawRoutePolyline(playerPt, route, vpMatrix, meshSet)
        }
        GLES20.glDepthMask(true)

        // 4. Local Player Hero Mesh at Origin
        val timeSec = (nowMs % 600_000L) / 1000f
        val localMotion = world.local.motion
        val localDest = localMotion?.to
        val heroYaw = if (localMotion != null && localDest != null) {
            val (mdx, mdz) = WorldCoordinateMath.worldDelta(localMotion.from, localDest)
            atan2(mdx, mdz).toFloat()
        } else {
            (playerPt.heading / 65536.0 * 2.0 * PI).toFloat()
        }
        val walkBob = if (localMotion?.to != null) abs(sin(timeSec * 9.0f)) * 0.22f else 0f
        GLES20.glDepthMask(false)
        drawFilledDisc(meshSet.unitFilledDisc, 0f, 0.04f, 0f, 1.15f, vpMatrix, 0f, 0f, 0f, 0.38f)
        drawRing(meshSet.unitRingLine, 0f, 0.07f, 0f, 1.35f, vpMatrix, 0.89f, 0.70f, 0.25f, 0.92f)
        GLES20.glDepthMask(true)

        // Hero torso + cloak/helm + floating crest
        drawLitMesh(
            mesh = meshSet.unitCylinder,
            model = WorldProjectionMath.translationRotationScale(0f, walkBob, 0f, heroYaw, 1.0f, 1.75f, 1.0f),
            vp = vpMatrix,
            r = 0.22f, g = 0.52f, b = 0.90f, a = 1f,
        )
        drawLitMesh(
            mesh = meshSet.unitCone,
            model = WorldProjectionMath.translationRotationScale(0f, 1.55f + walkBob, 0f, heroYaw, 1.15f, 0.95f, 1.15f),
            vp = vpMatrix,
            r = 0.90f, g = 0.72f, b = 0.26f, a = 1f,
        )

        // 5. Render Entities & Project Screen Labels
        val projectedLabels = ArrayList<ProjectedEntityLabel>(32)
        val filter = bot.config.monsterFilter
        val activeTarget = bot.activeTargetGid ?: world.local.selectedTargetGid

        for (entity in world.entities.values) {
            val pos = entity.currentPoint(nowMs)
            val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPt, pos)
            if (dxUnits.isNaN() || dzUnits.isNaN()) continue
            val dyUnits = (pos.y - playerPt.y).toDouble()
            val (gx, rawGy, gz) = WorldProjectionMath.sroDeltaToGl(dxUnits, dyUnits, dzUnits)
            val gy = rawGy.coerceIn(-35f, 35f)
            val distMeters = hypot(dxUnits, dzUnits) / 10.0
            if (distMeters > 210.0) continue

            val isSelected = entity.gid == world.local.selectedTargetGid || entity.gid == bot.activeTargetGid
            val isOnly = entity.kind == EntityKind.MONSTER && !filter.includeNames.isEmpty() && filter.matches(entity.name, entity.level)
            val isSkip = entity.kind == EntityKind.MONSTER && filter.excludeNames.any { it.equals(entity.name, ignoreCase = true) }

            renderEntity3D(
                meshSet = meshSet,
                entity = entity,
                gx = gx,
                gy = gy,
                gz = gz,
                distMeters = distMeters,
                isSelected = isSelected,
                isOnly = isOnly,
                isSkip = isSkip,
                playerLevel = world.local.level,
                timeSec = timeSec,
                vpMatrix = vpMatrix,
            )

            // Draw attack / target beam from hero to active target
            if (activeTarget != null && entity.gid == activeTarget && entity.alive) {
                drawLineSegment(
                    0f, 1.2f, 0f,
                    gx, gy + 1.1f, gz,
                    vpMatrix,
                    if (entity.kind == EntityKind.MONSTER) 0.92f else 0.89f,
                    if (entity.kind == EntityKind.MONSTER) 0.30f else 0.70f,
                    0.28f,
                    0.85f,
                )
            }

            // Screen projection for label badge & hit testing
            val labelHeight = when (entity.kind) {
                EntityKind.TELEPORT -> 3.6f
                EntityKind.MONSTER -> rarityScale(entity.rarity) * 2.4f + 0.5f
                EntityKind.NPC, EntityKind.PLAYER -> 2.7f
                EntityKind.COS -> 1.8f
                else -> 1.2f
            }
            val projected = WorldProjectionMath.projectToScreen(
                x = gx,
                y = gy + labelHeight,
                z = gz,
                vpMatrix = vpMatrix,
                width = surfaceWidth,
                height = surfaceHeight,
            )
            if (projected != null) {
                projectedLabels += ProjectedEntityLabel(
                    gid = entity.gid,
                    name = entity.name,
                    level = entity.level,
                    kind = entity.kind,
                    rarity = entity.rarity,
                    hpFraction = entity.hpFraction,
                    alive = entity.alive,
                    screenX = projected.screenX,
                    screenY = projected.screenY,
                    distMeters = distMeters,
                    isSelected = isSelected,
                    isOnly = isOnly,
                    isSkip = isSkip,
                )
            }
        }

        if (invVpMatrix != null && nowMs - lastSnapshotEmitMs >= 66L) {
            lastSnapshotEmitMs = nowMs
            _liveCamera.value = cam
            _viewportSnapshot.value = ViewportSnapshot(
                vpMatrix = vpMatrix,
                invVpMatrix = invVpMatrix,
                width = surfaceWidth,
                height = surfaceHeight,
                playerPoint = playerPt,
                camera = cam,
                labels = projectedLabels,
            )
        }
    }

    private fun stepCamera(dtSec: Float): WorldCameraState {
        synchronized(cameraLock) {
            val factor = (dtSec * 9f).coerceIn(0.08f, 1f)
            var yawDiff = targetCam.yawDeg - currentCam.yawDeg
            while (yawDiff > 180f) yawDiff -= 360f
            while (yawDiff < -180f) yawDiff += 360f

            val nextYaw = if (abs(yawDiff) < 0.05f) targetCam.yawDeg else currentCam.yawDeg + yawDiff * factor
            val nextPitch = if (abs(targetCam.pitchDeg - currentCam.pitchDeg) < 0.05f) {
                targetCam.pitchDeg
            } else {
                currentCam.pitchDeg + (targetCam.pitchDeg - currentCam.pitchDeg) * factor
            }
            val nextDist = if (abs(targetCam.distanceMeters - currentCam.distanceMeters) < 0.05f) {
                targetCam.distanceMeters
            } else {
                currentCam.distanceMeters + (targetCam.distanceMeters - currentCam.distanceMeters) * factor
            }
            currentCam = WorldCameraState(nextYaw, nextPitch, nextDist).clamped()
            return currentCam
        }
    }

    private fun renderEntity3D(
        meshSet: PrimitiveMeshes,
        entity: WorldEntity,
        gx: Float,
        gy: Float,
        gz: Float,
        distMeters: Double,
        isSelected: Boolean,
        isOnly: Boolean,
        isSkip: Boolean,
        playerLevel: Int,
        timeSec: Float,
        vpMatrix: FloatArray,
    ) {
        val motion = entity.motion
        val motionTo = motion?.to
        val yaw = if (motion != null && motionTo != null) {
            val (dx, dz) = WorldCoordinateMath.worldDelta(motion.from, motionTo)
            atan2(dx, dz).toFloat()
        } else 0f

        when (entity.kind) {
            EntityKind.MONSTER -> {
                val scale = rarityScale(entity.rarity)
                val (r, g, b) = when {
                    !entity.alive -> Triple(0.36f, 0.39f, 0.43f)
                    entity.rarity == MonsterRarity.UNIQUE || entity.rarity == MonsterRarity.TITAN -> Triple(0.75f, 0.35f, 0.92f)
                    entity.level <= playerLevel - 5 -> Triple(0.25f, 0.74f, 0.42f)
                    entity.level >= playerLevel + 4 -> Triple(0.88f, 0.31f, 0.31f)
                    else -> Triple(0.90f, 0.70f, 0.25f)
                }
                val alpha = if (isSkip) 0.38f else if (!entity.alive) 0.50f else 1f
                GLES20.glDepthMask(false)
                drawFilledDisc(meshSet.unitFilledDisc, gx, gy + 0.03f, gz, 0.9f * scale, vpMatrix, 0f, 0f, 0f, 0.35f)
                if (isOnly) {
                    drawRing(meshSet.unitRingLine, gx, gy + 0.08f, gz, 1.55f * scale, vpMatrix, 0.89f, 0.70f, 0.25f, 0.9f)
                }
                if (isSelected) {
                    drawRing(meshSet.unitRingLine, gx, gy + 0.11f, gz, 1.85f * scale, vpMatrix, 1f, 1f, 1f, 0.95f)
                }
                GLES20.glDepthMask(true)

                val bodyH = if (entity.alive) 1.65f * scale else 0.45f * scale
                drawLitMesh(
                    mesh = meshSet.unitCylinder,
                    model = WorldProjectionMath.translationRotationScale(gx, gy, gz, yaw, 0.95f * scale, bodyH, 0.95f * scale),
                    vp = vpMatrix,
                    r = r, g = g, b = b, a = alpha,
                )
                if (entity.alive) {
                    drawLitMesh(
                        mesh = meshSet.unitCone,
                        model = WorldProjectionMath.translationRotationScale(gx, gy + bodyH * 0.88f, gz, yaw, 0.90f * scale, 0.85f * scale, 0.90f * scale),
                        vp = vpMatrix,
                        r = (r * 1.15f).coerceAtMost(1f),
                        g = (g * 0.85f).coerceAtMost(1f),
                        b = (b * 0.85f).coerceAtMost(1f),
                        a = alpha,
                    )
                }
            }
            EntityKind.GROUND_ITEM -> {
                val isGold = entity.goldAmount > 0L
                val (r, g, b) = if (isGold) Triple(1.0f, 0.82f, 0.35f) else Triple(0.35f, 0.90f, 0.90f)
                val hover = 0.65f + sin(timeSec * 3.8f + (entity.gid % 10)) * 0.18f
                GLES20.glDepthMask(false)
                drawRing(meshSet.unitRingLine, gx, gy + 0.06f, gz, 0.85f, vpMatrix, r, g, b, 0.75f)
                GLES20.glDepthMask(true)
                drawLitMesh(
                    mesh = meshSet.unitOctahedron,
                    model = WorldProjectionMath.translationRotationScale(gx, gy + hover, gz, timeSec * 1.8f, 0.85f, 0.95f, 0.85f),
                    vp = vpMatrix,
                    r = r, g = g, b = b, a = 1f,
                )
            }
            EntityKind.NPC -> {
                GLES20.glDepthMask(false)
                drawFilledDisc(meshSet.unitFilledDisc, gx, gy + 0.03f, gz, 0.95f, vpMatrix, 0f, 0f, 0f, 0.32f)
                if (isSelected) drawRing(meshSet.unitRingLine, gx, gy + 0.08f, gz, 1.6f, vpMatrix, 1f, 1f, 1f, 0.95f)
                GLES20.glDepthMask(true)
                drawLitMesh(
                    mesh = meshSet.unitCylinder,
                    model = WorldProjectionMath.translationRotationScale(gx, gy, gz, 0f, 0.95f, 1.8f, 0.95f),
                    vp = vpMatrix,
                    r = 0.18f, g = 0.77f, b = 0.71f, a = 1f,
                )
                drawLitMesh(
                    mesh = meshSet.unitOctahedron,
                    model = WorldProjectionMath.translationRotationScale(gx, gy + 2.45f, gz, timeSec * 1.2f, 0.65f, 0.75f, 0.65f),
                    vp = vpMatrix,
                    r = 0.95f, g = 0.82f, b = 0.30f, a = 1f,
                )
            }
            EntityKind.TELEPORT -> {
                GLES20.glDepthMask(false)
                drawRing(meshSet.unitRingLine, gx, gy + 0.08f, gz, 2.2f, vpMatrix, 0.64f, 0.44f, 0.97f, 0.9f)
                if (isSelected) drawRing(meshSet.unitRingLine, gx, gy + 0.12f, gz, 2.6f, vpMatrix, 1f, 1f, 1f, 0.95f)
                GLES20.glDepthMask(true)
                drawLitMesh(
                    mesh = meshSet.unitArch,
                    model = WorldProjectionMath.translationRotationScale(gx, gy, gz, 0f, 2.6f, 2.8f, 2.6f),
                    vp = vpMatrix,
                    r = 0.64f, g = 0.44f, b = 0.97f, a = 1f,
                )
                drawLitMesh(
                    mesh = meshSet.unitOctahedron,
                    model = WorldProjectionMath.translationRotationScale(gx, gy + 1.55f, gz, timeSec * 1.6f, 0.95f, 1.25f, 0.95f),
                    vp = vpMatrix,
                    r = 0.42f, g = 0.86f, b = 0.99f, a = 1f,
                )
            }
            EntityKind.PLAYER -> {
                if (isSelected) {
                    GLES20.glDepthMask(false)
                    drawRing(meshSet.unitRingLine, gx, gy + 0.08f, gz, 1.45f, vpMatrix, 1f, 1f, 1f, 0.95f)
                    GLES20.glDepthMask(true)
                }
                drawLitMesh(
                    mesh = meshSet.unitCylinder,
                    model = WorldProjectionMath.translationRotationScale(gx, gy, gz, yaw, 0.9f, 1.7f, 0.9f),
                    vp = vpMatrix,
                    r = 0.31f, g = 0.66f, b = 0.87f, a = 1f,
                )
            }
            EntityKind.COS -> {
                drawLitMesh(
                    mesh = meshSet.unitCylinder,
                    model = WorldProjectionMath.translationRotationScale(gx, gy, gz, yaw, 0.75f, 0.95f, 1.1f),
                    vp = vpMatrix,
                    r = 0.96f, g = 0.74f, b = 0.38f, a = 1f,
                )
            }
            else -> {
                if (distMeters < 100.0) {
                    drawLitMesh(
                        mesh = meshSet.unitCylinder,
                        model = WorldProjectionMath.translationRotationScale(gx, gy, gz, 0f, 1.1f, 1.3f, 1.1f),
                        vp = vpMatrix,
                        r = 0.35f, g = 0.40f, b = 0.46f, a = 0.8f,
                    )
                }
            }
        }
    }

    private fun rarityScale(rarity: MonsterRarity): Float = when (rarity) {
        MonsterRarity.CHAMPION, MonsterRarity.PARTY_CHAMPION -> 1.45f
        MonsterRarity.GIANT, MonsterRarity.PARTY_GIANT, MonsterRarity.UNIQUE, MonsterRarity.TITAN -> 2.05f
        MonsterRarity.PARTY_NORMAL -> 1.30f
        else -> 1.0f
    }

    private fun drawTerrain(
        terrain: TerrainMeshData,
        offX: Float,
        offY: Float,
        offZ: Float,
        vpMatrix: FloatArray,
    ) {
        val triBuf = terrainTriBuffer ?: return
        GLES20.glUseProgram(terrainProgram)
        triBuf.position(0)
        GLES20.glEnableVertexAttribArray(tAttrPos)
        GLES20.glVertexAttribPointer(tAttrPos, 3, GLES20.GL_FLOAT, false, 9 * 4, triBuf)
        triBuf.position(3)
        GLES20.glEnableVertexAttribArray(tAttrNorm)
        GLES20.glVertexAttribPointer(tAttrNorm, 3, GLES20.GL_FLOAT, false, 9 * 4, triBuf)
        triBuf.position(6)
        GLES20.glEnableVertexAttribArray(tAttrColor)
        GLES20.glVertexAttribPointer(tAttrColor, 3, GLES20.GL_FLOAT, false, 9 * 4, triBuf)

        GLES20.glUniformMatrix4fv(tUniMvp, 1, false, vpMatrix, 0)
        GLES20.glUniform3f(tUniOffset, offX, offY, offZ)
        GLES20.glUniform3f(tUniFogColor, 0.039f, 0.063f, 0.086f)
        GLES20.glUniform1f(tUniFogEnd, 145f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, terrain.triangleVertexCount)

        GLES20.glDisableVertexAttribArray(tAttrPos)
        GLES20.glDisableVertexAttribArray(tAttrNorm)
        GLES20.glDisableVertexAttribArray(tAttrColor)

        val gridBuf = terrainGridBuffer
        if (gridBuf != null && terrain.gridLineVertexCount > 0) {
            val gridVp = WorldProjectionMath.multiply(
                vpMatrix,
                WorldProjectionMath.translationRotationScale(offX, offY, offZ, 0f, 1f, 1f, 1f),
            )
            GLES20.glUseProgram(lineProgram)
            gridBuf.position(0)
            GLES20.glEnableVertexAttribArray(lAttrPos)
            GLES20.glVertexAttribPointer(lAttrPos, 3, GLES20.GL_FLOAT, false, 3 * 4, gridBuf)
            GLES20.glUniformMatrix4fv(lUniMvp, 1, false, gridVp, 0)
            GLES20.glUniform4f(lUniColor, 0.22f, 0.34f, 0.44f, 0.32f)
            GLES20.glLineWidth(1.5f)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, terrain.gridLineVertexCount)
            GLES20.glDisableVertexAttribArray(lAttrPos)
        }
    }

    private fun drawLitMesh(
        mesh: MeshData,
        model: FloatArray,
        vp: FloatArray,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
    ) {
        val mvp = WorldProjectionMath.multiply(vp, model)
        GLES20.glUseProgram(entityProgram)
        mesh.buffer.position(0)
        GLES20.glEnableVertexAttribArray(eAttrPos)
        GLES20.glVertexAttribPointer(eAttrPos, 3, GLES20.GL_FLOAT, false, 6 * 4, mesh.buffer)
        mesh.buffer.position(3)
        GLES20.glEnableVertexAttribArray(eAttrNorm)
        GLES20.glVertexAttribPointer(eAttrNorm, 3, GLES20.GL_FLOAT, false, 6 * 4, mesh.buffer)

        GLES20.glUniformMatrix4fv(eUniMvp, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(eUniModel, 1, false, model, 0)
        GLES20.glUniform4f(eUniColor, r, g, b, a)
        GLES20.glUniform3f(eUniFogColor, 0.039f, 0.063f, 0.086f)
        GLES20.glUniform1f(eUniFogEnd, 185f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES20.glDisableVertexAttribArray(eAttrPos)
        GLES20.glDisableVertexAttribArray(eAttrNorm)
    }

    private fun drawRing(
        ringMesh: MeshData,
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        vp: FloatArray,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
    ) {
        val mvp = WorldProjectionMath.multiply(
            vp,
            WorldProjectionMath.translationRotationScale(cx, cy, cz, 0f, radius, 1f, radius),
        )
        GLES20.glUseProgram(lineProgram)
        ringMesh.buffer.position(0)
        GLES20.glEnableVertexAttribArray(lAttrPos)
        GLES20.glVertexAttribPointer(lAttrPos, 3, GLES20.GL_FLOAT, false, 3 * 4, ringMesh.buffer)
        GLES20.glUniformMatrix4fv(lUniMvp, 1, false, mvp, 0)
        GLES20.glUniform4f(lUniColor, r, g, b, a)
        GLES20.glLineWidth(2.5f)
        GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, ringMesh.vertexCount)
        GLES20.glDisableVertexAttribArray(lAttrPos)
    }

    private fun drawFilledDisc(
        discMesh: MeshData,
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        vp: FloatArray,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
    ) {
        val mvp = WorldProjectionMath.multiply(
            vp,
            WorldProjectionMath.translationRotationScale(cx, cy, cz, 0f, radius, 1f, radius),
        )
        GLES20.glUseProgram(lineProgram)
        discMesh.buffer.position(0)
        GLES20.glEnableVertexAttribArray(lAttrPos)
        GLES20.glVertexAttribPointer(lAttrPos, 3, GLES20.GL_FLOAT, false, 3 * 4, discMesh.buffer)
        GLES20.glUniformMatrix4fv(lUniMvp, 1, false, mvp, 0)
        GLES20.glUniform4f(lUniColor, r, g, b, a)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, discMesh.vertexCount)
        GLES20.glDisableVertexAttribArray(lAttrPos)
    }

    private fun drawRoutePolyline(
        playerPt: WorldPoint,
        route: List<WorldPoint>,
        vp: FloatArray,
        meshSet: PrimitiveMeshes,
    ) {
        lineScratchBuffer.clear()
        lineScratchBuffer.put(0f); lineScratchBuffer.put(0.28f); lineScratchBuffer.put(0f)
        var count = 1
        var lastGx = 0f
        var lastGy = 0.28f
        var lastGz = 0f
        for (wp in route) {
            if (count >= 500) break
            val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPt, wp)
            if (dxUnits.isNaN() || dzUnits.isNaN()) break
            val (gx, rawGy, gz) = WorldProjectionMath.sroDeltaToGl(dxUnits, (wp.y - playerPt.y).toDouble(), dzUnits)
            val gy = rawGy.coerceIn(-35f, 35f) + 0.28f
            lineScratchBuffer.put(gx); lineScratchBuffer.put(gy); lineScratchBuffer.put(gz)
            lastGx = gx; lastGy = gy; lastGz = gz
            count++
        }
        if (count >= 2) {
            lineScratchBuffer.flip()
            GLES20.glUseProgram(lineProgram)
            GLES20.glEnableVertexAttribArray(lAttrPos)
            GLES20.glVertexAttribPointer(lAttrPos, 3, GLES20.GL_FLOAT, false, 3 * 4, lineScratchBuffer)
            GLES20.glUniformMatrix4fv(lUniMvp, 1, false, vp, 0)
            GLES20.glUniform4f(lUniColor, 0.30f, 0.79f, 0.94f, 0.95f)
            GLES20.glLineWidth(5f)
            GLES20.glDrawArrays(GLES20.GL_LINE_STRIP, 0, count)
            GLES20.glDisableVertexAttribArray(lAttrPos)

            drawRing(meshSet.unitRingLine, lastGx, lastGy, lastGz, 1.4f, vp, 0.30f, 0.79f, 0.94f, 0.95f)
        }
    }

    private fun drawLineSegment(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        vp: FloatArray,
        r: Float, g: Float, b: Float, a: Float,
    ) {
        lineScratchBuffer.clear()
        lineScratchBuffer.put(x0); lineScratchBuffer.put(y0); lineScratchBuffer.put(z0)
        lineScratchBuffer.put(x1); lineScratchBuffer.put(y1); lineScratchBuffer.put(z1)
        lineScratchBuffer.flip()
        GLES20.glUseProgram(lineProgram)
        GLES20.glEnableVertexAttribArray(lAttrPos)
        GLES20.glVertexAttribPointer(lAttrPos, 3, GLES20.GL_FLOAT, false, 3 * 4, lineScratchBuffer)
        GLES20.glUniformMatrix4fv(lUniMvp, 1, false, vp, 0)
        GLES20.glUniform4f(lUniColor, r, g, b, a)
        GLES20.glLineWidth(4f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        GLES20.glDisableVertexAttribArray(lAttrPos)
    }

    private fun allocateBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(arr)
                position(0)
            }

    private fun compilePrograms() {
        terrainProgram = linkProgram(
            vertSrc = """
                uniform mat4 uMvp;
                uniform vec3 uOffset;
                attribute vec3 aPos;
                attribute vec3 aNorm;
                attribute vec3 aColor;
                varying vec3 vColor;
                varying float vDist;
                void main() {
                    vec3 pos = aPos + uOffset;
                    gl_Position = uMvp * vec4(pos, 1.0);
                    vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                    float diff = max(dot(normalize(aNorm), sunDir), 0.0);
                    float hemi = 0.42 + 0.16 * aNorm.y;
                    vColor = aColor * (hemi + 0.58 * diff);
                    vDist = length(pos.xz);
                }
            """.trimIndent(),
            fragSrc = """
                precision mediump float;
                uniform vec3 uFogColor;
                uniform float uFogEnd;
                varying vec3 vColor;
                varying float vDist;
                void main() {
                    float fog = clamp((vDist - 75.0) / max(uFogEnd - 75.0, 1.0), 0.0, 1.0);
                    gl_FragColor = vec4(mix(vColor, uFogColor, fog * 0.88), 1.0);
                }
            """.trimIndent(),
        )
        tAttrPos = GLES20.glGetAttribLocation(terrainProgram, "aPos")
        tAttrNorm = GLES20.glGetAttribLocation(terrainProgram, "aNorm")
        tAttrColor = GLES20.glGetAttribLocation(terrainProgram, "aColor")
        tUniMvp = GLES20.glGetUniformLocation(terrainProgram, "uMvp")
        tUniOffset = GLES20.glGetUniformLocation(terrainProgram, "uOffset")
        tUniFogColor = GLES20.glGetUniformLocation(terrainProgram, "uFogColor")
        tUniFogEnd = GLES20.glGetUniformLocation(terrainProgram, "uFogEnd")

        entityProgram = linkProgram(
            vertSrc = """
                uniform mat4 uMvp;
                uniform mat4 uModel;
                attribute vec3 aPos;
                attribute vec3 aNorm;
                varying float vLight;
                varying float vDist;
                void main() {
                    vec4 worldPos = uModel * vec4(aPos, 1.0);
                    gl_Position = uMvp * vec4(aPos, 1.0);
                    mat3 rotScale = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz);
                    vec3 n = normalize(rotScale * aNorm);
                    vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                    float diff = max(dot(n, sunDir), 0.0);
                    vLight = 0.46 + 0.54 * diff;
                    vDist = length(worldPos.xz);
                }
            """.trimIndent(),
            fragSrc = """
                precision mediump float;
                uniform vec4 uColor;
                uniform vec3 uFogColor;
                uniform float uFogEnd;
                varying float vLight;
                varying float vDist;
                void main() {
                    vec3 lit = uColor.rgb * vLight;
                    float fog = clamp((vDist - 95.0) / max(uFogEnd - 95.0, 1.0), 0.0, 1.0);
                    gl_FragColor = vec4(mix(lit, uFogColor, fog * 0.78), uColor.a);
                }
            """.trimIndent(),
        )
        eAttrPos = GLES20.glGetAttribLocation(entityProgram, "aPos")
        eAttrNorm = GLES20.glGetAttribLocation(entityProgram, "aNorm")
        eUniMvp = GLES20.glGetUniformLocation(entityProgram, "uMvp")
        eUniModel = GLES20.glGetUniformLocation(entityProgram, "uModel")
        eUniColor = GLES20.glGetUniformLocation(entityProgram, "uColor")
        eUniFogColor = GLES20.glGetUniformLocation(entityProgram, "uFogColor")
        eUniFogEnd = GLES20.glGetUniformLocation(entityProgram, "uFogEnd")

        lineProgram = linkProgram(
            vertSrc = """
                uniform mat4 uMvp;
                attribute vec3 aPos;
                void main() {
                    gl_Position = uMvp * vec4(aPos, 1.0);
                }
            """.trimIndent(),
            fragSrc = """
                precision mediump float;
                uniform vec4 uColor;
                void main() {
                    gl_FragColor = uColor;
                }
            """.trimIndent(),
        )
        lAttrPos = GLES20.glGetAttribLocation(lineProgram, "aPos")
        lUniMvp = GLES20.glGetUniformLocation(lineProgram, "uMvp")
        lUniColor = GLES20.glGetUniformLocation(lineProgram, "uColor")
    }

    private fun linkProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }
}
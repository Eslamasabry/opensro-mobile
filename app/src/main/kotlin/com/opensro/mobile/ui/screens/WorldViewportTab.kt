package com.opensro.mobile.ui.screens

import android.opengl.GLSurfaceView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.opensro.core.bot.BotRuntimeState
import com.opensro.core.nav.NavRepository
import com.opensro.core.nav.WorldDataCatalog
import com.opensro.core.protocol.WorldPoint
import com.opensro.core.world.EntityKind
import com.opensro.core.world.MonsterRarity
import com.opensro.core.world.WorldCoordinateMath
import com.opensro.core.world.WorldState
import com.opensro.mobile.ui.theme.SroColors
import com.opensro.mobile.ui.world3d.OpenSroGlRenderer
import com.opensro.mobile.ui.world3d.ProjectedEntityLabel
import com.opensro.mobile.ui.world3d.TerrainMeshBuilder
import com.opensro.mobile.ui.world3d.TerrainMeshData
import com.opensro.mobile.ui.world3d.WorldCameraState
import com.opensro.mobile.ui.world3d.WorldProjectionMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun WorldViewportTab(
    worldState: WorldState,
    botState: BotRuntimeState,
    catalog: WorldDataCatalog,
    navRepository: NavRepository,
    onSelectEntity: (Long?) -> Unit,
    onAttackEntity: (Long) -> Unit,
    onWalkToPoint: (WorldPoint) -> Unit,
    onSetHuntCenterHere: () -> Unit,
    onFarmHere: (String) -> Unit,
    onToggleIncludeMonster: (String) -> Unit,
    onToggleExcludeMonster: (String) -> Unit,
) {
    val renderer = remember { OpenSroGlRenderer() }
    var glSurfaceView by remember { mutableStateOf<GLSurfaceView?>(null) }
    var terrainMesh by remember { mutableStateOf<TerrainMeshData?>(null) }
    var lastTerrainKey by remember { mutableStateOf<Triple<Boolean, Double, Double>?>(null) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val snapshot by renderer.viewportSnapshot.collectAsState()
    val liveCamera by renderer.liveCamera.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(worldState.inWorld) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(200L)
        }
    }

    val playerPoint = worldState.local.currentPoint(nowMs)
    val nearestTown = remember(playerPoint.regionId, playerPoint.x.toInt() / 20, playerPoint.z.toInt() / 20) {
        catalog.nearestTown(playerPoint)
    }

    // Rebuild local 3D elevation mesh asynchronously when entering area or walking >35m
    val isDungeon = WorldCoordinateMath.isDungeon(playerPoint.regionId)
    val curWx = WorldCoordinateMath.toWorldX(playerPoint.regionId, playerPoint.x)
    val curWz = WorldCoordinateMath.toWorldZ(playerPoint.regionId, playerPoint.z)
    LaunchedEffect(isDungeon, (curWx / 150.0).toInt(), (curWz / 150.0).toInt()) {
        val prev = lastTerrainKey
        val movedUnits = if (prev != null && prev.first == isDungeon) {
            hypot(curWx - prev.second, curWz - prev.third)
        } else {
            Double.POSITIVE_INFINITY
        }
        if (terrainMesh == null || movedUnits > 350.0) {
            val built = withContext(Dispatchers.Default) {
                val area = if (isDungeon) null else catalog.areaFor(playerPoint)
                val graph = area?.let { navRepository.getGraph(it) }
                TerrainMeshBuilder.buildLocalTerrain(
                    graph = graph,
                    centerWx = curWx,
                    centerWz = curWz,
                    fallbackWorldY = playerPoint.y,
                    halfExtentMeters = 120f,
                    gridCells = 28,
                )
            }
            terrainMesh = built
            lastTerrainKey = Triple(isDungeon, curWx, curWz)
        }
    }

    SideEffect {
        renderer.updateScene(worldState, botState, terrainMesh)
    }

    DisposableEffect(lifecycleOwner, glSurfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val selectedEntity = worldState.local.selectedTargetGid?.let { worldState.entities[it] }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A1016))) {
        // Unified OpenGL ES 3D/2D Viewport + Multi-Touch Gesture Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { viewportSize = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        var totalMoved = 0.0
                        var multiTouch = false
                        var prevSpan = 0.0

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                multiTouch = true
                                val p0 = pressed[0].position
                                val p1 = pressed[1].position
                                val span = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble())
                                if (prevSpan > 12.0 && span > 12.0) {
                                    renderer.zoomBy((span / prevSpan).toFloat())
                                }
                                prevSpan = span
                                pressed.forEach { it.consume() }
                            } else {
                                prevSpan = 0.0
                                val p = pressed[0]
                                val delta = p.position - p.previousPosition
                                val stepDist = hypot(delta.x.toDouble(), delta.y.toDouble())
                                totalMoved += stepDist
                                if (!multiTouch && totalMoved > 12.0 && stepDist > 0.0) {
                                    renderer.orbitBy(-delta.x * 0.28f, delta.y * 0.26f)
                                    p.consume()
                                }
                            }
                        }

                        if (!multiTouch && totalMoved <= 12.0) {
                            val snap = renderer.viewportSnapshot.value
                            if (snap != null) {
                                val hit = snap.labels
                                    .map { it to hypot((it.screenX - downPos.x).toDouble(), (it.screenY - downPos.y).toDouble()) }
                                    .filter { it.second <= 58.0 }
                                    .minByOrNull { it.second }
                                if (hit != null) {
                                    onSelectEntity(hit.first.gid)
                                } else {
                                    val ground = WorldProjectionMath.unprojectToGroundPlane(
                                        tapX = downPos.x,
                                        tapY = downPos.y,
                                        invVpMatrix = snap.invVpMatrix,
                                        width = snap.width,
                                        height = snap.height,
                                        planeY = 0f,
                                    )
                                    if (ground != null) {
                                        val dxUnits = ground.first * 10.0
                                        val dzUnits = -ground.second * 10.0
                                        val pt = snap.playerPoint
                                        val dest = if (WorldCoordinateMath.isDungeon(pt.regionId)) {
                                            pt.copy(
                                                x = (pt.x + dxUnits).toFloat(),
                                                z = (pt.z + dzUnits).toFloat(),
                                            )
                                        } else {
                                            val wx = WorldCoordinateMath.toWorldX(pt.regionId, pt.x) + dxUnits
                                            val wz = WorldCoordinateMath.toWorldZ(pt.regionId, pt.z) + dzUnits
                                            WorldCoordinateMath.toWorldPoint(wx, wz, pt.y)
                                        }
                                        onWalkToPoint(dest)
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glSurfaceView = this
                    }
                },
            )

            // Floating projected 3D nameplates & mini HP bars
            val snap = snapshot
            if (snap != null && viewportSize.width > 0) {
                EntityNameplatesOverlay(
                    labels = snap.labels,
                    viewportSize = viewportSize,
                )
            }
        }

        // Top-left Location & Set Spot Pill
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(
                modifier = Modifier
                    .background(Color(0xBB0E141B), RoundedCornerShape(10.dp))
                    .border(1.dp, SroColors.Border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = nearestTown?.let { "${it.first.name} (${it.second.toInt()}m)" } ?: "Dungeon / Instance",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = SroColors.Gold,
                )
                Text(
                    text = "R:${playerPoint.regionId} • X:${playerPoint.x.toInt()} Z:${playerPoint.z.toInt()} • ${worldState.entities.size} objs",
                    style = MaterialTheme.typography.labelSmall,
                    color = SroColors.TextSecondary,
                )
            }
            OutlinedButton(
                onClick = onSetHuntCenterHere,
                border = BorderStroke(1.dp, SroColors.Gold.copy(alpha = 0.75f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xCC0E141B)),
            ) {
                Text("Set Spot", style = MaterialTheme.typography.labelMedium, color = SroColors.Gold)
            }
        }

        // Merged Top-Right 2D Mini-Radar (visible whenever in 3D/ISO, fades out when fully 2D; tap to snap to 2D)
        if (!liveCamera.isTopDown2D) {
            MiniRadarOverlay(
                worldState = worldState,
                botState = botState,
                playerPoint = playerPoint,
                nowMs = nowMs,
                onTapMiniRadar = { renderer.animateCameraTo(WorldCameraState.PRESET_2D) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            )
        }

        // Bottom Controls Stack: Camera Preset Pills + Selected Entity Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val modeIdx = when {
                        liveCamera.pitchDeg >= 80f -> 2
                        liveCamera.pitchDeg >= 55f -> 1
                        else -> 0
                    }
                    listOf(
                        Triple(0, "3D", WorldCameraState.PRESET_3D),
                        Triple(1, "ISO", WorldCameraState.PRESET_ISO),
                        Triple(2, "2D", WorldCameraState.PRESET_2D),
                    ).forEach { (idx, label, preset) ->
                        FilterChip(
                            selected = modeIdx == idx,
                            onClick = { renderer.animateCameraTo(preset) },
                            label = { Text(label, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xCC0E141B),
                                selectedContainerColor = SroColors.Gold.copy(alpha = 0.88f),
                                selectedLabelColor = SroColors.Background,
                                labelColor = SroColors.TextPrimary,
                            ),
                        )
                    }
                    if (abs(liveCamera.yawDeg) > 6f) {
                        FilterChip(
                            selected = false,
                            onClick = { renderer.resetNorth() },
                            label = { Text("N", color = SroColors.Azure, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = Color(0xCC0E141B)),
                        )
                    }
                }

                Text(
                    text = "Drag tilt • Tap walk",
                    style = MaterialTheme.typography.labelSmall,
                    color = SroColors.TextSecondary,
                    modifier = Modifier
                        .background(Color(0xAA0E141B), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }

            if (selectedEntity != null) {
                val isMonster = selectedEntity.kind == EntityKind.MONSTER
                val isOnly = botState.config.monsterFilter.includeNames.any { it.equals(selectedEntity.name, ignoreCase = true) }
                val isSkip = botState.config.monsterFilter.excludeNames.any { it.equals(selectedEntity.name, ignoreCase = true) }
                val dist = WorldCoordinateMath.toMeters(
                    WorldCoordinateMath.planarDistance(playerPoint, selectedEntity.currentPoint(nowMs)),
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = SroColors.Surface.copy(alpha = 0.94f)),
                    border = BorderStroke(1.dp, SroColors.Gold.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = buildString {
                                    append(selectedEntity.name)
                                    if (selectedEntity.level > 0) append(" (Lv.${selectedEntity.level})")
                                },
                                fontWeight = FontWeight.Bold,
                                color = SroColors.TextPrimary,
                            )
                            Text(
                                text = "${selectedEntity.kind.name} • ${selectedEntity.rarity.label} • ${dist.toInt()}m • HP ${selectedEntity.hp}/${selectedEntity.maxHp}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SroColors.TextSecondary,
                            )
                        }
                        if (isMonster) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Button(
                                    onClick = { onAttackEntity(selectedEntity.gid) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SroColors.Crimson),
                                ) {
                                    Text("Attack")
                                }
                                Button(
                                    onClick = { onFarmHere(selectedEntity.name) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SroColors.Emerald),
                                ) {
                                    Text("Farm Here")
                                }
                                OutlinedButton(onClick = { onToggleIncludeMonster(selectedEntity.name) }) {
                                    Text(
                                        text = if (isOnly) "Only ✓" else "Only",
                                        color = if (isOnly) SroColors.Gold else SroColors.TextPrimary,
                                    )
                                }
                                OutlinedButton(onClick = { onToggleExcludeMonster(selectedEntity.name) }) {
                                    Text(
                                        text = if (isSkip) "Skip ✓" else "Skip",
                                        color = if (isSkip) SroColors.Crimson else SroColors.TextPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntityNameplatesOverlay(
    labels: List<ProjectedEntityLabel>,
    viewportSize: IntSize,
) {
    val density = LocalDensity.current
    val halfLabelPx = with(density) { 48.dp.toPx() }
    val heightPx = with(density) { 20.dp.toPx() }

    val prioritized = remember(labels) {
        labels
            .filter {
                it.isSelected ||
                    (it.alive && (it.kind == EntityKind.MONSTER || it.kind == EntityKind.NPC || it.kind == EntityKind.TELEPORT))
            }
            .sortedWith(
                compareByDescending<ProjectedEntityLabel> { it.isSelected }
                    .thenBy { it.kind == EntityKind.MONSTER } // show NPCs & Teleports first, then closest monsters
                    .thenBy { it.distMeters },
            )
            .take(14)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        for (lbl in prioritized) {
            if (lbl.screenX < -20f || lbl.screenX > viewportSize.width + 20f) continue
            if (lbl.screenY < 20f || lbl.screenY > viewportSize.height - 20f) continue

            val borderColor = when {
                lbl.isSelected -> Color.White
                lbl.isOnly -> SroColors.Gold
                lbl.kind == EntityKind.TELEPORT -> SroColors.Violet
                lbl.kind == EntityKind.NPC -> SroColors.Teal
                lbl.rarity != MonsterRarity.NORMAL -> SroColors.Crimson
                else -> SroColors.Border
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (lbl.screenX - halfLabelPx).roundToInt(),
                            y = (lbl.screenY - heightPx).roundToInt(),
                        )
                    }
                    .widthIn(min = 56.dp, max = 112.dp)
                    .background(Color(0xB80E141B), RoundedCornerShape(6.dp))
                    .border(if (lbl.isSelected) 1.5.dp else 0.8.dp, borderColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (lbl.level > 0 && lbl.kind == EntityKind.MONSTER) "${lbl.name} (${lbl.level})" else lbl.name,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (lbl.isSkip) SroColors.TextSecondary else SroColors.TextPrimary,
                    fontWeight = if (lbl.isSelected) FontWeight.Bold else FontWeight.Medium,
                )
                if (lbl.kind == EntityKind.MONSTER && lbl.alive && lbl.hpFraction < 0.99f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color.Black),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(lbl.hpFraction)
                                .height(2.5.dp)
                                .background(SroColors.Crimson),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniRadarOverlay(
    worldState: WorldState,
    botState: BotRuntimeState,
    playerPoint: WorldPoint,
    nowMs: Long,
    onTapMiniRadar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rangeMeters = 120f
    Box(
        modifier = modifier
            .size(112.dp)
            .clip(CircleShape)
            .background(Color(0xCC0A1016))
            .border(1.5.dp, SroColors.Gold.copy(alpha = 0.65f), CircleShape)
            .clickable(onClick = onTapMiniRadar),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radiusPx = size.minDimension * 0.46f

            drawCircle(Color(0xFF1F2D3D), radius = radiusPx * 0.5f, center = Offset(cx, cy), style = Stroke(1f))
            drawCircle(Color(0xFF1F2D3D), radius = radiusPx, center = Offset(cx, cy), style = Stroke(1f))

            val huntCenter = botState.config.huntCenterPoint()
            if (huntCenter != null) {
                val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPoint, huntCenter)
                if (!dxUnits.isNaN() && !dzUnits.isNaN()) {
                    val hcx = (cx + ((dxUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                    val hcy = (cy - ((dzUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                    val hr = (botState.config.huntRadiusMeters / rangeMeters) * radiusPx
                    drawCircle(SroColors.Gold.copy(alpha = 0.55f), radius = hr, center = Offset(hcx, hcy), style = Stroke(1.5f))
                }
            }

            if (botState.activeRoutePreview.isNotEmpty()) {
                val path = Path().apply {
                    moveTo(cx, cy)
                    for (wp in botState.activeRoutePreview) {
                        val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPoint, wp)
                        if (dxUnits.isNaN() || dzUnits.isNaN()) break
                        val px = (cx + ((dxUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                        val py = (cy - ((dzUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                        lineTo(px, py)
                    }
                }
                drawPath(path, Color(0xFF4CC9F0), style = Stroke(2f))
            }

            for (entity in worldState.entities.values) {
                val p = entity.currentPoint(nowMs)
                val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPoint, p)
                if (dxUnits.isNaN() || dzUnits.isNaN()) continue
                val distM = hypot(dxUnits, dzUnits) / 10.0
                if (distM > rangeMeters) continue
                val px = (cx + ((dxUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                val py = (cy - ((dzUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                val color = when (entity.kind) {
                    EntityKind.MONSTER -> if (!entity.alive) Color(0xFF555E68) else SroColors.Emerald
                    EntityKind.GROUND_ITEM -> Color(0xFFFFD166)
                    EntityKind.NPC -> SroColors.Teal
                    EntityKind.TELEPORT -> SroColors.Violet
                    EntityKind.PLAYER -> SroColors.Azure
                    else -> Color(0xFFF6BD60)
                }
                if (entity.kind == EntityKind.NPC) {
                    drawRect(color, Offset(px - 2.5f, py - 2.5f), Size(5f, 5f))
                } else {
                    drawCircle(color, radius = if (entity.gid == worldState.local.selectedTargetGid) 4f else 2.6f, center = Offset(px, py))
                }
            }

            val tri = Path().apply {
                moveTo(cx, cy - 5.5f)
                lineTo(cx - 4.5f, cy + 4.5f)
                lineTo(cx + 4.5f, cy + 4.5f)
                close()
            }
            drawPath(tri, SroColors.Gold)
        }
        Text(
            text = "2D",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SroColors.Gold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 3.dp),
        )
    }
}
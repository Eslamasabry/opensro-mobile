package com.opensro.mobile.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.opensro.core.bot.BotRuntimeState
import com.opensro.core.nav.WorldDataCatalog
import com.opensro.core.protocol.WorldPoint
import com.opensro.core.world.EntityKind
import com.opensro.core.world.MonsterRarity
import com.opensro.core.world.WorldCoordinateMath
import com.opensro.core.world.WorldEntity
import com.opensro.core.world.WorldState
import com.opensro.mobile.ui.theme.SroColors
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.min

private data class ProjectedDot(
    val entity: WorldEntity,
    val px: Float,
    val py: Float,
    val distMeters: Double,
)

@Composable
fun RadarTab(
    worldState: WorldState,
    botState: BotRuntimeState,
    catalog: WorldDataCatalog,
    onSelectEntity: (Long?) -> Unit,
    onAttackEntity: (Long) -> Unit,
    onWalkToPoint: (WorldPoint) -> Unit,
    onSetHuntCenterHere: () -> Unit,
    onFarmHere: (String) -> Unit,
    onToggleIncludeMonster: (String) -> Unit,
    onToggleExcludeMonster: (String) -> Unit,
) {
    var rangeMeters by remember { mutableFloatStateOf(120f) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(worldState.inWorld) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(66L) // ~15 FPS smooth radar interpolation with minimal CPU/battery
        }
    }

    val playerPoint = worldState.local.currentPoint(nowMs)
    val nearestTown = remember(playerPoint.regionId, playerPoint.x.toInt() / 20, playerPoint.z.toInt() / 20) {
        catalog.nearestTown(playerPoint)
    }

    val projected = remember(worldState.entities, nowMs, rangeMeters, canvasSize) {
        if (canvasSize.width == 0 || canvasSize.height == 0) emptyList()
        else {
            val radiusPx = min(canvasSize.width, canvasSize.height) * 0.45f
            val cx = canvasSize.width / 2f
            val cy = canvasSize.height / 2f
            val list = ArrayList<ProjectedDot>(worldState.entities.size)
            for (entity in worldState.entities.values) {
                val p = entity.currentPoint(nowMs)
                val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPoint, p)
                if (dxUnits.isNaN() || dzUnits.isNaN()) continue
                val dxMeters = dxUnits / 10.0
                val dzMeters = dzUnits / 10.0
                val distMeters = hypot(dxMeters, dzMeters)
                if (distMeters > rangeMeters * 1.15) continue
                val px = (cx + (dxMeters / rangeMeters) * radiusPx).toFloat()
                // +Z is north in Silkroad world coordinates, so invert on screen Y
                val py = (cy - (dzMeters / rangeMeters) * radiusPx).toFloat()
                list += ProjectedDot(entity, px, py, distMeters)
            }
            list
        }
    }

    val selectedEntity = worldState.local.selectedTargetGid?.let { worldState.entities[it] }
    val huntCenter = botState.config.huntCenterPoint()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = nearestTown?.let { "${it.first.name} (${it.second.toInt()}m)" } ?: "Dungeon / Instance",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SroColors.Gold,
                )
                Text(
                    text = "Region ${playerPoint.regionId} • X:${playerPoint.x.toInt()} Z:${playerPoint.z.toInt()} • ${worldState.entities.size} objs",
                    style = MaterialTheme.typography.bodySmall,
                    color = SroColors.TextSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(60f to "60m", 120f to "120m", 200f to "200m").forEach { (r, label) ->
                    FilterChip(
                        selected = rangeMeters == r,
                        onClick = { rangeMeters = r },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SroColors.Gold.copy(alpha = 0.22f),
                            selectedLabelColor = SroColors.Gold,
                        ),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF0A1016), RoundedCornerShape(16.dp)),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(projected, playerPoint, rangeMeters, canvasSize) {
                        detectTapGestures { tap ->
                            val hit = projected
                                .map { it to hypot((it.px - tap.x).toDouble(), (it.py - tap.y).toDouble()) }
                                .filter { it.second <= 48.0 }
                                .minByOrNull { it.second }
                            if (hit != null) {
                                onSelectEntity(hit.first.entity.gid)
                            } else if (canvasSize.width > 0 && canvasSize.height > 0) {
                                val radiusPx = min(canvasSize.width, canvasSize.height) * 0.45f
                                if (radiusPx > 1f) {
                                    val cx = canvasSize.width / 2f
                                    val cy = canvasSize.height / 2f
                                    val dxMeters = ((tap.x - cx) / radiusPx) * rangeMeters
                                    val dzMeters = ((cy - tap.y) / radiusPx) * rangeMeters
                                    val dxUnits = dxMeters * 10.0
                                    val dzUnits = dzMeters * 10.0
                                    val dest = if (WorldCoordinateMath.isDungeon(playerPoint.regionId)) {
                                        playerPoint.copy(
                                            x = (playerPoint.x + dxUnits).toFloat(),
                                            z = (playerPoint.z + dzUnits).toFloat(),
                                        )
                                    } else {
                                        val wx = WorldCoordinateMath.toWorldX(playerPoint.regionId, playerPoint.x) + dxUnits
                                        val wz = WorldCoordinateMath.toWorldZ(playerPoint.regionId, playerPoint.z) + dzUnits
                                        WorldCoordinateMath.toWorldPoint(wx, wz, playerPoint.y)
                                    }
                                    onWalkToPoint(dest)
                                }
                            }
                        }
                    },
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radiusPx = min(size.width, size.height) * 0.45f

                // Concentric range rings
                val ringColor = Color(0xFF1F2D3D)
                listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                    drawCircle(
                        color = ringColor,
                        radius = radiusPx * frac,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.5f),
                    )
                }
                drawLine(ringColor, Offset(cx - radiusPx, cy), Offset(cx + radiusPx, cy), strokeWidth = 1f)
                drawLine(ringColor, Offset(cx, cy - radiusPx), Offset(cx, cy + radiusPx), strokeWidth = 1f)

                // Saved hunt circle overlay
                if (huntCenter != null) {
                    val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPoint, huntCenter)
                    if (!dxUnits.isNaN() && !dzUnits.isNaN()) {
                        val hcx = (cx + ((dxUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                        val hcy = (cy - ((dzUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                        val hRadiusPx = (botState.config.huntRadiusMeters / rangeMeters) * radiusPx
                        drawCircle(
                            color = SroColors.Gold.copy(alpha = 0.08f),
                            radius = hRadiusPx,
                            center = Offset(hcx, hcy),
                        )
                        drawCircle(
                            color = SroColors.Gold.copy(alpha = 0.6f),
                            radius = hRadiusPx,
                            center = Offset(hcx, hcy),
                            style = Stroke(
                                width = 2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                            ),
                        )
                    }
                }

                // Planned walking route preview polyline (cyan)
                val route = botState.activeRoutePreview
                if (route.isNotEmpty()) {
                    val routePath = Path().apply {
                        moveTo(cx, cy)
                        for (wp in route) {
                            val (dxUnits, dzUnits) = WorldCoordinateMath.worldDelta(playerPoint, wp)
                            if (dxUnits.isNaN() || dzUnits.isNaN()) break
                            val wx = (cx + ((dxUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                            val wy = (cy - ((dzUnits / 10.0) / rangeMeters) * radiusPx).toFloat()
                            lineTo(wx, wy)
                        }
                    }
                    drawPath(
                        path = routePath,
                        color = Color(0xFF4CC9F0),
                        style = Stroke(
                            width = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        ),
                    )
                }

                val filter = botState.config.monsterFilter
                for (dot in projected) {
                    val e = dot.entity
                    val center = Offset(dot.px, dot.py)
                    val isSelected = e.gid == worldState.local.selectedTargetGid

                    when (e.kind) {
                        EntityKind.MONSTER -> {
                            val included = !filter.includeNames.isEmpty() && filter.matches(e.name, e.level)
                            val excluded = filter.excludeNames.any { it.equals(e.name, ignoreCase = true) }
                            val baseColor = when {
                                !e.alive -> Color(0xFF555E68)
                                e.level <= worldState.local.level - 5 -> SroColors.Emerald
                                e.level >= worldState.local.level + 4 -> SroColors.Crimson
                                else -> SroColors.Gold
                            }
                            val alpha = if (excluded) 0.30f else 1f
                            val radius = when (e.rarity) {
                                MonsterRarity.CHAMPION, MonsterRarity.PARTY_CHAMPION -> 10f
                                MonsterRarity.GIANT, MonsterRarity.PARTY_GIANT, MonsterRarity.UNIQUE, MonsterRarity.TITAN -> 13f
                                else -> 7.5f
                            }
                            if (included) {
                                drawCircle(SroColors.Gold.copy(alpha = 0.45f), radius = radius + 6f, center = center, style = Stroke(2.5f))
                            }
                            drawCircle(baseColor.copy(alpha = alpha), radius = radius, center = center)
                            if (e.alive && e.maxHp > 0 && e.hp < e.maxHp) {
                                val barW = 24f
                                val barH = 4f
                                drawRect(Color.Black.copy(alpha = 0.6f), Offset(dot.px - barW / 2, dot.py - radius - 8f), Size(barW, barH))
                                drawRect(SroColors.Crimson, Offset(dot.px - barW / 2, dot.py - radius - 8f), Size(barW * e.hpFraction, barH))
                            }
                        }
                        EntityKind.GROUND_ITEM -> {
                            val color = if (e.goldAmount > 0L) Color(0xFFFFD166) else Color(0xFF64DFDF)
                            drawCircle(color, radius = 5.5f, center = center)
                        }
                        EntityKind.NPC -> {
                            drawRect(SroColors.Teal, topLeft = Offset(dot.px - 6f, dot.py - 6f), size = Size(12f, 12f))
                        }
                        EntityKind.TELEPORT -> {
                            drawCircle(SroColors.Violet, radius = 10f, center = center, style = Stroke(3f))
                        }
                        EntityKind.PLAYER -> {
                            drawCircle(SroColors.Azure, radius = 7f, center = center)
                        }
                        EntityKind.COS -> {
                            drawCircle(Color(0xFFF6BD60), radius = 6f, center = center)
                        }
                        else -> Unit
                    }

                    if (isSelected) {
                        drawCircle(Color.White, radius = 16f, center = center, style = Stroke(2.5f))
                    }
                }

                // Local player center marker
                val tri = Path().apply {
                    moveTo(cx, cy - 11f)
                    lineTo(cx - 8f, cy + 8f)
                    lineTo(cx + 8f, cy + 8f)
                    close()
                }
                drawPath(tri, color = SroColors.Gold)
                drawCircle(Color.White, radius = 12f, center = Offset(cx, cy), style = Stroke(1.5f))
            }

            // Legend Pill
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Color(0xAA0E141B), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("▲ You", style = MaterialTheme.typography.labelSmall, color = SroColors.Gold)
                Text("● Mobs", style = MaterialTheme.typography.labelSmall, color = SroColors.Emerald)
                Text("● Loot", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFD166))
                Text("■ NPC", style = MaterialTheme.typography.labelSmall, color = SroColors.Teal)
            }

            // Top-right quick Set Spot pill
            OutlinedButton(
                onClick = onSetHuntCenterHere,
                border = BorderStroke(1.dp, SroColors.Gold.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                Text("Set Spot", style = MaterialTheme.typography.labelMedium, color = SroColors.Gold)
            }

            // Tap empty space hint bottom-left
            Text(
                text = "Tap empty space to walk",
                style = MaterialTheme.typography.labelSmall,
                color = SroColors.TextSecondary.copy(alpha = 0.75f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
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
                colors = CardDefaults.cardColors(containerColor = SroColors.Surface),
                border = BorderStroke(1.dp, SroColors.Gold.copy(alpha = 0.5f)),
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
package com.opensro.core.world

import com.opensro.core.protocol.DecodedEntity
import com.opensro.core.protocol.DecodedVitals
import com.opensro.core.protocol.ProtocolEvent
import com.opensro.core.protocol.TransportPhase
import com.opensro.core.protocol.WorldPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.LinkedHashMap

class WorldStateStore {
    private val _state = MutableStateFlow(WorldState())
    val state: StateFlow<WorldState> = _state.asStateFlow()

    suspend fun collectFrom(events: Flow<ProtocolEvent>) {
        events.collect { event ->
            applyEvent(event, System.currentTimeMillis())
        }
    }

    fun applyEvent(event: ProtocolEvent, nowMs: Long = System.currentTimeMillis()) {
        _state.update { current -> reduce(current, event, nowMs) }
    }

    fun selectTarget(gid: Long?) {
        _state.update { it.copy(local = it.local.copy(selectedTargetGid = gid)) }
    }

    fun appendLog(level: String, message: String, nowMs: Long = System.currentTimeMillis()) {
        _state.update { cur ->
            val updated = (cur.logs + LogEntry(nowMs, level, message)).takeLast(MAX_LOGS)
            cur.copy(logs = updated)
        }
    }

    fun reset(phaseDetail: String = "Signed out") {
        _state.value = WorldState(phaseDetail = phaseDetail)
    }

    fun nearbyMonstersGrouped(nowMs: Long = System.currentTimeMillis()): List<NearbyMonsterSummary> {
        val snap = _state.value
        val me = snap.local.currentPoint(nowMs)
        val byName = LinkedHashMap<String, MutableList<Pair<WorldEntity, Double>>>()

        for (entity in snap.entities.values) {
            if (entity.kind != EntityKind.MONSTER || !entity.alive) continue
            val pos = entity.currentPoint(nowMs)
            val distUnits = WorldCoordinateMath.planarDistance(me, pos)
            val distMeters = WorldCoordinateMath.toMeters(distUnits)
            byName.getOrPut(entity.name) { mutableListOf() }.add(entity to distMeters)
        }

        return byName.entries.map { (name, list) ->
            val closest = list.minBy { it.second }
            NearbyMonsterSummary(
                name = name,
                refObjId = closest.first.refObjId,
                level = closest.first.level,
                count = list.size,
                minDistanceMeters = closest.second,
                closestGid = closest.first.gid,
            )
        }.sortedBy { it.minDistanceMeters }
    }

    private fun reduce(cur: WorldState, event: ProtocolEvent, nowMs: Long): WorldState {
        return when (event) {
            is ProtocolEvent.PhaseChanged -> {
                val diag = if (event.phase == TransportPhase.IN_WORLD && cur.diagnostics.connectedSinceMs == 0L) {
                    cur.diagnostics.copy(connectedSinceMs = nowMs)
                } else if (event.phase == TransportPhase.DISCONNECTED) {
                    cur.diagnostics.copy(connectedSinceMs = 0L)
                } else {
                    cur.diagnostics
                }
                cur.copy(
                    phase = event.phase,
                    phaseDetail = event.detail,
                    diagnostics = diag,
                )
            }
            is ProtocolEvent.BootstrapLoaded -> {
                val b = event.bootstrap
                val skills = b.learnedSkillIds.map { id ->
                    val meta = b.skillsCatalog[id]
                    LearnedSkillEntry(
                        id = id,
                        group = meta?.group ?: 0,
                        level = meta?.level ?: 1,
                        name = meta?.name?.takeIf { it.isNotBlank() } ?: "Skill#$id",
                        cooldownMs = meta?.cooldownMs ?: 0,
                        mpCost = meta?.mp ?: 0,
                        targetRequired = meta?.targetRequired ?: false,
                        passive = meta?.passive ?: false,
                        basicAttack = meta?.basicAttack ?: false,
                    )
                }.sortedBy { it.name }

                val items = b.items.map {
                    InventoryEntry(
                        slot = it.slot,
                        refObjId = it.refObjId,
                        typeFlags = it.typeFlags,
                        name = it.name,
                        codename = it.codename,
                        quantity = it.quantity,
                        plus = it.plus,
                        durability = it.durability,
                        summonState = it.summonState,
                        summonName = it.summonName,
                    )
                }.sortedBy { it.slot }

                val initialGold = cur.diagnostics.initialGold ?: b.gold
                cur.copy(
                    local = cur.local.copy(
                        name = b.characterName,
                        level = b.level,
                        maxLevel = b.maxLevel,
                        hp = b.hp,
                        maxHp = b.maxHp,
                        mp = b.mp,
                        maxMp = b.maxMp,
                        gold = b.gold,
                        experience = b.experience,
                        skillPoints = b.skillPoints,
                        statPoints = b.statPoints,
                        berserkGauge = b.berserkGauge,
                        walkSpeed = b.walkSpeed,
                        runSpeed = b.runSpeed,
                        point = b.startPoint,
                        alive = b.hp > 0,
                        motion = null,
                    ),
                    entities = emptyMap(),
                    inventory = items,
                    inventoryCapacity = b.inventorySlotCount,
                    equipmentCount = b.equipmentSlotCount,
                    skills = skills,
                    diagnostics = cur.diagnostics.copy(
                        initialGold = initialGold,
                        sessionGoldDelta = b.gold - initialGold,
                    ),
                )
            }
            is ProtocolEvent.LocalLatched -> {
                cur.copy(local = cur.local.copy(gid = event.gid))
            }
            is ProtocolEvent.WorldReset -> {
                val baseEntities = if (event.keepPlayer) emptyMap<Long, WorldEntity>() else emptyMap()
                cur.copy(
                    entities = baseEntities,
                    local = cur.local.copy(selectedTargetGid = null, motion = null),
                )
            }
            is ProtocolEvent.EntitySpawned -> {
                val mapped = mapDecodedEntity(event.entity, nowMs)
                cur.copy(entities = cur.entities + (mapped.gid to mapped))
            }
            is ProtocolEvent.EntitiesBatch -> {
                val next = cur.entities.toMutableMap()
                for (gid in event.despawns) next.remove(gid)
                for (raw in event.spawns) {
                    val mapped = mapDecodedEntity(raw, nowMs)
                    next[mapped.gid] = mapped
                }
                val selected = cur.local.selectedTargetGid?.takeIf { next.containsKey(it) }
                cur.copy(
                    entities = next,
                    local = cur.local.copy(selectedTargetGid = selected),
                )
            }
            is ProtocolEvent.EntityDespawned -> {
                val next = cur.entities - event.gid
                val selected = if (cur.local.selectedTargetGid == event.gid) null else cur.local.selectedTargetGid
                cur.copy(entities = next, local = cur.local.copy(selectedTargetGid = selected))
            }
            is ProtocolEvent.VitalsChanged -> applyVitals(cur, event.vitals)
            is ProtocolEvent.StateRefreshed -> applyStateRefresh(cur, event.gid, event.channel, event.value, nowMs)
            is ProtocolEvent.MovementUpdated -> applyMovement(cur, event, nowMs)
            is ProtocolEvent.PositionCorrected -> applyPositionCorrection(cur, event.gid, event.point, event.hardReset, nowMs)
            is ProtocolEvent.SpeedUpdated -> applySpeed(cur, event.gid, event.walkSpeed, event.runSpeed)
            is ProtocolEvent.PointsUpdated -> {
                val nextGold = event.gold ?: cur.local.gold
                val baseGold = cur.diagnostics.initialGold ?: nextGold
                cur.copy(
                    local = cur.local.copy(
                        gold = nextGold,
                        skillPoints = event.skillPoints ?: cur.local.skillPoints,
                        statPoints = event.statPoints ?: cur.local.statPoints,
                    ),
                    diagnostics = cur.diagnostics.copy(
                        initialGold = baseGold,
                        sessionGoldDelta = nextGold - baseGold,
                    ),
                )
            }
            is ProtocolEvent.LevelUp -> {
                if (event.gid == cur.local.gid && event.gid != 0L) {
                    cur.copy(
                        local = cur.local.copy(level = (cur.local.level + 1).coerceAtMost(cur.local.maxLevel)),
                        logs = (cur.logs + LogEntry(nowMs, "INFO", "${cur.local.name} leveled up!")).takeLast(MAX_LOGS),
                    )
                } else {
                    cur
                }
            }
            is ProtocolEvent.ChatReceived -> {
                val resolvedSender = event.sender.ifBlank {
                    val gid = event.senderGid
                    when {
                        gid == null -> "System"
                        gid == cur.local.gid -> cur.local.name
                        else -> cur.entities[gid]?.name ?: "Player#$gid"
                    }
                }
                val entry = ChatEntry(nowMs, event.channel, resolvedSender, event.text)
                cur.copy(chat = (cur.chat + entry).takeLast(MAX_CHAT))
            }
            is ProtocolEvent.CosRecordCreated -> cur
            is ProtocolEvent.PingMeasured -> cur.copy(
                diagnostics = cur.diagnostics.copy(lastPingMs = event.rttMs),
            )
            is ProtocolEvent.FrameObserved -> cur.copy(
                diagnostics = cur.diagnostics.copy(
                    framesReceived = cur.diagnostics.framesReceived + 1,
                    streamPosition = event.streamPosition,
                ),
            )
            is ProtocolEvent.Warning -> cur.copy(
                logs = (cur.logs + LogEntry(nowMs, "WARN", event.message)).takeLast(MAX_LOGS),
                diagnostics = cur.diagnostics.copy(decodeWarnings = cur.diagnostics.decodeWarnings + 1),
            )
            is ProtocolEvent.Disconnected -> cur.copy(
                phase = TransportPhase.DISCONNECTED,
                phaseDetail = event.reason,
                logs = (cur.logs + LogEntry(nowMs, "NET", "Disconnected: ${event.reason}")).takeLast(MAX_LOGS),
            )
        }
    }

    private fun mapDecodedEntity(raw: DecodedEntity, nowMs: Long): WorldEntity {
        val kind = EntityKind.fromWire(raw.kind)
        val rarity = MonsterRarity.fromCode(raw.rarity)
        val alive = raw.lifeState != 2
        val speed = if (raw.movementMode == 0) raw.walkSpeed else raw.runSpeed
        val motion = raw.movingDestination?.let { dest ->
            ActiveMotion(
                from = raw.point,
                to = dest,
                speedPerSec = speed,
                startedAtMs = nowMs,
            )
        }
        return WorldEntity(
            gid = raw.gid,
            refObjId = raw.refObjId,
            kind = kind,
            name = raw.name,
            level = raw.level,
            hp = raw.maxHp,
            maxHp = raw.maxHp,
            point = raw.point,
            walkSpeed = raw.walkSpeed,
            runSpeed = raw.runSpeed,
            alive = alive,
            movementMode = raw.movementMode,
            statusByte = raw.statusByte,
            rarity = rarity,
            ownerName = raw.ownerName,
            ownerGid = raw.ownerGid,
            goldAmount = raw.goldAmount,
            typeFlags = raw.typeFlags,
            motion = motion,
        )
    }

    private fun applyVitals(cur: WorldState, v: DecodedVitals): WorldState {
        if (v.gid == cur.local.gid && cur.local.gid != 0L) {
            return cur.copy(
                local = cur.local.copy(
                    hp = v.hp ?: cur.local.hp,
                    mp = v.mp ?: cur.local.mp,
                    maxHp = maxOf(cur.local.maxHp, v.hp ?: 0L),
                    maxMp = maxOf(cur.local.maxMp, v.mp ?: 0L),
                    abnormal = v.abnormal ?: cur.local.abnormal,
                ),
            )
        }
        val entity = cur.entities[v.gid] ?: return cur
        val newHp = v.hp ?: entity.hp
        val updated = entity.copy(
            hp = newHp,
            maxHp = maxOf(entity.maxHp, newHp),
            alive = if (v.hp != null && v.hp == 0L) false else entity.alive,
        )
        return cur.copy(entities = cur.entities + (entity.gid to updated))
    }

    private fun applyStateRefresh(cur: WorldState, gid: Long, channel: Int, value: Int, nowMs: Long): WorldState {
        if (gid == cur.local.gid && cur.local.gid != 0L) {
            return when (channel) {
                0 -> cur.copy(
                    local = cur.local.copy(
                        alive = value != 2,
                        point = cur.local.currentPoint(nowMs),
                        motion = if (value == 2) null else cur.local.motion,
                    ),
                )
                1 -> cur.copy(local = cur.local.copy(movementMode = value))
                else -> cur
            }
        }
        val entity = cur.entities[gid] ?: return cur
        return when (channel) {
            0 -> {
                val nowAlive = value != 2
                val killedMonster = entity.alive && !nowAlive && entity.kind == EntityKind.MONSTER
                val updated = entity.copy(
                    alive = nowAlive,
                    point = entity.currentPoint(nowMs),
                    motion = if (!nowAlive) null else entity.motion,
                )
                cur.copy(
                    entities = cur.entities + (gid to updated),
                    diagnostics = if (killedMonster) {
                        cur.diagnostics.copy(kills = cur.diagnostics.kills + 1)
                    } else {
                        cur.diagnostics
                    },
                )
            }
            1 -> cur.copy(entities = cur.entities + (gid to entity.copy(movementMode = value)))
            else -> cur
        }
    }

    private fun applyMovement(cur: WorldState, event: ProtocolEvent.MovementUpdated, nowMs: Long): WorldState {
        val mv = event.movement
        if (mv.gid == cur.local.gid && cur.local.gid != 0L) {
            if (mv.kind == "keep") return cur
            val start = mv.from ?: cur.local.currentPoint(nowMs)
            val speed = if (cur.local.movementMode == 0) cur.local.walkSpeed else cur.local.runSpeed
            return cur.copy(
                local = cur.local.copy(
                    point = start,
                    motion = ActiveMotion(
                        from = start,
                        to = mv.to,
                        speedPerSec = speed,
                        startedAtMs = nowMs,
                        directionHeading = mv.heading,
                    ),
                ),
            )
        }
        val entity = cur.entities[mv.gid] ?: return cur
        if (mv.kind == "keep") return cur
        val start = mv.from ?: entity.currentPoint(nowMs)
        val speed = if (entity.movementMode == 0) entity.walkSpeed else entity.runSpeed
        val updated = entity.copy(
            point = start,
            motion = ActiveMotion(
                from = start,
                to = mv.to,
                speedPerSec = speed,
                startedAtMs = nowMs,
                directionHeading = mv.heading,
            ),
        )
        return cur.copy(entities = cur.entities + (entity.gid to updated))
    }

    private fun applyPositionCorrection(
        cur: WorldState,
        gid: Long,
        point: WorldPoint,
        hardReset: Boolean,
        nowMs: Long,
    ): WorldState {
        if (gid == cur.local.gid && cur.local.gid != 0L) {
            return cur.copy(
                local = cur.local.copy(
                    point = point,
                    motion = if (hardReset) null else cur.local.motion,
                ),
            )
        }
        val entity = cur.entities[gid] ?: return cur
        val updated = entity.copy(
            point = point,
            motion = if (hardReset) null else entity.motion?.copy(from = point, startedAtMs = nowMs),
        )
        return cur.copy(entities = cur.entities + (gid to updated))
    }

    private fun applySpeed(cur: WorldState, gid: Long, walk: Float, run: Float): WorldState {
        if (gid == cur.local.gid && cur.local.gid != 0L) {
            return cur.copy(local = cur.local.copy(walkSpeed = walk, runSpeed = run))
        }
        val entity = cur.entities[gid] ?: return cur
        return cur.copy(entities = cur.entities + (gid to entity.copy(walkSpeed = walk, runSpeed = run)))
    }

    companion object {
        private const val MAX_CHAT = 150
        private const val MAX_LOGS = 200
    }
}

package com.opensro.core.world

import com.opensro.core.protocol.DecodedBootstrap
import com.opensro.core.protocol.DecodedEntity
import com.opensro.core.protocol.DecodedMovement
import com.opensro.core.protocol.DecodedVitals
import com.opensro.core.protocol.ProtocolEvent
import com.opensro.core.protocol.WorldPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorldStateStoreTest {
    @Test
    fun `coordinate math computes exact cross-sector distances and meters`() {
        val a = WorldPoint(regionId = 25000, x = 1900f, y = 0f, z = 1000f)
        // Next sector right in X (25001 = 25000 + 1): local x=20 is 40 units away
        val b = WorldPoint(regionId = 25001, x = 20f, y = 0f, z = 1000f)
        val distUnits = WorldCoordinateMath.planarDistance(a, b)
        assertEquals(40.0, distUnits, 0.001)
        assertEquals(4.0, WorldCoordinateMath.toMeters(distUnits), 0.001)

        // Dungeon vs outdoor returns infinity
        val dungeon = WorldPoint(regionId = 0x8001, x = 100f, y = 0f, z = 100f)
        assertTrue(WorldCoordinateMath.planarDistance(a, dungeon).isInfinite())
    }

    @Test
    fun `store tracks bootstrap, nearby monsters, vitals, death kills, and gold gain`() {
        val store = WorldStateStore()
        val bootstrap = DecodedBootstrap(
            characterName = "FarmKing",
            localModelRef = 1907,
            startPoint = WorldPoint(25000, 969f, 0f, 1369f),
            walkSpeed = 20f,
            runSpeed = 60f,
            level = 42,
            maxLevel = 110,
            hp = 2000,
            mp = 1500,
            maxHp = 2200,
            maxMp = 1600,
            gold = 50_000L,
            experience = "100",
            skillPoints = 4000L,
            statPoints = 3,
            berserkGauge = 1,
            inventorySlotCount = 45,
            equipmentSlotCount = 13,
            learnedSkillIds = emptyList(),
            skillsCatalog = emptyMap(),
            itemsCatalog = emptyMap(),
            objectsCatalog = emptyMap(),
            items = emptyList(),
        )
        store.applyEvent(ProtocolEvent.BootstrapLoaded(bootstrap), nowMs = 1000L)
        store.applyEvent(ProtocolEvent.LocalLatched(gid = 100L, serverClock = 1L), nowMs = 1000L)

        val tiger = DecodedEntity(
            gid = 2001L,
            refObjId = 1980,
            kind = "monster",
            name = "Tiger",
            level = 20,
            maxHp = 1200L,
            point = WorldPoint(25000, 1069f, 0f, 1369f),
            rarity = 3, // Giant
        )
        store.applyEvent(ProtocolEvent.EntitiesBatch(listOf(tiger), emptyList()), nowMs = 1000L)

        // Move monster closer after 500ms
        store.applyEvent(
            ProtocolEvent.MovementUpdated(
                DecodedMovement(
                    gid = 2001L,
                    kind = "destination",
                    from = tiger.point,
                    to = WorldPoint(25000, 1019f, 0f, 1369f),
                    heading = null,
                ),
            ),
            nowMs = 1500L,
        )
        val interpolated = store.state.value.entities[2001L]!!.currentPoint(nowMs = 2000L)
        assertTrue(interpolated.x < 1069f && interpolated.x >= 1019f)

        val nearby = store.nearbyMonstersGrouped(nowMs = 2000L)
        assertEquals(1, nearby.size)
        assertEquals("Tiger", nearby[0].name)

        // HP update & death -> kill increment
        store.applyEvent(ProtocolEvent.VitalsChanged(DecodedVitals(2001L, 0, hp = 400L)), nowMs = 2100L)
        assertEquals(400L, store.state.value.entities[2001L]?.hp)
        store.applyEvent(ProtocolEvent.StateRefreshed(2001L, channel = 0, value = 2), nowMs = 2200L)
        assertFalse(store.state.value.entities[2001L]!!.alive)
        assertEquals(1, store.state.value.diagnostics.kills)

        // Gold gain tracking
        store.applyEvent(ProtocolEvent.PointsUpdated(gold = 55_400L, notify = true), nowMs = 2300L)
        assertEquals(5_400L, store.state.value.diagnostics.sessionGoldDelta)
    }
}

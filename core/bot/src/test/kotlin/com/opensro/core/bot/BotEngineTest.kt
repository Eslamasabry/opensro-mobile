package com.opensro.core.bot

import com.opensro.core.nav.FarmSpot
import com.opensro.core.nav.SpotMatch
import com.opensro.core.world.WorldStateStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BotEngineTest {
    @Test
    fun `monster filter exclude wins over include and toggle switches lists cleanly`() {
        val filter = MonsterFilter(
            includeNames = setOf("Tiger", "Chakji"),
            excludeNames = setOf("Tiger"),
            minLevel = 15,
            maxLevel = 25,
        )
        assertFalse(filter.matches("Tiger", 20))
        assertTrue(filter.matches("chakji", 20))
        assertFalse(filter.matches("Chakji", 30))

        val store = WorldStateStore()
        val engine = BotEngine(store)
        engine.toggleIncludeMonster("Mangyang")
        assertTrue(engine.state.value.config.monsterFilter.includeNames.contains("Mangyang"))

        engine.toggleExcludeMonster("Mangyang")
        assertFalse(engine.state.value.config.monsterFilter.includeNames.contains("Mangyang"))
        assertTrue(engine.state.value.config.monsterFilter.excludeNames.contains("Mangyang"))

        engine.clearMonsterFilter()
        assertTrue(engine.state.value.config.monsterFilter.isEmpty)
    }

    @Test
    fun `selecting a spot updates bot state and logs message`() {
        val store = WorldStateStore()
        val engine = BotEngine(store)
        val spot = SpotMatch(
            spot = FarmSpot(25000, 500f, 0f, 500f, 20, 19, 21, 8),
            nearestTownKey = "CH",
            nearestTownName = "Jangan",
            distanceFromTownMeters = 120.0,
            distanceFromPlayerMeters = 45.0,
        )
        engine.selectSpot(spot)
        assertEquals(spot, engine.state.value.selectedSpot)
        assertTrue(store.state.value.logs.any { it.message.contains("Lv.20") })
    }
}

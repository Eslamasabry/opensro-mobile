package com.opensro.core.bot

import com.opensro.core.nav.SpotMatch
import com.opensro.core.world.WorldStateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class BotEngine(
    private val worldStore: WorldStateStore,
) {
    private val _state = MutableStateFlow(BotRuntimeState())
    val state: StateFlow<BotRuntimeState> = _state.asStateFlow()

    fun toggleIncludeMonster(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        _state.update { cur ->
            val filter = cur.config.monsterFilter
            val exists = filter.includeNames.any { it.equals(clean, ignoreCase = true) }
            val nextInclude = if (exists) {
                filter.includeNames.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
            } else {
                filter.includeNames + clean
            }
            val nextExclude = filter.excludeNames.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
            val updated = cur.copy(
                config = cur.config.copy(
                    monsterFilter = filter.copy(includeNames = nextInclude, excludeNames = nextExclude),
                ),
            )
            worldStore.appendLog(
                "BOT",
                if (exists) "Removed '$clean' from Only filter" else "Added '$clean' to Only filter",
            )
            updated
        }
    }

    fun toggleExcludeMonster(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        _state.update { cur ->
            val filter = cur.config.monsterFilter
            val exists = filter.excludeNames.any { it.equals(clean, ignoreCase = true) }
            val nextExclude = if (exists) {
                filter.excludeNames.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
            } else {
                filter.excludeNames + clean
            }
            val nextInclude = filter.includeNames.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
            val updated = cur.copy(
                config = cur.config.copy(
                    monsterFilter = filter.copy(includeNames = nextInclude, excludeNames = nextExclude),
                ),
            )
            worldStore.appendLog(
                "BOT",
                if (exists) "Removed '$clean' from Skip filter" else "Added '$clean' to Skip filter",
            )
            updated
        }
    }

    fun clearMonsterFilter() {
        _state.update { cur ->
            worldStore.appendLog("BOT", "Cleared monster Only/Skip filters")
            cur.copy(config = cur.config.copy(monsterFilter = MonsterFilter()))
        }
    }

    fun selectSpot(spot: SpotMatch?) {
        _state.update { cur ->
            if (spot != null) {
                worldStore.appendLog(
                    "BOT",
                    "Selected spot Lv.${spot.spot.level} near ${spot.nearestTownName} (${spot.spot.spawnCount} spawns)",
                )
            }
            cur.copy(
                selectedSpot = spot,
                statusText = if (spot != null) {
                    "Target Spot: Lv.${spot.spot.level} (${spot.nearestTownName})"
                } else {
                    "Phase 1 • Native Radar & Spot Preview"
                },
            )
        }
    }

    fun updateConfig(transform: (BotConfig) -> BotConfig) {
        _state.update { cur -> cur.copy(config = transform(cur.config)) }
    }
}

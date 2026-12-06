package com.opensro.core.bot

import com.opensro.core.nav.SpotMatch

enum class BotMode(val label: String) {
    IDLE("Idle"),
    HUNTING("Hunting"),
    WALKING_TO_SPOT("Walking to Spot"),
    TOWN_TRIP("Town Trip"),
}

data class MonsterFilter(
    val includeNames: Set<String> = emptySet(),
    val excludeNames: Set<String> = emptySet(),
    val minLevel: Int = 1,
    val maxLevel: Int = 110,
) {
    fun matches(name: String, level: Int): Boolean {
        val norm = name.trim().lowercase()
        if (excludeNames.any { it.equals(norm, ignoreCase = true) }) return false
        if (level < minLevel || level > maxLevel) return false
        if (includeNames.isNotEmpty()) {
            return includeNames.any { it.equals(norm, ignoreCase = true) }
        }
        return true
    }

    val isEmpty: Boolean
        get() = includeNames.isEmpty() && excludeNames.isEmpty()
}

data class BotConfig(
    val targetFarmLevel: Int = 20,
    val autoSellGear: Boolean = true,
    val storeSoxItems: Boolean = true,
    val hpPotionThresholdPct: Int = 65,
    val mpPotionThresholdPct: Int = 45,
    val monsterFilter: MonsterFilter = MonsterFilter(),
)

data class BotRuntimeState(
    val mode: BotMode = BotMode.IDLE,
    val statusText: String = "Phase 1 • Native Radar & Spot Preview",
    val config: BotConfig = BotConfig(),
    val selectedSpot: SpotMatch? = null,
)

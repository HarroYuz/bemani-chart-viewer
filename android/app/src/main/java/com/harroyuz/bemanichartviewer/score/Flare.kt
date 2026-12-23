package com.harroyuz.bemanichartviewer.score

import org.json.JSONArray

/** Indexed by official chart level and flare lamp. The community constant does not affect Skill. */
internal object Flare {
    private val table by lazy {
        val stream = checkNotNull(Flare::class.java.getResourceAsStream("/scores/flare-skill.json"))
        val data = JSONArray(stream.bufferedReader().use { it.readText() })
        List(data.length()) { index ->
            data.optJSONArray(index)?.let { row -> List(row.length()) { row.getInt(it) } }.orEmpty()
        }
    }

    fun value(level: Int, lamp: Int) = table.getOrNull(level)?.getOrNull(lamp) ?: 0

    private val ranks = listOf(
        Triple(90000, 0, "WORLD"), Triple(75000, 3750, "SUN"), Triple(60000, 3750, "NEPTUNE"),
        Triple(45000, 3750, "URANUS"), Triple(34000, 2750, "SATURN"), Triple(24000, 2500, "JUPITER"),
        Triple(16000, 2000, "MARS"), Triple(10000, 1500, "EARTH"), Triple(6000, 1000, "VENUS"),
        Triple(2000, 1000, "MERCURY"), Triple(0, 500, "NONE"),
    )
    fun name(total: Int): String {
        val (base, step, name) = ranks.first { total.coerceAtLeast(0) >= it.first }
        val stars = if (step == 0) 0 else ((total - base) / step).coerceIn(0, 3)
        return name + if (stars == 0) "" else " " + "+".repeat(stars)
    }
}

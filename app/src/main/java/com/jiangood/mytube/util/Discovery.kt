package com.jiangood.mytube.util

import kotlin.random.Random

const val DISCOVERY_PAGE_SIZE = 60

/**
 * Picks up to [limit] items from [items] in random order without returning
 * duplicates. Used by the discovery screen to turn its candidate pool into a
 * fresh batch on every shuffle.
 */
fun <T> shuffledSubset(
    items: List<T>,
    limit: Int,
    random: Random = Random.Default,
): List<T> {
    if (limit <= 0 || items.isEmpty()) return emptyList()
    return items.shuffled(random).take(limit)
}

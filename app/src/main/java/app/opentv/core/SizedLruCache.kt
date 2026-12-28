/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

/**
 * A small thread-safe LRU of lists, bounded by the total number of items held rather than the
 * number of lists. A list bigger than the whole budget is not kept.
 */
class SizedLruCache<K, T>(private val maxItems: Int) {
    private val entries = LinkedHashMap<K, List<T>>(16, 0.75f, true)
    private var items = 0

    @Synchronized
    fun get(key: K): List<T>? = entries[key]

    @Synchronized
    fun put(key: K, value: List<T>) {
        entries.remove(key)?.let { items -= it.size }
        if (value.size > maxItems) return
        entries[key] = value
        items += value.size
        val eldest = entries.values.iterator()
        while (items > maxItems && eldest.hasNext()) {
            items -= eldest.next().size
            eldest.remove()
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
        items = 0
    }
}

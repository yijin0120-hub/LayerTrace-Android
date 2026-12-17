// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import kotlin.math.abs

/** Maps user-visible layer numbers or millimeters to zero-based file indices. */
internal class LayerLookup(heights: List<Float>,private val first:Int=0) {
    // Use the shortest decimal representation to avoid biasing ties with float noise.
    private val z = DoubleArray(heights.size-first) { heights[first+it].toString().toDouble() }
    val low = z.minOrNull() ?: 0.0
    val high = z.maxOrNull() ?: 0.0

    fun resolve(input: String, byHeight: Boolean): Int? {
        val raw = input.trim()
        if (raw.isEmpty() || raw.length > 16 || z.isEmpty()) return null
        if (!byHeight) {
            if (!raw.all(Char::isDigit)) return null
            return raw.toIntOrNull()?.takeIf { it in 1..z.size }?.let { first+it-1 }
        }
        if (!decimal.matches(raw)) return null
        val mm = raw.replace(',', '.').toDoubleOrNull() ?: return null
        // Allow half a displayed unit at either end of the 0.001 mm range.
        if (mm < low - .00050001 || mm > high + .00050001) return null
        var best = 0
        var distance = abs(z[0] - mm)
        // Multipart prints can revisit heights or restart at a lower Z.
        for (i in 1 until z.size) {
            val d = abs(z[i] - mm)
            if (d < distance - 1e-8 || (abs(d - distance) <= 1e-8 && z[i] < z[best])) {
                best = i
                distance = d
            }
        }
        return first+best
    }

    private companion object {
        val decimal = Regex("""[+-]?(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)""")
    }
}

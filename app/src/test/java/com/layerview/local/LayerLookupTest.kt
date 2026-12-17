// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test

class LayerLookupTest {
    private val lookup = LayerLookup(listOf(.2f, .48f, .76f, .48f, .3f))

    @Test fun layerNumbersAreOneBased() {
        assertEquals(0, lookup.resolve(" 1 ", false))
        assertEquals(4, lookup.resolve("05", false))
        listOf("", "0", "-1", "+2", "2.0", "6", "999999999999").forEach {
            assertNull(it, lookup.resolve(it, false))
        }
    }

    @Test fun nearestUsesTheLowerHeightThenTheFirstOccurrence() {
        assertEquals(1, lookup.resolve(".48", true))
        assertEquals(1, lookup.resolve(" 0,62 ", true))
        assertEquals(4, lookup.resolve("0.39", true))
        assertEquals(2, lookup.resolve("+0.621", true))
        assertEquals(3, LayerLookup(listOf(3f,2f,1f,-.4f)).resolve("-0,4",true))
    }

    @Test fun roundedEndpointsAreValid() {
        val layers = LayerLookup(listOf(.20043f,12.34567f))
        assertEquals(0,layers.resolve("0.2",true))
        assertEquals(1,layers.resolve("12.346",true))
        assertNull(layers.resolve("12.347",true))
        assertNull(layers.resolve(".199",true))
    }

    @Test fun nonDecimalAndOutOfRangeHeightsAreRejected() {
        listOf("", "NaN", "Infinity", "0.4.1", "0,4mm", "2e-1", "0.8", "-", "0.19").forEach {
            assertNull(it, lookup.resolve(it,true))
        }
        assertNull(LayerLookup(emptyList()).resolve("0",true))
    }
}

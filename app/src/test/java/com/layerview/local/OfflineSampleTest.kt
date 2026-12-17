// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class OfflineSampleTest {
    private fun sample(name:String) = readDocument(File("src/main/assets",name),name).preview

    @Test fun assembliesKeepColorsAndSelectableParts() {
        for ((name,colors) in listOf("bearing.3mf" to 3, "lighthouse.3mf" to 7)) {
            val mesh=sample(name) as Mesh
            assertTrue(mesh.parts>=8)
            assertTrue(mesh.instances.all { it.faces>0 && it.name.isNotBlank() })
            assertEquals(colors,mesh.instances.mapNotNull { it.color }.distinct().size)
            assertTrue(mesh.thumbnailPixels().count { it!=0 }>1000)
        }
    }

    @Test fun animatedSamplesHaveContinuousLayersAndBothWallTypes() {
        for ((name,layers) in listOf("wave-lamp.gcode" to 144,"castle-rook.gcode" to 160)) {
            val t=sample(name) as Trace
            assertEquals(layers,t.heights.size)
            assertTrue(t.pathCounts[0]>0 && t.pathCounts[1]>0)
            assertTrue(t.travelCount>=layers)
            assertEquals(.43f,t.beadProfile.wall,.001f)
            assertEquals(.24f,t.beadProfile.nominal,.001f)
            for (i in t.heights.indices) {
                assertEquals((i+1)*.24f,t.heights[i],.001f)
                assertTrue(t.layerSize(i)>100)
                val tip=t.timeline.animationCursor(t,t.timeline.animationStart(t,i))
                assertEquals(i,tip.layer)
                assertEquals(t.layerStart(i),tip.paths)
            }
        }
    }
}

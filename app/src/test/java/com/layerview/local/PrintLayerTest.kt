// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class PrintLayerTest {
    private fun slice(body:String)=readTrace(("M83\nG0 X0 Y0 Z0.25\n"+body.trimIndent()).byteInputStream())
    private fun primed()=slice("""
        ; layer_height = 0.16
        ; first_layer_height = 0.20
        ; first_layer_line_width = 140%
        ; TYPE: Custom
        G1 X4 E1
        G0 X0 Y10 Z0.2
        ; FEATURE : Outer wall
        G1 X20 E2
        G0 Z0.44
        G1 X0 E2
    """)

    @Test fun primingRemainsPlayableButIsNotANumberedLayer() {
        val t=primed()
        assertEquals(listOf(.25f,.2f,.44f),t.heights)
        assertEquals(1,t.firstPrintLayer)
        assertEquals(2,t.printLayerCount)
        assertEquals(listOf(0,1,2),t.heights.indices.map(t::printLayerNumber))
        val lookup=LayerLookup(t.heights,t.firstPrintLayer)
        assertEquals(1,lookup.resolve("1",false))
        assertEquals(2,lookup.resolve("2",false))
        assertNull(lookup.resolve("3",false))
        assertEquals(1,lookup.resolve("0.25",true))
        val player=PathPlayer(t,animation=true)
        assertEquals(0,player.layer)
        player.selectLayer(lookup.resolve("1",false)!!)
        assertEquals(1,player.cursor!!.paths)
        assertEquals(1,player.layer)
        player.seek(0f)
        assertEquals(0,player.layer)
    }

    @Test fun firstBeadUsesModelSettingsAfterThePurgeLine() {
        val t=primed()
        val p=t.beadProfile
        assertEquals(.16f,p.sizes[0],.0001f)
        assertEquals(.2f,p.sizes[3],.0001f)
        assertEquals(.56f,p.sizes[4],.0001f)
        assertEquals(.24f,p.sizes[6],.0001f)
        assertEquals(0.0,p.floor,.0001)
        assertEquals(0f,modelBounds(t)!!.low[2],.0001f)
        val offset=slice(";first_layer_height = 0.18\nG1 X1 E1")
        assertEquals(.18f,offset.beadProfile.sizes[0],.0001f)
    }

    @Test fun comparisonExcludesPrimingAndKeepsSourceIndices() {
        val a=primed()
        val b=slice("G0 Z0.2\nG1 X2 E1\nG0 Z0.5\nG1 X3 E1")
        val scale=ComparisonScale(a,b)
        assertEquals(listOf(.2f,.44f,.5f),scale.heights)
        assertEquals(1,scale.left.layer(.2f,true))
        assertEquals(0,scale.right.layer(.2f,false))
        assertEquals(2,scale.left.layer(.5f,true))
        assertEquals(1,layerCursor(a,1,0.0)!!.paths)
        val row=compareSlices(a,b,Locale.US).first { it.label==R.string.comparison_layers }
        assertEquals("2",row.a)
        assertFalse(row.changed)
    }

    @Test fun sameHeightPrimingDoesNotHideFirstModelLayerOrSupport() {
        val t=slice(";TYPE:Skirt/Brim\nG1 X2 E1\n;TYPE:Inner wall\nG1 X4 E1")
        assertEquals(0,t.firstPrintLayer)
        assertEquals(1,t.printLayerCount)
        assertTrue(t.auxiliary[0])
        assertFalse(t.auxiliary[1])
        val support=slice(";TYPE:Support material\nG1 X3 E1\nG0 Z0.5\n;TYPE:Outer wall\nG1 X5 E1")
        assertEquals(0,support.firstPrintLayer)
        assertTrue(support.auxiliary[0])
        val custom=slice(";TYPE:Custom\nG1 X3 E1\nG0 Z0.5\nG1 X4 E1")
        assertEquals(2,custom.printLayerCount)
    }

    @Test fun repeatedHeightsAndLaterTowersPreserveFileOrder() {
        val t=slice("""
            ;TYPE:Skirt
            G1 X2 E1
            ;LAYER : -1
            ;TYPE:WIPE_TOWER
            G1 X4 E1
            ;LAYER : 0
            ;TYPE:Outer wall
            G1 X5 E1
            G0 Z0.5
            ;TYPE:Prime tower
            G1 X6 E1
            G0 Z0.25
            ;TYPE:Inner wall
            G1 X7 E1
        """)
        assertEquals(2,t.firstPrintLayer)
        val lookup=LayerLookup(t.heights,t.firstPrintLayer)
        assertEquals(2,lookup.resolve(".25",true))
        assertEquals(4,lookup.resolve("3",false))
        assertEquals(2,ComparisonScale(t,t).left.layer(.25f,true))
        assertEquals(3,t.printLayerCount)
    }
}

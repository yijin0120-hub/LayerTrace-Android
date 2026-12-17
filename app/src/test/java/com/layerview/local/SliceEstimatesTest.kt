// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class SliceEstimatesTest {
    private fun slice(header:String)=readTrace(("""
        $header
        G0 X0 Y0 Z.2
        M83
        G1 X10 E10 F600
        G1 E-2
        G1 X20 E7
    """).trimIndent().byteInputStream())

    @Test fun slicerTotalsTakePriorityAndModelTimeStaysSeparate() {
        val t=slice("""
            ; model printing time: 21m; total estimated time: 25m
            ; print_prepare_time = 4m
            ; total filament used [mm] = 1000.5, 20
            ; total filament weight [g] = 2.8, 0.5
            ; model filament length [mm] = 900
            ; model filament used [g] = 2.5
            ; filament_cost = 25
        """)
        assertEquals("25m",t.printTime)
        assertEquals("4m",t.info["prepare time"])
        assertEquals("21m",t.info["model printing time"])
        assertNull(t.info["filament cost"])
        assertEquals(1020.5,t.estimates.length!!,1e-8)
        assertEquals(3.3,t.estimates.weight!!,1e-8)
        assertEquals(900.0,t.estimates.modelLength!!,1e-8)
        assertEquals(2.5,t.estimates.modelWeight!!,1e-8)
        assertFalse(t.estimates.inferredLength)
        assertFalse(t.estimates.inferredWeight)
    }

    @Test fun missingSummaryUsesNetExtrusionAndUnambiguousMaterial() {
        val t=slice("; filament_density = 1.24\n; filament_diameter = 1.75")
        assertEquals(15.0,t.estimates.length!!,1e-8)
        assertEquals(15*Math.PI*.875*.875*1.24/1000,t.estimates.weight!!,1e-8)
        assertTrue(t.estimates.inferredWeight)
        assertTrue(t.estimates.inferredLength)
        val explicit=slice("; filament used [mm] = 10")
        val row=compareSlices(explicit,t,Locale.US).first { it.label==R.string.length }
        assertEquals("≈ 0.015 m",row.b)
        assertEquals("≈ +0.005 m",row.delta)
        val multiple=slice("; filament_density = 1.24;1.27\n; filament_diameter = 1.75")
        assertNull(multiple.estimates.weight)
        assertNull(slice("; use_volumetric_e = 1").estimates.length)
        assertNull(slice("M200 D1.75").estimates.length)
    }

    @Test fun timeCoverageIncludesUntimedAndUnsupportedSegments() {
        val t=readTrace((";TIME:240\nG0 X0 Y0 Z.2\nM83\nG1 X5 E1\nG1 Y10 E1 F600\n"+
            "G3 X2 Y2 E1\nG0 X12").byteInputStream())
        assertEquals("240s",t.printTime)
        assertTrue(t.estimates.partial)
        assertEquals(2,t.estimates.timed)
        assertEquals(4,t.estimates.total)
        assertEquals(2.0,t.estimates.motion!!,.0001)
        assertNull(compareSlices(t,t,Locale.US).first { it.label==R.string.path_time }.a)
    }

    @Test fun repeatedIncompatibleTargetsCannotProduceMatch() {
        val t=slice("; printer_model = MK4S\n; printer_model = Bambu Lab A1")
        assertTrue(t.settings.conflict)
        assertNull(t.settings.target)
        assertNull(t.settings.printer)
    }
}

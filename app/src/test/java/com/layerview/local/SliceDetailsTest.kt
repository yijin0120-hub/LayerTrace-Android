// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SliceDetailsTest {
    private fun parse(lines: String) = readTrace(lines.trimIndent().byteInputStream())

    @Test fun travelDoesNotCreateLayersOrEnlargeThePrintedFootprint() {
        val t=parse("""
            G90
            M83
            G0 X-20 Y-10 Z.2 F600
            G0 X0 Y0
            G1 X10 E1
            G0 Y5
            G1 X0 E1
            ;LAYER_CHANGE
            G0 Z.4
            G0 X2
            G1 X8 E1
        """)
        assertEquals(listOf(.2f,.4f),t.heights)
        assertEquals(3,t.count)
        assertEquals(3,t.travelCount)
        assertEquals(listOf(2,3),t.travelEnds)
        assertEquals(2,t.travelStart(1))
        assertTrue(t.travel.isDirect)
        assertEquals(6f,t.travel.getFloat(20),0f)
        assertEquals(10f,t.bounds.span(0),.0001f)
        assertEquals(5f,t.bounds.span(1),.0001f)
        assertEquals(2.6,t.usage[5].seconds,.0001)
    }

    @Test fun summaryFieldsAndTemperaturesAreIndependent() {
        val t=parse("""
            ; model printing time: 22m; total estimated time: 25m
            ; filament_type = PLA;PETG
            ; nozzle_temperature_initial_layer = 215
            M104 S0
            M109 S205 ; S220
            M104 S210
            M140 S60
            M190 S65
            G0 X0 Y0 Z.2
            G1 X10 E1
        """)
        assertEquals("25m",t.printTime)
        assertEquals("PLA;PETG",t.info["filament_type"])
        assertEquals("205",t.info["nozzle_temp"])
        assertEquals("215",t.info["nozzle_temperature_initial_layer"])
        assertEquals("60",t.info["bed_temp"])
        assertTrue(t.usage[5].missingRate)
    }

    @Test fun netFilamentAndMotionRespectRetractionsAndFeedChanges() {
        val t=parse("""
            M83
            G0 X0 Y0 Z.2 F600
            ;TYPE:External perimeter
            G1 X10 E2
            G1 E-1
            G0 X15
            G1 X20 E1.5 F300
            ;TYPE:Internal infill
            G1 X30 E2
        """)
        assertEquals(2.5,t.usage[0].filament,.0001)
        assertEquals(2.0,t.usage[0].seconds,.0001)
        assertEquals(2.0,t.usage[3].seconds,.0001)
        assertEquals(.5,t.usage[6].seconds,.0001)
    }

    @Test fun deviceCatalogMatchesWholeNamesAndChecksBothAxes() {
        assertEquals(56,printers.distinctBy { it.name }.size)
        assertEquals(9,printers.map { it.brand }.distinct().size)
        printers.forEach { assertEquals(it,identifyPrinter(it.name)) }
        assertNull(identifyPrinter("Unknown Kobra S1"))
        assertNull(identifyPrinter("Kobra S1 Pro"))
        assertEquals("Kobra S1 Max",identifyPrinter("Anycubic Kobra_S1-Max")?.model)
        val device=identifyPrinter("MK4S")!!
        val bounds=Extent()
        bounds.add(0f,0f,0f)
        bounds.add(250f,210f,0f)
        assertFalse(device.exceeded(bounds))
        bounds.add(240f,211f,0f)
        assertTrue(device.exceeded(bounds))
    }

    @Test fun realSampleProvidesSlicerSummaryAndSeparateTravel() {
        val t=File("src/main/assets/3dbenchy-preview.gcode").inputStream().use(::readTrace)
        assertEquals("30m 9s",t.printTime)
        assertEquals("11.55",t.info["total filament used [g]"])
        assertEquals("Kobra S1",identifyPrinter(t.info["printer_model"])?.model)
        assertEquals("AnycubicSlicerNext 2.0.0.6",t.info["slicer"])
        assertTrue(t.travelCount>100)
        assertEquals(t.heights.size,t.travelEnds.size)
        assertTrue(t.travelEnds.zipWithNext().all { it.first<=it.second })
        assertEquals(59844,t.count)
    }
}

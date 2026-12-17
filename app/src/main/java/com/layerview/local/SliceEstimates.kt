// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import kotlin.math.PI

// Slicers may report a list per extruder. A partly invalid list has no reliable sum.
private fun String?.total(unit:String):Double? {
    val parts=this?.split(',', ';') ?: return null
    return parts.sumOf {
        it.trim().removeSuffix(unit).trim().toDoubleOrNull()?.takeIf { n -> n.isFinite() && n>=0 }
            ?: return null
    }.takeIf { it.isFinite() }
}

internal class SliceEstimates(trace:Trace) {
    private val info=trace.info
    private val reportedLength=info["total filament used [mm]"].total("mm")
        ?: info["filament used [mm]"].total("mm")
        ?: info["filament used"]?.trim()?.takeIf { it.endsWith("m") && !it.endsWith("mm") }?.total("m")?.times(1000)
    private val reportedWeight=info["total filament used [g]"].total("g") ?: info["filament used [g]"].total("g")
    // With volumetric E or changing extrusion units, E cannot be summed as millimeters.
    val linear="volume_command" !in info && info["use_volumetric_e"]?.lowercase() !in setOf("1","true","yes")
    val length=reportedLength ?: trace.usage.sumOf { it.filament }.takeIf { linear && it>0 && it.isFinite() }
    val weight=reportedWeight ?: grams(length)
    val inferredLength=length!=null && reportedLength==null
    val inferredWeight=weight!=null && reportedWeight==null
    val modelLength=info["model filament used [mm]"].total("mm")
    val modelWeight=info["model filament used [g]"].total("g")
    val timed=trace.usage.sumOf { it.timedMoves }
    val total=trace.count+trace.travelCount+trace.skipped
    val partial=timed<total || trace.travelLimited
    val motion=trace.usage.sumOf { it.seconds }.takeIf { timed>0 && it.isFinite() && it<=1e9 }

    private fun grams(mm:Double?):Double? {
        if (mm==null) return null
        val diameter=info["filament_diameter"]?.toDoubleOrNull()?.takeIf { it in .01..10.0 } ?: return null
        val density=info["filament_density"]?.toDoubleOrNull()?.takeIf { it in .01..50.0 } ?: return null
        return (mm*PI*diameter*diameter/4/1000*density).takeIf { it.isFinite() }
    }
}

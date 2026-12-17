// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.*

internal fun isSliceName(name:String)=Import.Compare.accepts(name)
internal data class CompareSlot(val doc: Document, val entry: Recent?, val sample: String?) {
    val trace get() = doc.preview as Trace
}
internal data class Comparison(val a: CompareSlot?=null,val b: CompareSlot?=null)

internal class HeightIndex(heights: List<Float>,first:Int=0) {
    private val byHeight=sortedMapOf<Float,Int>().apply {
        for(i in first..heights.lastIndex) {
            val z=heights[i]
            if(z.isFinite()) putIfAbsent(if(z==0f) 0f else z,i)
        }
    }
    val values=byHeight.keys.toList()

    fun layer(z: Float, cumulative: Boolean): Int? {
        if(!z.isFinite() || values.isEmpty() || z<values.first()) return null
        val result=values.binarySearch(z)
        if(result>=0) return byHeight[z]
        val upper=-result-1
        val lower=values[upper-1]
        if(cumulative) return byHeight[lower]
        if(upper==values.size) return null
        val high=values[upper]
        // Use the decimal heights from the slice when the target is exactly between two layers.
        return byHeight[if(z.toString().toDouble()*2 <= lower.toString().toDouble()+high.toString().toDouble()+1e-9)
            lower else high]
    }
}

internal class ComparisonScale(a: Trace, b: Trace) {
    val left=HeightIndex(a.heights,a.firstPrintLayer)
    val right=HeightIndex(b.heights,b.firstPrintLayer)
    val heights=(left.values+right.values).distinct().sorted()
    // A replacement plate can have a different height grid. Keep Z, not its old array index.
    fun closest(z:Float):Int {
        if(!z.isFinite()) return 0
        val found=heights.binarySearch(z)
        if(found>=0) return found
        val upper=-found-1
        if(upper==0 || upper==heights.size) return upper.coerceAtMost(heights.lastIndex)
        return if(z.toString().toDouble()*2 <= heights[upper-1].toString().toDouble()+
            heights[upper].toString().toDouble()+1e-9) upper-1 else upper
    }
    val bounds=Extent().apply {
        for(t in listOf(a,b)) {
            val lo=t.bounds.low
            val hi=t.bounds.high
            add(lo[0],lo[1],lo[2])
            add(hi[0],hi[1],hi[2])
        }
    }
    val msPerHeight=when {
        heights.size<=10 -> 1800
        heights.size<=60 -> 800
        else -> 260
    }
}

internal fun layerCursor(trace:Trace,layer:Int,progress:Double): Cursor? {
    if(progress>=1) return null
    val start=trace.timeline.start(trace,layer)
    val end=trace.timeline.end(trace,layer)
    return trace.timeline.locate(trace,min(Math.nextDown(end), start+(end-start)*progress.coerceAtLeast(0.0)))
}

private val durationPart=Regex("""(\d+(?:\.\d+)?)\s*([dhms])""",RegexOption.IGNORE_CASE)
internal fun parseSliceSeconds(text:String?): Double? {
    if(text.isNullOrBlank()) return null
    val raw=text.trim()
    if(raw.matches(Regex("""\d+:\d{2}:\d{2}"""))) {
        val (h,m,s)=raw.split(':').map { it.toLongOrNull() ?: return null }
        if(m>=60 || s>=60 || h>100000) return null
        return (h*3600+m*60+s).toDouble()
    }
    if(durationPart.replace(raw,"").isNotBlank()) return null
    val sum=durationPart.findAll(raw).sumOf { m ->
        m.groupValues[1].toDouble() * when(m.groupValues[2].lowercase()) {
            "d" -> 86400; "h" -> 3600; "m" -> 60; else -> 1
        }
    }
    return sum.takeIf { it.isFinite() && it<=360000000 }
}

internal data class Difference(val label:Int,val a:String?,val b:String?,val delta:String?=null) {
    val changed get()=a!=null && b!=null && a!=b
}

internal fun compareSlices(a:Trace,b:Trace,locale:Locale):List<Difference> {
    val rows=mutableListOf<Difference>()
    val number=NumberFormat.getNumberInstance(locale).apply {maximumFractionDigits=3}
    fun metric(label:Int,unit:String,approximate:(Trace)->Boolean={false},read:(Trace)->Double?) {
        fun value(t:Trace)=read(t)?.takeIf { it.isFinite() && it>=0 }?.let {
            BigDecimal.valueOf(it).setScale(3,RoundingMode.HALF_UP)
        }
        fun show(n:BigDecimal)=number.format(n)+unit
        val left=value(a)
        val right=value(b)
        val diff=if(left==null || right==null) null else right-left
        fun prefix(t:Trace)=if(approximate(t)) "≈ " else ""
        val delta=if(diff==null || diff.signum()==0) null else
            (if(approximate(a) || approximate(b)) "≈ " else "")+(if(diff.signum()>0) "+" else "−")+show(diff.abs())
        rows+=Difference(label,left?.let { prefix(a)+show(it) },right?.let { prefix(b)+show(it) },delta)
    }
    fun duration(seconds:Long)=String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60)
    fun time(label:Int,raw:Boolean,read:(Trace)->Double?) {
        fun seconds(t:Trace)=read(t)?.takeIf {it.isFinite() && it in 0.0..360000000.0}?.roundToLong()
        val left=seconds(a)
        val right=seconds(b)
        val delta=if(left==null || right==null || left==right) null
            else (if(right>left) "+" else "−")+duration(abs(right-left))
        rows+=Difference(label,left?.let(::duration) ?: a.printTime.takeIf {raw},
            right?.let(::duration) ?: b.printTime.takeIf {raw},delta)
    }
    fun text(label:Int,read:(Trace)->String?) { rows+=Difference(label,read(a),read(b)) }
    fun Trace.numeric(key:String,unit:String="")=info[key]?.removeSuffix(unit)?.trim()?.toDoubleOrNull()
    fun field(label:Int,key:String,unit:String) {
        if(listOf(a,b).any {it.info[key]!=null && it.numeric(key,unit)==null})
            text(label) {it.info[key]}
        else metric(label," $unit") {it.numeric(key,unit)}
    }
    time(R.string.estimate,true) {parseSliceSeconds(it.printTime)}
    time(R.string.prepare_time,false) {parseSliceSeconds(it.info["prepare time"])}
    time(R.string.model_time,false) {parseSliceSeconds(it.info["model printing time"])}
    time(R.string.path_time,false) {t-> t.estimates.motion?.takeUnless { t.estimates.partial }}
    metric(R.string.length," m",{it.estimates.inferredLength}) { it.estimates.length?.div(1000) }
    metric(R.string.weight," g",{it.estimates.inferredWeight}) { it.estimates.weight }
    metric(R.string.model_length," m") { it.estimates.modelLength?.div(1000) }
    metric(R.string.model_weight," g") { it.estimates.modelWeight }
    metric(R.string.comparison_layers,"") {it.printLayerCount.toDouble()}
    field(R.string.layer_height,"layer_height","mm")
    field(R.string.first_height,"first_layer_height","mm")
    field(R.string.outer_width,"outer_wall_line_width","mm")
    field(R.string.nozzle,"nozzle_diameter","mm")
    text(R.string.material) {it.info["filament_type"]}
    field(R.string.filament_diameter,"filament_diameter","mm")
    field(R.string.density,"filament_density","g/cm³")
    field(R.string.hotend,"nozzle_temp","°C")
    field(R.string.heatbed,"bed_temp","°C")
    field(R.string.preset_hotend,"nozzle_temperature_initial_layer","°C")
    field(R.string.preset_bed,"hot_plate_temp_initial_layer","°C")
    text(R.string.device_target) { it.settings.target }
    text(R.string.printer_preset) { it.info["printer_settings_id"] }
    text(R.string.file_area) { trace -> trace.settings.area?.let { (x,y) ->
        number.format(x)+" × "+number.format(y)+" mm"
    } }
    text(R.string.slicer) {it.info["slicer"]}
    return rows
}

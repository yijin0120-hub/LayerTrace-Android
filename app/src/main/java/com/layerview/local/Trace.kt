// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.BitSet
import kotlin.math.*

sealed interface Preview

class Extent {
    val low = FloatArray(3) { Float.POSITIVE_INFINITY }
    val high = FloatArray(3) { Float.NEGATIVE_INFINITY }
    fun add(x: Float, y: Float, z: Float) {
        validate(abs(x)<=100000f && abs(y)<=100000f && abs(z)<=100000f, R.string.err_coordinate)
        low[0] = min(x, low[0]); high[0] = max(x, high[0])
        low[1] = min(y, low[1]); high[1] = max(y, high[1])
        low[2] = min(z, low[2]); high[2] = max(z, high[2])
    }
    fun span(i: Int) = high[i] - low[i]
    fun center(i: Int) = (low[i] + high[i]) / 2.0
}

class PathUsage {
    var filament = 0.0
    var seconds = 0.0
    var missingRate = false
    var timedMoves = 0
        private set
    fun add(amount: Double, distance: Double, feed: Double) {
        filament += amount
        if (feed > 0) {
            seconds += 60 * distance / feed
            timedMoves++
        } else missingRate = true
    }
}

class Trace(val bytes: ByteBuffer, val heights: List<Float>, val ends: List<Int>,
            val bounds: Extent, val settings: PrintSettings, val skipped: Int,
            val pathCounts: IntArray, val usage: List<PathUsage>, val travel: ByteBuffer,
            val travelEnds: List<Int>, val travelLimited: Boolean, val timeline: PathTimeline,
            internal val auxiliary: BitSet, val firstPrintLayer:Int=0) : Preview {
    // Byte buffers and the playback timeline keep every layer in file order.
    // Only the leading, separately sliced priming layers are unnumbered.
    val printLayerCount get() = heights.size-firstPrintLayer
    fun printLayerNumber(index:Int) = (index-firstPrintLayer+1).coerceAtLeast(0)
    val info get() = settings.values
    val travelCount get() = travelEnds.last()
    fun travelStart(layer: Int) = if (layer==0) 0 else travelEnds[layer-1]
    val printTime get() = info["total estimated time"] ?: info["estimated printing time (normal mode)"]
        ?: info["print_time"] ?: info["time"]?.toLongOrNull()?.takeIf { it>=0 }?.let { "${it}s" }
        ?: info["model printing time"]
    internal val estimates by lazy { SliceEstimates(this) }
    internal val beadProfile by lazy { BeadProfile(this) }
    val count get() = ends.last()
    val present = pathCounts.indices.fold(0) { bits, i ->
        if (pathCounts[i] > 0) bits or (1 shl i) else bits
    }

    fun layerStart(layer: Int) = if (layer==0) 0 else ends[layer-1]
    fun layerSize(layer: Int) = ends[layer]-layerStart(layer)
    fun canHide(mask: Int) = present and mask.inv() != 0
}

private fun role(type: String): Int {
    val s = type.lowercase()
    return when {
        "outer" in s || "external" in s || "overhang wall" in s -> 0
        "wall" in s || "perimeter" in s -> 1
        "top" in s || "bottom" in s || "skin" in s -> 2
        "support" in s || "bridge" in s -> 4
        "fill" in s -> 3
        else -> 5
    }
}

private val stats = setOf("printer_model","printer_settings_id","filament_type","layer_height","print_time",
    "estimated printing time (normal mode)","total estimated time","total filament used [g]",
    "filament used [mm]","filament used [g]","total filament cost","model printing time",
    "nozzle_diameter","filament_density","filament_diameter","first_layer_height","outer_wall_line_width",
    "line_width","first_layer_line_width","initial_layer_line_width","external_perimeter_extrusion_width",
    "gcode_flavor","nozzle_temperature_initial_layer","hot_plate_temp_initial_layer",
    "initial_layer_print_height","first_layer_temperature","first_layer_bed_temperature","bed_shape","printable_area",
    "time","use_volumetric_e","prepare time","model filament used [mm]","model filament used [g]",
    "total filament used [mm]","filament used","filament cost")
private val summaryAliases=mapOf(
    "estimated printing time" to "total estimated time","total printing time" to "total estimated time",
    "preparation time" to "prepare time","print prepare time" to "prepare time",
    "total filament length [mm]" to "total filament used [mm]","total filament weight [g]" to "total filament used [g]",
    "model filament length [mm]" to "model filament used [mm]","model filament weight [g]" to "model filament used [g]",
    "estimated cost" to "total filament cost","total cost" to "total filament cost")
private val tempParam = Regex("""[Ss]\s*(\d+(?:\.\d+)?)""")
private val auxiliaryType = Regex("support|skirt|brim|raft|wipe[ _-]*tower|prime[ _-]*tower|purge|custom",RegexOption.IGNORE_CASE)
private val featureTag=Regex("""^(?:TYPE|FEATURE)\s*:\s*(.+)$""",RegexOption.IGNORE_CASE)
private val layerTag=Regex("""^(?:LAYER\s*:\s*-?\d+|LAYER_CHANGE|CHANGE_LAYER)(?:\s|$)""",RegexOption.IGNORE_CASE)
private val primingType=Regex("""custom(?:[ _/-]+gcode)?|skirt(?:[ _/-]+brim)?|brim|(?:prime|wipe)[ _/-]*tower|purge(?:[ _/-]+line)?""",RegexOption.IGNORE_CASE)
private const val MAX_TRAVEL = 300000

private val decimalScale=DoubleArray(16).apply {
    this[0]=1.0
    for(i in 1..lastIndex) this[i]=this[i-1]*10
}

// The scanner passes only an optional sign, digits and dots. Up to 15 digits,
// both the integer mantissa and divisor are exact, with one final rounding.
internal fun gcodeDecimal(line:String,start:Int,end:Int):Double {
    if(start>=end) return Double.NaN
    if(end-start>17) return line.substring(start,end).toDoubleOrNull() ?: Double.NaN
    val negative=line[start]=='-'
    var i=if(negative || line[start]=='+') start+1 else start
    var mantissa=0L
    var digits=0
    var point=-1
    while(i<end) {
        val c=line[i++]
        if(c=='.') {
            if(point>=0) return Double.NaN
            point=digits
        } else {
            digits++
            mantissa=mantissa*10+(c-'0')
        }
    }
    if(digits==0) return Double.NaN
    if(digits>15) return line.substring(start,end).toDoubleOrNull() ?: Double.NaN
    val value=if(point<0) mantissa.toDouble() else mantissa/decimalScale[digits-point]
    return if(negative) -value else value
}

// Stream positions and path types into direct buffers shared with JNI.
fun readTrace(stream: InputStream): Trace = readTrace(stream,ArchiveSettings())

internal fun readTrace(stream: InputStream,settings:ArchiveSettings): Trace {
    val reader=TraceReader()
    stream.bufferedReader().use { input ->
        var lines=0
        while(true) {
            val raw=input.readLine() ?: break
            validate(++lines<=1_200_000 && raw.length<262144,R.string.err_lines)
            if(raw.isEmpty()) continue
            when(raw[0]) {
                'G','M' -> reader.command(raw)
                ';' -> reader.comment(raw)
                else -> {
                    val line=raw.trimStart()
                    if(line.isEmpty()) continue
                    if(line[0]==';') reader.comment(line) else reader.command(line)
                }
            }
        }
    }
    return reader.finish(settings)
}

// Keep the hot command path separate from slicer metadata and infrequent travel moves.
private class TraceReader {
    private var data = ByteBuffer.allocateDirect(24 * 8192).order(ByteOrder.nativeOrder())
    private val heights = mutableListOf<Float>()
    private val ends = mutableListOf<Int>()
    private val bounds = Extent()
    private val pathCounts = IntArray(6)
    private val auxiliary = BitSet()
    private var extra = false
    private var priming = false
    private var firstPrintLayer:Int? = null
    private val usage = List(7) { PathUsage() }
    private var travel = ByteBuffer.allocateDirect(24 * 1024).order(data.order())
    private val travelEnds = mutableListOf<Int>()
    private var travelLimited = false
    private val order = TravelOrder()
    private var feed = 0.0
    private val info = mutableMapOf<String,String>()
    private var x = Double.NaN
    private var y = Double.NaN
    private var z = 0.0
    private var e = 0.0
    private var retract = 0.0
    private var absolute = true
    private var absoluteE = true
    private var unit = 1.0
    private var newLayer = false
    private var kind = 5
    private var count = 0
    private var skipped = 0
    private var purge = false
    private val params = DoubleArray(5)

    fun comment(line:String) {
        val c = line.substring(1).trim()
        val feature=if(c.startsWith("TYPE",true) || c.startsWith("FEATURE",true))
            featureTag.matchEntire(c)?.groupValues?.get(1) else null
        if (purge && (feature!=null || listOf("AFTER_LAYER_CHANGE","LAYER","CHANGE_LAYER","END PURGE")
                .any { c.startsWith(it,true) })) purge = false
        if ((c.startsWith("LAYER",true) || c.startsWith("CHANGE_LAYER",true)) &&
            layerTag.containsMatchIn(c)) newLayer = true
        else if (feature!=null) {
            kind = role(feature)
            // Supports count towards printing even though finished meshes omit them.
            priming = primingType.matches(feature)
            extra = priming || auxiliaryType.containsMatchIn(feature)
        }
        else if (c.equals("PURGE LINE", true)) purge = true
        else if (c.startsWith("generated by ",true)) {
            info["slicer"] = c.drop(13).substringBefore(" on ").take(80)
        } else {
            val fields = if (c.contains("total estimated time",true) || c.contains("total_estimated_time",true))
                c.take(512).split(';',limit=6) else listOf(c)
            for (field in fields) {
                val sep = field.indexOfAny(charArrayOf('=', ':'))
                if (sep in 1..48) {
                    val raw = field.substring(0,sep).trim().lowercase()
                    // filament_cost in a preset is a unit price, not a job cost.
                    if (raw=="filament_cost") continue
                    val key=if(raw in stats) raw else raw.replace('_',' ')
                    val name=summaryAliases[key] ?: key
                    val value = field.substring(sep+1).trim().take(120)
                    if (name in stats && value.isNotEmpty()) {
                        if (name=="printer_model" || name=="printer_settings_id") {
                            val before=info[name]?.let(::presetPrinter)
                            val next=presetPrinter(value)
                            if(before!=null && next!=null && before!=next) info["conflicting_models"]="1"
                        }
                        info[name] = value
                    }
                }
            }
        }
    }

    fun command(line:String) {
        // Most lines are G0/G1. Keep packed fields, leading zeros and other codes supported.
        if(line.length>=2 && line[0]=='G' && (line[1]=='1' || line[1]=='0') &&
            (line.length==2 || !line[2].isDigit())) {
            readParameters(line,2)
            move(line[1]-'0')
            return
        }
        val prefix = line[0].uppercaseChar()
        if (prefix != 'G' && prefix != 'M') return
        var i = 1
        while (i < line.length && line[i].isDigit()) i++
        val cmd = if(i==2 && line[1] in '0'..'9') line[1]-'0' else line.substring(1,i).toIntOrNull() ?: return
        if (prefix == 'M') {
            if (cmd==200) info["volume_command"]="1"
            if (cmd == 82 || cmd == 83) absoluteE = cmd == 82
            if (cmd==104 || cmd==109 || cmd==140 || cmd==190) {
                val key = if (cmd<140) "nozzle_temp" else "bed_temp"
                if (key !in info) tempParam.find(line.substringBefore(';').substringBefore('('),i)
                    ?.groupValues?.get(1)?.takeIf { (it.toDoubleOrNull() ?: 0.0) in .01..999.0 }
                    ?.let { info[key] = it }
            }
            return
        }
        when (cmd) {
            20,21 -> { unit = if (cmd == 20) 25.4 else 1.0; return }
            90,91 -> { absolute = cmd == 90; absoluteE = absolute; return }
            28 -> { x = Double.NaN; y = Double.NaN; return }
            0,1,2,3,5,92 -> Unit
            else -> return
        }
        readParameters(line,i)
        move(cmd)
    }

    private fun readParameters(line:String,offset:Int) {
        var i=offset
        params.fill(Double.NaN)
        while (i < line.length) {
            val key = when (line[i++]) {
                'X','x' -> 0
                'Y','y' -> 1
                'Z','z' -> 2
                'E','e' -> 3
                'F','f' -> 4
                ';','*','(' -> break
                else -> continue
            }
            val start = i
            if (i < line.length && (line[i]=='+' || line[i]=='-')) i++
            while (i < line.length && (line[i] in '0'..'9' || line[i]=='.')) i++
            val value = gcodeDecimal(line,start,i)
            if(value.isNaN()) continue
            validate(value.isFinite(), R.string.err_number)
            params[key] = value * unit
        }
    }

    private fun next(old:Double,k:Int,absolute:Boolean,cmd:Int):Double = when {
        params[k].isNaN() -> old
        absolute || cmd==92 -> params[k]
        else -> old+params[k]
    }

    private fun move(cmd:Int) {
        val x0 = x; val y0 = y; val e0 = e; val z0 = z
        x = next(x,0,absolute,cmd); y = next(y,1,absolute,cmd); z = next(z,2,absolute,cmd)
        e = next(e,3,absoluteE,cmd)
        if (cmd == 92) return
        if (params[4].isFinite()) feed = params[4]
        validate(e.isFinite() && abs(e)<1e12, R.string.err_number)
        val amount = e - e0 - retract
        retract = max(0.0,-amount)
        if (cmd > 1) { skipped++; return }
        if (purge || !x0.isFinite() || !y0.isFinite()) return
        if (x == x0 && y == y0) {
            if (z!=z0 && x in -1e5..1e5 && y in -1e5..1e5 && z in -1e5..1e5 && z0 in -1e5..1e5)
                order.lift(count,x,y,z0,z)
            return
        }
        val h = z.toFloat()
        if(amount<=1e-8) recordTravel(x0,y0,h) else extrude(x0,y0,h,amount)
    }

    private fun recordTravel(x0:Double,y0:Double,h:Float) {
        // Keep travel independent of extrusion bounds, layer detection and role counts.
        if (x0 !in -1e5..1e5 || y0 !in -1e5..1e5 || x !in -1e5..1e5 ||
            y !in -1e5..1e5 || h !in -1e5f..1e5f) return
        if (travel.position() == MAX_TRAVEL * 24) {
            travelLimited = true
            return
        }
        if (travel.remaining() < 24) {
            val larger = ByteBuffer.allocateDirect(min(MAX_TRAVEL*24,travel.capacity()*2)).order(data.order())
            travel.flip(); larger.put(travel); travel = larger
        }
        order.append(count)
        travel.putFloat(x0.toFloat()).putFloat(y0.toFloat()).putFloat(x.toFloat()).putFloat(y.toFloat())
            .putFloat(h).putFloat(6f)
        usage[6].add(0.0,hypot(x-x0,y-y0),feed)
        if (travelEnds.isNotEmpty() && !newLayer && abs(heights.last()-h)<=.001f)
            travelEnds[travelEnds.lastIndex] = travel.position()/24
    }

    private fun extrude(x0:Double,y0:Double,h:Float,amount:Double) {
        if (heights.isEmpty() || newLayer || abs(heights.last()-h) > 0.001f) {
            validate(heights.size < MAX_LAYERS, R.string.err_layers)
            heights.add(h); ends.add(count)
            travelEnds.add(travel.position()/24)
        }
        newLayer = false
        if(firstPrintLayer==null && !priming) firstPrintLayer=heights.lastIndex
        bounds.add(x0.toFloat(),y0.toFloat(),h); bounds.add(x.toFloat(),y.toFloat(),h)
        validate(count < 800000, R.string.err_segments)
        if (data.remaining() < 24) {
            val larger = ByteBuffer.allocateDirect(min(800000*24,data.capacity()*2)).order(data.order())
            data.flip(); larger.put(data); data = larger
        }
        data.putFloat(x0.toFloat()).putFloat(y0.toFloat()).putFloat(x.toFloat()).putFloat(y.toFloat())
            .putFloat(h).putFloat(kind.toFloat())
        pathCounts[kind]++
        if (extra) auxiliary.set(count)
        usage[kind].add(amount,hypot(x-x0,y-y0),feed)
        travelEnds[travelEnds.lastIndex] = travel.position()/24
        count++
        ends[ends.lastIndex] = count
    }

    fun finish(settings:ArchiveSettings):Trace {
        validate(count > 0, R.string.err_empty)
        data.flip()
        travel.flip()
        return Trace(data,heights,ends,bounds,settings.resolve(info),skipped,pathCounts,usage,travel,travelEnds,travelLimited,
            order.finish(data,travel,travelEnds.last()),auxiliary,firstPrintLayer ?: 0)
    }
}

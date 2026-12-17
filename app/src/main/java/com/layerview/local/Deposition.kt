// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import kotlin.math.*

// Vertical moves are indexed separately so XY toolpath playback and slicer statistics
// remain unchanged. An entry precedes the next travel or extrusion in file order.
internal class LiftLog {
    private var steps = IntArray(64)
    private var coords = FloatArray(64*4)
    private var count = 0
    private lateinit var starts: DoubleArray
    private lateinit var prefix: DoubleArray
    var limited=false
        private set

    fun append(step: Int, x: Double, y: Double, from: Double, to: Double) {
        if(count==100000) { limited=true; return }
        if(count==steps.size) {
            steps=steps.copyOf(count*2)
            coords=coords.copyOf(count*8)
        }
        steps[count]=step
        val i=count++*4
        coords[i]=x.toFloat()
        coords[i+1]=y.toFloat()
        coords[i+2]=from.toFloat()
        coords[i+3]=to.toFloat()
    }

    fun index(distance: DoubleArray) {
        // Parking after the last printed move is outside the demonstration.
        while(count>0 && steps[count-1]>=distance.lastIndex) count--
        starts=DoubleArray(count)
        prefix=DoubleArray(count+1)
        for(i in 0 until count) {
            starts[i]=distance[steps[i]]+prefix[i]
            prefix[i+1]=prefix[i]+max(.00001,abs(coords[i*4+3]-coords[i*4+2])*.25)
        }
    }

    val extra get()=prefix.last()
    fun step(i:Int)=steps[i]
    fun offset(n:Int)=prefix[n]
    fun end(i:Int)=starts[i]+(prefix[i+1]-prefix[i])

    fun before(step:Int): Double {
        var low=0
        var high=count
        while(low<high) {
            val mid=(low+high) ushr 1
            if(steps[mid]<step) low=mid+1 else high=mid
        }
        return prefix[low]
    }

    fun started(position:Double): Int {
        val match=starts.binarySearch(position)
        return if(match>=0) match+1 else -match-1
    }

    fun interpolate(i:Int,position:Double,base:Cursor): Cursor {
        val f=((position-starts[i])/(prefix[i+1]-prefix[i])).coerceIn(0.0,1.0)
        val j=i*4
        val z=coords[j+2]+(coords[j+3]-coords[j+2])*f
        return base.copy(role=6,fraction=0.0,x=coords[j].toDouble(),y=coords[j+1].toDouble(),z=z,lifting=true)
    }
}

/** Three dimensions per layer: thickness, outer wall width and remaining bead width. */
internal class BeadProfile(t: Trace) {
    val ends=t.ends.toIntArray()
    val sizes=FloatArray(3*ends.size)
    val floor: Double
    val wall: Float
    val nominal: Float
    init {
        fun width(key:String, base:Float): Float? {
            val value=t.info[key]?.substringBefore(';')?.substringBefore(',')?.trim() ?: return null
            val n=value.removeSuffix("%").toFloatOrNull() ?: return null
            return (if(value.endsWith("%")) n*base/100 else n).takeIf { it in .02f..4f }
        }
        val nozzle=width("nozzle_diameter",.4f) ?: .4f
        val general=width("line_width",nozzle) ?: nozzle*1.05f
        wall=width("outer_wall_line_width",nozzle) ?: width("external_perimeter_extrusion_width",nozzle) ?: general
        val first=width("initial_layer_line_width",nozzle) ?: width("first_layer_line_width",nozzle)
        nominal=width("layer_height",nozzle) ?: .2f
        val firstHeight=width("first_layer_height",nominal) ?: width("initial_layer_print_height",nominal)
        var bottom=Double.POSITIVE_INFINITY
        for(i in ends.indices) {
            val top=t.heights[i]
            val delta=when {
                i<t.firstPrintLayer -> nominal
                i==t.firstPrintLayer -> firstHeight ?: top
                else -> top-t.heights[i-1]
            }
            val thickness=if(delta>.001f && delta<=2f) delta else nominal
            bottom=min(bottom,(top-thickness).toDouble())
            sizes[i*3]=thickness
            sizes[i*3+1]=if(i==t.firstPrintLayer) first ?: wall else wall
            sizes[i*3+2]=if(i==t.firstPrintLayer) first ?: general else general
        }
        floor=bottom
    }
}

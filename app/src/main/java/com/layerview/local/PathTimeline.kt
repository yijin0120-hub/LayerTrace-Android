// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import java.nio.ByteBuffer
import kotlin.math.*

/** The two native buffers remain separate. Only travel needs an extra index to recover file order. */
internal class TravelOrder {
    private var steps = IntArray(512)
    private var count = 0
    private val lifts = LiftLog()

    fun lift(extruded: Int,x: Double,y: Double,from: Double,to: Double) {
        lifts.append(extruded+count,x,y,from,to)
    }

    fun append(extruded: Int) {
        if (count == steps.size) steps = steps.copyOf(count * 2)
        steps[count] = extruded + count
        count++
    }

    fun finish(paths: ByteBuffer, travel: ByteBuffer, used: Int): PathTimeline {
        val distance = DoubleArray(paths.limit()/24 + used + 1)
        var hops = 0
        for (step in 0 until distance.lastIndex) {
            val moving = hops < used && steps[hops] == step
            val index = if (moving) hops++ else step - hops
            val data = if (moving) travel else paths
            val pos = index * 24
            val dx = (data.getFloat(pos+8) - data.getFloat(pos)).toDouble()
            val dy = (data.getFloat(pos+12) - data.getFloat(pos+4)).toDouble()
            val length = hypot(dx,dy) * (if (moving) .25 else 1.0)
            distance[step+1] = max(Math.nextUp(distance[step]), distance[step] + max(.000001,length))
        }
        lifts.index(distance)
        return PathTimeline(steps.copyOf(used),distance,lifts)
    }
}

internal data class Cursor(
    val layer: Int, val paths: Int, val hops: Int, val role: Int, val fraction: Double,
    val x: Double, val y: Double, val z: Double, val lifting: Boolean = false
)

class PathTimeline internal constructor(private val travelSteps: IntArray, private val distance: DoubleArray,
                                        internal val lifts: LiftLog) {
    val length get() = distance.last()
    val animationLength get() = length + lifts.extra
    internal fun animationStart(t: Trace, layer: Int) =
        start(t,layer) + lifts.before(t.layerStart(layer)+t.travelStart(layer))

    internal fun animationCursor(t: Trace, position: Double): Cursor {
        val n=lifts.started(position)
        if (n==0) return locate(t,position)
        val i=n-1
        if (position < lifts.end(i)) {
            val step=lifts.step(i)
            return lifts.interpolate(i,position,locate(t,distance[step]))
        }
        return locate(t,position-lifts.offset(n))
    }
    fun start(t: Trace, layer: Int) = distance[t.layerStart(layer) + t.travelStart(layer)]
    fun end(t: Trace, layer: Int) = distance[t.ends[layer] + t.travelEnds[layer]]

    // An exact boundary belongs to the next segment. Never round-trip through the UI slider.
    internal fun locate(t: Trace, position: Double): Cursor {
        val at = position.coerceIn(0.0,length)
        val found = distance.binarySearch(at)
        val step = if (found>=0) min(found,distance.lastIndex-1) else -found-2
        val match = travelSteps.binarySearch(step)
        val hops = if (match>=0) match else -match-1
        val paths = step-hops
        val data = if (match>=0) t.travel else t.bytes
        val offset = 24 * if (match>=0) hops else paths
        val fraction = (at-distance[step]) / (distance[step+1]-distance[step])
        fun lerp(pos: Int): Double {
            val first = data.getFloat(pos).toDouble()
            return first + (data.getFloat(pos+8)-first)*fraction
        }
        var lo = 0
        var hi = t.ends.lastIndex
        while (lo < hi) {
            val mid = (lo+hi) ushr 1
            if (step < t.ends[mid]+t.travelEnds[mid]) hi=mid else lo=mid+1
        }
        return Cursor(lo,paths,hops,data.getFloat(offset+20).toInt(),fraction,
            lerp(offset),lerp(offset+4),data.getFloat(offset+16).toDouble())
    }
}

internal const val ANIMATION_DURATION_MS=160000.0

/** Weighted distances share a coordinate system between full and single-layer playback. */
internal class PlaybackRange(t: Trace, layer: Int?, animation: Boolean=false) {
    val start = if (layer==null) 0.0 else t.timeline.start(t,layer)
    val end = if(animation) t.timeline.animationLength else if (layer==null) t.timeline.length else t.timeline.end(t,layer)
    private val length = end-start
    val durationMs = if(animation) ANIMATION_DURATION_MS else if (layer==null) min(440000.0,40000.0+3.4*length)
        else min(128000.0,34000.0+20.0*length)

    fun seek(progress: Double) = when {
        progress<=0.0 -> start
        progress>=1.0 -> end
        else -> start+length*progress
    }

    fun progress(position: Double) = ((position-start)/length).coerceIn(0.0,1.0)

    fun advance(anchor: Double, elapsedMs: Double, speed: Float) =
        min(end,anchor + max(0.0,elapsedMs)*speed*length/durationMs)
}

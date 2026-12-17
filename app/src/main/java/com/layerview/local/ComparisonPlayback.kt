// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver

/** The two canvases must publish the completed height before the clock can advance. */
@Stable
internal class ComparisonPlayback(start:Int, fraction:Double=1.0, following:Boolean=false) {
    var index by mutableIntStateOf(start)
        private set
    var progress by mutableDoubleStateOf(fraction)
        private set
    private var continuous by mutableStateOf(following)
    var playing by mutableStateOf(false)
        private set

    fun pause() { playing=false }

    fun seek(target:Int) {
        pause()
        index=target
        progress=1.0
        continuous=false
    }

    fun toggle(last:Int) {
        if(playing) return pause()
        if(progress>=1.0) {
            if(index==last) index=0
            progress=0.0
            continuous=false
        }
        playing=true
    }

    // Do not replay a coarse layer on each finer step. Explicit Play always starts
    // both sides at the requested height, even if a previous height also matched.
    fun hold(heights:HeightIndex,scale:ComparisonScale,layer:Int,single:Boolean):Boolean =
        continuous && index>0 && heights.layer(scale.heights[index-1],!single)==layer

    fun advance(elapsedMs:Double,speed:Float,scale:ComparisonScale,shown:Int?,complete:Boolean) {
        if(!playing || shown!=index || (progress==0.0 && complete)) return
        if(progress<1.0) {
            progress=(progress+elapsedMs.coerceAtLeast(0.0)*speed/scale.msPerHeight).coerceAtMost(1.0)
        } else if(complete) {
            if(index==scale.heights.lastIndex) return pause()
            index++
            progress=0.0
            continuous=true
        }
    }

    companion object {
        // A restored screen resumes paused and keeps its exact in-layer position.
        val saver=listSaver<ComparisonPlayback,Any>(
            save={ listOf(it.index,it.progress,it.continuous) },
            restore={ ComparisonPlayback(it[0] as Int,it[1] as Double,it[2] as Boolean) }
        )
    }
}

// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.round

// The saved pose is always the destination. The renderer can temporarily sample
// a point along the way without writing intermediate values to saved state.
internal data class CameraPosition(val yaw:Double,val pitch:Double,val zoom:Float,val x:Float,val y:Float) {
    fun towards(end:CameraPosition,t:Float):CameraPosition {
        if(t<=0f) return this
        if(t>=1f) return end
        val turn=2*PI
        val delta=end.yaw-yaw
        return CameraPosition(yaw+(delta-round(delta/turn)*turn)*t,pitch+(end.pitch-pitch)*t,
            zoom+(end.zoom-zoom)*t,x+(end.x-x)*t,y+(end.y-y)*t)
    }
}

@Stable
internal class CameraMotion {
    private var job:Job?=null
    var frame by mutableStateOf<CameraPosition?>(null)
        private set

    fun start(scope:CoroutineScope,from:CameraPosition,to:CameraPosition,ms:Int) {
        val origin=frame ?: from
        stop()
        if(origin==to) return
        frame=origin
        job=scope.launch(start=CoroutineStart.LAZY) {
            try {
                animate(0f,1f,animationSpec=tween(ms,easing=FastOutSlowInEasing)) { t,_ ->
                    frame=origin.towards(to,t)
                }
            } finally {
                // A new tap may have started a different animation on the same pose.
                if(job===coroutineContext[Job]) frame=null
            }
        }
        job?.start()
    }

    fun stop():CameraPosition? {
        val current=frame
        job?.cancel()
        job=null
        frame=null
        return current
    }
}

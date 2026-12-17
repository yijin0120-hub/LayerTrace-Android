// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.PI
import kotlinx.coroutines.CoroutineScope

// The canvas and the sidebar share the camera, including across rotation and tab changes.
@Stable
internal class PathPose(private val demo:Boolean) {
    var view by mutableIntStateOf(1)
        private set
    var yaw by mutableDoubleStateOf(ORBIT_YAW)
    var pitch by mutableDoubleStateOf(ORBIT_PITCH)
    var zoom by mutableFloatStateOf(if(demo) 1.22f else 1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var shell by mutableStateOf(false)

    private val motion=CameraMotion()
    private fun destination()=CameraPosition(yaw,pitch,zoom,panX,panY)
    val camera get()=motion.frame ?: destination()
    val animating get()=motion.frame!=null

    fun moveTo(scope:CoroutineScope,index:Int) {
        val from=destination()
        changeView(index)
        motion.start(scope,from,destination(),280)
    }

    fun zoomBy(scope:CoroutineScope,factor:Float) {
        val from=destination()
        scaleBy(factor)
        motion.start(scope,from,destination(),165)
    }

    fun takeOver() {
        val current=motion.stop() ?: return
        // Keep orthographic presets axis-aligned when interrupting a camera turn.
        if(view==1) {
            yaw=current.yaw
            pitch=current.pitch
        }
        panX=current.x
        panY=current.y
        zoom=current.zoom
    }

    fun scaleBy(factor:Float,anchor:Offset=Offset.Zero,dx:Float=0f,dy:Float=0f) {
        val next=(zoom*factor).coerceIn(.35f,24f)
        panX=anchoredPan(panX,anchor.x,dx,zoom,next)
        panY=anchoredPan(panY,anchor.y,dy,zoom,next)
        zoom=next
    }

    fun transform(dx:Float,dy:Float,factor:Float,multi:Boolean,size:IntSize,anchor:Offset=Offset.Zero) {
        if (view==1 && !multi) {
            yaw=(yaw+dx*.007)%(2*PI)
            pitch=(pitch+dy*.006).coerceIn(-1.56,1.56)
        } else {
            scaleBy(factor,anchor,dx/size.width.coerceAtLeast(1),dy/size.height.coerceAtLeast(1))
        }
    }

    fun changeView(index:Int) {
        view=index
        zoom=if(demo && index==1) 1.22f else 1f
        panX=0f
        panY=0f
        yaw=when(index) { 1 -> ORBIT_YAW; 3 -> PI/2; else -> 0.0 }
        pitch=when(index) { 0 -> PI/2; 1 -> ORBIT_PITCH; else -> 0.0 }
    }

    companion object {
        private const val ORBIT_YAW=-.68
        private const val ORBIT_PITCH=.59
        fun saver(demo:Boolean)=listSaver<PathPose,Any>(
            save={ listOf(it.view,it.yaw,it.pitch,it.zoom,it.panX,it.panY,it.shell) },
            restore={ values -> PathPose(demo).apply {
                view=values[0] as Int
                yaw=values[1] as Double
                pitch=values[2] as Double
                zoom=values[3] as Float
                panX=values[4] as Float
                panY=values[5] as Float
                shell=values[6] as Boolean
            } }
        )
    }
}

@Composable
internal fun PathViewControls(pose:PathPose) {
    val scope=rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        listOf(R.string.top,R.string.orbit,R.string.front,R.string.side).forEachIndexed { i,label ->
            val active = pose.view==i
            val fill by androidx.compose.animation.animateColorAsState(if(active) green else tint,
                androidx.compose.animation.core.tween(150),label="camera")
            Box(Modifier.weight(1f).heightIn(min=47.dp).clip(RoundedCornerShape(8.dp))
                .selectable(active,role=Role.Tab) { pose.moveTo(scope,i) },contentAlignment=Alignment.Center) {
                Box(Modifier.fillMaxWidth().heightIn(min=32.dp).background(fill,RoundedCornerShape(8.dp)),
                    contentAlignment=Alignment.Center) {
                    Text(stringResource(label),fontSize=12.sp,color=if(active) Color.White else muted,
                        fontWeight=if(active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

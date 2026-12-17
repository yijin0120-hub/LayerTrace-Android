// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.*
import java.text.NumberFormat
import kotlin.math.floor
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider

// The thumb may be at either screen edge. Prefer the free space above a finger
// and avoid moving the track or changing the measured height of the controls.
internal class ScrubPosition(private val gap:Int):PopupPositionProvider {
    override fun calculatePosition(anchorBounds:IntRect,windowSize:IntSize,layoutDirection:LayoutDirection,
                                   popupContentSize:IntSize):IntOffset {
        val x=anchorBounds.center.x-popupContentSize.width/2
        val above=anchorBounds.top-gap-popupContentSize.height
        val y=if(above>=0) above else anchorBounds.bottom+gap
        return IntOffset(x.coerceIn(0,(windowSize.width-popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0,(windowSize.height-popupContentSize.height).coerceAtLeast(0)))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PathSlider(value:Float,maximum:Float,modifier:Modifier,onScrub:(Boolean)->Unit,
                        hint:@Composable ()->String,change:(Float)->Unit) {
    val source=remember { MutableInteractionSource() }
    val dragging by source.collectIsDraggedAsState()
    val notify by rememberUpdatedState(onScrub)
    if(dragging) DisposableEffect(source) {
        notify(true)
        onDispose { notify(false) }
    }
    val size by animateFloatAsState(if(dragging) 1.25f else 1f,tween(140),label="slider thumb")
    Slider(value,change,modifier,valueRange=0f..maximum,interactionSource=source,
        thumb={
            Box(Modifier.size(17.dp)) {
                Box(Modifier.matchParentSize().graphicsLayer { scaleX=size;scaleY=size }
                    .shadow(3.dp,CircleShape).background(green,CircleShape))
                if(dragging) {
                    val gap=with(LocalDensity.current) { 23.dp.roundToPx() }
                    val label=hint()
                    Popup(remember(gap) { ScrubPosition(gap) }) {
                        Text(label,Modifier.padding(horizontal=6.dp).background(ink,RoundedCornerShape(12.dp))
                            .border(1.dp,Color(0x88ffffff),RoundedCornerShape(12.dp))
                            .padding(horizontal=12.dp,vertical=7.dp),color=Color.White,fontSize=13.sp,
                            fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        },
        track={ state ->
            Box(Modifier.fillMaxWidth().height(4.dp).background(tint,round)) {
                Box(Modifier.fillMaxWidth(state.value/maximum).fillMaxHeight().background(green,round))
            }
        })
}

// The two halves of the play triangle separate into pause bars without swapping layouts.
@Composable
internal fun PlayMark(playing:Boolean) {
    val phase by animateFloatAsState(if(playing) 1f else 0f,tween(165,easing=easeOut),label="play mark")
    val path=remember { Path() }
    Canvas(Modifier.size(14.dp)) {
        val t=phase
        val w=size.width
        val h=size.height
        fun segment(left:Float,right:Float,a:Float,b:Float) {
            path.reset()
            path.moveTo(left*w,a*h)
            path.lineTo(right*w,b*h)
            path.lineTo(right*w,(1-b)*h)
            path.lineTo(left*w,(1-a)*h)
            path.close()
            drawPath(path,Color.White)
        }
        segment(.15f,.53f-.14f*t,.08f,.29f-.21f*t)
        segment(.52f+.09f*t,.91f-.06f*t,.29f-.21f*t,.5f-.42f*t)
    }
}

@Composable
internal fun PlaybackControls(player:PathPlayer,number:NumberFormat,showMotion:Boolean=false,compactMotion:Boolean=false) {
    val play = when {
        player.playing -> R.string.pause
        player.finished -> R.string.replay
        player.animation -> R.string.animation_play
        else -> R.string.play_motion
    }
    val label=stringResource(R.string.play_scope)
    val shape=RoundedCornerShape(if(player.animation) 9.dp else 18.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale=LocalDensity.current.fontScale.coerceAtLeast(1f)
        val compact=maxWidth/fontScale<286.dp
        val scroll=maxWidth/fontScale<218.dp
        val row=if(scroll) Modifier.horizontalScroll(rememberScrollState()).width(288.dp*fontScale)
            else Modifier.fillMaxWidth()
        val playLabel=stringResource(play)
        val short=compact && !player.playing && !player.finished
        Row(row,horizontalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 6.dp),verticalAlignment=Alignment.CenterVertically) {
            val playWidth=if(player.animation) Modifier.width((if(compact) 88.dp else 130.dp)*fontScale)
                else Modifier.weight(1.52f)
            Button(player::playPause,playWidth.semantics { contentDescription=playLabel },
                shape=shape,contentPadding=PaddingValues(horizontal=2.dp)) {
                PlayMark(player.playing)
                Spacer(Modifier.width(4.dp))
                Text(if(short) stringResource(R.string.compare_play) else playLabel,
                    Modifier.clearAndSetSemantics {},fontSize=13.sp,lineHeight=16.sp,maxLines=1,
                    textAlign=TextAlign.Center)
            }
            TextButton({player.seek(0f)},if(player.animation) Modifier.widthIn(min=64.dp) else Modifier.weight(1.16f),
                shape=shape,contentPadding=PaddingValues(horizontal=3.dp),
                colors=ButtonDefaults.textButtonColors(containerColor=tint,contentColor=green)) {
                Text(stringResource(R.string.rewind),fontSize=12.sp,lineHeight=16.sp,maxLines=1,textAlign=TextAlign.Center)
            }
            if(!player.animation) TextButton(player::switchRange,Modifier.weight(.85f).semantics {
                selected=player.layerOnly
                contentDescription=label
            },shape=shape,contentPadding=PaddingValues(0.dp),
                colors=ButtonDefaults.textButtonColors(containerColor=if(player.layerOnly) green else tint,
                    contentColor=if(player.layerOnly) Color.White else green)) {
                Text(stringResource(if(player.layerOnly) R.string.play_layer else R.string.play_all),fontSize=12.sp,maxLines=1)
            }
            if(player.animation) Spacer(Modifier.weight(1f))
            SpeedMenu(player.speed,number,if(player.animation) Modifier.width(52.dp*fontScale) else Modifier.weight(.88f),shape) { player.speed=it }
        }
    }
    val progress=player.progress
    val percentFormat=remember(number) {
        (number.clone() as NumberFormat).apply { minimumFractionDigits=1; maximumFractionDigits=1 }
    }
    val percent=percentFormat.format(floor(progress*1000)/10)+"%"
    val progressTitle=stringResource(if(player.animation) R.string.animation_progress else R.string.path_progress)
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        PathSlider(progress.toFloat(),1f,Modifier.weight(1f).semantics {
            contentDescription=progressTitle
            stateDescription=percent
        },player::scrub,{ percent+"  ·  "+player.scrubLabel(number) },player::seek)
        if(!showMotion) Column(Modifier.width(72.dp),horizontalAlignment=Alignment.End) {
            Text(percent,fontSize=13.sp,lineHeight=16.sp,fontWeight=FontWeight.SemiBold,color=green)
            val status=when {
                player.finished -> stringResource(R.string.play_done)
                progress==0.0 -> stringResource(R.string.animation_ready)
                else -> player.trace.layerLabel(player.visibleLayer,number)
            }
            Text(status,fontSize=11.sp,lineHeight=15.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
        } else if(compactMotion) MotionLabel(player,number,Modifier.width(118.dp),percent)
    }
    if(showMotion && !compactMotion) Row(Modifier.fillMaxWidth().padding(horizontal=5.dp).padding(bottom=7.dp),
        verticalAlignment=Alignment.CenterVertically) {
        MotionLabel(player,number,Modifier.weight(1f))
        Text(percent,fontSize=13.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold,color=green)
    }
}

@Composable
internal fun MotionLabel(player:PathPlayer,number:NumberFormat,modifier:Modifier=Modifier,percent:String?=null) {
    val cursor=player.labelCursor
    val role=cursor?.role
    val name=when(role) {
        0 -> R.string.outer
        1 -> R.string.inner
        2 -> R.string.surface
        3 -> R.string.infill
        4 -> R.string.support
        5 -> R.string.other
        6 -> if(cursor.lifting) R.string.animation_lift else R.string.travel_label
        else -> if(player.finished) R.string.play_done else R.string.play_idle
    }
    val z=cursor?.z ?: player.trace.heights[player.layer].toDouble()
    val prefix=if (player.animation && cursor!=null && kotlin.math.abs(z-player.trace.heights[cursor.layer])>.001)
        stringResource(R.string.nozzle_z)+" " else "Z "
    val height=prefix+number.format(z)+" mm"
    val roleLabel:@Composable RowScope.()->Unit={
        Box(Modifier.size(9.dp).background(if(role==null) green else Color(palette[role] or 0xff000000.toInt()),CircleShape))
        Text(stringResource(name),fontSize=12.sp,lineHeight=16.sp,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis,
            modifier=Modifier.weight(1f,fill=false))
    }
    if(percent==null) {
        Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            roleLabel()
            Text(height,fontSize=12.sp,color=muted,maxLines=1)
        }
    } else Column(modifier,horizontalAlignment=Alignment.End) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.End)) {
            Text(height,Modifier.weight(1f,fill=false),fontSize=11.sp,lineHeight=16.sp,color=muted,maxLines=1)
            Text(percent,fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.SemiBold,color=green,maxLines=1)
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp,Alignment.End),
            content=roleLabel)
    }
}

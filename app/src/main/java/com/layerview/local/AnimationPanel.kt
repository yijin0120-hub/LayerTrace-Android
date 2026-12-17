// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.text.NumberFormat

@Composable
internal fun AnimationStatus(player: PathPlayer, number: NumberFormat) {
    val duration=(ANIMATION_DURATION_MS/1000).toInt()
    fun timestamp(seconds: Int)=(seconds/60).toString()+":"+(seconds%60).toString().padStart(2,'0')
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        MotionLabel(player,number,Modifier.weight(1f))
        Text(stringResource(R.string.animation_time)+"  "+timestamp((player.progress*duration).toInt())+
            " / "+timestamp(duration),fontSize=12.sp,color=muted,lineHeight=17.sp)
    }
}

@Composable
internal fun AnimationLayer(player: PathPlayer, number: NumberFormat, jump: ()->Unit) {
    val t=player.trace
    val layer=player.visibleLayer
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val detailed=maxWidth/LocalDensity.current.fontScale>=276.dp
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(t.layerLabel(layer,number,total=detailed),
                Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=15.sp,lineHeight=19.sp,
                maxLines=1,overflow=TextOverflow.Ellipsis)
            Text("Z "+number.format(t.heights[layer])+" mm",
                Modifier.background(tint,RoundedCornerShape(8.dp)).padding(horizontal=8.dp,vertical=6.dp),
                fontSize=12.sp,lineHeight=16.sp,color=green,fontWeight=FontWeight.Medium)
            if(t.heights.size>1) SmallAction(stringResource(R.string.locate),click=jump)
        }
    }
}

@Composable
internal fun AnimationDetails(player:PathPlayer,number:NumberFormat,jump:()->Unit) {
    Panel {
        AnimationStatus(player,number)
        HorizontalDivider(Modifier.padding(top=8.dp),color=line)
        AnimationLayer(player,number,jump)
        LayerStepper(player,number)
    }
    Text(stringResource(R.string.animation_note),Modifier.padding(horizontal=9.dp),
        fontSize=12.sp,lineHeight=17.sp,color=muted)
    if(player.trace.travelLimited || player.trace.timeline.lifts.limited)
        Text(stringResource(R.string.animation_limited),Modifier.padding(horizontal=9.dp),
            fontSize=12.sp,lineHeight=17.sp,color=muted)
}

@Composable
internal fun AnimationFocus(player: PathPlayer, number: NumberFormat, jump: ()->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=8.dp)) {
        if(maxWidth>=640.dp) Row(verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f)) { PlaybackControls(player,number) }
            Column(Modifier.weight(1f)) {
                AnimationLayer(player,number,jump)
                AnimationStatus(player,number)
                LayerStepper(player,number)
            }
        } else Column {
            Spacer(Modifier.height(7.dp))
            Panel {
                PlaybackControls(player,number)
                AnimationStatus(player,number)
                AnimationLayer(player,number,jump)
                LayerStepper(player,number)
            }
        }
    }
}

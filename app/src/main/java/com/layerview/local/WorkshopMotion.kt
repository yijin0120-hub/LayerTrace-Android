// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

internal val easeOut=CubicBezierEasing(0f,0f,.58f,1f)

// Only display lightweight pages twice during a crossfade. The live preview
// always has a single renderer, even while its frame is changing.
@Composable
internal fun <T> SectionSwap(target:T,modifier:Modifier=Modifier,content:@Composable (T)->Unit) {
    val shift=with(LocalDensity.current) { 13.dp.roundToPx() }
    AnimatedContent(target,modifier,transitionSpec={
        (fadeIn(tween(180,easing=easeOut))+slideInVertically(tween(230,easing=easeOut)) { minOf(it/12,shift) })
            .togetherWith(fadeOut(tween(100))).using(null)
    },label="section") { content(it) }
}

@Composable
internal fun Modifier.pageEntrance(tab:Tab):Modifier {
    val launched=remember { mutableStateOf(false) }
    val firstPage=remember(tab) { !launched.value }
    SideEffect { launched.value=true }
    if(tab==Tab.Preview) return this
    val enter=remember(tab) { Animatable(0f) }
    LaunchedEffect(enter) {
        enter.animateTo(1f,if(firstPage) tween(300,20,easeOut) else tween(230,easing=easeOut))
    }
    // A clamped blur on the whole page extends the first/last card pixels into the gutters.
    return graphicsLayer {
        val remaining=1f-enter.value
        alpha=1f-.85f*remaining
        translationY=remaining*(if(firstPage) 12.dp else 10.dp).toPx()
    }
}

@Composable
internal fun Modifier.headerEntrance(key:Any):Modifier {
    val enter=remember(key) { Animatable(0f) }
    LaunchedEffect(enter) { enter.animateTo(1f,tween(220,easing=easeOut)) }
    return graphicsLayer {
        alpha=.28f+.72f*enter.value
        translationY=(enter.value-1f)*5.dp.toPx()
    }
}

@Composable
internal fun Modifier.pressFeedback(source:MutableInteractionSource,scale:Float):Modifier {
    val factor=remember(source) { Animatable(1f) }
    LaunchedEffect(source,scale) {
        source.interactions.filter { it is PressInteraction }.collectLatest { event ->
            when(event) {
                is PressInteraction.Press -> factor.animateTo(scale,tween(85,easing=easeOut))
                is PressInteraction.Release -> {
                    // Scrollable parents can deliver press and release on the same frame.
                    if(factor.value>scale+.01f) factor.animateTo(scale,tween(55,easing=easeOut))
                    factor.animateTo(1f,spring(dampingRatio=.78f,stiffness=560f))
                }
                is PressInteraction.Cancel -> factor.animateTo(1f,tween(110))
            }
        }
    }
    return graphicsLayer { scaleX=factor.value; scaleY=factor.value }
}

private class FramePlacement(var full:Boolean) {
    var bounds:Rect?=null
    var origin by mutableStateOf<Rect?>(null)
    var destination by mutableStateOf<Rect?>(null)
    val progress=Animatable(1f)
}

// Measure the canvas once in its destination layout. Only transform its existing
// layer during the transition. Ordinary scrolling and rotation never start a move.
@Composable
internal fun ViewportFrame(modifier:Modifier,full:Boolean,content:@Composable BoxScope.()->Unit) {
    val frame=remember { FramePlacement(full) }
    val scope=rememberCoroutineScope()
    Box(modifier.onGloballyPositioned { coordinates ->
        val rect=Rect(coordinates.positionInRoot(),coordinates.size.toSize())
        val last=frame.bounds
        frame.bounds=rect
        if(last!=null && frame.full!=full && !last.isEmpty && !rect.isEmpty) {
            val previous=frame.origin
            frame.origin=if(previous==null) last else lerp(previous,last,frame.progress.value)
            frame.destination=rect
            scope.launch(start=CoroutineStart.UNDISPATCHED) {
                frame.progress.snapTo(0f)
                frame.progress.animateTo(1f,tween(260,easing=FastOutSlowInEasing))
                frame.origin=null
                frame.destination=null
            }
        } else if(frame.origin!=null) frame.destination=rect
        frame.full=full
    }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val start=frame.origin
            val end=frame.destination
            if(start!=null && end!=null && !end.isEmpty) {
                val current=lerp(start,end,frame.progress.value)
                translationX=current.center.x-end.center.x
                translationY=current.center.y-end.center.y
                val scale=minOf(current.width/end.width,current.height/end.height)
                scaleX=scale
                scaleY=scale
            }
        },content=content)
    }
}

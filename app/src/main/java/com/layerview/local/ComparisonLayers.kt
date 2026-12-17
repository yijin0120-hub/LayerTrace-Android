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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.text.NumberFormat
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class SliceFrame(val index:Int,val image:ImageBitmap)
private data class PairRequest(val index:Int,val complete:Boolean,val left:FrameRequest?,val right:FrameRequest?)
private data class ComparisonFrame(val request:PairRequest,val a:SliceFrame?,val b:SliceFrame?)

@Composable
internal fun ComparisonLayers(a:Trace,b:Trace,scale:ComparisonScale,playback:ComparisonPlayback,
                              lastZ:MutableFloatState,showTravel:Boolean,enabled:Boolean,compact:Boolean,
                              fullscreen:Boolean,toggleFullscreen:()->Unit) {
    val last=scale.heights.lastIndex
    val locale=LocalConfiguration.current.locales[0]
    val number=remember(locale) { NumberFormat.getNumberInstance(locale).apply {isGroupingUsed=false} }
    var explicitSingle by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var travel by rememberSaveable { mutableStateOf(showTravel) }
    val index=playback.index
    val progress=playback.progress
    val playing=playback.playing
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var jump by rememberSaveable { mutableStateOf(false) }
    val pose=rememberSaveable(saver=PathPose.saver(false)) { PathPose(false).apply { changeView(0) } }
    val view=pose.view
    val single=explicitSingle ?: (view==0)
    val percent=remember(locale) { NumberFormat.getPercentInstance(locale) }
    val scope=rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    val moving=dragging || pose.animating || scrubbing
    val camera=pose.camera
    fun seek(i:Int) = playback.seek(i.coerceIn(0,last))
    var displayed by remember(scale) { mutableStateOf<ComparisonFrame?>(null) }
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner,playback) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_PAUSE) playback.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            playback.pause()
            owner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(playing,enabled,scale) {
        if(!enabled) playback.pause()
        if(playback.playing) {
            var previous=withFrameNanos { it }
            while(playback.playing) {
                val now=withFrameNanos { it }
                val shown=displayed?.request
                playback.advance((now-previous)/1e6,speed,scale,shown?.index,shown?.complete==true)
                previous=now
            }
        }
    }
    val z=scale.heights[index]
    SideEffect { lastZ.floatValue=z }
    val visibleIndex=if(playing) displayed?.request?.index ?: index else index
    if(jump) {
        LayerPicker(scale.heights,index,{ jump=false },{ seek(it);jump=false },shared=true) { i,format ->
            val height=scale.heights[i]
            Text("Z "+format.format(height)+" mm",fontSize=16.sp,fontWeight=FontWeight.Bold,color=ink)
            for(right in listOf(false,true)) {
                val trace=if(right) b else a
                val layer=(if(right) scale.right else scale.left).layer(height,!single)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(24.dp).background(if(right) compareBlue else green,round),
                        contentAlignment=Alignment.Center) {
                        Text(if(right) "B" else "A",fontSize=12.sp,color=Color.White,fontWeight=FontWeight.Bold)
                    }
                    Text(if(layer==null) stringResource(R.string.compare_none)
                        else stringResource(R.string.layer_match,format.format(trace.printLayerNumber(layer)),
                            format.format(trace.heights[layer])),color=if(layer==null) muted else ink,
                        fontSize=13.sp,lineHeight=17.sp)
                }
            }
        }
    }

    var size by remember { mutableStateOf(IntSize.Zero) }
    fun request(t:Trace,heights:HeightIndex):FrameRequest? {
        val layer=heights.layer(z,!single) ?: return null
        val held=playback.hold(heights,scale,layer,single)
        return FrameRequest(size,camera.yaw,camera.pitch,camera.zoom,camera.x,camera.y,layer,single,0,false,travel,
            if(held) null else layerCursor(t,layer,progress),moving,orbit=view==1)
    }
    val requests by rememberUpdatedState(PairRequest(index,progress>=1.0,request(a,scale.left),request(b,scale.right)))
    LaunchedEffect(scale) {
        val left=PlaybackCache()
        val right=PlaybackCache()
        snapshotFlow { requests }.conflate().collect { next ->
            val viewport=next.left?.size ?: next.right?.size
            if(viewport!=null && viewport.width>0 && viewport.height>0) {
                val old=displayed
                // Publish both frames together, reusing a completed side when only its peer advances.
                displayed=withContext(renderer) {
                    fun draw(r:FrameRequest?,t:Trace,cache:PlaybackCache)=r?.let {
                        SliceFrame(it.layer,it.render(t,cache,scale.bounds))
                    }
                    ComparisonFrame(next,
                        if(next.left==old?.request?.left) old?.a else draw(next.left,a,left),
                        if(next.right==old?.request?.right) old?.b else draw(next.right,b,right))
                }
            }
        }
    }
    val gestures=Modifier.canvasGestures(view,{ dragging=it },pose::takeOver) { delta,factor,multi,anchor ->
        pose.transform(delta.x,delta.y,factor,multi,size,anchor)
    }
    val heightLabel=stringResource(R.string.compare_height)
    val visibleZ="Z "+number.format(scale.heights[visibleIndex])+" mm"
    val heightButton:@Composable ()->Unit={
        TextButton({playback.pause();jump=true},Modifier.widthIn(min=88.dp)
            .semantics { contentDescription=heightLabel },
            shape=RoundedCornerShape(11.dp),contentPadding=PaddingValues(horizontal=8.dp),
            colors=ButtonDefaults.textButtonColors(containerColor=tint,contentColor=green)) {
            Text("$visibleZ  ▾",fontSize=13.sp,maxLines=1,fontWeight=FontWeight.SemiBold)
        }
    }
    val zoomButtons:@Composable ()->Unit={
        ZoomControls(percent.format(camera.zoom),true,
            {pose.zoomBy(scope,it)},{pose.moveTo(scope,view)})
    }
    val end=index==last && progress>=1
    val playLabel=when {playing -> R.string.pause; end -> R.string.replay; else -> R.string.compare_play}
    val controls:@Composable RowScope.()->Unit={
        Button({ playback.toggle(last) },Modifier.widthIn(min=if(compact) 72.dp else 80.dp),contentPadding=PaddingValues(horizontal=8.dp)) {
            PlayMark(playing)
            Spacer(Modifier.width(4.dp))
            Text(stringResource(playLabel),fontSize=13.sp,maxLines=1)
        }
        SpeedMenu(speed,number,Modifier.width(if(compact) 48.dp else 54.dp)) { speed=it }
        val toggle=stringResource(R.string.toggle_layers)
        SmallAction(stringResource(if(single) R.string.single_layer else R.string.cumulative),
            Modifier.semantics { selected=single; contentDescription=toggle }) { explicitSingle=!single }
        TextButton({travel=!travel},Modifier.semantics { selected=travel },
            shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(horizontal=8.dp),
            colors=ButtonDefaults.textButtonColors(containerColor=if(travel) green else tint,
                contentColor=if(travel) Color.White else green)) {
            Text(stringResource(R.string.travel_label),fontSize=12.sp,maxLines=1)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide=maxWidth>maxHeight
        val combined=compact && wide && maxHeight<420.dp
        val short=wide && maxHeight<250.dp
        val fontScale=LocalDensity.current.fontScale.coerceAtLeast(1f)
        val minTools=520.dp*fontScale
        val toolRow=if(combined && maxWidth<minTools) Modifier.horizontalScroll(rememberScrollState()).width(minTools)
            else Modifier.fillMaxWidth()
        val inlineZoom=wide && maxWidth>=482.dp*fontScale
        val zoomRow=if(maxWidth<282.dp*fontScale) Modifier.horizontalScroll(rememberScrollState())
            else Modifier.fillMaxWidth()
        Column(Modifier.fillMaxSize().sectionEntrance(Unit)) {
            Row(toolRow,verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                listOf(R.string.top,R.string.orbit,R.string.front,R.string.side).forEachIndexed { i,label ->
                    val fill by androidx.compose.animation.animateColorAsState(if(view==i) green else tint,
                        androidx.compose.animation.core.tween(150),label="comparison view")
                    TextButton({if(view!=i) pose.moveTo(scope,i)},Modifier.weight(1f).semantics { selected=view==i },
                        contentPadding=PaddingValues(0.dp),shape=RoundedCornerShape(12.dp),
                        colors=ButtonDefaults.textButtonColors(containerColor=fill,
                            contentColor=if(view==i) Color.White else green)) {
                        Text(stringResource(label),fontSize=13.sp,maxLines=1)
                    }
                }
                if(combined) controls()
            }
            if(!inlineZoom) Row(zoomRow.padding(bottom=4.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                heightButton()
                Spacer(Modifier.weight(1f))
                zoomButtons()
            }
            val pane:@Composable (Boolean,Modifier)->Unit={ right,modifier ->
                val frame=if(right) displayed?.b else displayed?.a
                val trace=if(right) b else a
                val letter=if(right) "B" else "A"
                Box(modifier.clip(round).background(Brush.radialGradient(listOf(Color(0xff294039),Color(0xff172c27))))
                    .then(if(!right) Modifier.onSizeChanged { size=it } else Modifier)) {
                    if(frame!=null) Image(frame.image,trace.layerDescription(frame.index),
                        Modifier.fillMaxSize())
                    else if(displayed==null) CircularProgressIndicator(Modifier.align(Alignment.Center),color=tint)
                    else Text(stringResource(R.string.compare_none),Modifier.align(Alignment.Center),color=tint,fontSize=13.sp)
                    // The gesture detector consumes the initial pointer pass. Keep it behind the
                    // full-screen action so the button can receive the entire tap.
                    Spacer(Modifier.matchParentSize().then(gestures))
                    val detail=when {
                        frame==null -> ""
                        short -> "  "+trace.layerLabel(frame.index,number)+"\nZ "+number.format(trace.heights[frame.index])+" mm"
                        else -> "   "+stringResource(R.string.layer_match,
                            number.format(trace.printLayerNumber(frame.index)),number.format(trace.heights[frame.index]))
                    }
                    Text(letter+detail,Modifier.padding(7.dp).background(if(right) compareBlue else green,
                        if(short) RoundedCornerShape(9.dp) else round)
                        .padding(horizontal=if(short) 7.dp else 10.dp,vertical=3.dp),
                        fontSize=if(short) 11.sp else 12.sp,lineHeight=if(short) 14.sp else 16.sp,color=Color.White)
                    if(!right) ExpandButton(fullscreen,Modifier.align(Alignment.TopEnd).padding(6.dp),toggleFullscreen)
                }
            }
            ViewportFrame(Modifier.fillMaxWidth().weight(1f),fullscreen) {
                if(wide) Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    pane(false,Modifier.weight(1f).fillMaxHeight())
                    pane(true,Modifier.weight(1f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    pane(false,Modifier.weight(1f).fillMaxWidth())
                    pane(true,Modifier.weight(1f).fillMaxWidth())
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                if(inlineZoom) heightButton()
                LayerStepButton(false,visibleIndex>0) { seek(visibleIndex-1) }
                if(last>0) PathSlider(visibleIndex.toFloat(),last.toFloat(),
                    Modifier.weight(1f).semantics {contentDescription=heightLabel;stateDescription=visibleZ},
                    { scrubbing=it; if(it) playback.pause() },{ "${visibleIndex+1}/${last+1}  ·  $visibleZ" }) {
                    val next=it.roundToInt()
                    if(playing || next!=index) seek(next)
                }
                else Spacer(Modifier.weight(1f))
                LayerStepButton(true,visibleIndex<last) { seek(visibleIndex+1) }
                Text("${visibleIndex+1}/${last+1}",color=muted,fontSize=12.sp)
                if(inlineZoom) Row(Modifier.padding(start=10.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    zoomButtons()
                }
            }
            if(!combined) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 8.dp,Alignment.CenterHorizontally),
                content=controls)
            if(!fullscreen && this@BoxWithConstraints.maxHeight>540.dp) Text(stringResource(R.string.compare_sync),Modifier.padding(vertical=6.dp),
                color=muted,fontSize=12.sp,lineHeight=16.sp)
        }
    }
}

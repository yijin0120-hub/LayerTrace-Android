// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import java.text.NumberFormat
import kotlin.math.roundToInt

// Short landscape windows need the full canvas height for the model.
internal fun usePreviewSidebar(width:Dp,height:Dp)=width>=520.dp && width>height

internal fun focusPanelWidth(width:Dp,height:Dp):Dp =
    if (width>=552.dp && width>height && height<540.dp) (width*.42f).coerceIn(272.dp,388.dp)
    else 0.dp

private val sceneMinimum=284.dp
private val sliderSpace=12.dp+106.dp
private val legendSpace=sliderSpace+31.dp
internal fun inlineMotion(room:Dp)=room<sceneMinimum+legendSpace

// Keep the Harmony scene heights as upper bounds. Reserve the measured title,
// tabs, plate selector and dock before deciding which controls fit on the first screen.
internal fun previewFrameHeight(height:Dp,mode:PreviewMode,header:Dp,dock:Dp,playback:Boolean):Dp {
    val preferred=if(mode==PreviewMode.Paths) 392.dp+47.dp+63.dp else 416.dp+40.dp+54.dp
    val room=height-header-dock
    // Keep complete controls visible when a slightly shorter canvas makes them fit.
    val short=240.dp
    val minimum=if(playback && room>=short) short else sceneMinimum
    val reserved=when {
        !playback -> 0.dp
        room<minimum+sliderSpace -> 66.dp // Keep the play row clear. Scroll for the slider.
        mode==PreviewMode.Paths && !inlineMotion(room) -> legendSpace
        else -> sliderSpace
    }
    return (room-reserved).coerceIn(minimum,preferred)
}

internal fun previewSidebarWidth(width:Dp):Dp {
    val gap=16.dp
    for (columns in 3..5) {
        val panel=(width+gap)*columns/12-gap
        if(panel>=272.dp) return panel
    }
    return (width-gap)/2
}

@Composable
internal fun PreviewHeader(vm:WorkshopState,doc:Document,compact:Boolean,favorite:@Composable ()->Unit) {
    val trace=doc.preview as? Trace
    val label=if(trace!=null) stringResource(R.string.preview_slice,
        trace.settings.target ?: stringResource(R.string.preview_unknown))
        else if(doc.name.endsWith(".stl",true)) stringResource(R.string.stl_model)
        else stringResource(R.string.assembly_model,doc.project?.target ?: stringResource(R.string.preview_unknown))
    val fileSize=if(doc.sampleBytes!=null) String.format(LocalConfiguration.current.locales[0],"%.2f MiB",doc.sampleBytes/1048576.0)
        else vm.previewBytes?.let { Formatter.formatShortFileSize(LocalContext.current,it) }
    val name:@Composable ()->Unit={
        Text(doc.displayName(vm.bundled),fontSize=if(compact) 18.sp else 23.sp,lineHeight=if(compact) 22.sp else 28.sp,
            fontWeight=FontWeight.Bold,maxLines=if(compact) 1 else 2,overflow=TextOverflow.MiddleEllipsis)
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(if(compact) 2.dp else 5.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(label,color=green,fontSize=13.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
                if(compact) name()
            }
            if(fileSize!=null) Text(fileSize,color=muted,fontSize=12.sp,lineHeight=16.sp,maxLines=1)
            if(trace!=null && !doc.builtIn) {
                Button({vm.beginCompare(true)},Modifier.height(if(compact) 34.dp else 40.dp),shape=RoundedCornerShape(10.dp),
                    contentPadding=PaddingValues(horizontal=11.dp,vertical=4.dp)) {
                    Text(stringResource(R.string.preview_compare),fontSize=14.sp,fontWeight=FontWeight.Bold)
                }
            } else if(trace==null) favorite()
        }
        if(!compact) name()
    }
}

@Composable
internal fun PlatePicker(doc:Document,side:Boolean,selectPlate:(Int)->Unit) {
    val name=doc.plates.getOrNull(doc.selected)?.substringAfterLast('/') ?: return
    var expanded by remember(doc) { mutableStateOf(false) }
    Surface(shape=round,color=Color.White,border=BorderStroke(1.dp,line)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(side) 8.dp else 12.dp)) {
            if(!side) Icon(painterResource(R.drawable.ic_printer),null,Modifier.size(20.dp),tint=green)
            Text(stringResource(R.string.plate_title),color=ink,fontSize=14.sp,fontWeight=FontWeight.Medium)
            Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) {
                if(doc.plates.size==1) {
                    Text(name,fontSize=13.sp,color=muted,maxLines=1,overflow=TextOverflow.MiddleEllipsis)
                } else Box {
                    val angle by animateFloatAsState(if(expanded) -90f else 90f,label="plate arrow")
                    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(tint)
                        .clickable(role=Role.Button,onClickLabel=stringResource(R.string.choose_plate)) { expanded=true }
                        .heightIn(min=38.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(name,Modifier.weight(1f,fill=false),color=green,fontSize=14.sp,
                            fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.MiddleEllipsis)
                        Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(16.dp).rotate(angle),tint=green)
                    }
                    PlateMenu(doc,green,expanded,{expanded=false},selectPlate)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlateMenu(doc:Document,color:Color,expanded:Boolean,dismiss:()->Unit,select:(Int)->Unit) {
    val option:@Composable (Int,String)->Unit={ i,name ->
        val current=doc.selected==i
        DropdownMenuItem(
            text={ Text(name.substringAfterLast('/'),maxLines=1,overflow=TextOverflow.MiddleEllipsis) },
            modifier=Modifier.semantics { selected=current },
            trailingIcon={if(current) Text("✓",color=color)},
            onClick={ dismiss();if(!current) select(i) })
    }
    if(doc.plates.size<=8) {
        DropdownMenu(expanded,dismiss,containerColor=Color.White,shape=round) {
            doc.plates.forEachIndexed { i,name -> option(i,name) }
        }
    } else if(expanded) {
        // A dropdown measures every entry. Large archives need a lazy list.
        ModalBottomSheet(onDismissRequest=dismiss,containerColor=Color.White) {
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.choose_plate),Modifier.weight(1f),fontWeight=FontWeight.Bold)
                ClosePanel(dismiss)
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max=420.dp),
                state=rememberLazyListState(initialFirstVisibleItemIndex=(doc.selected-1).coerceAtLeast(0))) {
                itemsIndexed(doc.plates) { i,name -> option(i,name) }
            }
        }
    }
}

@Composable
internal fun SliceModes(compact:Boolean,mode:PreviewMode,select:(PreviewMode)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val short=(compact || maxWidth<340.dp) && LocalConfiguration.current.locales[0].language!="zh"
        val labels=if(short) listOf(R.string.animation_tab,R.string.solid_tab,R.string.paths_tab)
            else PreviewMode.entries.map { it.label }
        PreviewSwitch(labels,mode.ordinal) { select(PreviewMode.entries[it]) }
    }
}

@Composable
internal fun Trace.layerLabel(index:Int,number:NumberFormat,total:Boolean=false):String {
    val layer=printLayerNumber(index)
    return when {
        layer==0 -> stringResource(R.string.priming_layer)
        total -> stringResource(R.string.layer_index,number.format(layer),number.format(printLayerCount))
        else -> stringResource(R.string.preview_layer,number.format(layer))
    }
}

@Composable
internal fun Trace.layerDescription(index:Int):String =
    if(index<firstPrintLayer) stringResource(R.string.priming_image)
    else stringResource(R.string.layer_image,printLayerNumber(index).toString())

@Composable
internal fun PrintLayerCard(player:PathPlayer,number:NumberFormat,jump:()->Unit) {
    val t=player.trace
    val layer=player.visibleLayer
    val last=t.heights.lastIndex
    val count=t.layerSize(layer)
    val moves=count+t.travelEnds[layer]-t.travelStart(layer)
    Panel {
        Row(Modifier.fillMaxWidth().padding(top=4.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            Column(Modifier.weight(1f)) {
                Text(t.layerLabel(layer,number),fontSize=20.sp,
                    lineHeight=24.sp,fontWeight=FontWeight.Bold)
                Text(stringResource(R.string.preview_total,number.format(t.printLayerCount)),fontSize=12.sp,lineHeight=17.sp,color=muted)
            }
            Text("Z "+number.format(t.heights[layer])+" mm",
                Modifier.background(tint,RoundedCornerShape(8.dp)).padding(horizontal=9.dp,vertical=6.dp),
                fontSize=13.sp,lineHeight=17.sp,color=green,fontWeight=FontWeight.Medium)
            if(last>0) SmallAction(stringResource(R.string.locate),click=jump)
        }
        LayerStepper(player,number)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Text(if(t.travelLimited) stringResource(R.string.layer_segments,number.format(count))
                else stringResource(R.string.preview_moves,number.format(moves),number.format(count)),
                Modifier.weight(1f),fontSize=12.sp,lineHeight=17.sp,color=muted)
            if(last>0) SmallAction(stringResource(if(player.single) R.string.single_layer else R.string.cumulative)) {
                player.single=!player.single
            }
        }
    }
}

@Composable
internal fun LayerStepButton(forward:Boolean,enabled:Boolean,step:()->Unit) {
    val label=stringResource(if(forward) R.string.next else R.string.previous)
    val interaction=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    IconButton(step,Modifier.pressFeedback(interaction,.91f),enabled=enabled,interactionSource=interaction) {
        Box(Modifier.size(38.dp).background(if(enabled) tint else paper,RoundedCornerShape(10.dp)),
            contentAlignment=Alignment.Center) {
            Icon(painterResource(R.drawable.ic_arrow),label,Modifier.size(19.dp).rotate(if(forward) 0f else 180f),
                tint=if(enabled) green else muted.copy(alpha=.42f))
        }
    }
}

@Composable
internal fun PathPlayer.scrubLabel(number:NumberFormat):String {
    val index=visibleLayer
    return trace.layerLabel(index,number)+" · Z "+number.format(trace.heights[index])+" mm"
}

@Composable
internal fun LayerStepper(player:PathPlayer,number:NumberFormat,modifier:Modifier=Modifier) {
    val layer=player.visibleLayer
    val last=player.trace.heights.lastIndex
    if(last>0) Row(modifier,verticalAlignment=Alignment.CenterVertically) {
        val description=player.trace.layerLabel(layer,number,total=true)
        val title=stringResource(R.string.select_layer)
        LayerStepButton(false,layer>0) { player.selectLayer(layer-1) }
        PathSlider(layer.toFloat(),last.toFloat(),Modifier.weight(1f).semantics {
            contentDescription=title
            stateDescription=description
        },player::scrub,{ player.scrubLabel(number) }) {
            player.scrubLayer(it.roundToInt())
        }
        LayerStepButton(true,layer<last) { player.selectLayer(layer+1) }
    }
}

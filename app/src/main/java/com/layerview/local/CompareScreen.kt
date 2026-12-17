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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.rotate

internal val compareBlue=Color(0xff365e93)

@Composable
internal fun CompareEntry(open:()->Unit) {
    Surface(onClick=open,modifier=Modifier.fillMaxWidth(),shape=round,border=BorderStroke(1.dp,line)) {
        Row(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            PanelIcon(R.drawable.ic_compare)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.compare),fontWeight=FontWeight.SemiBold)
                Text(stringResource(R.string.compare_entry),color=muted,fontSize=12.sp,lineHeight=17.sp)
            }
            Icon(painterResource(R.drawable.ic_arrow),null,tint=green)
        }
    }
}

@Composable
internal fun CompareScreen(vm:WorkshopState,pair:Comparison) {
    var right by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var layers by rememberSaveable { mutableStateOf(false) }
    val pick=rememberPrintPicker { _,uri -> vm.compareFile(right,uri=uri) }
    if(choosing) {
        val other=if(right) pair.a else pair.b
        fun choose(action:()->Unit) { choosing=false; action() }
        AlertDialog(onDismissRequest={choosing=false},
            title={Text(stringResource(R.string.compare_pick,if(right) "B" else "A"))},
            text={
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Button({ choose { pick(Import.Compare) } },Modifier.fillMaxWidth()) {
                        Text("+  "+stringResource(R.string.import_file))
                    }
                    if(other!=null) SourceOption(stringResource(R.string.compare_other,if(right) "A" else "B"),other.doc.displayName(other.sample)) {
                        choose { vm.setSlot(right,other) }
                    }
                    val current=vm.current
                    if(current?.preview is Trace && current!==other?.doc)
                        SourceOption(stringResource(R.string.compare_current),current.displayName(vm.bundled)) { choose { vm.useCurrent(right) } }
                    SourceHeading(R.string.samples)
                    SourceOption("3DBenchy","G-code") { choose { vm.compareFile(right) } }
                    sampleAssets.forEach { asset ->
                        if(asset.slice) SourceOption(stringResource(asset.title),asset.kind) {
                            choose { vm.compareFile(right,sample=asset.file) }
                        }
                    }
                    val recent=sliceChoices(vm.recent) { it.item }
                    if(recent.isNotEmpty()) SourceHeading(R.string.recent)
                    recent.forEach { entry ->
                        SourceOption(entry.item.name) { choose { vm.compareFile(right,entry=entry) } }
                    }
                }
            },confirmButton={TextButton({choosing=false}) { Text(stringResource(R.string.cancel)) }})
    }

    val a=pair.a?.trace
    val b=pair.b?.trace
    val ready=a!=null && b!=null
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val focus=fullscreen && ready && layers
    if(focus) ImmersivePreview()
    BackHandler { if(focus) fullscreen=false else vm.closeCompare() }
    BoxWithConstraints(Modifier.fillMaxSize().background(paper).safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
        val compact=maxHeight<500.dp || (ready && (maxWidth<360.dp || maxHeight<720.dp))
        val inlinePlates=compact && maxWidth>=510.dp
        val narrow=ready && maxWidth<360.dp
        Column(Modifier.widthIn(max=if(focus) Dp.Infinity else 1080.dp).fillMaxSize()
            .padding(horizontal=if(focus) 8.dp else 12.dp)) {
            if(!focus) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton(vm::closeCompare) {
                    Icon(painterResource(R.drawable.ic_arrow),stringResource(R.string.back_action),Modifier.rotate(180f),tint=green)
                }
                if(!compact || !ready) Text(stringResource(R.string.compare),Modifier.weight(1f),
                    fontWeight=FontWeight.Bold,fontSize=21.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                else CompareTabs(layers,Modifier.weight(1f)) { layers=it }
                if(narrow) IconButton(vm::swapCompare) {
                    val swap=stringResource(R.string.compare_swap)
                    Text("⇄",Modifier.clearAndSetSemantics { contentDescription=swap },fontSize=21.sp,color=green)
                } else TextButton(vm::swapCompare,enabled=pair.a!=null || pair.b!=null) {
                    Text("⇄  "+stringResource(R.string.compare_swap))
                }
            }
            if(!focus) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf(pair.a,pair.b).forEachIndexed { index,slot ->
                    FileCard(slot,index==1,Modifier.weight(1f),compact,inlinePlates,
                        open={right=index==1;choosing=true},plate={ i ->
                            if(slot!=null && i!=slot.doc.selected)
                                vm.compareFile(index==1,entry=slot.entry,sample=slot.sample,plate=i)
                        })
                }
            }
            Spacer(Modifier.height(6.dp))
            if(a==null || b==null) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Panel {
                        Text(stringResource(R.string.compare_empty),Modifier.padding(vertical=12.dp),color=muted)
                        Text(stringResource(R.string.compare_format),color=green,fontSize=13.sp)
                        Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    if(a==null && b==null) {
                        Button(vm::compareSamplePlates,Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.compare_demo))
                        }
                    } else {
                        val source=pair.a ?: pair.b!!
                        if(source.doc.plates.size>1) {
                            SmallAction(stringResource(R.string.compare_other,if(b==null) "A" else "B"),Modifier.fillMaxWidth()) {
                                vm.setSlot(b==null,source)
                            }
                        }
                        Button({right=b==null;choosing=true},Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.compare_pick,if(b==null) "B" else "A"))
                        }
                    }
                }
            } else {
                if(!compact && !focus) CompareTabs(layers,Modifier.fillMaxWidth()) { layers=it }
                val scroll=rememberScrollState()
                // Keep view preferences across plate changes. A swap is still the same pair.
                val saved=rememberSaveableStateHolder()
                val lastZ=rememberSaveable { mutableFloatStateOf(Float.NaN) }
                val scale=remember(a,b) { ComparisonScale(a,b) }
                val playback=rememberSaveable(setOf(a,b),saver=ComparisonPlayback.saver) {
                    ComparisonPlayback(scale.closest(lastZ.floatValue))
                }
                if(layers) saved.SaveableStateProvider("layers") {
                    ComparisonLayers(a,b,scale,playback,lastZ,vm.showTravel,!choosing && !vm.busy,compact,focus) {
                        fullscreen=!fullscreen
                    }
                }
                else ComparisonMetrics(a,b,scroll)
            }
        }
    }
}

@Composable
private fun SourceHeading(label:Int) {
    Text(stringResource(label),Modifier.padding(top=14.dp,bottom=4.dp),color=green,
        fontSize=13.sp,fontWeight=FontWeight.Bold)
}

@Composable
private fun SourceOption(name:String,note:String?=null,select:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(onClick=select).padding(vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name,color=ink,fontWeight=FontWeight.Medium)
            if(note!=null) Text(note,color=muted,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Icon(painterResource(R.drawable.ic_arrow),null,tint=green)
    }
    HorizontalDivider(color=line)
}

@Composable
private fun FileCard(slot:CompareSlot?,right:Boolean,modifier:Modifier,compact:Boolean,inlinePlates:Boolean,open:()->Unit,plate:(Int)->Unit) {
    val color=if(right) compareBlue else green
    val letter=if(right) "B" else "A"
    val doc=slot?.doc
    val label=stringResource(R.string.compare_pick,letter)
    var menu by remember(doc) { mutableStateOf(false) }
    val file:@Composable (Modifier)->Unit={ width ->
        Row(width.clickable(onClickLabel=label,onClick=open)
            .heightIn(min=if(compact) 44.dp else 54.dp).padding(horizontal=if(compact) 7.dp else 10.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(compact) 5.dp else 7.dp)) {
            Box(Modifier.size(26.dp).background(color,RoundedCornerShape(9.dp)),contentAlignment=Alignment.Center) {
                val description=stringResource(R.string.compare_file,letter)
                Text(letter,Modifier.clearAndSetSemantics { contentDescription=description },
                    color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold)
            }
            Text(slot?.doc?.displayName(slot.sample,short=compact) ?: stringResource(R.string.compare_choose),Modifier.weight(1f),
                color=if(doc==null) color else ink,fontWeight=FontWeight.Medium,fontSize=13.sp,lineHeight=17.sp,
                maxLines=if(compact) 1 else 2,overflow=TextOverflow.Ellipsis)
            if(doc==null) Text("+",fontSize=20.sp,color=color)
            else Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(16.dp),tint=color)
        }
    }
    val plateMenu:@Composable (Modifier)->Unit={ width ->
        if(doc!=null && doc.plates.size>1) Box(width) {
            Row(Modifier.fillMaxWidth().background(color.copy(.07f))
                .clickable(onClickLabel=stringResource(R.string.choose_plate)) { menu=true }
                .heightIn(min=if(inlinePlates) 44.dp else 38.dp).padding(horizontal=9.dp),
                verticalAlignment=Alignment.CenterVertically) {
                val plateName=doc.plates[doc.selected].substringAfterLast('/')
                Text(if(inlinePlates) plateName.substringBeforeLast('.') else plateName,Modifier.weight(1f),
                    fontSize=12.sp,color=color,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text("▾",color=color,fontSize=12.sp)
            }
            PlateMenu(doc,color,menu,{menu=false},plate)
        }
    }
    Surface(modifier,shape=round,border=BorderStroke(1.dp,if(doc==null) color.copy(.45f) else line)) {
        if(inlinePlates && doc!=null && doc.plates.size>1) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                file(Modifier.weight(1f))
                plateMenu(Modifier.fillMaxWidth(.36f))
            }
        } else Column {
            file(Modifier.fillMaxWidth())
            if(slot!=null && !compact && slot.doc.plates.size<=1) {
                Text(stringResource(R.string.comparison_layers)+"  "+slot.trace.printLayerCount,
                    Modifier.fillMaxWidth().background(color.copy(.07f)).padding(horizontal=12.dp,vertical=7.dp),
                    color=color,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            plateMenu(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CompareTabs(layers:Boolean,modifier:Modifier,change:(Boolean)->Unit) {
    Box(modifier.padding(vertical=4.dp)) {
        PreviewSwitch(listOf(R.string.compare_params,R.string.compare_by_layer),if(layers) 1 else 0) {
            change(it==1)
        }
    }
}

@Composable
private fun ComparisonMetrics(a:Trace,b:Trace,scroll:ScrollState) {
    val locale=LocalConfiguration.current.locales[0]
    val rows=remember(a,b,locale) { compareSlices(a,b,locale) }
    Column(Modifier.sectionEntrance(a to b).verticalScroll(scroll).padding(vertical=6.dp)) {
        Panel {
            Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.compare_file,"A"),Modifier.weight(1f),color=green,fontWeight=FontWeight.Bold,fontSize=13.sp)
                Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.compare_file,"B"),Modifier.weight(1f),color=compareBlue,fontWeight=FontWeight.Bold,fontSize=13.sp)
                    Text(stringResource(R.string.compare_difference),color=muted,fontSize=12.sp)
                }
            }
            HorizontalDivider(color=line)
            rows.filter {it.a!=null || it.b!=null}.forEachIndexed { i,row ->
                if(i>0) HorizontalDivider(color=line)
                Column(Modifier.padding(vertical=10.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(stringResource(row.label),Modifier.weight(1f),fontSize=13.sp,color=muted,lineHeight=18.sp)
                        row.delta?.let {
                            Text(it,Modifier.background(tint,round).padding(horizontal=9.dp,vertical=2.dp),
                                color=green,fontWeight=FontWeight.SemiBold,fontSize=13.sp,lineHeight=18.sp)
                        }
                    }
                    Row(Modifier.padding(top=4.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        listOf(row.a,row.b).forEachIndexed { index,value ->
                            Text(value ?: "—",Modifier.weight(1f),color=if(!row.changed) ink else if(index==0) green else compareBlue,
                                fontWeight=if(row.changed) FontWeight.Bold else FontWeight.Normal,fontSize=15.sp,lineHeight=20.sp)
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.compare_note),Modifier.padding(12.dp),color=muted,fontSize=12.sp,lineHeight=18.sp)
    }
}

// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.text.NumberFormat

@Composable
internal fun instanceName(part: MeshInstance, index: Int): String =
    part.name.ifBlank { stringResource(R.string.instance, index + 1) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ModelInspector(
    mesh: Mesh, number: NumberFormat, selection: Int, modifier: Modifier,
    select: (Int)->Unit, source: ModelSource?=null
) {
    val list = rememberLazyListState()
    val heading = with(LocalDensity.current) { 48.dp.roundToPx() }
    val assembly = mesh.instances.first().objectId.isNotEmpty()
    LaunchedEffect(selection) {
        if (selection >= 0 && assembly) {
            list.scrollToItem(selection + 2,-heading)
        }
    }
    Surface(modifier,shape=round,border=BorderStroke(1.dp,line)) {
        LazyColumn(Modifier.fillMaxWidth(),state=list,contentPadding=PaddingValues(horizontal=14.dp,vertical=8.dp)) {
            item {
                if (source!=null) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_solid),null,Modifier.size(17.dp),tint=green)
                        Text(stringResource(source.label),fontWeight=FontWeight.SemiBold,fontSize=14.sp,color=green)
                    }
                    if (source==ModelSource.Contours || source==ModelSource.Paths) {
                        Text(stringResource(R.string.solid_note),color=muted,fontSize=12.sp,lineHeight=18.sp)
                    }
                    HorizontalDivider(Modifier.padding(vertical=9.dp),color=line)
                }
                Text(stringResource(R.string.model_size),fontWeight=FontWeight.Bold,fontSize=17.sp)
                Row(Modifier.padding(vertical=7.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.width_x,R.string.depth_y,R.string.height_z).forEachIndexed { i, label ->
                        Column(Modifier.weight(1f).background(tint,RoundedCornerShape(10.dp)).padding(8.dp)) {
                            Text(stringResource(label),fontSize=12.sp,color=muted,lineHeight=16.sp)
                            Text(number.format(mesh.bounds.span(i)),fontWeight=FontWeight.SemiBold,
                                fontSize=16.sp,lineHeight=21.sp)
                            Text("mm",fontSize=11.sp,color=muted,lineHeight=14.sp)
                        }
                    }
                }
                Text(pluralStringResource(R.plurals.parts,mesh.parts,number.format(mesh.parts)) + "  ·  " +
                    pluralStringResource(R.plurals.faces,mesh.faces,number.format(mesh.faces)),color=muted,fontSize=13.sp)
                mesh.plate?.let { plate ->
                    Text(stringResource(R.string.preview_plate,number.format(plate.width),number.format(plate.depth)),
                        color=muted,fontSize=12.sp,lineHeight=17.sp)
                }
                if(mesh.hasNegativeParts) Text(stringResource(R.string.mesh_negative_note),
                    color=muted,fontSize=12.sp,lineHeight=17.sp)
                Text(stringResource(if (assembly) R.string.tap_parts else R.string.mesh_gesture),
                    color=muted,fontSize=12.sp,lineHeight=17.sp,modifier=Modifier.padding(bottom=8.dp))
                if (assembly) HorizontalDivider(color=line)
            }
            if (assembly) stickyHeader {
                Row(Modifier.fillMaxWidth().background(Color.White).heightIn(min=48.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.assembly),Modifier.weight(1f),fontWeight=FontWeight.Bold)
                    if (selection >= 0) TextButton({select(-1)}) { Text(stringResource(R.string.clear_part)) }
                }
            }
            if (assembly) itemsIndexed(mesh.instances) { index, part ->
                val active = index == selection
                val color = part.color ?: MINT
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp)
                    .background(if(active) tint else Color.Transparent,RoundedCornerShape(10.dp))
                    .semantics { selected=active }.clickable { select(if(active) -1 else index) }
                    .padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.size(13.dp).background(Color(0xff000000.toInt() or color),CircleShape)
                        .border(1.dp,line,CircleShape))
                    Text(instanceName(part,index),Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.Medium,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text("#"+part.objectId,fontSize=12.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis,
                        modifier=Modifier.widthIn(max=85.dp))
                }
                if (active || mesh.parts == 1) {
                    val b = part.bounds
                    Column(Modifier.padding(horizontal=6.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        val size = stringResource(R.string.dimensions,number.format(b.span(0)),
                            number.format(b.span(1)),number.format(b.span(2)))
                        PartMeasurement(R.string.part_size,size)
                        PartMeasurement(R.string.part_center,
                            (0..2).joinToString(" / ") { number.format(b.center(it)) }+"\u00a0mm")
                        val hex = "#" + color.toString(16).padStart(6,'0').uppercase()
                        Text(pluralStringResource(R.plurals.faces,part.faces,number.format(part.faces)) + "  ·  " +
                            stringResource(if(part.color==null) R.string.default_color else R.string.part_color,hex),
                            color=muted,fontSize=12.sp,lineHeight=17.sp)
                    }
                }
                HorizontalDivider(color=line)
            }
        }
    }
}

@Composable
private fun PartMeasurement(title:Int,value:String) {
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title),color=muted,fontSize=13.sp,lineHeight=18.sp)
        Text(value,fontSize=13.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium)
    }
}

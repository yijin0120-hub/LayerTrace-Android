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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

internal enum class PreviewMode(val label:Int) {
    Animation(R.string.preview_animation), Finished(R.string.preview_result), Paths(R.string.paths_tab)
}

@Composable
internal fun PreviewSwitch(labels:List<Int>,selectedIndex:Int,icons:List<Int> = emptyList(),select:(Int)->Unit) {
    SlidingTabs(labels.size,selectedIndex) {
        labels.forEachIndexed { i,label ->
            val selectedTab=i==selectedIndex
            val color by androidx.compose.animation.animateColorAsState(if(selectedTab) green else muted,
                androidx.compose.animation.core.tween(150),label="tab label")
            Row(Modifier.weight(1f).heightIn(min=36.dp).clip(RoundedCornerShape(11.dp))
                .selectable(selectedTab,role=Role.Tab) {select(i)}.padding(horizontal=3.dp,vertical=3.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally)) {
                icons.getOrNull(i)?.let { Icon(painterResource(it),null,Modifier.size(17.dp),tint=color) }
                Text(stringResource(label),fontSize=13.sp,lineHeight=16.sp,color=color,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                    fontWeight=if(selectedTab) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Title(label: Int) {
    Text(stringResource(label),fontWeight=FontWeight.Bold,fontSize=17.sp,
        modifier=Modifier.padding(top=8.dp,bottom=10.dp))
}

@Composable
private fun Fact(label: Int, value: String?) {
    if(value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label),Modifier.weight(.44f),fontSize=13.sp,color=muted,lineHeight=18.sp)
        Text(value,Modifier.weight(.56f),fontSize=13.sp,fontWeight=FontWeight.Medium,lineHeight=18.sp,
            textAlign=androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun Metrics(vararg items: Pair<Int,String?>) {
    Row(Modifier.fillMaxWidth().padding(bottom=8.dp).height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        for ((title,value) in items) {
            Column(Modifier.weight(1f).fillMaxHeight().background(tint,RoundedCornerShape(12.dp)).padding(9.dp)) {
                Text(stringResource(title),fontSize=12.sp,lineHeight=16.sp,color=muted)
                Spacer(Modifier.height(4.dp))
                Text(value ?: "—",fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Bold)
            }
        }
    }
}

private fun String?.unit(suffix: String): String? {
    val text=this?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (text.last().isDigit()) "$text $suffix" else text
}

private fun PathUsage.duration(): String {
    if(missingRate || !seconds.isFinite() || seconds>1e9) return "—"
    if(seconds in 0.0..0.49) return "<1 s"
    val n=seconds.roundToLong()
    return String.format(Locale.ROOT,"%d:%02d:%02d",n/3600,n/60%60,n%60)
}

private val pathLabels=listOf(R.string.outer,R.string.inner,R.string.surface,R.string.infill,
    R.string.support,R.string.other,R.string.travel_label)

@Composable
internal fun PathTypes(t:Trace,layer:Int,number:NumberFormat,hidden:Int,toggle:(Int)->Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Panel {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(stringResource(R.string.types),Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=18.sp)
            SmallAction(stringResource(if(expanded) R.string.collapse else R.string.expand)) { expanded=!expanded }
        }
        androidx.compose.animation.AnimatedVisibility(expanded,
            enter=androidx.compose.animation.expandVertically()+androidx.compose.animation.fadeIn(),
            exit=androidx.compose.animation.shrinkVertically()+androidx.compose.animation.fadeOut()) {
            Column {
                Text(stringResource(R.string.layer_segments,number.format(t.layerSize(layer)))+"  ·  "+
                    pluralStringResource(R.plurals.segments,t.count,number.format(t.count)),color=muted,fontSize=12.sp,lineHeight=17.sp)
                Text(stringResource(R.string.path_foot),Modifier.padding(vertical=7.dp),color=muted,fontSize=12.sp,lineHeight=17.sp)
                for(i in t.pathCounts.indices) {
                    val count=t.pathCounts[i]
                    if(count==0) continue
                    val bit=1 shl i
                    val visible=hidden and bit==0
                    val label=stringResource(pathLabels[i])
                    val action=stringResource(if(visible) R.string.path_hide else R.string.path_show)
                    val description=stringResource(R.string.path_toggle,action,label)
                    val usage=t.usage[i]
                    HorizontalDivider(color=line)
                    Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(10.dp).background(if(visible) Color(palette[i] or 0xff000000.toInt())
                            else Color.LightGray,CircleShape))
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                            Text(label,fontSize=14.sp,lineHeight=19.sp,fontWeight=FontWeight.Medium,color=if(visible) ink else muted)
                            Text(usage.duration()+"  ·  "+pluralStringResource(R.plurals.segments,count,number.format(count)),
                                fontSize=12.sp,lineHeight=17.sp,color=muted)
                            if(usage.filament>0) Text(stringResource(R.string.path_usage)+"  "+number.format(usage.filament.roundToLong())+" mm",
                                fontSize=12.sp,lineHeight=17.sp,color=muted)
                        }
                        TextButton({toggle(hidden xor bit)},Modifier.semantics {contentDescription=description},
                            enabled=t.canHide(hidden xor bit),shape=RoundedCornerShape(8.dp),
                            colors=ButtonDefaults.textButtonColors(containerColor=if(visible) tint else Color(0xfff1f2ed),
                                contentColor=green)) {
                            Text(action,fontSize=12.sp)
                        }
                    }
                }
            }
        }
        if(t.skipped>0) Text(pluralStringResource(R.plurals.skipped,t.skipped,number.format(t.skipped)),
            Modifier.padding(bottom=6.dp),color=muted)
    }
}

@Composable
internal fun SliceStats(t: Trace, number: NumberFormat, vm: WorkshopState) {
    val info=t.info
    val estimate=t.estimates
    fun measurement(n:Double?,unit:String,approximate:Boolean=false):String?=n?.let {
        (if(approximate) "≈ " else "")+number.format(it)+" "+unit
    }
    fun length(mm:Double?,approximate:Boolean=false)=if(mm!=null && mm>=1000)
        measurement(mm/1000,"m",approximate) else measurement(mm,"mm",approximate)
    Column(Modifier.fillMaxWidth().padding(bottom=8.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Panel {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                Icon(painterResource(R.drawable.ic_chart),null,Modifier.size(18.dp),tint=green)
                Title(R.string.summary)
            }
            Metrics(R.string.estimate to t.printTime,
                R.string.weight to measurement(estimate.weight,"g",estimate.inferredWeight),
                R.string.length to length(estimate.length,estimate.inferredLength))
            Fact(R.string.cost,info["total filament cost"] ?: info["filament cost"])
            Fact(R.string.model_length,length(estimate.modelLength))
            Fact(R.string.model_weight,measurement(estimate.modelWeight,"g"))
            Fact(R.string.prepare_time,info["prepare time"])
            Fact(R.string.model_time,info["model printing time"])
            if(estimate.inferredLength || estimate.inferredWeight)
                Text(stringResource(R.string.inferred_usage),Modifier.padding(vertical=6.dp),
                    color=muted,fontSize=12.sp,lineHeight=17.sp)
        }
        Panel {
            Title(R.string.path_breakdown)
            estimate.motion?.let { seconds ->
                val n=seconds.roundToLong()
                Fact(if(estimate.partial) R.string.partial_motion else R.string.path_time,
                    String.format(Locale.ROOT,"%d:%02d:%02d",n/3600,n/60%60,n%60))
            }
            if(estimate.partial) Fact(R.string.timing_coverage,
                number.format(estimate.timed)+" / "+number.format(estimate.total)+if(t.travelLimited) "+" else "")
            HorizontalDivider(Modifier.padding(vertical=7.dp),color=line)
            Row {
                listOf(R.string.path_kind,R.string.path_time,R.string.path_usage).forEachIndexed { index, id ->
                    Text(stringResource(id),Modifier.weight(if(index==0) 1.4f else 1f),
                        fontSize=12.sp,color=muted,lineHeight=17.sp)
                }
            }
            for ((i,stat) in t.usage.withIndex()) {
                if ((t.pathCounts.getOrNull(i) ?: t.travelCount)==0) continue
                HorizontalDivider(color=line)
                Row(Modifier.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1.4f),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(Color(palette[i] or 0xff000000.toInt()),CircleShape))
                        Text(stringResource(pathLabels[i]),Modifier.padding(horizontal=6.dp),fontSize=13.sp,lineHeight=18.sp)
                    }
                    Text(stat.duration(),Modifier.weight(1f),fontSize=13.sp)
                    Text(if(i==6 || !estimate.linear) "—" else number.format(stat.filament.roundToLong())+" mm",
                        Modifier.weight(1f),fontSize=13.sp)
                }
            }
            Text(stringResource(R.string.path_foot),color=muted,fontSize=12.sp,lineHeight=18.sp,
                modifier=Modifier.padding(vertical=7.dp))
            if(t.travelLimited) Text(stringResource(R.string.travel_limit),color=muted,fontSize=12.sp)
            HorizontalDivider(color=line)
            TravelSetting(vm)
        }
    }
}

@Composable
internal fun PrintProfile(settings:PrintSettings,number:NumberFormat,bounds:Extent?=null) {
    val info=settings.values
    Panel {
        Row(Modifier.fillMaxWidth().padding(top=9.dp,bottom=4.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if(bounds==null) R.string.project_profile else R.string.device_target),
                Modifier.weight(1f),color=muted,fontSize=13.sp,lineHeight=17.sp)
            if(bounds!=null) settings.source?.let {
                Text(stringResource(it),Modifier.background(tint,RoundedCornerShape(8.dp))
                    .padding(horizontal=8.dp,vertical=4.dp),color=green,fontSize=12.sp,lineHeight=16.sp)
            }
        }
        Text(settings.target ?: stringResource(R.string.unknown),fontSize=19.sp,lineHeight=24.sp,
            fontWeight=FontWeight.Bold,modifier=Modifier.padding(bottom=10.dp))
        if(settings.conflict || settings.ignoredProject) {
            Text(stringResource(if(settings.conflict) R.string.target_conflict else R.string.project_ignored),
                Modifier.fillMaxWidth().background(Color(0xfffff0d5),RoundedCornerShape(10.dp)).padding(10.dp),
                color=Color(0xff804514),fontSize=13.sp,lineHeight=18.sp)
            Spacer(Modifier.height(8.dp))
        }
        Metrics(R.string.layer_height to info["layer_height"].unit("mm"),
            R.string.material to info["filament_type"],R.string.nozzle to info["nozzle_diameter"].unit("mm"))
        Fact(R.string.printer_preset,info["printer_settings_id"]?.takeUnless { it==settings.target })
        val area=settings.area
        if(area!=null) Fact(R.string.file_area,number.format(area.first)+" × "+number.format(area.second)+" mm")
        else Fact(R.string.nominal_area,settings.printer?.size)
        bounds?.let {
            Fact(R.string.footprint,number.format(it.span(0))+" × "+number.format(it.span(1))+" mm")
            Fact(R.string.z_range,number.format(it.low[2])+" – "+number.format(it.high[2])+" mm")
        }
        Spacer(Modifier.height(4.dp))
    }
    if (listOf("slicer","first_layer_height","outer_wall_line_width","filament_diameter","filament_density")
            .any { it in info }) Panel {
        Title(R.string.preset_details)
        Fact(R.string.slicer,info["slicer"])
        Fact(R.string.first_height,info["first_layer_height"].unit("mm"))
        Fact(R.string.outer_width,info["outer_wall_line_width"].unit("mm"))
        Fact(R.string.filament_diameter,info["filament_diameter"].unit("mm"))
        Fact(R.string.density,info["filament_density"].unit("g/cm³"))
    }
    if (listOf("nozzle_temp","bed_temp","nozzle_temperature_initial_layer","hot_plate_temp_initial_layer")
            .any { it in info }) Panel {
        Title(R.string.temperature_details)
        Fact(R.string.hotend,info["nozzle_temp"].unit("°C"))
        Fact(R.string.heatbed,info["bed_temp"].unit("°C"))
        Fact(R.string.preset_hotend,info["nozzle_temperature_initial_layer"].unit("°C"))
        Fact(R.string.preset_bed,info["hot_plate_temp_initial_layer"].unit("°C"))
    }
}

@Composable
internal fun PrinterCheck(t:Trace,vm:WorkshopState) {
    val detected=t.settings.printer
    val b=t.bounds
    Panel {
        Row(Modifier.padding(top=7.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Icon(painterResource(R.drawable.ic_printer),null,Modifier.size(18.dp),tint=green)
            Text(stringResource(R.string.device_selected),color=muted,fontSize=13.sp)
        }
        PrinterPicker(vm)
        vm.printer?.let { device ->
            val over=device.exceeded(b)
            val match=when(detected) {
                null -> R.string.device_unknown
                device -> R.string.device_match
                else -> R.string.device_mismatch
            }
            val caution = over || detected!=null && detected!=device
            Text(stringResource(match)+" "+stringResource(if(over) R.string.device_over else R.string.device_within),
                Modifier.fillMaxWidth().background(if(caution) Color(0xfffff0d5) else tint,RoundedCornerShape(10.dp)).padding(10.dp),
                color=if(caution) Color(0xff804514) else green,fontSize=14.sp,lineHeight=20.sp)
            Text(stringResource(R.string.device_note),Modifier.padding(vertical=8.dp),fontSize=12.sp,lineHeight=17.sp,color=muted)
        }
    }
}

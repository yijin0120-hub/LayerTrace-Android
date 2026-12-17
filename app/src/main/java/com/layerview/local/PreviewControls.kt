// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.NumberFormat

@Composable
internal fun ImmersivePreview() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowInsetsCompat.Type.systemBars()
        val controller = WindowCompat.getInsetsController(window,window.decorView)
        val original = controller.systemBarsBehavior
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(bars)
        onDispose {
            controller.show(bars)
            controller.systemBarsBehavior = original
        }
    }
}

@Composable
internal fun ExpandButton(full: Boolean, modifier: Modifier, toggle: () -> Unit) {
    val press=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(onClick=toggle,interactionSource=press,modifier=modifier.size(44.dp).pressFeedback(press,.92f),shape=RoundedCornerShape(12.dp),
        color=Color(0xd01a3028), border=BorderStroke(1.dp,Color(0x6ab9d7c3))) {
        Icon(painterResource(if (full) R.drawable.exit_fullscreen else R.drawable.enter_fullscreen),
            stringResource(if (full) R.string.exit_fullscreen else R.string.fullscreen),
            Modifier.padding(11.dp),tint=Color(0xffdcebe1))
    }
}

@Composable
internal fun LayerDialog(trace: Trace, current: Int, dismiss: ()->Unit, select: (Int)->Unit) {
    LayerPicker(trace.heights,current,dismiss,select,first=trace.firstPrintLayer) { index,number ->
        Text(stringResource(R.string.layer_match,number.format(trace.printLayerNumber(index)),
            number.format(trace.heights[index])),color=green,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LayerPicker(heights:List<Float>, current:Int, dismiss:()->Unit, select:(Int)->Unit,
                         first:Int=0, shared:Boolean=false, result:@Composable (Int,NumberFormat)->Unit) {
    val lookup = remember(heights,first) { LayerLookup(heights,first) }
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits=3; isGroupingUsed=false }
    }
    var byHeight by rememberSaveable { mutableStateOf(shared) }
    var input by rememberSaveable { mutableStateOf("") }
    var shortcut by rememberSaveable { mutableIntStateOf(-1) }
    val target = remember(lookup,input,byHeight) { lookup.resolve(input,byHeight) }
    val invalid = input.isNotBlank() && target==null
    val last = number.format(heights.size-first)
    val lo = number.format(lookup.low)
    val hi = number.format(lookup.high)
    val window=LocalWindowInfo.current.containerSize
    val compact=with(LocalDensity.current) { window.width.toDp()>=540.dp && window.height.toDp()<540.dp }
    val fields:@Composable ()->Unit={
        if(!shared) PreviewSwitch(listOf(R.string.jump_number,R.string.jump_height),if(byHeight) 1 else 0) {
            if((it==1)!=byHeight) {
                byHeight=it==1
                input=""
                shortcut=-1
            }
        }
        OutlinedTextField(value=input,onValueChange={ if(it.length<=16) { input=it; shortcut=-1 } },
            modifier=Modifier.fillMaxWidth(),singleLine=true,isError=invalid,shape=RoundedCornerShape(12.dp),
            label={ Text(if(byHeight) stringResource(R.string.z_label) else stringResource(R.string.jump_label,last)) },
            placeholder={ Text(when {
                current<first -> ""
                byHeight -> number.format(heights[current])
                else -> number.format(current-first+1)
            }) },
            keyboardOptions=KeyboardOptions(keyboardType=if(byHeight) KeyboardType.Decimal else KeyboardType.Number,
                imeAction=ImeAction.Go),
            keyboardActions=KeyboardActions(onGo={ target?.let(select) }))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            val labels=if(byHeight) listOf(R.string.lowest_jump,R.string.current_jump,R.string.highest_jump)
                else listOf(R.string.first_jump,R.string.current_jump,R.string.last_jump)
            val values=if(byHeight) listOf(lo,number.format(heights[current]),hi)
                else listOf("1",number.format(current-first+1),last)
            labels.forEachIndexed { i,id ->
                val enabled=i!=1 || current>=first
                val active=enabled && i==shortcut
                val fill by androidx.compose.animation.animateColorAsState(if(active) green else tint,
                    androidx.compose.animation.core.tween(150),label="layer shortcut")
                TextButton({ input=values[i]; shortcut=i },Modifier.weight(1f).semantics { selected=active },enabled=enabled,
                    contentPadding=PaddingValues(horizontal=3.dp),shape=RoundedCornerShape(11.dp),
                    colors=ButtonDefaults.textButtonColors(containerColor=fill,contentColor=if(active) Color.White else green)) {
                    Text(stringResource(id),fontSize=13.sp,maxLines=1)
                }
            }
        }
    }
    val match:@Composable ()->Unit={
        val hint=if(byHeight) stringResource(R.string.z_hint,lo,hi) else stringResource(R.string.preview_total,last)
        Text(hint,color=muted,fontSize=13.sp,lineHeight=18.sp)
        val show=target ?: current
        // Keep the shortcuts and submit button stationary as validation replaces the preview.
        val fill by androidx.compose.animation.animateColorAsState(
            if(invalid) MaterialTheme.colorScheme.errorContainer else Color.White,
            androidx.compose.animation.core.tween(160),label="location validation")
        Column(Modifier.fillMaxWidth().background(fill,RoundedCornerShape(12.dp)).padding(12.dp)
            .heightIn(min=if(shared) 84.dp else 24.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterVertically)) {
            when {
                invalid -> Text(if(byHeight) stringResource(R.string.z_invalid,lo,hi)
                    else stringResource(R.string.layer_invalid,last),
                    color=MaterialTheme.colorScheme.onErrorContainer,fontSize=13.sp,lineHeight=18.sp)
                show<first -> Text(stringResource(R.string.priming_layer),color=green,fontWeight=FontWeight.SemiBold)
                else -> result(show,number)
            }
        }
        Button({target?.let(select)},Modifier.fillMaxWidth().heightIn(min=46.dp),enabled=target!=null,
            shape=RoundedCornerShape(11.dp)) { Text(stringResource(R.string.jump_submit),fontSize=15.sp) }
    }
    ModalBottomSheet(onDismissRequest=dismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        dragHandle=null,scrimColor=Color(0x42172c27),
        containerColor=paper,shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp)) {
        // Keep the selected layer, validation and submit action above a landscape keyboard.
        if (compact) {
            Row(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalArrangement=Arrangement.spacedBy(20.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1.15f),verticalArrangement=Arrangement.spacedBy(8.dp)) { fields() }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) { match() }
            }
        } else {
            Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max=500.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal=18.dp).padding(top=14.dp,bottom=24.dp),
                verticalArrangement=Arrangement.spacedBy(11.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(if(shared) R.string.compare_height else R.string.jump_title),Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Bold)
                    ClosePanel(dismiss)
                }
                fields()
                match()
            }
        }
    }
}

@Composable
internal fun SpeedMenu(speed: Float, number: NumberFormat, modifier: Modifier,
                       shape:RoundedCornerShape=RoundedCornerShape(12.dp),select: (Float)->Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.speed)
    Box(modifier) {
        TextButton({open=true},Modifier.fillMaxWidth().semantics { contentDescription=label },
            shape=shape,contentPadding=PaddingValues(horizontal=2.dp),
            colors=ButtonDefaults.textButtonColors(containerColor=tint,contentColor=green)) {
            Text(number.format(speed)+"×",fontSize=12.sp,maxLines=1)
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}) {
            listOf(.1f,.25f,.5f,1f,2f,5f).forEach { rate ->
                DropdownMenuItem(text={ Text(number.format(rate)+"×") },
                    trailingIcon={ if (rate==speed) Text("✓",color=green) },
                    onClick={select(rate); open=false})
            }
        }
    }
}

@Composable
internal fun FocusSidebar(player: PathPlayer, number: NumberFormat, jump: ()->Unit) {
    Panel {
        PlaybackControls(player,number,showMotion=!player.animation)
        if(player.animation) AnimationStatus(player,number)
    }
    Panel {
        if (player.animation) AnimationLayer(player,number,jump)
        else {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                val multiple=player.trace.heights.size>1
                if(multiple) SmallAction(stringResource(R.string.locate),click=jump)
                Text(player.trace.layerLabel(player.visibleLayer,number),
                    Modifier.weight(1f),fontSize=13.sp,lineHeight=16.sp)
                if(multiple) {
                    val toggle=stringResource(R.string.toggle_layers)
                    SmallAction(stringResource(if(player.single) R.string.single_layer else R.string.cumulative),
                        Modifier.semantics { contentDescription=toggle; selected=player.single }) {
                        player.single=!player.single
                    }
                }
            }
        }
        LayerStepper(player,number)
    }
}

@Composable
internal fun FocusControls(player: PathPlayer, number: NumberFormat, jump: ()->Unit) {
    val t=player.trace
    val layer=player.visibleLayer
    val label=t.layerLabel(layer,number,total=true)
    val toggle=stringResource(R.string.toggle_layers)
    val layerBar: @Composable ()->Unit = {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val inline=t.heights.size>1 && maxWidth>=448.dp && LocalDensity.current.fontScale<=1.1f
            Column {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    if(t.heights.size>1) SmallAction(stringResource(R.string.locate),click=jump)
                    if(inline) {
                        Text(t.layerLabel(layer,number),fontSize=13.sp,
                            modifier=Modifier.width(82.dp),maxLines=1,
                            overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        LayerStepper(player,number,Modifier.weight(1f))
                    } else Text(label,Modifier.weight(1f),fontSize=13.sp,lineHeight=16.sp,maxLines=1)
                    if(t.heights.size>1) SmallAction(stringResource(if(player.single) R.string.single_layer else R.string.cumulative),
                        Modifier.semantics { contentDescription=toggle; selected=player.single }) {player.single=!player.single}
                }
                if(!inline) LayerStepper(player,number)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom=8.dp)) {
        if(maxWidth>=660.dp) {
            Row(horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                Column(Modifier.weight(1f)) { PlaybackControls(player,number,showMotion=true) }
                Column(Modifier.weight(1f)) { layerBar() }
            }
        } else Column {
            Spacer(Modifier.height(7.dp))
            Panel { PlaybackControls(player,number,showMotion=true) }
            Spacer(Modifier.height(9.dp))
            Panel { layerBar() }
        }
    }
}

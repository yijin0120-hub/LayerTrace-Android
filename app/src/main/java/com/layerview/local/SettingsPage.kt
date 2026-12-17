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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri

@Composable
internal fun Panel(body: @Composable ColumnScope.()->Unit) {
    Surface(Modifier.fillMaxWidth(),shape=round,border=BorderStroke(1.dp,line)) {
        Column(Modifier.padding(horizontal=15.dp,vertical=5.dp),content=body)
    }
}

@Composable
internal fun PanelIcon(icon: Int) {
    Icon(painterResource(icon),null,Modifier.size(34.dp).background(tint,RoundedCornerShape(11.dp)).padding(8.dp),tint=green)
}

@Composable
private fun Link(icon: Int, title: Int, detail: String?=null, external:Boolean=false, click: ()->Unit) {
    val action=if(external) stringResource(R.string.library_link,stringResource(title),detail.orEmpty()) else null
    Row(Modifier.fillMaxWidth().heightIn(min=51.dp).clickable(onClickLabel=action,role=Role.Button,onClick=click).padding(vertical=7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        PanelIcon(icon)
        Text(stringResource(title),Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.Medium)
        if(detail!=null) Text(detail,fontSize=13.sp,color=muted)
        Icon(painterResource(if(external) R.drawable.ic_external else R.drawable.ic_arrow),null,Modifier.size(17.dp),tint=muted)
    }
}

@Composable
internal fun TravelSetting(vm: WorkshopState) {
    val title = stringResource(R.string.travel)
    Row(Modifier.padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(11.dp),
        verticalAlignment=Alignment.CenterVertically) {
        PanelIcon(R.drawable.ic_travel)
        Column(Modifier.weight(1f)) {
            Text(title,fontWeight=FontWeight.Medium,fontSize=15.sp)
            Text(stringResource(R.string.travel_hint),color=muted,fontSize=12.sp,lineHeight=17.sp)
        }
        SettingSwitch(title,vm.showTravel,onChange=vm::toggleTravel)
    }
}

@Composable
internal fun SettingSwitch(title:String,checked:Boolean,enabled:Boolean=true,onChange:(Boolean)->Unit) {
    val offset by animateFloatAsState(if(checked) 16f else 0f,tween(175),label="switch position")
    val fill by animateColorAsState(when {
        !enabled -> line
        checked -> green
        else -> Color(0xffa4b1aa)
    },tween(175),label="switch tint")
    Box(Modifier.size(46.dp,44.dp).toggleable(checked,enabled,Role.Switch,onValueChange=onChange)
        .semantics { contentDescription=title },contentAlignment=Alignment.CenterEnd) {
        Box(Modifier.size(36.dp,20.dp).background(fill,CircleShape).padding(2.dp)) {
            Box(Modifier.offset { IntOffset(offset.dp.roundToPx(),0) }.size(16.dp).background(Color.White,CircleShape))
        }
    }
}

@Composable
private fun PrinterChoice(title:Int,value:String,options:List<String>,onSelect:(Int)->Unit) {
    var open by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val label=stringResource(title)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.widthIn(min=54.dp).padding(end=8.dp),fontSize=15.sp,fontWeight=FontWeight.Medium)
        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().heightIn(min=42.dp).onSizeChanged { width=it.width }.clip(CircleShape)
                .background(tint).clickable(role=Role.DropdownList) { open=true }.semantics { contentDescription=label }
                .padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(value,Modifier.weight(1f),fontSize=16.sp,color=green,fontWeight=FontWeight.Medium)
                val turn by animateFloatAsState(if(open) 270f else 90f,tween(170),label="printer list")
                Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(17.dp).rotate(turn),tint=ink)
            }
            DropdownMenu(open,{open=false},modifier=Modifier.width(with(LocalDensity.current) { width.toDp() }),
                shape=RoundedCornerShape(16.dp),containerColor=Color.White) {
                options.forEachIndexed { index,option ->
                    DropdownMenuItem(text={ Text(option,fontSize=14.sp) },onClick={ open=false;onSelect(index) })
                }
            }
        }
    }
}

@Composable
internal fun PrinterPicker(vm: WorkshopState) {
    val device=vm.printer
    var brand by rememberSaveable(device?.brand) { mutableStateOf(device?.brand) }
    val brands=remember { printers.map { it.brand }.distinct() }
    val group=brand
    Column(Modifier.padding(vertical=8.dp).animateContentSize(tween(220,easing=easeOut)),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        PrinterChoice(R.string.device_brand,group ?: stringResource(R.string.choose_brand),brands) { brand=brands[it] }
        if(group!=null) {
            val models=remember(group) { printers.filter { it.brand==group } }
            PrinterChoice(R.string.device_model,device?.takeIf { it.brand==group }?.model
                ?: stringResource(R.string.choose_printer_model),models.map { it.model+" · "+it.size }) {
                vm.choosePrinter(models[it])
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            val hint=when {
                device==null -> stringResource(R.string.device_hint)
                device.brand!=group -> stringResource(R.string.printer_pending,device.name)
                else -> device.size
            }
            Text(hint,Modifier.weight(1f),color=muted,fontSize=12.sp,lineHeight=18.sp)
            if(group!=null) TextButton({ brand=null;vm.choosePrinter(null) }) { Text(stringResource(R.string.device_clear)) }
        }
    }
}

@Composable
private fun Heading(title:Int, tight:Boolean=false) {
    Text(stringResource(title),Modifier.padding(start=4.dp,top=if(tight) 0.dp else 4.dp),fontSize=14.sp,lineHeight=18.sp,color=muted,fontWeight=FontWeight.Medium)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Settings(vm: WorkshopState, compact: Boolean,help:Boolean,setHelp:(Boolean)->Unit) {
    var about by rememberSaveable { mutableStateOf(false) }
    var legal by rememberSaveable { mutableStateOf(false) }
    val context=LocalContext.current
    val info=remember(context) { context.packageManager.getPackageInfo(context.packageName,0) }
    val version=info.versionName.orEmpty()
    BackHandler(help) { setHelp(false) }
    val sections=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    SectionSwap(help,Modifier.fillMaxSize()) { detail ->
        sections.SaveableStateProvider(detail) {
            Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max=if(detail) 760.dp else 1280.dp).fillMaxWidth()
                    .height(if(compact) 50.dp else if(detail) 58.dp else 56.dp)) {
                    if(detail) {
                        IconButton({setHelp(false)},Modifier.align(Alignment.CenterStart).size(44.dp).background(tint,CircleShape)) {
                            Icon(painterResource(R.drawable.ic_arrow),stringResource(R.string.back_action),
                                Modifier.size(21.dp).rotate(180f),tint=ink)
                        }
                        Text(stringResource(R.string.help),Modifier.align(Alignment.Center),
                            fontSize=19.sp,fontWeight=FontWeight.Bold)
                    } else {
                        Text(stringResource(R.string.settings),Modifier.align(Alignment.CenterStart),
                            fontSize=if(compact) 24.sp else 29.sp,fontWeight=FontWeight.Bold)
                    }
                }
                if(detail) HelpPage(vm)
                else SettingsContent(vm,version,{ setHelp(true) },{ about=true })
            }
        }
    }
    if(about) {
        ModalBottomSheet(onDismissRequest={about=false},sheetMaxWidth=480.dp,containerColor=paper,
            sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
            scrimColor=Color(0x42172c27),dragHandle=null,shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.about),Modifier.weight(1f),fontSize=21.sp,fontWeight=FontWeight.Bold)
                    ClosePanel { about=false }
                }
                Row(Modifier.padding(vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.app_icon),null,Modifier.size(60.dp).clip(round))
                    Column {
                        Text(stringResource(R.string.app_name),fontSize=21.sp,fontWeight=FontWeight.Bold)
                        Text(stringResource(R.string.subtitle),fontSize=13.sp,color=muted)
                    }
                }
                Panel {
                    Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.version_title),fontSize=13.sp,color=muted)
                            Text("$version (${PackageInfoCompat.getLongVersionCode(info)})",fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                        }
                        Text("Android",color=green,fontWeight=FontWeight.Medium,fontSize=14.sp,
                            modifier=Modifier.background(tint,RoundedCornerShape(11.dp)).padding(10.dp))
                    }
                    HorizontalDivider(color=line)
                    Link(R.drawable.ic_import,if(vm.updates.checking) R.string.update_checking else R.string.update_check) {
                        about=false
                        vm.updates.check(true)
                    }
                    HorizontalDivider(color=line)
                    Row(Modifier.fillMaxWidth().heightIn(min=54.dp).toggleable(value=vm.updates.automatic,
                        role=Role.Switch,onValueChange=vm.updates::toggle),verticalAlignment=Alignment.CenterVertically) {
                        Text(stringResource(R.string.update_auto),Modifier.weight(1f))
                        Switch(checked=vm.updates.automatic,onCheckedChange=null)
                    }
                    HorizontalDivider(color=line)
                    Link(R.drawable.ic_book,R.string.license,"Apache-2.0") { legal=true }
                }
                Panel {
                    Heading(R.string.web_last)
                    Text(stringResource(R.string.web_rights),Modifier.padding(vertical=10.dp),color=muted,fontSize=14.sp,lineHeight=22.sp)
                    HorizontalDivider(color=line)
                    Heading(R.string.privacy)
                    Text(stringResource(R.string.privacy_note),Modifier.padding(vertical=10.dp),color=muted,fontSize=14.sp,lineHeight=22.sp)
                }
                Text("© 2026 YiJin",Modifier.align(Alignment.CenterHorizontally),fontSize=12.sp,color=muted)
            }
        }
    }
    if (legal) {
        val text = remember { listOf("NOTICE","LICENSE").joinToString("\n") { name ->
            context.assets.open(name).bufferedReader().use { it.readText() }
        } }
        AlertDialog(onDismissRequest={legal=false},title={Text(stringResource(R.string.license))},
            text={Text(text,Modifier.verticalScroll(rememberScrollState()),fontSize=13.sp)},
            confirmButton={TextButton({legal=false}) { Text(stringResource(R.string.dismiss)) }})
    }
}

@Composable
internal fun ClosePanel(close:()->Unit) {
    IconButton(close,Modifier.size(40.dp).background(Color(0xffe6ebe7),CircleShape)) {
        val label=stringResource(R.string.close_panel)
        Text("×",Modifier.semantics { contentDescription=label },fontSize=23.sp,color=ink)
    }
}

@Composable
private fun HelpPage(vm:WorkshopState) {
    Column(Modifier.widthIn(max=760.dp).fillMaxWidth().verticalScroll(rememberTabScroll(vm))
        .padding(top=10.dp,bottom=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        listOf(R.string.help_open to R.string.help_open_answer,
            R.string.help_source to R.string.help_source_body,
            R.string.help_external to R.string.help_external_answer,
            R.string.help_find to R.string.help_find_body,
            R.string.help_files to R.string.help_files_body,
            R.string.help_layers to R.string.help_layers_answer,
            R.string.help_play to R.string.help_play_answer,R.string.animation_help to R.string.animation_answer,
            R.string.solid_help to R.string.solid_answer,
            R.string.compare_help to R.string.compare_answer,
            R.string.help_models to R.string.help_models_answer,R.string.help_privacy to R.string.privacy_note).forEach { (q,a) ->
            Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(17.dp),border=BorderStroke(1.dp,line)) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).background(tint,RoundedCornerShape(8.dp)),contentAlignment=Alignment.Center) {
                            Text(stringResource(R.string.help_mark),Modifier.clearAndSetSemantics { },
                                fontSize=13.sp,fontWeight=FontWeight.Medium,color=green)
                        }
                        Text(stringResource(q),fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.Bold)
                    }
                    Text(stringResource(a),color=muted,fontSize=14.sp,lineHeight=23.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsContent(vm:WorkshopState,version:String,help:()->Unit,about:()->Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tight=maxWidth<690.dp && maxHeight<590.dp
        val main: @Composable ()->Unit = {
            Heading(R.string.device_setup,tight)
            Panel { PrinterPicker(vm) }
            Heading(R.string.preferences,tight)
            Panel {
                TravelSetting(vm)
                HorizontalDivider(Modifier.padding(start=45.dp),color=line)
                RetentionSetting(vm)
            }
        }
        val extra: @Composable ()->Unit = {
            Heading(R.string.support_section,tight)
            Panel {
                LanguageMenu()
                HorizontalDivider(Modifier.padding(start=45.dp),color=line)
                Link(R.drawable.ic_help,R.string.help) { help() }
                HorizontalDivider(Modifier.padding(start=45.dp),color=line)
                val context=LocalContext.current
                val contact=stringResource(R.string.author_page)
                Link(R.drawable.ic_contact,R.string.contact_author,contact.toUri().host,external=true) {
                    context.openModelSite(contact)
                }
                HorizontalDivider(Modifier.padding(start=45.dp),color=line)
                Link(R.drawable.ic_info,R.string.about,"v$version") { about() }
            }
        }
        val spacing=Arrangement.spacedBy(if(tight) 4.dp else 9.dp)
        val scrolling=Modifier.verticalScroll(rememberTabScroll(vm)).padding(bottom=if(tight) 4.dp else 14.dp)
        if(maxWidth>=690.dp) Row(scrolling,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=spacing) { main() }
            Column(Modifier.weight(1f),verticalArrangement=spacing) { extra() }
        } else Column(scrolling,verticalArrangement=spacing) { main(); extra() }
    }
}

// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.text.format.Formatter
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
private fun Confirm(title: Int, detail: String, action: Int, dismiss: ()->Unit, accept: ()->Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest=dismiss) {
        Surface(Modifier.fillMaxWidth().sectionEntrance(title),shape=RoundedCornerShape(30.dp),
            color=Color(0xfafcfcfc),shadowElevation=9.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=16.dp,vertical=14.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(stringResource(title),fontSize=19.sp,fontWeight=FontWeight.Bold,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                Text(detail,fontSize=15.sp,lineHeight=21.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(dismiss,Modifier.weight(1f)) { Text(stringResource(R.string.cancel),fontSize=16.sp) }
                    VerticalDivider(Modifier.height(24.dp),color=line)
                    TextButton({dismiss();accept()},Modifier.weight(1f)) {
                        Text(stringResource(action),fontSize=16.sp,color=MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RetentionSetting(vm: WorkshopState) {
    var confirm by remember { mutableStateOf(false) }
    val enabled=vm.index.retain
    val title=stringResource(R.string.retention)
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        PanelIcon(R.drawable.icon_history)
        Column(Modifier.weight(1f)) {
            Text(title,fontWeight=FontWeight.Medium,fontSize=15.sp)
            Text(stringResource(R.string.retention_hint),fontSize=12.sp,lineHeight=17.sp,color=muted)
        }
        SettingSwitch(title,enabled,!vm.busy) { value ->
            if (!value && vm.recent.isNotEmpty()) confirm=true else vm.setRetention(value)
        }
    }
    if (confirm) Confirm(R.string.turn_off, stringResource(R.string.clear_confirm,vm.recent.size),
        R.string.turn_off,{confirm=false}) { vm.setRetention(false) }
}

internal class FileNavigation(
    val recent:ScrollState,
    val favorites:LazyGridState,
    val choices:ScrollState,
    val selection:MutableState<List<String>?>
)

@Composable
internal fun rememberFileNavigation(vm:WorkshopState):FileNavigation {
    val active=vm.tab==Tab.Files
    val favorites=vm.showFavorites
    // Keep a pending pair when returning from comparison, but leave selection
    // mode on a deliberate tab change. Each list owns its scroll position.
    val selection=rememberSaveable(active,favorites) { mutableStateOf<List<String>?>(null) }
    val recent=rememberTabScroll(vm,active && !favorites && selection.value==null)
    val grid=rememberTabGrid(vm,active && favorites)
    val choices=key(selection.value!=null) { rememberTabScroll(vm,active && selection.value!=null) }
    return remember(recent,grid,choices,selection) { FileNavigation(recent,grid,choices,selection) }
}

@Composable
internal fun FilesPage(vm: WorkshopState,pick: (Import)->Unit,files:FileNavigation) {
    Column(Modifier.fillMaxSize().padding(top=10.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        SlidingTabs(2,if(vm.showFavorites) 1 else 0) {
            for(favorites in listOf(false,true)) {
                val active=favorites==vm.showFavorites
                val count=if(favorites) vm.index.favorites.size else vm.recent.size
                Row(Modifier.weight(1f).heightIn(min=40.dp).clip(RoundedCornerShape(13.dp))
                    .selectable(active,role=Role.Tab) { vm.showFavorites=favorites },
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                    Text(stringResource(if(favorites) R.string.favorites else R.string.recent),
                        fontSize=15.sp,fontWeight=if(active) FontWeight.Bold else FontWeight.Medium,
                        color=if(active) ink else muted)
                    Text("  $count",fontSize=13.sp,color=green)
                }
            }
        }
        SectionSwap(vm.showFavorites,Modifier.fillMaxWidth().weight(1f)) { favorites ->
            if (favorites) {
                if(vm.index.favorites.isEmpty()) {
                    Surface(Modifier.fillMaxWidth(),shape=round,border=BorderStroke(1.dp,line)) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,
                            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(R.drawable.library_vase),null,Modifier.size(132.dp))
                            Text(stringResource(R.string.favorite_empty),fontSize=18.sp,fontWeight=FontWeight.Bold)
                            Text(stringResource(R.string.favorite_note),color=muted,fontSize=14.sp)
                            Button({ pick(Import.Favorite) }) { Text(stringResource(R.string.choose_local_model)) }
                        }
                    }
                } else {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        LazyVerticalGrid(columns=GridCells.Fixed(if(maxWidth>=600.dp) 3 else 2),state=files.favorites,
                            horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            items(vm.index.favorites,key={it.id}) { item -> ModelCard(vm,item,Modifier.animateItem()) }
                            item(span={GridItemSpan(maxLineSpan)}) {
                                Text(stringResource(R.string.saved_note),Modifier.padding(4.dp),
                                    fontSize=13.sp,lineHeight=18.sp,color=muted)
                            }
                        }
                    }
                }
            } else {
                RecentPage(vm,files)
            }
        }
    }
}

@Composable
private fun RecentPage(vm:WorkshopState,files:FileNavigation) {
    var clear by remember { mutableStateOf(false) }
    val choices=remember(vm.recent) { sliceChoices(vm.recent) { it.item } }
    // Null is normal browsing. A non-null list holds A and B in tap order.
    var selection by files.selection
    val selecting=selection!=null && choices.size>=2
    val picked=selection.orEmpty().mapNotNull { id -> choices.find { it.item.id==id } }
    BackHandler(selecting) { if(!vm.busy) selection=null }
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        val action=RoundedCornerShape(11.dp)
        if(selecting) {
            Row(Modifier.fillMaxWidth().background(Color.White,round).padding(horizontal=8.dp,vertical=4.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton({ selection=null },enabled=!vm.busy) { Text(stringResource(R.string.cancel)) }
                Text(stringResource(R.string.pair_count,picked.size),color=muted,fontSize=14.sp)
                Button({ vm.compareRecent(picked[0],picked[1]) },enabled=picked.size==2 && !vm.busy,
                    shape=action,contentPadding=PaddingValues(horizontal=13.dp)) {
                    Text(stringResource(R.string.pair_start),fontSize=14.sp)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Button({
                    if(choices.size>=2) selection=emptyList() else vm.beginCompare(false)
                },shape=action,enabled=!vm.busy,contentPadding=PaddingValues(horizontal=12.dp)) {
                    Text(stringResource(R.string.compare),fontSize=14.sp,fontWeight=FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                if(vm.recent.isNotEmpty()) TextButton({clear=true}) { Text(stringResource(R.string.clear_recent)) }
            }
        }
        key(selecting) {
            Column(Modifier.weight(1f).verticalScroll(if(selecting) files.choices else files.recent).sectionEntrance(selecting),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(selecting) {
                    Surface(Modifier.fillMaxWidth(),shape=round,border=BorderStroke(1.dp,line)) {
                        Column {
                            choices.forEachIndexed { index,entry ->
                                if(index>0) HorizontalDivider(Modifier.padding(horizontal=14.dp),color=line)
                                RecentRow(vm,entry,false,picked.indexOf(entry)) {
                                    val ids=picked.map { it.item.id }
                                    val id=entry.item.id
                                    if(id in ids) selection=ids-id
                                    else if(ids.size<2) selection=ids+id
                                }
                            }
                        }
                    }
                    TextButton({ vm.beginCompare(false) },enabled=!vm.busy) { Text(stringResource(R.string.pair_other)) }
                } else {
                    RecentFiles(vm,false)
                    val note=if(vm.index.retain) {
                        val bytes=vm.index.recent.sumOf { it.size }
                        stringResource(R.string.saved_usage,Formatter.formatShortFileSize(LocalContext.current,bytes))
                    } else stringResource(R.string.session_note)
                    Text(note,Modifier.padding(horizontal=4.dp),fontSize=13.sp,lineHeight=19.sp,color=muted)
                    if(vm.recent.isNotEmpty()) Text(stringResource(R.string.recent_hold),Modifier.padding(horizontal=4.dp),
                        fontSize=12.sp,lineHeight=17.sp,color=muted)
                }
            }
        }
    }
    if (clear) Confirm(R.string.clear_recent,stringResource(R.string.clear_confirm,vm.recent.size),
        R.string.clear_recent,{clear=false}) { vm.clearRecent() }
}

@Composable
private fun savedDate(item:SavedFile):String {
    if(item.recordedAt<=0) return Formatter.formatShortFileSize(LocalContext.current,item.size)
    val locale=LocalConfiguration.current.locales[0]
    val format=remember(locale) {
        val pattern=android.text.format.DateFormat.getBestDateTimePattern(locale,"yMd")
        DateTimeFormatter.ofPattern(pattern,locale)
    }
    return Instant.ofEpochMilli(item.recordedAt).atZone(ZoneId.systemDefault()).format(format)
}

@Composable
internal fun RecentRow(vm:WorkshopState,entry:Recent,home:Boolean,slot:Int=-1,toggle:(()->Unit)?=null) {
    var confirm by remember(entry) { mutableStateOf(false) }
    val item=entry.item
    val resume=toggle==null && vm.isPreview(entry)
    val local=vm.index.recent.any { it.id==item.id } || vm.index.favorites.any { it.id==item.id }
    val selecting=toggle!=null
    val remove=stringResource(R.string.recent_remove)
    val detail=stringResource(when {
        resume -> R.string.resume_preview
        local -> R.string.copy_note
        else -> R.string.session_only
    })
    val active=slot>=0
    val interaction=if(toggle!=null) Modifier.selectable(active,enabled=!vm.busy,role=Role.Checkbox,onClick=toggle)
        else Modifier.combinedClickable(enabled=!vm.busy,onLongClickLabel=if(home) null else remove,
            onLongClick=if(home) null else { { confirm=true } },
            onClick={ vm.reopen(entry) })
    Row(Modifier.fillMaxWidth().heightIn(min=66.dp).background(if(active) tint else Color.White)
        .then(interaction).semantics { stateDescription=detail }
        .padding(start=12.dp,end=14.dp,top=7.dp,bottom=7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Image(painterResource(if(item.model) R.drawable.import_model else R.drawable.import_layers),null,
            Modifier.size(44.dp).background(Color(0xfff1f6f3),RoundedCornerShape(13.dp)).padding(7.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(item.name,fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium,
                maxLines=if(selecting) Int.MAX_VALUE else 1,overflow=TextOverflow.Ellipsis)
            val caption=item.format+" · "+savedDate(item)
            Text(if(resume) "$caption · $detail" else caption,color=if(resume) green else muted,
                fontSize=12.sp,lineHeight=16.sp)
        }
        when {
            selecting -> Box(Modifier.size(24.dp).background(if(active) green else Color.White,RoundedCornerShape(7.dp))
                .border(1.dp,if(active) green else line,RoundedCornerShape(7.dp)),contentAlignment=Alignment.Center) {
                if(active) Text(if(slot==0) "A" else "B",color=Color.White,fontSize=13.sp,fontWeight=FontWeight.Bold)
            }
            resume -> Icon(painterResource(R.drawable.shelf_play),null,
                Modifier.size(34.dp).background(tint,RoundedCornerShape(12.dp)).padding(8.dp),tint=green)
            else -> Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(20.dp),tint=green)
        }
    }
    if (confirm) Confirm(R.string.recent_remove,stringResource(R.string.recent_confirm,item.name),
        R.string.remove,{confirm=false}) { vm.remove(item,false) }
}

// Existing favorites store a transparent thumbnail. Draw the backdrop separately
// so the whole shelf can use the new style without reopening user files.
@Composable
internal fun ModelTileImage(image:ImageBitmap) {
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        drawRect(Brush.radialGradient(listOf(Color(0xff284b42),Color(0xff172c27)),radius=size.width*.62f))
        val center=Offset(size.width*.5f,size.height*.68f)
        val a=Offset(size.width*.31f,size.height*.20f)
        val b=Offset(-size.width*.24f,size.height*.24f)
        val color=Color(0x856e9695)
        for(i in -5..5) {
            val u=center+a*(i/5f)
            val v=center+b*(i/5f)
            drawLine(color,u-b,u+b,.8.dp.toPx())
            drawLine(color,v-a,v+a,.8.dp.toPx())
        }
    }
    Image(image,null,Modifier.fillMaxSize().padding(5.dp))
}

@Composable
internal fun ResumeBadge(modifier:Modifier) {
    Row(modifier.background(Color(0xe01a3d33),RoundedCornerShape(12.dp))
        .border(1.dp,Color(0x50ffffff),RoundedCornerShape(12.dp)).padding(horizontal=8.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        Icon(painterResource(R.drawable.shelf_play),null,Modifier.size(12.dp),tint=Color(0xffcefacb))
        Text(stringResource(R.string.resume_preview),color=Color.White,fontSize=11.sp,
            lineHeight=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun ModelCard(vm: WorkshopState, item: SavedFile, modifier:Modifier) {
    val image by produceState(vm.cachedFavorite(item),item.id) {
        if(value==null) value=vm.favoriteImage(item)
    }
    val source=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val entry=Recent(item)
    val resume=vm.isPreview(entry)
    Surface(modifier.fillMaxWidth().pressFeedback(source,.967f),shape=round,border=BorderStroke(1.dp,if(resume) green else line)) {
        Column(Modifier.clickable(interactionSource=source,indication=LocalIndication.current) { vm.reopen(entry) }) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.35f).background(Color(0xff172c27)),
                contentAlignment=Alignment.Center) {
                image?.let { ModelTileImage(it) }
                    ?: Icon(painterResource(R.drawable.import_model),null,Modifier.size(42.dp),tint=Color.White)
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { FavoriteButton(vm,item) }
                if(resume) ResumeBadge(Modifier.align(Alignment.BottomStart).padding(7.dp))
            }
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Box(Modifier.heightIn(min=40.dp),contentAlignment=Alignment.CenterStart) {
                    Text(item.name,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.Medium)
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(item.format,fontSize=11.sp,lineHeight=15.sp,
                        fontWeight=FontWeight.Bold,color=green,modifier=Modifier.background(tint,RoundedCornerShape(6.dp))
                            .padding(horizontal=7.dp,vertical=3.dp))
                    Text(savedDate(item),fontSize=12.sp,lineHeight=16.sp,color=muted)
                }
            }
        }
    }
}

@Composable
internal fun FavoriteButton(vm: WorkshopState, item: SavedFile?=vm.activeFavorite,labeled:Boolean=false) {
    var confirm by remember(item) { mutableStateOf(false) }
    val toggle:()->Unit={ if(item==null) vm.saveCurrent() else confirm=true }
    val icon=painterResource(if(item==null) R.drawable.star else R.drawable.star_on)
    val label=stringResource(if(item==null) R.string.favorite_add else R.string.favorite_remove)
    if(labeled) {
        val saved=item!=null
        val fill by androidx.compose.animation.animateColorAsState(if(saved) green else tint,label="favorite fill")
        val foreground by androidx.compose.animation.animateColorAsState(if(saved) Color.White else green,label="favorite tint")
        val press=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Button(toggle,Modifier.height(38.dp).pressFeedback(press,.94f).semantics { contentDescription=label;selected=item!=null },
            enabled=!vm.busy,interactionSource=press,contentPadding=PaddingValues(horizontal=13.dp,vertical=6.dp),
            colors=ButtonDefaults.buttonColors(containerColor=fill,contentColor=foreground)) {
            Icon(icon,null,Modifier.size(17.dp),tint=if(item!=null) Color(0xffdcf9bb) else green)
            Spacer(Modifier.width(5.dp))
            Text(stringResource(if(item==null) R.string.save_model else R.string.saved_model),fontSize=14.sp)
        }
    } else IconButton(toggle,Modifier.size(40.dp).border(1.dp,Color(0x66ffffff),RoundedCornerShape(20.dp)),
        enabled=!vm.busy,colors=IconButtonDefaults.iconButtonColors(containerColor=Color(0xc81a352e))) {
        Icon(icon,label,Modifier.size(18.dp),tint=Color(0xffdcf9bb))
    }
    if(confirm && item!=null) Confirm(R.string.favorite_remove,stringResource(R.string.favorite_confirm,item.name),
        R.string.remove,{confirm=false}) { vm.remove(item,true) }
}

// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.os.Build
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

enum class Import(val extensions:Set<String>) {
    Any(setOf("gcode","gco","stl","3mf")),
    Code(setOf("gcode","gco")),
    Model(setOf("stl","3mf")),
    Favorite(Model.extensions),
    Compare(setOf("gcode","gco","3mf"));

    fun accepts(name:String)=name.substringAfterLast('.',"").lowercase() in extensions
}
enum class Tab(val title: Int, val icon: Int) {
    Home(R.string.home,R.drawable.nav_home),
    Library(R.string.resources,R.drawable.nav_compass),
    Preview(R.string.preview,R.drawable.nav_preview),
    Files(R.string.files,R.drawable.nav_folder),
    Settings(R.string.settings,R.drawable.nav_settings)
}

internal val tint = Color(0xffe4ece6)
internal val line = Color(0xffe3ebe5)
private val dark = Color(0xff172c27)

internal fun visitPlate(previous:List<Int>,plate:Int,evict:(Int)->Unit):List<Int> {
    val limit=8
    val next=listOf(plate)+(previous-plate)
    next.drop(limit).forEach(evict)
    return next.take(limit)
}

@Composable
internal fun WorkshopPages(vm: WorkshopState, pick: (Import) -> Unit) {
    val tab = vm.tab
    val doc = vm.current
    var help by rememberSaveable(tab) { mutableStateOf(false) }
    var fullscreen by rememberSaveable(vm.previewId) { mutableStateOf(false) }
    val focus = fullscreen && tab==Tab.Preview && doc!=null
    if (focus) ImmersivePreview()
    BackHandler(tab != Tab.Home) {
        if (focus) fullscreen=false else vm.back()
    }
    val previewId = vm.previewId
    // Keep lightweight controls per plate, never the parsed document or rendered frames.
    val saved = key(previewId) { rememberSaveableStateHolder() }
    var mode by rememberSaveable(previewId) { mutableStateOf(PreviewMode.Animation) }
    var visited by rememberSaveable(previewId) { mutableStateOf(emptyList<Int>()) }
    val plate=doc?.selected ?: 0
    LaunchedEffect(previewId,plate) {
        visited=visitPlate(visited,plate) { saved.removeState(it) }
    }
    val homeScroll=rememberTabScroll(vm,active=tab==Tab.Home)
    val sites=rememberTabGrid(vm,active=tab==Tab.Library && !vm.onlineLibrary)
    val gallery=rememberTabGrid(vm,active=tab==Tab.Library && vm.onlineLibrary)
    val libraryScroll=if(vm.onlineLibrary) gallery else sites
    val files=rememberFileNavigation(vm)
    vm.comparison?.let {
        CompareScreen(vm,it)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(
        Brush.verticalGradient(listOf(Color(0xffeaf3ed),paper),endY=with(androidx.compose.ui.platform.LocalDensity.current) { 112.dp.toPx() })
    ).safeDrawingPadding(),contentAlignment=Alignment.TopCenter) {
        val compact=maxWidth>maxHeight && maxHeight<480.dp
        val tablet=maxWidth>=1024.dp
        val windowHeight=maxHeight
        val windowWidth=maxWidth
        val preview=tab==Tab.Preview && doc!=null
        val wide=if(preview) usePreviewSidebar(maxWidth,maxHeight) else maxWidth>=640.dp && maxWidth>maxHeight
        val inset=if(focus) 8.dp else if(wide && maxWidth>=640.dp) 24.dp else if(maxWidth>maxHeight) 16.dp else 12.dp
        val limit=when {
            focus -> Dp.Infinity
            tab==Tab.Library || tab==Tab.Files -> 820.dp
            else -> 1280.dp-inset*2
        }
        val overlay=(tab==Tab.Home && !compact) || tab==Tab.Library || (tab==Tab.Preview && !wide && !compact)
        val floatingTitle=tab==Tab.Home || tab==Tab.Library
        val inlineSources=compact && maxWidth>=540.dp && LocalDensity.current.fontScale<=1.15f
        var libraryHeader by remember(inlineSources,compact) {
            mutableStateOf(if(inlineSources) 48.dp else if(compact) 104.dp else 120.dp)
        }
        // Compact previews already have the document title and printer above the canvas.
        val header=when {
            preview && (compact || maxHeight<705.dp) -> 0.dp
            tab==Tab.Library -> libraryHeader
            compact -> 48.dp
            else -> 56.dp
        }
        val page=rememberGraphicsLayer()
        val frost=overlay && !focus && Build.VERSION.SDK_INT>=31
        Box(Modifier.padding(horizontal=inset).widthIn(max=limit).fillMaxSize()) {
            val content=if(frost) Modifier.drawWithContent {
                page.record { this@drawWithContent.drawContent() }
                drawLayer(page)
            } else Modifier
            Column(Modifier.fillMaxSize().then(content).padding(bottom=if(focus || overlay || help) 0.dp else dockSpace)) {
                if(!focus && !floatingTitle && tab!=Tab.Settings && header>0.dp) {
                    Header(vm,compact,pick,files.selection.value!=null)
                }
                Box(Modifier.weight(1f).pageEntrance(tab)) {
                    when(tab) {
                        Tab.Home -> Home(vm,pick,wide,compact,tablet,windowHeight,header,homeScroll)
                        Tab.Preview -> if(doc==null) EmptyPreview(pick) else key(previewId) {
                            saved.SaveableStateProvider(plate) {
                                PreviewPanel(vm,doc,mode,{ mode=it },focus,{ fullscreen=!fullscreen },wide,compact,overlay) {
                                    if(vm.canFavorite) FavoriteButton(vm,labeled=true)
                                }
                            }
                        }
                        Tab.Settings -> Settings(vm,compact,help) { help=it }
                        Tab.Files -> FilesPage(vm,pick,files)
                        Tab.Library -> Library(vm,wide,compact,pick,header,libraryScroll,minOf(windowWidth-inset*2,limit))
                    }
                }
            }
            if(floatingTitle) {
                FrostedTitle(header,if(frost) page else null,if(tab==Tab.Home) homeScroll else libraryScroll)
                if(tab==Tab.Library) {
                    val density=LocalDensity.current
                    Column(Modifier.fillMaxWidth().onSizeChanged { libraryHeader=with(density) { it.height.toDp() } }) {
                        if(inlineSources) {
                            Row(verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.weight(.41f)) { Header(vm,compact,pick) }
                                Box(Modifier.weight(.59f)) { LibrarySwitch(vm) }
                            }
                        } else {
                            Header(vm,compact,pick)
                            Box(Modifier.padding(top=8.dp,bottom=4.dp)) { LibrarySwitch(vm) }
                        }
                    }
                } else Header(vm,compact,pick)
            }
            if(overlay && !focus) {
                Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(22.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent,paper))))
                if(!floatingTitle && (!compact || tab!=Tab.Preview)) {
                    Spacer(Modifier.align(Alignment.TopCenter).padding(top=header)
                        .fillMaxWidth().height(8.dp).background(Brush.verticalGradient(listOf(paper,Color.Transparent))))
                }
            }
            if(!focus && !help) WorkshopDock(tab,if(frost) page else null,Modifier.align(Alignment.BottomCenter)
                .padding(bottom=6.dp)) { if(vm.tab==it) vm.reselected.tryEmit(Unit) else vm.navigate(it) }
        }
    }
}

@Composable
private fun Header(vm: WorkshopState,compact: Boolean,pick: (Import)->Unit,selecting:Boolean=false) {
    val tab=vm.tab
    val branded=tab==Tab.Home || tab==Tab.Preview
    val short=branded && !compact
    Row(Modifier.fillMaxWidth().headerEntrance(if(branded) Tab.Home else tab)
        .height(if(compact) 48.dp else if(short) 56.dp else 64.dp)
        .padding(top=if(short) 12.dp else 4.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        if (branded) {
            Image(painterResource(R.drawable.app_icon),null,Modifier.size(if(compact) 36.dp else 44.dp).clip(RoundedCornerShape(13.dp)))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_name),fontSize=21.sp,lineHeight=25.sp,fontWeight=FontWeight.Bold,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(stringResource(R.string.subtitle),fontSize=12.sp,lineHeight=16.sp,letterSpacing=.8.sp,color=muted,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        } else {
            Text(stringResource(if(tab==Tab.Library) R.string.library_title else tab.title),
                Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=if(compact) 24.sp else 28.sp,
                maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        if(tab==Tab.Files && !selecting) {
            val saving=vm.showFavorites
            Button({pick(if(saving) Import.Favorite else Import.Any)},contentPadding=PaddingValues(horizontal=15.dp)) {
                Text("+  "+stringResource(if(saving) R.string.import_model else R.string.import_file))
            }
        }
    }
}

@Composable
private fun Home(vm:WorkshopState,pick:(Import)->Unit,wide:Boolean,compact:Boolean,tablet:Boolean,windowHeight:Dp,
                 header:Dp,scroll:ScrollState) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sidebar=wide && !compact && tablet
        val actionsLeft=sidebar && vm.recent.size>=4
        val tight=!wide && (maxWidth<346.dp || maxHeight-header<540.dp)
        val height=when {
            actionsLeft -> (windowHeight*.48f).coerceIn(180.dp,330.dp)
            sidebar -> (windowHeight*.50f).coerceIn(245.dp,456.dp)
            wide && compact -> (maxHeight-header-86.dp).coerceIn(98.dp,206.dp)
            wide -> minOf(286.dp,windowHeight*.48f)
            tight -> (maxHeight-header-352.dp).coerceIn(116.dp,260.dp)
            else -> (maxHeight-header-384.dp).coerceIn(190.dp,312.dp)
        }
        val history:@Composable ()->Unit={
            vm.current?.takeUnless { it.builtIn || vm.homeFiles.any(vm::isPreview) }?.let { doc ->
                FileRow(doc.displayName(vm.bundled),stringResource(R.string.resume_preview)) { vm.navigate(Tab.Preview) }
            }
            RecentFiles(vm,true)
        }
        val gap=if(wide && !compact) 16.dp else 12.dp
        val spacing=Arrangement.spacedBy(gap)
        Column(Modifier.fillMaxWidth().verticalScroll(scroll)
            .padding(top=header+10.dp,bottom=if(compact) 6.dp else dockSpace+6.dp),verticalArrangement=spacing) {
            if(!wide) {
                Actions(false,pick,tight)
                Boat(height,vm.isCurrentSample(null),tight=tight) { vm.openSample() }
            } else {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    val shape=RoundedCornerShape(22.dp)
                    val framed=Modifier.fillMaxHeight().clip(shape).background(Color.White)
                        .border(1.dp,line,shape).padding(12.dp)
                    Column(Modifier.weight(.58f).then(if(actionsLeft) framed else
                        Modifier.fillMaxHeight().clip(shape).background(dark).border(1.dp,Color(0xff345347),shape)),
                        verticalArrangement=Arrangement.spacedBy(14.dp,Alignment.CenterVertically)) {
                        if(actionsLeft) Actions(false,pick)
                        Boat(height,vm.isCurrentSample(null),actionsLeft) { vm.openSample() }
                    }
                    Column(Modifier.weight(.42f).then(framed),
                        verticalArrangement=Arrangement.spacedBy(if(compact) 8.dp else 16.dp,Alignment.CenterVertically)) {
                        if(!actionsLeft) Actions(true,pick,compact)
                        if(sidebar) history()
                    }
                }
            }
            if(!sidebar) history()
        }
    }
}

@Composable
private fun Actions(stacked: Boolean,pick:(Import)->Unit,compact:Boolean=false) {
    Column(Modifier.padding(start=4.dp,end=4.dp,top=3.dp,bottom=2.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        val titleSize=when { compact && !stacked -> 24; compact -> 22; stacked -> 34; else -> 30 }
        Text(stringResource(R.string.headline),fontSize=titleSize.sp,
            style=LocalTextStyle.current.copy(lineBreak=androidx.compose.ui.text.style.LineBreak.Heading),
            lineHeight=(titleSize+5).sp,fontWeight=FontWeight.Bold)
        Text(stringResource(R.string.slogan),fontSize=if(compact) 12.sp else 14.sp,
            lineHeight=if(compact) 15.sp else 21.sp,color=muted)
    }
    if (stacked) {
        ImportCard(Import.Code,Modifier.fillMaxWidth(),pick,true,compact)
        ImportCard(Import.Model,Modifier.fillMaxWidth(),pick,true,compact)
    } else Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        ImportCard(Import.Code,Modifier.weight(1f),pick,compact=compact)
        ImportCard(Import.Model,Modifier.weight(1f),pick,compact=compact)
    }
}

@Composable
private fun ImportCard(kind: Import, modifier: Modifier, pick: (Import)->Unit,stacked:Boolean=false,compact:Boolean=false) {
    val code = kind==Import.Code
    val interaction=remember { MutableInteractionSource() }
    Surface({pick(kind)},modifier.pressFeedback(interaction,.965f),shape=RoundedCornerShape(19.dp),
        interactionSource=interaction,border=BorderStroke(1.dp,line)) {
        val narrow=compact && !stacked
        val minimum=when { narrow -> 64.dp; compact -> 54.dp; stacked -> 80.dp; else -> 76.dp }
        Row(Modifier.heightIn(min=minimum).padding(start=if(narrow) 9.dp else 13.dp,end=8.dp,top=8.dp,bottom=8.dp),
            horizontalArrangement=Arrangement.spacedBy(if(narrow) 6.dp else 10.dp),verticalAlignment=Alignment.CenterVertically) {
            val iconSize=when { narrow -> 30.dp; stacked && !compact -> 44.dp; else -> 38.dp }
            Image(painterResource(if(code) R.drawable.import_layers else R.drawable.import_model),null,Modifier.size(iconSize))
            Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(stringResource(if(code) R.string.paths_action else R.string.models_action),
                    fontWeight=FontWeight.Bold,fontSize=if(narrow) 14.sp else if(stacked) 17.sp else 15.sp,lineHeight=19.sp)
                Text(if(stacked && !compact) stringResource(if(code) R.string.home_gcode else R.string.home_model)
                    else if(code) ".gcode / .gco" else ".3mf / .stl",fontSize=if(narrow) 11.sp else 12.sp,lineHeight=16.sp,color=muted)
            }
        }
    }
}

@Composable
private fun Boat(boatHeight:Dp,resume:Boolean,framed:Boolean=true,tight:Boolean=false,open:()->Unit) {
    val shape=RoundedCornerShape(if(framed) 23.dp else 0.dp)
    val interaction=remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().pressFeedback(interaction,.98f).clip(shape)
        .clickable(interactionSource=interaction,indication=LocalIndication.current,onClick=open)
        .drawBehind {
            drawRect(Brush.radialGradient(listOf(Color(0xff315a49),dark),
                center=androidx.compose.ui.geometry.Offset(size.width*.5f,size.height*.36f),radius=220.dp.toPx()))
        }
        .then(if(framed) Modifier.border(1.dp,Color(0xff335949),shape) else Modifier)) {
        Box(Modifier.fillMaxWidth().height(boatHeight)) {
            Image(painterResource(R.drawable.benchy_trajectory),stringResource(R.string.boat_description),
                Modifier.fillMaxSize().padding(top=8.dp,bottom=2.dp))
            Row(Modifier.padding(start=14.dp,top=13.dp).heightIn(min=28.dp).background(Color(0x8a193d32),round).border(1.dp,Color(0x38ffffff),round)
                .padding(horizontal=10.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Icon(painterResource(R.drawable.nav_preview),null,Modifier.size(15.dp),tint=Color.White)
                Text(stringResource(R.string.built_in),fontSize=12.sp,lineHeight=17.sp,color=Color.White)
            }
        }
        Row(Modifier.padding(start=if(tight) 12.dp else 18.dp,end=if(tight) 12.dp else 16.dp,top=7.dp,bottom=if(tight) 12.dp else 16.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text("3DBenchy",fontWeight=FontWeight.Bold,fontSize=if(tight) 20.sp else 23.sp,lineHeight=if(tight) 25.sp else 27.sp,color=Color.White)
                Text(stringResource(R.string.boat_caption),fontSize=if(tight) 11.sp else 13.sp,lineHeight=if(tight) 17.sp else 18.sp,color=Color(0xffdcebe1))
            }
            val button=remember { MutableInteractionSource() }
            Button(open,interactionSource=button,colors=ButtonDefaults.buttonColors(containerColor=Color(0xffd3f5c9),contentColor=dark),
                contentPadding=if(tight) PaddingValues(horizontal=10.dp) else PaddingValues(start=15.dp,end=17.dp),
                modifier=Modifier.heightIn(min=44.dp).pressFeedback(button,.95f)) {
                Icon(painterResource(R.drawable.shelf_play),null,Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(stringResource(if(resume) R.string.resume_preview else R.string.open_sample),
                    fontWeight=FontWeight.Bold,fontSize=if(tight && resume) 12.sp else 14.sp)
            }
        }
    }
}

@Composable
internal fun RecentFiles(vm: WorkshopState, home: Boolean) {
    if (home) Row(Modifier.fillMaxWidth().heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(stringResource(R.string.recent),Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Bold)
        if(vm.recent.isNotEmpty()) TextButton({vm.showFavorites=false;vm.navigate(Tab.Files)}) {
            Text(stringResource(R.string.all_files))
        }
    }
    if(vm.recent.isEmpty()) {
        Surface(Modifier.fillMaxWidth(),shape=round,border=BorderStroke(1.dp,line)) {
            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(11.dp)) {
                Box(Modifier.size(43.dp).background(tint,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
                    Icon(painterResource(R.drawable.icon_history),null,Modifier.size(24.dp),tint=ink)
                }
                Column {
                    Text(stringResource(R.string.no_recent),fontSize=14.sp,fontWeight=FontWeight.Medium)
                    Text(stringResource(if(vm.index.retain) R.string.recent_saved_hint else R.string.recent_hint),fontSize=12.sp,lineHeight=17.sp,color=muted)
                }
            }
        }
    } else Surface(Modifier.fillMaxWidth(),shape=round,border=BorderStroke(1.dp,line)) {
        Column {
            (if(home) vm.homeFiles else vm.recent).forEachIndexed { i,file ->
                if(i>0) HorizontalDivider(Modifier.padding(horizontal=14.dp),color=line)
                RecentRow(vm,file,home)
            }
        }
    }
}

@Composable
private fun FileRow(title: String, caption: String, open: ()->Unit) {
    Surface(open,Modifier.fillMaxWidth().padding(vertical=4.dp),shape=round,border=BorderStroke(1.dp,line)) {
        Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            PanelIcon(R.drawable.nav_preview)
            Column(Modifier.weight(1f)) {
                Text(title,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.MiddleEllipsis)
                Text(caption,color=muted,fontSize=12.sp)
            }
            Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(17.dp),tint=muted)
        }
    }
}

internal data class SampleAsset(val title:Int,val file:String,val kind:String,val slice:Boolean=false)

internal val sampleAssets=listOf(
    SampleAsset(R.string.lighthouse,"lighthouse.3mf","3MF"),
    SampleAsset(R.string.wave_lamp,"wave-lamp.gcode","G-code",slice=true),
    SampleAsset(R.string.castle_rook,"castle-rook.gcode","G-code",slice=true),
    SampleAsset(R.string.bearing,"bearing.3mf","3MF"),
    SampleAsset(R.string.vase,"twisted-vase.stl","STL"),
    SampleAsset(R.string.color_model,"colored-instances.3mf","3MF"),
    SampleAsset(R.string.two_plates,"two-plates.gcode.3mf","G-code · 3MF",slice=true)
)

@Composable
internal fun Document.displayName(bundled:String?,short:Boolean=false):String {
    // Only translate assets opened from the Library. Imports can have identical names.
    val title=if(builtIn) name else {
        val asset=sampleAssets.find { it.file==bundled } ?: return name
        stringResource(asset.title)
    }
    return if(short) title else stringResource(R.string.preview_sample,title)
}

@Composable
private fun LibrarySwitch(vm:WorkshopState) {
    PreviewSwitch(listOf(R.string.web_local,R.string.web_online),if(vm.onlineLibrary) 1 else 0) {
        vm.onlineLibrary=it==1
    }
}

@Composable
private fun Library(vm: WorkshopState,wide:Boolean,compact:Boolean,pick:(Import)->Unit,header:Dp,grid:LazyGridState,width:Dp) {
    var dialog by rememberSaveable { mutableIntStateOf(-1) }
    if(dialog>=0) OnlineSheet(vm,featuredModels.getOrNull(dialog)) { dialog=-1 }
    val columns=when {
        width>=660.dp -> 4
        width>=470.dp -> 3
        width>=276.dp -> 2
        else -> 1
    }
    LazyVerticalGrid(GridCells.Fixed(columns),state=grid,modifier=Modifier.sectionEntrance(vm.onlineLibrary),
        contentPadding=PaddingValues(top=header+10.dp,bottom=dockSpace+8.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(vm.onlineLibrary) {
            item(key="github",span={ GridItemSpan(maxLineSpan) }) {
                OnlineIntro { dialog=featuredModels.size }
            }
            itemsIndexed(featuredModels,key={ _,model -> model.hash }) { i,model ->
                OnlineTile(vm,model) { dialog=i }
            }
            item(key="more") { MoreModelsTile() }
            return@LazyVerticalGrid
        }
        item(span={ GridItemSpan(maxLineSpan) }) {
            ModelSites(wide,compact) { pick(Import.Model) }
        }
        item(span={ GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.samples),fontWeight=FontWeight.SemiBold,fontSize=16.sp,color=muted)
        }
        item { Sample(vm,"3DBenchy","G-code",null) }
        items(sampleAssets,key={ it.file }) { Sample(vm,stringResource(it.title),it.kind,it.file) }
        if(vm.index.favorites.isNotEmpty()) item(span={GridItemSpan(maxLineSpan)}) {
            FileRow(stringResource(R.string.favorites),vm.index.favorites.size.toString()) {
                vm.showFavorites=true
                vm.navigate(Tab.Files)
            }
        }
    }
}

@Composable
private fun Sample(vm: WorkshopState, name: String, kind: String, file: String?) {
    val plates=file=="two-plates.gcode.3mf"
    val image by produceState(file?.let(vm::cachedSample),file) {
        if(value==null && file!=null && !plates) {
            try {
                value=vm.sampleImage(file)
            } catch (_:java.io.IOException) { /* Keep the fallback icon if the cache is unavailable. */ }
            catch (_:PreviewException) { /* Opening the sample reports the specific format error. */ }
        }
    }
    val interaction=remember { MutableInteractionSource() }
    val resume=vm.isCurrentSample(file)
    Surface({vm.openSample(file)},modifier=Modifier.pressFeedback(interaction,.974f),
        interactionSource=interaction,shape=round,border=BorderStroke(1.dp,if(resume) green else line)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.25f)
                .background(Brush.radialGradient(listOf(Color(0xff325b4c),dark))),
                contentAlignment=Alignment.Center) {
                when {
                    file==null -> Image(painterResource(R.drawable.benchy_trajectory),null,Modifier.fillMaxSize().padding(8.dp))
                    plates -> Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        repeat(2) { i ->
                            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                Image(painterResource(R.drawable.import_layers),null,Modifier.size(53.dp))
                                Text("0"+(i+1),fontSize=11.sp,color=Color(0xffcdebd9),letterSpacing=1.sp)
                            }
                        }
                    }
                    else -> image?.let {
                        if(file.endsWith(".gcode")) Image(it,null,Modifier.fillMaxSize())
                        else ModelTileImage(it)
                    }
                        ?: Image(painterResource(R.drawable.import_model),null,Modifier.size(42.dp))
                }
                if(resume) ResumeBadge(Modifier.align(Alignment.BottomStart).padding(7.dp))
            }
            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name,fontSize=14.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(kind,fontSize=12.sp,lineHeight=18.sp,color=muted)
                }
                Icon(painterResource(R.drawable.shelf_play),null,
                    Modifier.size(26.dp).background(tint,RoundedCornerShape(13.dp)).padding(6.dp),tint=green)
            }
        }
    }
}

@Composable
private fun EmptyPreview(pick:(Import)->Unit) {
    val press=remember { MutableInteractionSource() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top=10.dp,bottom=dockSpace),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Surface(Modifier.widthIn(max=680.dp).fillMaxWidth().sectionEntrance(Unit),shape=round,border=BorderStroke(1.dp,line)) {
            Column(Modifier.padding(horizontal=22.dp).padding(top=35.dp,bottom=33.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(13.dp)) {
                Icon(painterResource(R.drawable.nav_preview),null,Modifier.size(55.dp)
                    .background(tint,RoundedCornerShape(16.dp)).padding(13.dp),tint=green)
                Text(stringResource(R.string.empty_preview),fontSize=21.sp,fontWeight=FontWeight.Bold,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                Text(stringResource(R.string.empty_hint),fontSize=14.sp,lineHeight=22.sp,color=muted,
                    style=LocalTextStyle.current.copy(lineBreak=androidx.compose.ui.text.style.LineBreak.Heading),
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                Button({pick(Import.Any)},Modifier.heightIn(min=46.dp).pressFeedback(press,.95f),
                    shape=RoundedCornerShape(13.dp),interactionSource=press,
                    contentPadding=PaddingValues(horizontal=17.dp,vertical=9.dp)) {
                    Icon(painterResource(R.drawable.ic_import),null,Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.import_file),fontSize=15.sp,fontWeight=FontWeight.Medium)
                }
            }
        }
    }
}

// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.text.format.Formatter
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
internal fun OnlineIntro(open:()->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Surface(open,Modifier.fillMaxWidth(),shape=round,color=green) {
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(11.dp)) {
                Icon(painterResource(R.drawable.ic_import),null,Modifier.size(40.dp)
                    .background(Color(0xffd3f5c9),RoundedCornerShape(12.dp)).padding(9.dp),tint=green)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.web_link),color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp)
                    Text("STL · 3MF · G-code · GCO",color=Color(0xffdcebe1),fontSize=12.sp,lineHeight=17.sp)
                }
                Icon(painterResource(R.drawable.ic_arrow),null,Modifier.size(20.dp),tint=Color.White)
            }
        }
        Column(Modifier.padding(horizontal=4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val title:@Composable ()->Unit={ Text(stringResource(R.string.web_featured),fontWeight=FontWeight.Bold,fontSize=18.sp) }
                val credit:@Composable ()->Unit={ Text(stringResource(R.string.web_credit),fontSize=12.sp,fontWeight=FontWeight.Medium,color=green) }
                if(maxWidth/LocalDensity.current.fontScale>=350.dp) Row(Modifier.fillMaxWidth(),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    title()
                    credit()
                } else Column { title();credit() }
            }
            Text(stringResource(R.string.web_network),color=muted,fontSize=13.sp,lineHeight=19.sp)
        }
    }
}

@Composable
private fun Poster(model:FeaturedModel,modifier:Modifier) {
    Box(modifier.background(Brush.radialGradient(listOf(Color(0xff345d50),Color(0xff152d26))))) {
        Image(painterResource(model.poster),null,Modifier.fillMaxSize().padding(5.dp))
    }
}

@Composable
internal fun MoreModelsTile() {
    val context=LocalContext.current
    Surface({ context.openModelSite("https://science.nasa.gov/3d-resources/") },
        Modifier.fillMaxWidth(),color=tint,shape=round) {
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.32f),contentAlignment=Alignment.Center) {
                Icon(painterResource(R.drawable.ic_external),null,Modifier.size(32.dp),tint=green)
            }
            Column(Modifier.padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.web_more),fontSize=15.sp,lineHeight=20.sp,fontWeight=FontWeight.Bold,color=green)
                Text("science.nasa.gov",fontSize=12.sp,lineHeight=16.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun OnlineTile(vm:WorkshopState,model:FeaturedModel,open:()->Unit) {
    val current=vm.viewing(model)
    val saved=vm.savedModel(model)!=null
    val press=remember { MutableInteractionSource() }
    Surface(onClick={ if(current || saved) vm.openOnline(model.link) else open() },
        interactionSource=press,modifier=Modifier.fillMaxWidth().pressFeedback(press,.97f),
        shape=round,border=BorderStroke(1.dp,if(current) green else line)) {
        Column {
            Box {
                Poster(model,Modifier.fillMaxWidth().aspectRatio(1.32f))
                // Keep attribution accessible even when tapping the card resumes a local copy.
                if(current || saved) IconButton(open,Modifier.align(Alignment.TopEnd)) {
                    Icon(painterResource(R.drawable.ic_info),stringResource(R.string.web_source),
                        Modifier.size(32.dp).background(Color(0xcc142f24),round).padding(6.dp),tint=Color.White)
                }
                if(current) ResumeBadge(Modifier.align(Alignment.BottomStart).padding(6.dp))
                else if(saved) Text(stringResource(R.string.web_cached),Modifier.align(Alignment.BottomStart)
                    .padding(7.dp).background(tint,round).padding(horizontal=7.dp,vertical=3.dp),
                    color=green,fontSize=11.sp,lineHeight=15.sp)
            }
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(stringResource(model.title),fontWeight=FontWeight.SemiBold,fontSize=15.sp,
                    lineHeight=20.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(model.link.name.substringAfterLast('.').uppercase()+"  ·  "+
                    Formatter.formatShortFileSize(LocalContext.current,model.bytes),
                    color=muted,fontSize=12.sp,lineHeight=16.sp)
            }
        }
    }
}

@Composable
private fun SourceCard(link:GitHubPrint,compact:Boolean) {
    val context=LocalContext.current
    Surface({ context.openModelSite(link.source) },Modifier.fillMaxWidth(),shape=round) {
        Row(Modifier.padding(horizontal=13.dp,vertical=if(compact) 7.dp else 12.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(link.name,fontWeight=FontWeight.Medium,fontSize=15.sp,lineHeight=20.sp,
                    maxLines=if(compact) 1 else 2,overflow=TextOverflow.MiddleEllipsis)
                Text(link.project,fontSize=12.sp,lineHeight=16.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Icon(painterResource(R.drawable.ic_external),stringResource(R.string.web_source),tint=green)
        }
    }
}

@Composable
private fun LinkEntry(input:String,change:(String)->Unit,link:GitHubPrint?,compact:Boolean) {
    val focus=LocalFocusManager.current
    var invalid by remember(input) { mutableStateOf(false) }
    LaunchedEffect(input) {
        if(input.isNotBlank() && link==null) {
            kotlinx.coroutines.delay(550)
            invalid=true
        }
    }
    OutlinedTextField(input,change,Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),
        label={ Text(stringResource(R.string.web_placeholder)) },singleLine=true,
        placeholder={ Text("https://github.com/…") },
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri,imeAction=ImeAction.Done),
        keyboardActions=KeyboardActions(onDone={ focus.clearFocus() }),isError=invalid)
    // Keep the field in place while a pasted URL replaces the format hint.
    Box(Modifier.fillMaxWidth().heightIn(min=if(compact) 50.dp else 64.dp),contentAlignment=Alignment.CenterStart) {
        when {
            link!=null -> SourceCard(link,compact)
            invalid -> Text(stringResource(R.string.web_invalid),color=MaterialTheme.colorScheme.error,
                fontSize=13.sp,lineHeight=18.sp)
            else -> Text(stringResource(R.string.web_intro)+"\n"+stringResource(R.string.web_limit),
                color=muted,fontSize=12.sp,lineHeight=16.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnlineSheet(vm:WorkshopState,model:FeaturedModel?,close:()->Unit) {
    // No saved-state entry or history for pasted links.
    var input by remember { mutableStateOf("") }
    val link=remember(input,model) { model?.link ?: GitHubPrint.parse(input) }
    val context=LocalContext.current
    val window=LocalWindowInfo.current.containerSize
    val landscape=window.width>window.height
    val action=when {
        model!=null && vm.viewing(model) -> R.string.resume_preview
        model!=null && vm.savedModel(model)!=null -> R.string.web_local_copy
        else -> R.string.web_fetch
    }
    val confirm:@Composable ()->Unit={
        Text(stringResource(if(model==null) R.string.web_external_rights else R.string.web_disclaimer),
            fontSize=12.sp,lineHeight=17.sp,color=muted)
        Button({ if(link!=null) { close();vm.openOnline(link) } },
            Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=link!=null && !vm.busy,shape=RoundedCornerShape(13.dp)) {
            Text(stringResource(action),fontWeight=FontWeight.Bold)
        }
    }
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=paper,dragHandle=null,scrimColor=Color(0x55172c27)) {
        val keyboard=WindowInsets.ime.getBottom(LocalDensity.current)>0
        val dense=keyboard || landscape
        val split=landscape && model==null && with(LocalDensity.current) { window.width.toDp()>=540.dp }
        val scroll=rememberScrollState()
        LaunchedEffect(keyboard) { scroll.scrollTo(0) }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max=540.dp).fillMaxWidth()
            .verticalScroll(scroll).padding(horizontal=16.dp,vertical=if(dense) 8.dp else 16.dp),
            verticalArrangement=Arrangement.spacedBy(if(dense) 7.dp else 12.dp)) {
            if(!keyboard || !landscape) Row(verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(model?.title ?: R.string.web_link),Modifier.weight(1f),
                    fontSize=if(dense) 18.sp else 21.sp,fontWeight=FontWeight.Bold)
                ClosePanel(close)
            }
            if(model==null) {
                // Keep the same text field through rotation and keyboard changes.
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(16.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(if(dense) 6.dp else 12.dp)) {
                        LinkEntry(input,{input=it.take(2049)},link,dense)
                    }
                    if(split) Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) { confirm() }
                }
            } else {
                if(!landscape) Surface(shape=round) { Poster(model,Modifier.fillMaxWidth().height(156.dp)) }
                Text(stringResource(R.string.web_credit)+"  ·  "+Formatter.formatShortFileSize(context,model.bytes),
                    color=green,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                SourceCard(model.link,dense)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    TextButton({context.openModelSite(model.source)},Modifier.weight(1f)) {
                        Text(stringResource(R.string.web_source_page))
                    }
                    TextButton({context.openModelSite(NASA_TERMS)},Modifier.weight(1f)) {
                        Text(stringResource(R.string.web_terms))
                    }
                }
            }
            if(!split) confirm()
        }
    }
}

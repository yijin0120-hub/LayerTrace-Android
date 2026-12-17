// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.net.toUri

internal fun android.content.Context.openModelSite(link:String) {
    val intent=Intent(Intent.ACTION_VIEW,link.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    try { startActivity(intent) }
    catch (_:ActivityNotFoundException) { Toast.makeText(this,R.string.library_error,Toast.LENGTH_SHORT).show() }
    catch (_:SecurityException) { Toast.makeText(this,R.string.library_error,Toast.LENGTH_SHORT).show() }
}

private data class ModelSite(val name:String,val hint:Int,val host:String,val tint:Color,val ink:Color)

@Composable
private fun SiteList(compact:Boolean,modifier:Modifier) {
    val locale=LocalConfiguration.current.locales[0]
    val china=locale.language=="zh" && locale.script!="Hant" && locale.country !in listOf("TW","HK","MO")
    val sites=listOf(
        ModelSite("MakerWorld",R.string.makerworld_hint,if(china) "makerworld.com.cn" else "makerworld.com",
            Color(0xffdcf3e5),Color(0xff186446)),
        ModelSite(stringResource(R.string.creality_title),R.string.creality_hint,
            if(china) "www.crealitycloud.cn" else "www.crealitycloud.com",Color(0xffe1eff4),Color(0xff295d73)),
        ModelSite("Printables",R.string.printables_hint,"www.printables.com",Color(0xfff9ebdd),Color(0xff9d5127)),
        ModelSite("Thingiverse",R.string.thingiverse_hint,"www.thingiverse.com",Color(0xffe7edf9),Color(0xff34528d))
    )
    val context=LocalContext.current
    Surface(modifier,shape=RoundedCornerShape(20.dp),border=BorderStroke(1.dp,line)) {
        Column(verticalArrangement=Arrangement.Center) {
            sites.forEachIndexed { index,site ->
                if(index!=0) HorizontalDivider(Modifier.padding(start=72.dp,end=16.dp),color=line)
                val domain=site.host.removePrefix("www.")
                val label=stringResource(R.string.library_link,site.name,domain)
                val interaction=remember { MutableInteractionSource() }
                Surface(onClick={
                    context.openModelSite("https://${site.host}/")
                },interactionSource=interaction,modifier=Modifier.fillMaxWidth().pressFeedback(interaction,.985f)
                    .semantics { contentDescription=label },shape=round) {
                    Row(Modifier.padding(horizontal=14.dp,vertical=if(compact) 10.dp else 14.dp)
                        .clearAndSetSemantics { },verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(13.dp)) {
                        Box(Modifier.size(if(compact) 40.dp else 46.dp).background(site.tint,RoundedCornerShape(15.dp)),
                            contentAlignment=Alignment.Center) {
                            Text(site.name.take(1),fontSize=23.sp,fontWeight=FontWeight.Bold,color=site.ink)
                        }
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                            Text(site.name,fontSize=17.sp,lineHeight=21.sp,fontWeight=FontWeight.Bold)
                            if(!compact) Text(stringResource(site.hint),fontSize=13.sp,lineHeight=17.sp,color=muted)
                            Text(domain,fontSize=12.sp,lineHeight=16.sp,color=green)
                        }
                        Icon(painterResource(R.drawable.ic_external),null,Modifier.size(20.dp),tint=green)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelDownload(wide:Boolean,compact:Boolean,modifier:Modifier,onImport:()->Unit) {
    val dark=Color(0xff172c27)
    val panel=modifier.background(Brush.linearGradient(listOf(dark,Color(0xff285745))),RoundedCornerShape(22.dp))
    val align=if(wide) TextAlign.Center else TextAlign.Start
    val content:@Composable ()->Unit={
        Text(stringResource(R.string.library_download),fontSize=if(wide) 20.sp else 22.sp,lineHeight=26.sp,
            color=Color.White,fontWeight=FontWeight.Bold,textAlign=align)
        Text(stringResource(if(wide) R.string.library_hint_wide else R.string.library_hint),
            fontSize=14.sp,lineHeight=21.sp,color=Color(0xffdcebe1),textAlign=align)
        val interaction=remember { MutableInteractionSource() }
        Button(onImport,Modifier.padding(top=6.dp).heightIn(min=42.dp).pressFeedback(interaction,.96f),
            interactionSource=interaction,contentPadding=PaddingValues(horizontal=15.dp,vertical=8.dp),
            colors=ButtonDefaults.buttonColors(containerColor=Color(0xffd3f5c9),contentColor=dark)) {
            Text(stringResource(R.string.library_import),fontSize=14.sp,lineHeight=18.sp,textAlign=TextAlign.Center)
        }
    }
    if(wide) Column(panel.padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterVertically)) {
        Image(painterResource(R.drawable.library_vase),null,Modifier.size(if(compact) 94.dp else 142.dp))
        content()
    } else Row(panel.padding(start=20.dp,end=6.dp,top=19.dp,bottom=19.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)) { content() }
        Image(painterResource(R.drawable.library_vase),null,Modifier.fillMaxWidth(.37f).wrapContentWidth().widthIn(max=180.dp).aspectRatio(1f))
    }
}

@Composable
internal fun ModelSites(wide:Boolean,compact:Boolean,onImport:()->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        if(wide) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            ModelDownload(true,compact,Modifier.weight(.43f).fillMaxHeight(),onImport)
            SiteList(compact,Modifier.weight(.57f).fillMaxHeight())
        } else {
            ModelDownload(false,false,Modifier.fillMaxWidth(),onImport)
            Row(Modifier.fillMaxWidth().padding(horizontal=4.dp).padding(top=5.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.library_sites),Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Bold)
                Text(stringResource(R.string.library_external),fontSize=13.sp,color=muted)
            }
            SiteList(false,Modifier.fillMaxWidth())
        }
        if(compact) Text(stringResource(R.string.library_short),Modifier.padding(horizontal=4.dp),
            fontSize=13.sp,lineHeight=19.sp,color=muted)
        else Column(Modifier.fillMaxWidth().background(tint,round).padding(horizontal=15.dp,vertical=12.dp),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(stringResource(R.string.library_license),fontSize=14.sp,fontWeight=FontWeight.Medium)
            Text(stringResource(R.string.library_note),fontSize=13.sp,lineHeight=21.sp,color=muted)
        }
    }
}

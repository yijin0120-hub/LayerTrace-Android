// Copyright 2026 YiJin (易劲)
// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer

internal val dockSpace=74.dp

@Composable
internal fun FrostedTitle(height:Dp,backdrop:GraphicsLayer?,scroll:ScrollableState) {
    val scrolled=scroll.canScrollBackward
    val opacity by animateFloatAsState(if(scrolled) 1f else 0f,tween(160),label="title edge")
    Column(Modifier.fillMaxWidth()) {
        // A drag on the title scrolls the list, while a tap cannot open a link hidden below it.
        Box(Modifier.fillMaxWidth().height(height).scrollable(scroll,Orientation.Vertical,reverseDirection=true)) {
            if(Build.VERSION.SDK_INT>=31 && backdrop!=null && scrolled) {
                Canvas(Modifier.matchParentSize().graphicsLayer {
                    val radius=18.dp.toPx()
                    renderEffect=BlurEffect(radius,radius,TileMode.Clamp)
                    clip=true
                }) { drawLayer(backdrop) }
            }
            Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color(0xffeaf3ed),Color(0xfff1f5f1),if(backdrop==null || !scrolled) paper else Color(0xeff1f5f1)))))
        }
        Spacer(Modifier.fillMaxWidth().height(18.dp).graphicsLayer { alpha=opacity }
            .background(Brush.verticalGradient(0f to Color(0xeff1f5f1),.56f to Color(0x35f1f5f1),1f to paper.copy(alpha=0f))))
    }
}

@Composable
internal fun rememberTabScroll(vm:WorkshopState,active:Boolean=true):ScrollState {
    val scroll=rememberScrollState()
    if(active) LaunchedEffect(vm,scroll) { vm.reselected.collectLatest { scroll.animateScrollTo(0) } }
    return scroll
}

@Composable
internal fun rememberTabGrid(vm:WorkshopState,active:Boolean=true):LazyGridState {
    val grid=rememberLazyGridState()
    if(active) LaunchedEffect(vm,grid) { vm.reselected.collectLatest { grid.animateScrollToItem(0) } }
    return grid
}

@Composable
internal fun Modifier.sectionEntrance(section:Any,delay:Int=0):Modifier {
    val transition=remember(section) { Animatable(0f) }
    LaunchedEffect(transition) { transition.animateTo(1f,tween(190,delay,easing=LinearOutSlowInEasing)) }
    return graphicsLayer {
        alpha=if(delay>0) transition.value else .55f+.45f*transition.value
        translationY=(1f-transition.value)*7.dp.toPx()
    }
}

@Composable
internal fun SlidingTabs(count:Int,index:Int,content:@Composable RowScope.()->Unit) {
    val position by animateFloatAsState(index.toFloat(),tween(170,easing=easeOut),label="tab selection")
    val shape=RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().background(tint,shape).border(1.dp,line,shape).padding(4.dp)
        .drawBehind {
            val gap=4.dp.toPx()
            val width=(size.width-gap*(count-1)).coerceAtLeast(0f)/count
            val offset=if(layoutDirection==LayoutDirection.Ltr) position else count-1-position
            drawRoundRect(Color.White,Offset(offset*(width+gap),0f),Size(width,size.height),
                CornerRadius(11.dp.toPx()))
        },horizontalArrangement=Arrangement.spacedBy(4.dp),content=content)
}

@Composable
internal fun WorkshopDock(tab:Tab,backdrop:GraphicsLayer?,modifier:Modifier,select:(Tab)->Unit) {
    val shape=RoundedCornerShape(30.dp)
    val pill=RoundedCornerShape(22.dp)
    val entrance=remember { Animatable(0f) }
    LaunchedEffect(entrance) { entrance.animateTo(1f,tween(250,55,easing=LinearOutSlowInEasing)) }
    val position by animateFloatAsState(tab.ordinal.toFloat(),tween(180,easing=easeOut),label="navigation")
    val glass=Build.VERSION.SDK_INT>=31 && backdrop!=null
    val rtl=androidx.compose.ui.platform.LocalLayoutDirection.current==LayoutDirection.Rtl
    Box(modifier.widthIn(max=486.dp).fillMaxWidth().height(62.dp)
        .graphicsLayer {
            alpha=.2f+.8f*entrance.value
            translationY=9.dp.toPx()*(1f-entrance.value)
        }
        .shadow(2.dp,shape,ambientColor=green.copy(.16f),spotColor=green.copy(.12f))
        .clip(shape).border(1.dp,Color(0xdcffffff),shape)) {
        // Reuse the page display list, blurring only the area under the dock.
        if(glass) Canvas(Modifier.matchParentSize().graphicsLayer {
            val radius=16.dp.toPx()
            renderEffect=BlurEffect(radius,radius,TileMode.Clamp)
            clip=true
        }) {
            drawRect(paper)
            translate((size.width-backdrop.size.width)*.5f,size.height-backdrop.size.height+6.dp.toPx()) {
                drawLayer(backdrop)
            }
        }
        val background=when {
            !glass -> Color(0xfff6fff9)
            tab==Tab.Preview || tab==Tab.Home -> Color(0xccf6fff9)
            else -> Color(0xd6f6fff9)
        }
        Box(Modifier.matchParentSize().background(background)
            .padding(6.dp)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f/Tab.entries.size).graphicsLayer {
                translationX=position*size.width*(if(rtl) -1f else 1f)
            }.background(Color(0xe2cdebd9),pill).border(1.dp,Color(0x779ad4b2),pill))
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEach { item ->
                    val active=tab==item
                    val color by animateColorAsState(if(active) green else Color(0xff486157),tween(180,easing=easeOut),label="tab tint")
                    val source=remember { MutableInteractionSource() }
                    val sizeFactor by animateFloatAsState(if(active) 1.08f else 1f,tween(180,easing=easeOut),label="tab icon")
                    Column(Modifier.weight(1f).fillMaxHeight().clip(pill)
                        .selectable(active,source,null,role=Role.Tab) { select(item) }
                        .pressFeedback(source,.92f),horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(2.dp,Alignment.CenterVertically)) {
                        Icon(painterResource(item.icon),null,Modifier.size(22.dp).graphicsLayer {
                            scaleX=sizeFactor;scaleY=sizeFactor
                        },tint=color)
                        Text(stringResource(item.title),fontSize=12.sp,lineHeight=15.sp,
                            color=color,fontWeight=if(active) FontWeight.Bold else FontWeight.Medium,
                            maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

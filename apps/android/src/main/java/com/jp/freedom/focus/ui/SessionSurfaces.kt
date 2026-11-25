package com.jp.freedom.focus.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.jp.freedom.ui.*

@Composable
internal fun SessionGlass(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF22223E).copy(alpha=.5f),Color(0xFF12192C).copy(alpha=.53f))),RoundedCornerShape(18.dp)).border(.7.dp,CosmicLavender.copy(alpha=.14f),RoundedCornerShape(18.dp)),content=content)
}

@Composable
internal fun SessionHeading(eyebrow:String,title:String,subtitle:String) {
    Column(Modifier.padding(top=8.dp,bottom=10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Text(eyebrow,color=Color(0xFFBDAEE4),fontSize=10.sp,lineHeight=14.sp,letterSpacing=2.5.sp)
        Text(buildAnnotatedString {if(title.endsWith(".")) {append(title.dropLast(1));withStyle(SpanStyle(color=CosmicGold)) {append(".")}} else append(title)},color=CosmicIvory,fontSize=37.sp,lineHeight=44.sp,fontWeight=FontWeight(550),letterSpacing=(-1.6).sp)
        Text(subtitle,color=Color(0xFFB8AAD3),fontSize=13.sp,lineHeight=21.sp)
    }
}

@Composable
internal fun SessionRow(icon:ImageVector,title:String,subtitle:String,value:String?=null,selected:Boolean=false,onClick:()->Unit) {
    Surface(onClick=onClick,color=Color.Transparent,shape=RoundedCornerShape(15.dp),modifier=Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal=13.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)) {
            Box(Modifier.size(35.dp).background(CosmicLavender.copy(alpha=.05f),RoundedCornerShape(11.dp)).border(.7.dp,CosmicLavender.copy(alpha=.15f),RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center) {
                if(icon==Icons.Outlined.Public) RingedPlanetMark(Modifier.size(21.dp)) else Icon(icon,null,Modifier.size(18.dp),tint=CosmicLavender)
            }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(title,color=CosmicIvory,fontSize=14.sp,lineHeight=19.sp,fontWeight=FontWeight.Medium)
                Text(subtitle,color=CosmicMuted,fontSize=11.sp,lineHeight=16.sp)
                value?.let {Text(it,color=if(selected) CosmicGold else CosmicLavender,fontSize=10.sp,lineHeight=15.sp)}
            }
            Icon(if(selected) Icons.Outlined.RadioButtonChecked else Icons.Outlined.ChevronRight,null,Modifier.size(17.dp),tint=if(selected) CosmicGold else CosmicLavender.copy(alpha=.65f))
        }
    }
}

@Composable
internal fun SessionDivider() {HorizontalDivider(Modifier.padding(horizontal=14.dp),color=CosmicLavender.copy(alpha=.10f),thickness=.7.dp)}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionSheet(eyebrow:String,title:String,subtitle:String,onDismiss:()->Unit,dismissible:Boolean=true,actions:@Composable ColumnScope.()->Unit={},content:@Composable ColumnScope.()->Unit) {
    val state=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange={dismissible})
    ModalBottomSheet(modifier=Modifier.border(.7.dp,CosmicLavender.copy(alpha=.14f),RoundedCornerShape(topStart=26.dp,topEnd=26.dp)),onDismissRequest={if(dismissible) onDismiss()},sheetState=state,containerColor=Color(0xFF101526),contentColor=CosmicIvory,
        shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp),scrimColor=CosmicNight.copy(alpha=.68f),
        dragHandle={Box(Modifier.padding(top=12.dp,bottom=6.dp).size(32.dp,3.dp).background(CosmicLavender.copy(alpha=.25f),RoundedCornerShape(3.dp)))}) {
        Column(Modifier.fillMaxWidth().heightIn(max=740.dp).background(Brush.linearGradient(listOf(Color(0xFF22223B),Color(0xFF101526)))).imePadding().padding(horizontal=20.dp).padding(top=18.dp,bottom=16.dp)) {
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(bottom=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Text(eyebrow,color=CosmicLavender,fontSize=10.sp,lineHeight=15.sp,letterSpacing=2.sp)
                Text(title,color=CosmicIvory,fontSize=28.sp,lineHeight=35.sp,fontWeight=FontWeight(550))
                Text(subtitle,color=CosmicSecondary,fontSize=13.sp,lineHeight=20.sp)
                content()
            }
            Column(verticalArrangement=Arrangement.spacedBy(9.dp),content=actions)
        }
    }
}

@Composable
internal fun SessionCancel(label:String="Cancel",enabled:Boolean=true,onClick:()->Unit) {
    OutlinedButton(onClick=onClick,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),shape=RoundedCornerShape(13.dp),border=BorderStroke(.7.dp,CosmicLavender.copy(alpha=.22f)),colors=ButtonDefaults.outlinedButtonColors(contentColor=CosmicLavender)) {Text(label)}
}

@Composable
internal fun CustomDurationSheet(initial:Int,onDismiss:()->Unit,onSet:(Int)->Unit) {
    var draft by rememberSaveable {mutableStateOf(initial.toString())}
    val value=draft.toIntOrNull()
    val valid=value!=null&&value in 1..MAX_SESSION_MINUTES
    SessionSheet("YOUR TIME, YOUR RHYTHM","Custom duration","Choose the amount of time you want to dedicate to this session.",onDismiss,actions={
        CosmicPrimaryButton("Set duration",valid,shimmer=false,tag="set-session-duration") {if(valid) onSet(value)}
        SessionCancel(onClick=onDismiss)
    }) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedIconButton(onClick={draft=((value?:1)-5).coerceAtLeast(1).toString()},enabled=(value?:1)>1,modifier=Modifier.size(48.dp),shape=RoundedCornerShape(13.dp)) {Icon(Icons.Outlined.Remove,"Decrease duration by five minutes",tint=CosmicLavender)}
            OutlinedTextField(draft,{if(it.length<=4&&it.all(Char::isDigit)) draft=it},Modifier.weight(1f),singleLine=true,label={Text("Minutes")},textStyle=MaterialTheme.typography.headlineLarge.copy(textAlign=TextAlign.Center,fontFeatureSettings="tnum"),keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=KeyboardType.Number),shape=RoundedCornerShape(12.dp))
            OutlinedIconButton(onClick={draft=((value?:0)+5).coerceAtMost(MAX_SESSION_MINUTES).toString()},enabled=(value?:0)<MAX_SESSION_MINUTES,modifier=Modifier.size(48.dp),shape=RoundedCornerShape(13.dp)) {Icon(Icons.Outlined.Add,"Increase duration by five minutes",tint=CosmicLavender)}
        }
        Text("MINUTES",Modifier.fillMaxWidth(),textAlign=TextAlign.Center,color=CosmicLavender,fontSize=10.sp,letterSpacing=3.sp)
        Text(if(valid) "Choose 1–720 minutes. Custom values can be entered precisely." else "Enter a duration between 1 and 720 minutes.",color=if(valid) CosmicMuted else MaterialTheme.colorScheme.error,fontSize=12.sp)
    }
}

@Composable
internal fun CelestialShield() {
    val time=rememberCosmicAnimationTime()
    Canvas(Modifier.fillMaxWidth().height(132.dp)) {
        val unit=132.dp.toPx()/132f
        translate(size.width/2-85*unit,0f) {scale(unit,pivot=Offset.Zero) {
            val c=Offset(85f,66f)
            drawCircle(Brush.radialGradient(listOf(CosmicLavender.copy(alpha=.2f),Color.Transparent),c,66f),66f,c)
            drawCircle(CosmicLavender.copy(alpha=.17f),55f,c,style=Stroke(.7f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(1f,4f))))
            drawCircle(CosmicLavender.copy(alpha=.12f),41f,c,style=Stroke(.7f))
            rotate(-27f,c) {drawOval(CosmicLavender.copy(alpha=.3f),Offset(9f,39f),Size(152f,54f),style=Stroke(.8f))}
            val shield=Path().apply {moveTo(85f,30f);lineTo(112f,40f);lineTo(112f,66f);cubicTo(112f,81f,96f,95f,85f,100f);cubicTo(74f,95f,58f,81f,58f,66f);lineTo(58f,40f);close()}
            drawPath(shield,Color(0xFF29233F));drawPath(shield,CosmicLavender,style=Stroke(1.3f))
            drawRoundRect(CosmicGold.copy(alpha=.09f),Offset(75f,61f),Size(20f,19f),CornerRadius(4f))
            drawRoundRect(CosmicGold,Offset(75f,61f),Size(20f,19f),CornerRadius(4f),style=Stroke(1.2f))
            drawArc(CosmicGold,180f,180f,false,Offset(79f,49f),Size(12f,23f),style=Stroke(1.2f))
            drawLine(CosmicGold,Offset(85f,68f),Offset(85f,74f),1.4f,StrokeCap.Round)
            val pulse=.65f+.35f*kotlin.math.cos(time.value*(2*kotlin.math.PI/3).toFloat())
            listOf(Offset(130f,35f) to CosmicGold,Offset(36f,99f) to CosmicLavender,Offset(138f,104f) to CosmicGold.copy(alpha=pulse)).forEachIndexed {i,(p,color)->
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha=.25f),Color.Transparent),p,7f),7f,p)
                drawLine(color,p-Offset(if(i==2) 4f else 2f,0f),p+Offset(if(i==2) 4f else 2f,0f),.9f)
                drawLine(color,p-Offset(0f,if(i==2) 4f else 2f),p+Offset(0f,if(i==2) 4f else 2f),.9f)
            }
        }}
    }
}

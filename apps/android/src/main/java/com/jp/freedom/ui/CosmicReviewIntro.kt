package com.jp.freedom.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun CosmicReviewIntro(date:LocalDate,onEnter:()->Unit) {
    val reduced=!ValueAnimator.areAnimatorsEnabled()
    val loop=rememberInfiniteTransition(label="Cosmic invitation")
    val phase by loop.animateFloat(0f,1f,infiniteRepeatable(tween(3000,easing=LinearEasing)),label="Halo")
    val gold=Color(0xFFFFC582)
    val muted=Color(0xFFC8B8F3)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Surface(color=gold,shape=CircleShape) { Text(date.format(DateTimeFormatter.ofPattern("MMM d",Locale.ENGLISH)),Modifier.padding(horizontal=16.dp,vertical=8.dp),color=Color(0xFF060817),fontWeight=FontWeight.SemiBold) }
            Text(date.format(DateTimeFormatter.ofPattern("EEEE",Locale.ENGLISH)),color=muted)
        }
        Spacer(Modifier.weight(1f))
        Text("RESUMEN DIARIO",color=gold,style=MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(12.dp))
        Text("Tu progreso\ndel día",color=Color(0xFFF7F1E9),style=MaterialTheme.typography.displayMedium,fontWeight=FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Text("Cada paso de hoy te acerca a tus estrellas.",color=muted,style=MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(28.dp))
        Box(Modifier.align(Alignment.CenterHorizontally).size(112.dp),contentAlignment=Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { if(!reduced) repeat(2) { val p=(phase+it*.5f)%1f; drawCircle(gold.copy(alpha=(1-p)*.35f),size.minDimension*(.28f+.22f*p),style=Stroke(1.dp.toPx())) } }
            OutlinedButton(onClick=onEnter,modifier=Modifier.size(64.dp),shape=CircleShape,contentPadding=PaddingValues(0.dp),border=BorderStroke(1.dp,gold),colors=ButtonDefaults.outlinedButtonColors(containerColor=gold.copy(alpha=.1f),contentColor=gold)) {
                Canvas(Modifier.size(28.dp)) {
                    val c=center; val r=size.minDimension/2
                    val path=androidx.compose.ui.graphics.Path().apply { moveTo(c.x,c.y-r); quadraticBezierTo(c.x+3,c.y-3,c.x+r,c.y); quadraticBezierTo(c.x+3,c.y+3,c.x,c.y+r); quadraticBezierTo(c.x-3,c.y+3,c.x-r,c.y); quadraticBezierTo(c.x-3,c.y-3,c.x,c.y-r); close() }
                    drawPath(path,gold)
                }
            }
        }
        Text("Toca para ver tu resumen",Modifier.align(Alignment.CenterHorizontally),color=muted,style=MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
    }
}

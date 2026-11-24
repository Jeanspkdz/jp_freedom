package com.jp.freedom.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun CosmicReviewIntro(date:LocalDate,onEnter:()->Unit) {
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
        CelestialReviewButton(Modifier.align(Alignment.CenterHorizontally), onEnter)
        Text("Toca para ver tu resumen",Modifier.align(Alignment.CenterHorizontally),color=Color(0xFFEEE6DD),style=MaterialTheme.typography.bodyMedium,fontSize=14.sp)
        Spacer(Modifier.height(16.dp))
    }
}

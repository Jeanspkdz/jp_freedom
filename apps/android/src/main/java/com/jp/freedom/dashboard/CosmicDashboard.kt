package com.jp.freedom.dashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jp.freedom.ui.CosmicBackground
import com.jp.freedom.ui.CosmicEnvironmentStyle
import com.jp.freedom.ui.CosmicInteraction
import com.jp.freedom.ui.GalaxyStyle
import com.jp.freedom.ui.cosmicParallax
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun CosmicDashboard(
    date: LocalDate,
    tomorrow: Boolean,
    studiedMinutes: Int,
    goalMinutes: Int,
    accessibilityEnabled: Boolean,
    sessionAction: String,
    onSettings: () -> Unit,
    onTasks: () -> Unit,
    onSession: () -> Unit,
    onReview: () -> Unit,
    onToday: () -> Unit,
    onTomorrow: () -> Unit,
) {
    val interaction = remember { CosmicInteraction() }
    val environment = remember { CosmicEnvironmentStyle(
        mainGalaxy = GalaxyStyle(.94f,.24f,.505f,.39f,-37.24f,2.578f,.61f,19000),
        distantGalaxies = listOf(
            GalaxyStyle(.13f,.40f,.115f,.45f,14.32f,.3f,.31f,700),
            GalaxyStyle(.16f,.10f,.065f,.40f,-28.65f,-.2f,.28f,500),
        ),
        starCount = 350,
        cometIntervalSeconds = 10f..18f,
        maxComets = 2,
        parallaxX = 9f,
        parallaxY = 8f,
        asyncTextures = true,
        galaxyTextureResources = listOf(com.jp.freedom.R.drawable.cosmic_galaxy_840_19000_42,
            com.jp.freedom.R.drawable.cosmic_galaxy_256_700_43,com.jp.freedom.R.drawable.cosmic_galaxy_256_500_44),
        nebulaTextureResource = com.jp.freedom.R.drawable.cosmic_nebula_384,
    ) }
    Box(Modifier.fillMaxSize().background(DashboardNight).cosmicParallax(interaction)) {
        CosmicBackground(Modifier.fillMaxSize(), summary = .18f, style = environment, interaction = interaction)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to DashboardNight.copy(alpha = .15f), .5f to DashboardNight.copy(alpha = .3f), 1f to DashboardNight.copy(alpha = .94f))))
        Column(Modifier.safeDrawingPadding().widthIn(max = 560.dp).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                DashboardHeader(onSettings)
                DashboardDaySelector(tomorrow, onToday, onTomorrow)
                Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("YOUR JOURNEY", color = Color(0xFFB1A3DB), fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 2.1.sp)
                        Text(date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)), Modifier.padding(top = 5.dp), color = DashboardWhite, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                    }
                    Surface(color = Color(0xFF12192C).copy(alpha = .55f), shape = RoundedCornerShape(50), border = BorderStroke(.7.dp, DashboardLavender.copy(alpha = .16f))) {
                        Text(date.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)), Modifier.padding(horizontal = 11.dp, vertical = 7.dp), color = DashboardSecondary, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                    OrbitalStudyProgress(studiedMinutes, goalMinutes, onReview)
                }
                Text("Every great journey begins with a small step.", Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 27.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = DashboardSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                Row(Modifier.fillMaxWidth().padding(bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (tomorrow) "Tomorrow's plan" else "Today's plan", Modifier.weight(1f), color = DashboardWhite, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    // Home currently has no planned-block model: preserve its real empty state.
                    Text("0 study blocks", color = DashboardMuted, fontSize = 11.sp, lineHeight = 16.sp)
                }
                DashboardGlassCard {
                    Row(Modifier.padding(horizontal = 15.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DashboardIcon(Icons.AutoMirrored.Outlined.EventNote, DashboardLavender)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("No study blocks planned", color = DashboardWhite, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                            Text("A little focus can take you far.", color = DashboardMuted, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                }
                Surface(onClick = onTasks, color = Color.Transparent, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Row(Modifier.padding(vertical = 16.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DashboardIcon(Icons.Outlined.Checklist, DashboardGold)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Tasks", color = DashboardWhite, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
                            Text("Organize your next steps", color = DashboardMuted, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(19.dp), tint = DashboardGold)
                    }
                }
                HorizontalDivider(color = DashboardLavender.copy(alpha = .12f), thickness = .7.dp)
                if (!accessibilityEnabled) {
                    Surface(color = Color(0xFF171A2C).copy(alpha = .67f), shape = RoundedCornerShape(14.dp), border = BorderStroke(.7.dp, DashboardLavender.copy(alpha = .16f)), modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        Row(Modifier.padding(start = 13.dp, end = 5.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Outlined.Shield, null, Modifier.size(19.dp), tint = DashboardSecondary)
                            Text("Enable accessibility to block distracting apps during a session.", Modifier.weight(1f), color = DashboardSecondary, fontSize = 11.sp, lineHeight = 17.sp)
                            TextButton(onClick = onSettings, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Settings", color = DashboardGold, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("MAKE TIME FOR WHAT MATTERS", color = DashboardMuted, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 1.3.sp)
                Spacer(Modifier.height(12.dp))
                DashboardStartButton(sessionAction, onSession)
            }
        }
    }
}

@Composable
private fun DashboardIcon(icon: ImageVector, tint: Color) {
    Box(Modifier.size(39.dp).background(tint.copy(alpha = .065f), RoundedCornerShape(13.dp)).border(.7.dp, tint.copy(alpha = .15f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(19.dp), tint = tint)
    }
}

@Composable
private fun DashboardGlassCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF22223E).copy(alpha = .67f),Color(0xFF12192C).copy(alpha = .53f))), RoundedCornerShape(18.dp)).border(.7.dp, DashboardLavender.copy(alpha = .17f), RoundedCornerShape(18.dp))) { content() }
}

package com.jp.freedom.ui

import com.jp.freedom.mascot.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jp.freedom.enforcement.BlockedReason

@Composable
fun BlockedScreen(
    reason: BlockedReason?,
    onOpenPlanner: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackToBlockedApp: () -> Unit,
) {
    val entryToken = rememberSaveable { java.util.UUID.randomUUID().toString() }
    val isSiteFilterSetup = reason == BlockedReason.SITE_FILTER_SETUP
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                TallyMascot(modifier = Modifier.padding(12.dp), size = 144.dp,
                    mood = if (isSiteFilterSetup) MascotMood.THINKING else MascotMood.FOCUSED,
                    reaction = MascotReaction.LAUNCH, eventKey = "blocked-entry:$entryToken")
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = when {
                    isSiteFilterSetup -> "Website filter needs setup"
                    else -> "App blocked during focus time"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    isSiteFilterSetup -> "Turn on the website filter in Settings to use Chrome during a study session."
                    else -> "This app isn't included in the allowed apps list for this study session."
                },
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onOpenPlanner,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text("Open home")
            }
            if (isSiteFilterSetup) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Set up website filter")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onBackToBlockedApp, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Go to home")
            }
        }
    }
}

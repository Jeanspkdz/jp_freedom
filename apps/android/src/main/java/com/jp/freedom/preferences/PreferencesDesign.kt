package com.jp.freedom.preferences

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jp.freedom.ui.*

internal val PrefNight = Color(0xFF080B1B)
internal val PrefWhite = Color(0xFFF4F0EB)
internal val PrefText = Color(0xFFB6A9D1)
internal val PrefMuted = Color(0xFFA99DBF)
internal val PrefLavender = Color(0xFFC9B5FF)
internal val PrefGold = Color(0xFFFFC582)
internal val PrefMint = Color(0xFFA8D5BD)
internal val PrefRose = Color(0xFFEFACB8)

@Composable
internal fun PreferencesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            background = PrefNight, onBackground = PrefWhite,
            surface = Color(0xFF12192C), onSurface = PrefWhite,
            surfaceVariant = Color(0xFF22223E), onSurfaceVariant = PrefText,
            primary = PrefGold, onPrimary = Color(0xFF342314),
            secondary = PrefLavender, onSecondary = PrefNight,
            secondaryContainer = PrefLavender.copy(alpha = .13f), onSecondaryContainer = PrefWhite,
            outline = PrefLavender.copy(alpha = .24f), outlineVariant = PrefLavender.copy(alpha = .12f),
            error = PrefRose, onError = PrefNight,
        ),
        typography = MaterialTheme.typography.copy(
            bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 21.sp),
            bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 18.sp),
            bodySmall = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
        ), content = content,
    )
}

/** Shared with the existing allowed-apps routes; UI stays still while only space responds to touch. */
@Composable
internal fun PreferencesSpace(content: @Composable BoxScope.() -> Unit) {
    val interaction = remember { CosmicInteraction() }
    val environment = remember { CosmicEnvironmentStyle(
        mainGalaxy = GalaxyStyle(.92f,.13f,.455f,.37f,-34.377f,2.005f,.52f,16000),
        distantGalaxies = listOf(GalaxyStyle(.13f,.39f,.08f,.45f,20f,.2f,.20f,500),GalaxyStyle(.84f,.73f,.06f,.5f,-28f,-.2f,.12f,350)),
        starCount = 260, maxComets = 0, parallaxX = 7f, parallaxY = 6f,
    ) }
    PreferencesTheme {
        Box(Modifier.fillMaxSize().background(PrefNight).cosmicParallax(interaction)) {
            CosmicBackground(Modifier.fillMaxSize(), summary = .25f, style = environment, interaction = interaction)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to PrefNight.copy(alpha = .25f),.4f to PrefNight.copy(alpha = .55f),1f to PrefNight.copy(alpha = .96f))))
            content()
        }
    }
}

@Composable
internal fun PreferencesHeader(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp,bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Box(Modifier.size(39.dp).background(PrefLavender.copy(alpha = .06f),CircleShape).border(.7.dp,PrefLavender.copy(alpha = .17f),CircleShape),contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Back",Modifier.size(18.dp),tint = PrefLavender)
            }
        }
        Text("YOUR UNIVERSE",Modifier.weight(1f).padding(start = 10.dp),color = PrefText,fontSize = 10.sp,lineHeight = 14.sp,letterSpacing = 2.sp)
        Text("Tally",color = PrefWhite,fontSize = 18.sp,fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.padding(start = 6.dp).size(12.dp)) {
            val c = center; val r = size.minDimension*.45f
            val path = Path().apply { moveTo(c.x,c.y-r); quadraticTo(c.x+r*.15f,c.y-r*.15f,c.x+r,c.y); quadraticTo(c.x+r*.15f,c.y+r*.15f,c.x,c.y+r); quadraticTo(c.x-r*.15f,c.y+r*.15f,c.x-r,c.y); quadraticTo(c.x-r*.15f,c.y-r*.15f,c.x,c.y-r); close() }
            drawPath(path,PrefGold,style = Stroke(.8.dp.toPx()))
        }
    }
}

@Composable
internal fun PreferencesTitle(title: String, subtitle: String? = null, overview: Boolean = false) {
    Column(Modifier.padding(top = 8.dp,bottom = 22.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (overview) Text("PERSONALIZE YOUR JOURNEY",color = PrefLavender,fontSize = 10.sp,lineHeight = 14.sp,letterSpacing = 2.7.sp)
        Text(title,color = PrefWhite,fontSize = if (overview) 38.sp else 30.sp,lineHeight = if (overview) 44.sp else 37.sp,fontWeight = FontWeight(560))
        if (subtitle != null) Text(subtitle,color = PrefMuted,fontSize = 12.sp,lineHeight = 18.sp)
    }
}

@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF22223E).copy(alpha = .50f),Color(0xFF12192C).copy(alpha = .51f))),RoundedCornerShape(19.dp)).border(.7.dp,PrefLavender.copy(alpha = .12f),RoundedCornerShape(19.dp))) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsSection(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(label.uppercase(),color = PrefLavender,fontSize = 10.sp,lineHeight = 14.sp,letterSpacing = 1.8.sp)
            Canvas(Modifier.weight(1f).height(1.dp)) { drawLine(Brush.horizontalGradient(listOf(PrefLavender.copy(alpha = .23f),Color.Transparent)),Offset(0f,center.y),Offset(size.width,center.y),.7.dp.toPx()) }
        }
        SettingsGroup(content = content)
    }
}

@Composable
internal fun PreferenceDivider() { HorizontalDivider(Modifier.padding(horizontal = 15.dp),thickness = .6.dp,color = PrefLavender.copy(alpha = .09f)) }

@Composable
internal fun PreferenceIcon(icon: ImageVector,tint: Color = PrefLavender) {
    Box(Modifier.size(36.dp).background(tint.copy(alpha = .05f),RoundedCornerShape(11.dp)).border(.7.dp,tint.copy(alpha = .13f),RoundedCornerShape(11.dp)),contentAlignment = Alignment.Center) {
        Icon(icon,null,Modifier.size(18.dp),tint = tint)
    }
}

@Composable
internal fun SettingsItem(icon: ImageVector,title: String,subtitle: String,value: String? = null,valueColor: Color = PrefGold,onClick: () -> Unit) {
    Surface(onClick = onClick,color = Color.Transparent,shape = RoundedCornerShape(16.dp),modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints {
        val stackValue = maxWidth < 330.dp || LocalDensity.current.fontScale > 1.15f
        Row(Modifier.padding(horizontal = 14.dp,vertical = 15.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            PreferenceIcon(icon)
            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title,color = PrefWhite,fontSize = 14.sp,lineHeight = 19.sp,fontWeight = FontWeight.Medium)
                Text(subtitle,color = PrefMuted,fontSize = 11.sp,lineHeight = 16.sp)
                if (stackValue && value != null) Text(value,color = valueColor,fontSize = 11.sp,lineHeight = 16.sp)
            }
            if (!stackValue && value != null) Text(value,color = valueColor,fontSize = 11.sp,lineHeight = 16.sp)
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(15.dp),tint = PrefLavender.copy(alpha = .65f))
        }
        }
    }
}

@Composable
internal fun PreferencePrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(onClick = onClick,enabled = enabled,color = Color.Transparent,shape = RoundedCornerShape(16.dp),border = BorderStroke(.7.dp,PrefGold.copy(alpha = if (enabled) .6f else .2f)),modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
        Box(Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFFFCE92).copy(alpha = if (enabled) 1f else .35f),Color(0xFFFFBD75).copy(alpha = if (enabled) 1f else .35f)))).padding(horizontal = 18.dp,vertical = 17.dp),contentAlignment = Alignment.Center) {
            Text(text,color = if (enabled) Color(0xFF342314) else PrefMuted,fontSize = 14.sp,lineHeight = 20.sp,fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun PreferenceCaption(text: String) { Text(text,color = PrefText,style = MaterialTheme.typography.bodyMedium) }

/** Keep confirmation reachable while long content and the keyboard use the remaining space. */
@Composable
internal fun PreferenceDetailLayout(
    title: String,
    subtitle: String,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PreferencesTitle(title, subtitle)
            content()
        }
        Column(
            Modifier.fillMaxWidth().testTag("preference-bottom-actions").padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = actions,
        )
    }
}

@Composable
internal fun PreferenceStatus(label: String,color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Canvas(Modifier.size(5.dp)) { drawCircle(color) }
        Text(label,color = color,fontSize = 12.sp,lineHeight = 18.sp,fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun CosmicTextInput(value: String,onValueChange: (String) -> Unit,label: String,modifier: Modifier = Modifier,password: Boolean = false,showPassword: Boolean = false,error: Boolean = false,trailingIcon: (@Composable () -> Unit)? = null,onDone: (() -> Unit)? = null) {
    OutlinedTextField(value,onValueChange,modifier.fillMaxWidth(),label = { Text(label) },singleLine = true,isError = error,shape = RoundedCornerShape(12.dp),visualTransformation = if (password && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,imeAction = ImeAction.Done,autoCorrectEnabled = false),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),trailingIcon = trailingIcon,
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = PrefWhite,unfocusedTextColor = PrefWhite,focusedContainerColor = Color(0xFF12192C).copy(alpha = .65f),unfocusedContainerColor = Color(0xFF12192C).copy(alpha = .55f),focusedBorderColor = PrefGold,unfocusedBorderColor = PrefLavender.copy(alpha = .20f),focusedLabelColor = PrefGold,unfocusedLabelColor = PrefMuted,cursorColor = PrefGold))
}

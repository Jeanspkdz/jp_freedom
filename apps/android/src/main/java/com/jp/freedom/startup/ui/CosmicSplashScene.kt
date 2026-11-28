package com.jp.freedom.startup.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.jp.freedom.ui.*
import kotlin.math.*
import kotlin.random.Random

internal val SplashTexturesReady=SemanticsPropertyKey<Boolean>("Splash textures ready")
private val Navy=Color(0xFF060817)
private val Lavender=Color(0xFFC9B5FF)
private val Gold=Color(0xFFFFC582)
private val Starlight=Color(0xFFE5D6FF)
private data class CosmicMatter(val angle:Float,val radius:Float,val size:Float,val brightness:Float,val delay:Float,val offset:Float,val gold:Boolean)

@Composable
internal fun CosmicSplashScene(
    elapsedSeconds:()->Float,exitProgress:()->Float={0f},modifier:Modifier=Modifier,
    reducedMotion:Boolean=false,lightweight:Boolean?=null,entranceOpacity:()->Float={1f},onVisualReady:()->Unit={},
) {
    val context=LocalContext.current
    val low=lightweight ?: remember(context) {(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice}
    val interaction=remember {CosmicInteraction()}
    val ambientTime=rememberCosmicAnimationTime()
    var texturesReady by remember {mutableStateOf(false)}
    val style=remember(low) {CosmicEnvironmentStyle(
        // All four galaxies reuse one cached stellar texture; only transforms animate at runtime.
        mainGalaxy=GalaxyStyle(.88f,.20f,.585f,.43f,-35.523f,3.4f,.72f,SplashVisualConfiguration.CachedGalaxyParticles),
        distantGalaxies=listOf(GalaxyStyle(.12f,.68f,.24f,.50f,26.929f,-.51566f,.47f,26000),GalaxyStyle(.22f,.095f,.07f,.42f,-25.783f,.40107f,.34f,26000),GalaxyStyle(.90f,.76f,.09f,.26f,-34.377f,-.28648f,.27f,26000)),
        starCount=if(low) 220 else SplashVisualConfiguration.BackgroundStars,maxComets=2,cometIntervalSeconds=.7f..1.6f,parallaxX=10f,parallaxY=9f,
        galaxyDepths=listOf(1.2f,.7f,.4f,.45f),galaxyDriftDp=2f,asyncTextures=true,
        sharedGalaxyTexture=true,textureEdge=SplashVisualConfiguration.TextureEdge,nebulaTextureEdge=192,
        galaxyTextureResources=listOf(com.jp.freedom.R.drawable.cosmic_galaxy_760_26000_42),
        nebulaTextureResource=com.jp.freedom.R.drawable.cosmic_nebula_192,
    )}
    val particles=remember(low) {
        val random=Random(7301)
        List(if(low) 180 else SplashVisualConfiguration.ConvergenceParticles) {CosmicMatter(random.nextFloat()*(2*PI).toFloat(),.13f+random.nextFloat().pow(.65f)*1.25f,.3f+random.nextFloat()*1.25f,.25f+random.nextFloat()*.65f,.2f+random.nextFloat()*.65f*.74f,random.nextFloat()-.5f,random.nextFloat()<.2f)}
    }
    BoxWithConstraints(modifier.fillMaxSize().background(Navy).testTag("cosmic-splash-scene")
        .semantics {this[SplashTexturesReady]=texturesReady}
        .graphicsLayer {alpha=(1f-exitProgress())*entranceOpacity()}
        .then(if(reducedMotion) Modifier else Modifier.cosmicParallax(interaction))) {
        val reference={if(reducedMotion) 4.5f else elapsedSeconds()}
        CosmicBackground(Modifier.fillMaxSize(),style=style,interaction=interaction,entranceSeconds=reference,reduceMotion=reducedMotion,onTexturesReady={texturesReady=true;onVisualReady()})
        // Logo geometry is independent of parallax. Its layout remains fixed throughout the reveal.
        val emblemSize=minOf(SplashVisualConfiguration.EmblemSize.dp,maxWidth*.42f,maxHeight*.25f)
        val wordStyle=MaterialTheme.typography.displayLarge.copy(fontSize=59.sp,lineHeight=72.sp,fontWeight=FontWeight(550),letterSpacing=(-3.5).sp,color=Color(0xFFF4F0EB))
        val measurer=rememberTextMeasurer()
        val layout=measurer.measure(AnnotatedString("Tally."),wordStyle,maxLines=1)
        val emblemCenterY=maxHeight*SplashVisualConfiguration.EmblemCenterY
        val emblemTop=emblemCenterY-emblemSize/2
        val wordTop=maxOf(maxHeight*SplashVisualConfiguration.WordmarkTop,emblemTop+emblemSize+12.dp)
        Canvas(Modifier.fillMaxSize()) {
            val center=Offset(size.width/2,emblemCenterY.toPx()+45.dp.toPx())
            val opacity=splashSmooth((reference()-.2f)/1.1f)*.55f
            drawCircle(Brush.radialGradient(listOf(Navy.copy(alpha=opacity),Color.Transparent),center,145.dp.toPx()),145.dp.toPx(),center)
        }
        if(!reducedMotion) Canvas(Modifier.fillMaxSize()) {
            val t=elapsedSeconds()
            val c=Offset(size.width/2,emblemCenterY.toPx())
            particles.forEachIndexed {index,particle->
                val p=splashSmooth((t-particle.delay)/2.15f)
                val opacity=splashSmooth((t-particle.delay)/.4f)*(1-splashSmooth((t-1.85f-particle.delay)/1.1f))*particle.brightness
                if(opacity>.001f) {
                    val angle=particle.angle+p*3.1f+particle.offset*.5f
                    val radius=size.width*particle.radius*(1-p)+36.dp.toPx()*p
                    val at=c+Offset(cos(angle)*radius,sin(angle)*radius*.8f)
                    val color=if(particle.gold) Color(0xFFFFC98B) else Color(0xFFB19EF7)
                    if(index%12==0) drawCircle(color.copy(alpha=opacity*.09f),particle.size*3*density,at,blendMode=BlendMode.Screen)
                    if(p>.45f&&particle.size>1.15f) {
                        val tailRadius=radius+(3+p*6)*density
                        val tail=c+Offset(cos(angle-.065f)*tailRadius,sin(angle-.065f)*tailRadius*.8f)
                        drawLine(color.copy(alpha=opacity*.28f),tail,at,.5.dp.toPx(),StrokeCap.Round,blendMode=BlendMode.Screen)
                    }
                    drawCircle(color.copy(alpha=opacity),particle.size*(1-p*.27f)*density,at,blendMode=BlendMode.Screen)
                }
            }
        }
        AnimatedPlanetaryEmblem(reference,exitProgress,Modifier.align(Alignment.TopCenter).padding(top=emblemTop).size(emblemSize),reducedMotion,ambientSeconds={ambientTime.value})
        Column(Modifier.align(Alignment.TopCenter).padding(top=wordTop),horizontalAlignment=Alignment.CenterHorizontally) {
            AnimatedWordmark(reference,exitProgress,layout,wordStyle,reducedMotion,low)
            Text("MAKE SPACE FOR FOCUS",Modifier.padding(top=22.dp).fillMaxWidth().padding(horizontal=20.dp).graphicsLayer {
                val progress=splashSmooth(splashPhase(reference(),3.05f,1.25f))
                alpha=progress*(1-exitProgress())
                translationY=if(reducedMotion) 0f else (1-progress)*5.dp.toPx()
            },color=Color(0xFFC2B1E7),fontSize=12.sp,lineHeight=22.sp,letterSpacing=3.2.sp,textAlign=TextAlign.Center)
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal=20.dp).padding(bottom=maxOf(24.dp,maxHeight*.07f-WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())).graphicsLayer {
            alpha=splashSmooth(splashPhase(reference(),3.35f,1.15f))
        },horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(19.dp)) {
            Canvas(Modifier.width(105.dp).height(1.dp)) {drawLine(Brush.horizontalGradient(listOf(Color.Transparent,Lavender.copy(alpha=.33f),Color.Transparent)),Offset.Zero,Offset(size.width,0f),.7.dp.toPx())}
            Text("YOUR TIME. YOUR UNIVERSE.",color=Color(0xFFA69ABD),fontSize=9.sp,lineHeight=15.sp,letterSpacing=2.4.sp,textAlign=TextAlign.Center)
        }
    }
}

@Composable
private fun AnimatedWordmark(seconds:()->Float,exit:()->Float,layout:TextLayoutResult,style:TextStyle,reduced:Boolean,low:Boolean) {
    val density=LocalDensity.current
    Box(Modifier.size(with(density){layout.size.width.toDp()},with(density){layout.size.height.toDp()}).clearAndSetSemantics {contentDescription="Tally"}) {
        "Tally.".forEachIndexed {index,char->
            val x=layout.getHorizontalPosition(index,usePrimaryDirection=true)
            Text(char.toString(),Modifier.offset {IntOffset(x.roundToInt(),0)}.graphicsLayer {
                val p=splashEaseOut(splashPhase(seconds(),2.35f+index*.095f,.8f))
                alpha=p*(1-exit())
                translationY=if(reduced) 0f else (1-p)*14.dp.toPx()
                val blur=if(reduced||low) 0f else (1-p)*5.dp.toPx()
                renderEffect=if(Build.VERSION.SDK_INT>=31&&blur>.05f) BlurEffect(blur,blur,TileMode.Decal) else null
            },style=style.copy(letterSpacing=0.sp,color=if(char=='.') Gold else Color(0xFFF4F0EB)),maxLines=1,softWrap=false)
        }
    }
}

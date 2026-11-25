package com.jp.freedom.startup.ui

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.Layout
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
private val RevealEase=CubicBezierEasing(.16f,1f,.3f,1f)
private data class CosmicMatter(val angle:Float,val radius:Float,val size:Float,val brightness:Float,val delay:Float,val offset:Float,val gold:Boolean)

@Composable
internal fun CosmicSplashScene(
    elapsedSeconds:()->Float,exitProgress:()->Float={0f},modifier:Modifier=Modifier,
    reducedMotion:Boolean=false,lightweight:Boolean?=null,entranceOpacity:()->Float={1f},
) {
    val context=LocalContext.current
    val low=lightweight ?: remember(context) {(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice}
    val interaction=remember {CosmicInteraction()}
    var texturesReady by remember {mutableStateOf(false)}
    val style=remember(low) {CosmicEnvironmentStyle(
        // Texture densities and seeds match Home so its generated assets can be reused on launch.
        mainGalaxy=GalaxyStyle(.88f,.20f,.585f,.43f,-35.523f,1.9f,.72f,19000),
        distantGalaxies=listOf(GalaxyStyle(.12f,.68f,.24f,.50f,26.929f,-1.4f,.47f,700),GalaxyStyle(.22f,.095f,.07f,.42f,-25.783f,1.3f,.34f,500),GalaxyStyle(.90f,.76f,.09f,.26f,-34.377f,-.7f,.27f,450)),
        starCount=if(low) 220 else 350,maxComets=0,parallaxX=8f,parallaxY=6f,
        galaxyDepths=listOf(1.2f,.7f,.4f,.45f),galaxyDriftDp=2f,asyncTextures=true,
    )}
    val particles=remember(low) {
        val random=Random(7301)
        List(if(low) 180 else 480) {CosmicMatter(random.nextFloat()*(2*PI).toFloat(),.2f+random.nextFloat()*1.2f,.3f+random.nextFloat()*1.25f,.25f+random.nextFloat()*.6f,.2f+random.nextFloat()*.65f,random.nextFloat()*2-1,random.nextFloat()<.2f)}
    }
    BoxWithConstraints(modifier.fillMaxSize().background(Navy).testTag("cosmic-splash-scene")
        .semantics {this[SplashTexturesReady]=texturesReady}
        .graphicsLayer {alpha=(1f-exitProgress())*entranceOpacity()}
        .cosmicParallax(interaction)) {
        val reference={if(reducedMotion) 4.5f else elapsedSeconds()}
        CosmicBackground(Modifier.fillMaxSize(),style=style,interaction=interaction,entranceSeconds=reference,onTexturesReady={texturesReady=true})
        Box(Modifier.matchParentSize().graphicsLayer {alpha=splashSmooth((reference()-.2f)/1.1f)}.background(Brush.radialGradient(listOf(Color(0xFF2A194D).copy(alpha=.12f),Color.Transparent))))
        // Logo geometry is independent of parallax. Its layout remains fixed throughout the reveal.
        val emblemSize=minOf(142.dp,maxWidth*.42f,maxHeight*.25f)
        val wordStyle=MaterialTheme.typography.displayLarge.copy(fontSize=59.sp,lineHeight=72.sp,fontWeight=FontWeight(550),letterSpacing=(-3.5).sp,color=Color(0xFFF4F0EB))
        val measurer=rememberTextMeasurer()
        val layout=measurer.measure(AnnotatedString("Tally."),wordStyle,maxLines=1)
        val wordHeight=with(LocalDensity.current) {layout.size.height.toDp()}
        val groupHeight=emblemSize+20.dp+wordHeight+22.dp+22.dp
        val groupTop=(maxHeight*.44f-groupHeight/2).coerceAtLeast(16.dp)
        val emblemCenterY=groupTop+emblemSize/2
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
                    drawCircle(color.copy(alpha=opacity),particle.size*density,at,blendMode=BlendMode.Screen)
                }
            }
        }
        Column(Modifier.align(Alignment.TopCenter).padding(top=groupTop),horizontalAlignment=Alignment.CenterHorizontally) {
            AnimatedPlanetaryEmblem(reference,exitProgress,Modifier.size(emblemSize),reducedMotion)
            Spacer(Modifier.height(20.dp))
            AnimatedWordmark(reference,exitProgress,layout,wordStyle,reducedMotion,low)
            Text("MAKE SPACE FOR FOCUS",Modifier.padding(top=22.dp).fillMaxWidth().padding(horizontal=20.dp).graphicsLayer {
                alpha=splashSmooth(splashPhase(reference(),3.05f,1.25f))*(1-exitProgress())
            },color=Color(0xFFC2B1E7),fontSize=12.sp,lineHeight=22.sp,letterSpacing=3.2.sp,textAlign=TextAlign.Center)
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal=20.dp).padding(bottom=30.dp).graphicsLayer {
            alpha=splashSmooth(splashPhase(reference(),3.35f,1.15f))
        },horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(17.dp)) {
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
                val p=RevealEase.transform(splashPhase(seconds(),2.35f+index*.095f,.8f))
                alpha=p*(1-exit())
                translationY=if(reduced) 0f else (1-p)*14.dp.toPx()
                val blur=if(reduced||low) 0f else (1-p)*5.dp.toPx()
                renderEffect=if(Build.VERSION.SDK_INT>=31&&blur>.05f) BlurEffect(blur,blur,TileMode.Decal) else null
            },style=style.copy(letterSpacing=0.sp,color=if(char=='.') Gold else Color(0xFFF4F0EB)),maxLines=1,softWrap=false)
        }
    }
}

@Composable
private fun AnimatedPlanetaryEmblem(seconds:()->Float,exit:()->Float,modifier:Modifier,reduced:Boolean) {
    val planet=remember {Path().apply {addOval(Rect(37f,37f,105f,105f))}}
    val ellipse=remember {Path().apply {addOval(Rect(8f,50f,134f,92f))}}
    val satellite=remember {Path().apply {moveTo(18f,103f);cubicTo(-2f,78f,50f,31f,100f,26f);cubicTo(140f,20f,140f,38f,120f,44f)}}
    val planetMeasure=remember {PathMeasure().apply {setPath(planet,false)}}
    val orbitMeasure=remember {PathMeasure().apply {setPath(ellipse,false)}}
    val satelliteMeasure=remember {PathMeasure().apply {setPath(satellite,false)}}
    val segment=remember {Path()}
    val centerStar=remember {Path().apply {moveTo(71f,60f);quadraticTo(71f,71f,82f,71f);quadraticTo(71f,71f,71f,82f);quadraticTo(71f,71f,60f,71f);quadraticTo(71f,71f,71f,60f);close()}}
    Canvas(modifier.graphicsLayer {scaleX=if(reduced) 1f else 1+exit()*.12f;scaleY=scaleX}) {
        scale(size.minDimension/142f,pivot=Offset.Zero) {
            val t=seconds()
            val c=Offset(71f,71f)
            val halo=splashSmooth(splashPhase(t,1.4f,2f))
            val haloOpacity=if(halo<.6f) halo/.6f*.8f else .8f-(halo-.6f)/.4f*.5f
            scale(if(reduced) 1f else .45f+halo*.55f,pivot=c) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF9E83E5).copy(alpha=.28f*haloOpacity),Color.Transparent),c,70f),70f,c)
                drawCircle(Lavender.copy(alpha=.2f*halo),66f,c,style=Stroke(.6f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(1f,4f))))
                drawCircle(Lavender.copy(alpha=.15f*halo),57f,c,style=Stroke(.6f))
            }
            if(!reduced) {
                val ripple=splashPhase(t,1.45f,1.35f)
                val opacity=sin(ripple*PI).toFloat()*.12f
                drawCircle(Lavender.copy(alpha=opacity.coerceAtLeast(0f)),20+ripple*115,c,style=Stroke(.8f))
            }
            segment.reset()
            planetMeasure.getSegment(0f,planetMeasure.length*splashSmooth(splashPhase(t,1.1f,1.35f)),segment,true)
            drawPath(segment,Brush.linearGradient(listOf(Color(0xFF8873BE),Lavender,Color(0xFFE4D7FF)),Offset(37f,37f),Offset(105f,105f)),style=Stroke(1.65f,cap=StrokeCap.Round))
            segment.reset()
            orbitMeasure.getSegment(0f,orbitMeasure.length*RevealEase.transform(splashPhase(t,1.45f,1.5f)),segment,true)
            rotate(-39f,c) {drawPath(segment,Brush.linearGradient(listOf(Color(0xFF8E7AD1),Color(0xFFC6A6EC),Color(0xFFFFD08D)),Offset(8f,92f),Offset(134f,50f)),style=Stroke(1.7f,cap=StrokeCap.Round))}
            val ignition=splashPhase(t,1.2f,1.5f)
            val starScale=if(reduced) 1f else if(ignition<.6f) RevealEase.transform(ignition/.6f)*1.6f else 1.6f-splashSmooth((ignition-.6f)/.4f)*.6f
            val starOpacity=splashSmooth(ignition*3)
            scale(starScale,pivot=c) {
                drawCircle(Brush.radialGradient(listOf(Lavender.copy(alpha=.25f*starOpacity),Color.Transparent),c,24f),24f,c)
                drawPath(centerStar,Starlight.copy(alpha=starOpacity))
                drawCircle(Color(0xFFFFF8FF).copy(alpha=starOpacity*.8f),1.3f,c)
            }
            val travel=RevealEase.transform(splashPhase(t,1.3f,1.9f))
            if(travel>0) {
                val at=satelliteMeasure.getPosition(satelliteMeasure.length*travel)
                val opacity=splashSmooth(splashPhase(t,1.3f,.4f))
                drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha=.45f*opacity),Color.Transparent),at,10f),10f,at)
                drawCircle(Color(0xFFFFD08D).copy(alpha=opacity),4f,at)
            }
            val decorations=splashSmooth(splashPhase(t,2.6f,.6f))
            listOf(Offset(112f,16f),Offset(20f,115f),Offset(25f,42f)).forEachIndexed {i,p->
                val color=(if(i==0) Gold else Lavender).copy(alpha=decorations*(if(i==0) .8f else .5f))
                if(i==0) {
                    drawLine(color,p-Offset(0f,3f),p+Offset(0f,3f),.8f)
                    drawLine(color,p-Offset(2f,0f),p+Offset(2f,0f),.8f)
                } else drawCircle(color,if(i==1) 1.2f else .8f,p)
            }
        }
    }
}

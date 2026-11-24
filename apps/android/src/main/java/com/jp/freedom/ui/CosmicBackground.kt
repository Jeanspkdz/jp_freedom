package com.jp.freedom.ui

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.*
import kotlin.random.Random

internal data class GalaxyStyle(val x:Float,val y:Float,val radius:Float,val inclination:Float,val angle:Float,val speed:Float,val brightness:Float,val density:Int)
private data class CosmicParticle(val x:Float,val y:Float,val radius:Float,val phase:Float,val color:Color)
private val gold=Color(0xFFFFC582)
private val lavender=Color(0xFFBDADFA)

/** Seeded geometry is cached; each galaxy is transformed as one drawing layer. */
internal class GalaxyRenderer(style:GalaxyStyle,seed:Int,private val calm:Boolean=false) {
    private fun noise(x:Double,y:Double):Double {
        fun hash(a:Int,b:Int):Double { val n=sin(a*127.1+b*311.7+seedValue)*43758.5453; return n-floor(n) }
        val ix=floor(x).toInt(); val iy=floor(y).toInt()
        val u=(x-ix).let { it*it*(3-2*it) }; val v=(y-iy).let { it*it*(3-2*it) }
        return (hash(ix,iy)*(1-u)+hash(ix+1,iy)*u)*(1-v)+(hash(ix,iy+1)*(1-u)+hash(ix+1,iy+1)*u)*v
    }
    private val seedValue=seed.toDouble()
    private val texture=run {
        val edge=if(calm) 512 else 840; val center=edge/2f; val extent=center-15f
        val bitmap=android.graphics.Bitmap.createBitmap(edge,edge,android.graphics.Bitmap.Config.ARGB_8888)
        val pixels=IntArray(edge*edge)
        // Multi-frequency density field: luminous arms and offset absorbing dust lanes.
        for(y in 0 until edge) for(x in 0 until edge) {
            val nx=(x-center)/extent.toDouble(); val ny=(y-center)/extent.toDouble()
            val r=hypot(nx,ny)
            if(r>1) continue
            val angle=atan2(ny,nx)-3.15*ln(r+.065)
            val arm=exp(-sin(angle).pow(2)/(.018+r*.055))
            val dust=exp(-sin(angle+.16).pow(2)/.012)
            val n=noise(nx*17+4,ny*17+9)*.56+noise(nx*48,ny*48)*.29+noise(nx*121,ny*121)*.15
            val fall=exp(-r*2.4)*(1-r).pow(.6)
            val density=((.08+arm*(.4+n*1.4))*fall*(1-dust*.78)).coerceIn(0.0,1.0)
            val core=exp(-r*r/.007)
            val alpha=((density*.9+core)*255).toInt().coerceIn(0,255)
            val warm=exp(-r*9)
            val red=(100+155*warm+35*n).toInt().coerceAtMost(255)
            val green=(110+135*warm+20*n).toInt().coerceAtMost(255)
            val blue=(245-55*warm).toInt().coerceAtMost(255)
            pixels[y*edge+x]=android.graphics.Color.argb(alpha,red,green,blue)
        }
        bitmap.setPixels(pixels,0,edge,0,0,edge,edge)
        val canvas=android.graphics.Canvas(bitmap)
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val random=Random(seed)
        fun gaussian():Double = sqrt(-2*ln(random.nextDouble().coerceAtLeast(.00001)))*cos(2*PI*random.nextDouble())
        repeat(style.density) {
            val r=random.nextDouble().pow(.85)
            val angle=random.nextInt(2)*PI+3.15*ln(r+.065)+gaussian()*(.13+r*.17)
            val x=cos(angle)*r; val y=sin(angle)*r
            val n=noise(x*17+4,y*17+9)*.56+noise(x*48,y*48)*.29+noise(x*121,y*121)*.15
            val warm=r<.18; val bright=random.nextFloat()>.993f
            val color=if(calm) { if(warm) 0xFFF2F0EA.toInt() else if(n>.5) 0xFFB39DDB.toInt() else 0xFF839EDD.toInt() } else when { warm->0xFFFFD39E.toInt(); n>.64->0xFFFF6EDE.toInt(); n<.4->0xFF5B84FF.toInt(); else->0xFF91B0FF.toInt() }
            val alpha=((.16+random.nextDouble()*.8)*exp(-r*.9)*(.4+n)*255).toInt().coerceIn(0,255)
            paint.color=(color and 0x00FFFFFF) or (alpha shl 24)
            val radius=if(bright) 1.2f+random.nextFloat()*1.8f else .35f+random.nextFloat()*.9f
            canvas.drawCircle(center+(x*extent).toFloat(),center+(y*extent).toFloat(),radius,paint)
            if(bright) { paint.alpha=45; canvas.drawCircle(center+(x*extent).toFloat(),center+(y*extent).toFloat(),radius*3,paint) }
        }
        paint.shader=android.graphics.RadialGradient(center,center,94f,if(calm) intArrayOf(0xFFF2F0EA.toInt(),0xFFEBDDFF.toInt(),0xB0B39DDB.toInt(),0x00B39DDB) else intArrayOf(0xFFFFFDEF.toInt(),0xFFFFEAC2.toInt(),0xB0FFB168.toInt(),0x00FFB168),floatArrayOf(0f,.12f,.38f,1f),android.graphics.Shader.TileMode.CLAMP)
        paint.alpha=255
        canvas.drawCircle(center,center,94f,paint)
        bitmap.asImageBitmap()
    }
    fun draw(scope:DrawScope,style:GalaxyStyle,time:Float,shift:Offset) = with(scope) {
        val center=Offset(size.width*style.x,size.height*style.y)+shift
        val radius=size.width*style.radius
        translate(center.x,center.y) {
            rotate(style.angle,Offset.Zero) {
                scale(1f,style.inclination,Offset.Zero) {
                    drawCircle(Brush.radialGradient(listOf(lavender.copy(alpha=.12f*style.brightness),Color.Transparent),Offset.Zero,radius),radius,Offset.Zero)
                    rotate(time*style.speed,Offset.Zero) { drawImage(texture,dstOffset=androidx.compose.ui.unit.IntOffset(-radius.toInt(),-radius.toInt()),dstSize=androidx.compose.ui.unit.IntSize((radius*2).toInt(),(radius*2).toInt()),alpha=style.brightness,blendMode=BlendMode.Screen) }
                }
            }
        }
    }
}

@Composable
internal fun CosmicBackground(modifier:Modifier=Modifier,summary:Float=0f) {
    val reduced=!ValueAnimator.areAnimatorsEnabled()
    val owner=LocalLifecycleOwner.current
    var active by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,_-> active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val context=LocalContext.current
    val low=remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }
    val styles=remember { listOf(GalaxyStyle(.76f,.285f,.60f,.43f,-32.66f,3.72f,1f,if(low) 18000 else 29000),GalaxyStyle(.13f,.12f,.13f,.55f,35f,-1.3f,.35f,600),GalaxyStyle(.22f,.64f,.10f,.6f,-15f,.9f,.3f,400),GalaxyStyle(.88f,.81f,.16f,.4f,50f,-.5f,.22f,600)) }
    val galaxies=remember { styles.mapIndexed { i,s->GalaxyRenderer(s,42+i) } }
    val stars=remember { val r=Random(84); List(if(low) 100 else 220) { CosmicParticle(r.nextFloat(),r.nextFloat(),.4f+r.nextFloat()*1.7f,r.nextFloat()*6.28f,if(r.nextBoolean()) Color(0xFF90B5FF) else Color(0xFFF7F1E9)) } }
    var time by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableStateOf(Offset.Zero) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    var touchAt by remember { mutableFloatStateOf(-10f) }
    LaunchedEffect(active,reduced) {
        if(active && !reduced) {
            var previous=withFrameNanos { it }
            while(true) withFrameNanos { now ->
                val dt=((now-previous)/1_000_000_000f).coerceAtMost(.05f); previous=now
                time+=dt; shift+=(target-shift)*(1-exp(-dt*7f))
            }
        }
    }
    Canvas(modifier.pointerInput(reduced) {
        awaitPointerEventScope {
            while(true) {
                val event=awaitPointerEvent(PointerEventPass.Initial)
                val finger=event.changes.firstOrNull()
                if(finger!=null && finger.pressed) {
                    if(!finger.previousPressed) { touch=finger.position; touchAt=time }
                    if(!reduced) target=Offset((finger.position.x/size.width-.5f)*45,(finger.position.y/size.height-.5f)*45)
                } else target=Offset.Zero
            }
        }
    }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF060817),Color(0xFF0E1229))))
        // Nebulae drift independently behind the galaxies.
        repeat(5) { i->
            val center=Offset(size.width*(.15f+i*.19f)+sin(time*.03f+i)*15,size.height*(.14f+i*.17f))+shift*.25f
            drawCircle(Brush.radialGradient(listOf(lavender.copy(alpha=.035f),Color.Transparent),center,size.width*.5f),size.width*.5f,center)
        }
        stars.forEachIndexed { i,s->
            val depth=if(i%4==0) 1.5f else .12f
            val pos=Offset(s.x*size.width,s.y*size.height)+shift*depth
            val twinkle=if(reduced) .7f else .5f+.35f*sin(time*(.45f+s.phase*.1f)+s.phase)
            val nearby=if(touch.isSpecified) (1-(pos-touch).getDistance()/(size.width*.25f)).coerceAtLeast(0f)*exp(-(time-touchAt)*2) else 0f
            drawCircle(s.color.copy(alpha=(twinkle+nearby).coerceIn(0f,1f)),s.radius,pos)
            if(i%31==0) { drawLine(s.color.copy(alpha=twinkle*.4f),pos-Offset(5f,0f),pos+Offset(5f,0f)); drawLine(s.color.copy(alpha=twinkle*.4f),pos-Offset(0f,5f),pos+Offset(0f,5f)) }
        }
        styles.forEachIndexed { i,s->galaxies[i].draw(this,s,time,shift*(if(i==0) .7f else .45f)+Offset(sin(time*.08f+i)*3,cos(time*.06f+i)*3)) }
        repeat(8) { i->
            val pos=Offset(size.width*(i+.5f)/8,size.height*(.2f+(i%3)*.3f))+shift*2.3f
            drawCircle(Brush.radialGradient(listOf(lavender.copy(alpha=.09f),Color.Transparent),pos,12f),12f,pos)
        }
        if(!reduced && touch.isSpecified && time-touchAt<1.5f) {
            val p=((time-touchAt)/1.5f).coerceIn(0f,1f)
            drawCircle(gold.copy(alpha=(1-p)*.3f),20+p*90,touch,style=Stroke(1.5f))
        }
        drawRect(Color(0xFF060817).copy(alpha=summary*.68f))
    }
}

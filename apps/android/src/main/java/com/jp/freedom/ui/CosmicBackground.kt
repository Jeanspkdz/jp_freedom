package com.jp.freedom.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import kotlin.random.Random

internal data class GalaxyStyle(val x:Float,val y:Float,val radius:Float,val inclination:Float,val angle:Float,val speed:Float,val brightness:Float,val density:Int)
private val lavender=Color(0xFFB39DDB)

/** Seeded geometry is cached; each galaxy is transformed as one drawing layer. */
internal class GalaxyRenderer(style:GalaxyStyle,seed:Int,private val calm:Boolean=false,private val textureEdge:Int=if(calm) 512 else 840,textureOverride:ImageBitmap?=null) {
    private fun noise(x:Double,y:Double):Double {
        fun hash(a:Int,b:Int):Double { val n=sin(a*127.1+b*311.7+seedValue)*43758.5453; return n-floor(n) }
        val ix=floor(x).toInt(); val iy=floor(y).toInt()
        val u=(x-ix).let { it*it*(3-2*it) }; val v=(y-iy).let { it*it*(3-2*it) }
        return (hash(ix,iy)*(1-u)+hash(ix+1,iy)*u)*(1-v)+(hash(ix,iy+1)*(1-u)+hash(ix+1,iy+1)*u)*v
    }
    private val seedValue=seed.toDouble()
    private val texture=textureOverride ?: if (!calm) OrganicGalaxyTexture.generate(textureEdge, style.density, seed) else run {
        val edge=textureEdge; val center=edge/2f; val extent=center-15f
        val bitmap=android.graphics.Bitmap.createBitmap(edge,edge,android.graphics.Bitmap.Config.ARGB_8888)
        val pixels=IntArray(edge*edge)
        // Multi-frequency density field: luminous arms and offset absorbing dust lanes.
        for(y in 0 until edge) for(x in 0 until edge) {
            val nx=(x-center)/extent.toDouble(); val ny=(y-center)/extent.toDouble()
            val r=hypot(nx,ny)
            if(r>1) continue
            val angle=atan2(ny,nx)-3.15*ln(r+.065)+(if(calm) 0.0 else (noise(nx*9+2,ny*9+7)-.5)*.65)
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
            val angle=random.nextInt(2)*PI+3.15*ln(r+.065)+gaussian()*(.13+r*.17)+(if(calm) 0.0 else (noise(r*11, r*7)-.5)*.6)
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
        val coreRadius=if(calm) 94f else edge*.07f
        paint.shader=android.graphics.RadialGradient(center,center,coreRadius,if(calm) intArrayOf(0xFFF2F0EA.toInt(),0xFFEBDDFF.toInt(),0xB0B39DDB.toInt(),0x00B39DDB) else intArrayOf(0xFFFFFDEF.toInt(),0xFFFFEAC2.toInt(),0xB0FFB168.toInt(),0x00FFB168),floatArrayOf(0f,.12f,.38f,1f),android.graphics.Shader.TileMode.CLAMP)
        paint.alpha=255
        canvas.drawCircle(center,center,coreRadius,paint)
        bitmap.asImageBitmap()
    }
    fun draw(scope:DrawScope,style:GalaxyStyle,time:Float,shift:Offset) = with(scope) {
        val center=Offset(size.width*style.x,size.height*style.y)+shift
        val radius=size.width*style.radius
        translate(center.x,center.y) {
            rotate(style.angle,Offset.Zero) {
                scale(1f,style.inclination,Offset.Zero) {
                    val breath=if(calm) 1f else 1f+sin(time*.9f)*.025f
                    drawCircle(Brush.radialGradient(listOf(lavender.copy(alpha=(if(calm) .12f else .018f)*style.brightness*breath),Color.Transparent),Offset.Zero,radius),radius,Offset.Zero)
                    rotate(time*style.speed,Offset.Zero) { drawImage(texture,dstOffset=androidx.compose.ui.unit.IntOffset(-radius.toInt(),-radius.toInt()),dstSize=androidx.compose.ui.unit.IntSize((radius*2).toInt(),(radius*2).toInt()),alpha=style.brightness,blendMode=BlendMode.Screen) }
                }
            }
        }
    }
}

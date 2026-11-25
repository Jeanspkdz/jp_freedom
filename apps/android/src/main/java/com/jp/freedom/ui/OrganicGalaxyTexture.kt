package com.jp.freedom.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.*
import kotlin.random.Random

/** Transparent light-only texture, generated once by GalaxyRenderer and screen-blended at draw time. */
internal object OrganicGalaxyTexture {
    private data class TextureKey(val edge:Int,val particles:Int,val seed:Int)
    private val cache=object:android.util.LruCache<TextureKey,ImageBitmap>(12*1024*1024) {
        override fun sizeOf(key:TextureKey,value:ImageBitmap)=value.width*value.height*4
    }
    fun generate(edge:Int,particles:Int,seed:Int):ImageBitmap {
        val key=TextureKey(edge,particles,seed)
        cache.get(key)?.let {return it}
        // Generate outside the cache lock so startup rendering never waits on another texture.
        return create(edge,particles,seed).also {cache.put(key,it)}
    }
    private fun create(edge: Int, particles: Int, seed: Int): ImageBitmap {
        fun smooth(a: Double, b: Double, value: Double): Double {
            val t = ((value-a)/(b-a)).coerceIn(0.0, 1.0)
            return t*t*(3-2*t)
        }
        fun noise(x: Double, y: Double): Double {
            fun hash(a: Int, b: Int): Double {
                val n = sin(a*127.1+b*311.7+seed)*43758.5453
                return n-floor(n)
            }
            val ix = floor(x).toInt(); val iy = floor(y).toInt()
            val u = smooth(0.0, 1.0, x-ix); val v = smooth(0.0, 1.0, y-iy)
            return (hash(ix, iy)*(1-u)+hash(ix+1, iy)*u)*(1-v) + (hash(ix, iy+1)*(1-u)+hash(ix+1, iy+1)*u)*v
        }
        fun fbm(x: Double, y: Double): Double = noise(x,y)*.55 + noise(x*2.03+7,y*2.03-3)*.28 + noise(x*4.11-9,y*4.11+5)*.12 + noise(x*8.23+2,y*8.23+11)*.05
        fun taper(r: Double): Double = (1-smooth(.66, 1.0, r)).pow(2.0)*exp(-r*1.25)
        fun color(r: Double, region: Double, detail: Double): Int {
            val outer = smooth(.15, .75, r)
            val pink = smooth(.56, .74, region)*(1-smooth(.4,.9,r))
            val blue = smooth(.22,.62,detail)*outer
            var red = 99.0 + 80*(1-outer) + 20*blue
            var green = 87.0 + 65*blue + 30*(1-outer)
            var b = 181.0 + 65*blue + 25*(1-outer)
            red = red*(1-pink)+214*pink; green = green*(1-pink)+138*pink; b = b*(1-pink)+201*pink
            return Color.rgb(red.toInt().coerceIn(0,255),green.toInt().coerceIn(0,255),b.toInt().coerceIn(0,255))
        }
        val bitmap = Bitmap.createBitmap(edge,edge,Bitmap.Config.ARGB_8888)
        val pixels = IntArray(edge*edge)
        val center = edge/2.0; val extent = center-2
        for (y in 0 until edge) for (x in 0 until edge) {
            val nx = (x-center)/extent; val ny = (y-center)/extent
            val r = hypot(nx,ny)
            if (r >= 1) continue
            val region = fbm(nx*4+11,ny*4+23)
            val cloud = fbm(nx*15+3,ny*15+9)
            val detail = noise(nx*61+19,ny*61+2)
            val phase = atan2(ny,nx)-3.0*ln(r+.075)+(region-.5)*2.1
            val width = .14 + region*.30 + r*.07
            val arm = exp(-(sin(phase)/width).pow(2))
            val gas = exp(-(sin(phase+.06)/(width*2.7)).pow(2))
            val secondary = exp(-(sin(phase+.60)/(width*1.4)).pow(2))*.13
            val dust = exp(-(sin(phase+.16)/(.08+cloud*.10)).pow(2))
            val fragmented = .03 + .97*smooth(.33,.72,cloud)
            val light = (.018 + gas*.25*cloud + arm*.70*fragmented + secondary*cloud)*(1-dust*.58)*taper(r)
            // Dust lanes remove emitted light, never paint an opaque dark background.
            val halo = exp(-r*r/.16)*(.008+region*.018)*taper(r)
            val violet = exp(-r*r/.018)*.22
            val peach = exp(-r*r/.003)*.55
            val core = exp(-r*r/.00060)*.95
            val rgb = color(r,region,detail)
            val total = light+halo+violet+peach+core
            if (total < .001) continue
            val red = (Color.red(rgb)*(light+halo)+179*violet+255*peach+255*core)/total
            val green = (Color.green(rgb)*(light+halo)+157*violet+224*peach+244*core)/total
            val blue = (Color.blue(rgb)*(light+halo)+219*violet+190*peach+224*core)/total
            pixels[y*edge+x] = Color.argb((total*255).toInt().coerceIn(0,255),red.toInt(),green.toInt(),blue.toInt())
        }
        bitmap.setPixels(pixels,0,edge,0,0,edge,edge)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val random = Random(seed)
        fun gaussian() = sqrt(-2*ln(random.nextDouble().coerceAtLeast(.00001)))*cos(random.nextDouble()*2*PI)
        repeat(particles) {
            val r = random.nextDouble().pow(.7)
            val arm = random.nextInt(2)*PI
            val spread = if (random.nextFloat()<.20f) .70 else .24+r*.33
            val angle = arm+3.0*ln(r+.075)+gaussian()*spread + (noise(r*9+2,arm+7)-.5)*.35
            val nx = cos(angle)*r; val ny = sin(angle)*r
            val cluster = fbm(nx*15+3,ny*15+9)
            if (random.nextDouble() > .20+cluster*.85) return@repeat
            val region = fbm(nx*4+11,ny*4+23)
            val rgb = if (r<.06) 0xFFFFE0BE.toInt() else color(r,region,cluster)
            val opacity = ((.12+random.nextDouble()*.7)*taper(r)*(.25+cluster)*255).toInt().coerceIn(0,180)
            val bright = random.nextFloat()>.997f
            val radius = (if (bright) .9+random.nextDouble()*.6 else .20+random.nextDouble()*.65)*edge/840.0
            val px = (center+nx*extent).toFloat(); val py = (center+ny*extent).toFloat()
            if (bright) {
                paint.color = Color.argb(opacity/9,200,218,255)
                canvas.drawCircle(px,py,(radius*4).toFloat(),paint)
            }
            paint.color = (rgb and 0x00FFFFFF) or (opacity shl 24)
            canvas.drawCircle(px,py,radius.toFloat(),paint)
        }
        return bitmap.asImageBitmap()
    }
}

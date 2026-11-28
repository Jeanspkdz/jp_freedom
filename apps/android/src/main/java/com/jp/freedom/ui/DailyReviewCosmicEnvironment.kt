package com.jp.freedom.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.*
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive

/** Visual-only tuning; positions are proportions, velocities and parallax distances are dp. */
internal data class CosmicEnvironmentStyle(
    val mainGalaxy: GalaxyStyle = GalaxyStyle(.60f, .30f, .59f, .48f, -37f, 4f, 1f, 29000),
    val distantGalaxies: List<GalaxyStyle> = listOf(
        GalaxyStyle(.14f, .135f, .105f, .55f, 35f, -.3f, .50f, 900),
        GalaxyStyle(.89f, .785f, .115f, .4f, 50f, .2f, .29f, 800),
        GalaxyStyle(.17f, .39f, .0475f, .6f, -15f, .15f, .13f, 350),
    ),
    val starCount: Int = 900,
    val cometIntervalSeconds: ClosedFloatingPointRange<Float> = 2f..6f,
    val maxComets: Int = 3,
    val parallaxX: Float = 14f,
    val parallaxY: Float = 12f,
    val galaxyDepths: List<Float>? = null,
    val galaxyDriftDp: Float = 0f,
    val asyncTextures: Boolean = false,
    val textureEdge: Int? = null,
    val sharedGalaxyTexture: Boolean = false,
    val nebulaTextureEdge: Int? = null,
    val galaxyTextureResources: List<Int>? = null,
    val nebulaTextureResource: Int? = null,
)

/** Hidden startup destinations keep their data and cached assets, without rendering beneath the splash. */
internal val LocalCosmicRenderingEnabled = staticCompositionLocalOf { true }

/** Plain targets are sampled by the drawing clock, without recomposing the review content. */
internal class CosmicInteraction { var target = Offset.Zero }

internal fun Modifier.cosmicParallax(interaction: CosmicInteraction): Modifier = pointerInput(interaction) {
    try {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.pressed }
                interaction.target = if (finger == null) Offset.Zero else Offset(
                    (finger.position.x / size.width * 2f - 1f).coerceIn(-1f, 1f),
                    (finger.position.y / size.height * 2f - 1f).coerceIn(-1f, 1f),
                )
                // Observe only. The content keeps its scrolling, clicks and accessibility gestures.
            }
        }
    } finally { interaction.target = Offset.Zero }
}

private val Starlight = Color(0xFFE9E1FF)
private val SpaceLavender = Color(0xFFB39DDB)
private data class EnvironmentStar(val x: Float, val y: Float, val radius: Float, val phase: Float, val frequency: Float, val opacity: Float, val color: Color, val layer: Int)
private class Comet {
    var born = -100f
    var life = 2f
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var trail = 60f
    var brightness = 1f
    var color = Starlight
}

/** A bounded pool; random parameters are sampled only when a comet is born. */
private class CometSystem(private val count: Int, private val interval: ClosedFloatingPointRange<Float>) {
    private val random = Random.Default
    val particles = List(count) { Comet() }
    private var next = random.nextFloat() * (interval.endInclusive - interval.start) + interval.start
    private fun between(a: Float, b: Float) = a + random.nextFloat() * (b - a)
    fun advance(time: Float, widthDp: Float, heightDp: Float) {
        if (time < next) return
        next = time + between(interval.start, interval.endInclusive)
        val comet = particles.firstOrNull { time - it.born > it.life } ?: return
        val rightToLeft = random.nextFloat() < .8f
        comet.born = time
        comet.life = between(1.8f, 3.3f)
        comet.x = if (rightToLeft) widthDp + 12f else -12f
        comet.y = between(.025f, .22f) * heightDp
        comet.vx = between(150f, 250f) * if (rightToLeft) -1f else 1f
        comet.vy = between(65f, 140f)
        comet.trail = between(45f, 100f)
        comet.brightness = between(.55f, .9f)
        comet.color = if (random.nextFloat() < .12f) Color(0xFFF2F0EA) else Starlight
    }
}

/** Smooth value noise and fBm are evaluated only while the cached cloud texture is generated. */
private val nebulaTextures = android.util.LruCache<Int, ImageBitmap>(3)

private fun nebulaTexture(edge: Int): ImageBitmap {
    synchronized(nebulaTextures) { nebulaTextures.get(edge)?.let { return it } }
    fun noise(x: Float, y: Float): Float {
        fun hash(a: Int, b: Int): Float {
            val n = sin(a * 127.1 + b * 311.7 + 19) * 43758.5453
            return (n - floor(n)).toFloat()
        }
        val ix = floor(x).toInt(); val iy = floor(y).toInt()
        val u = (x - ix).let { it * it * (3 - 2 * it) }
        val v = (y - iy).let { it * it * (3 - 2 * it) }
        return (hash(ix, iy) * (1-u) + hash(ix+1, iy) * u) * (1-v) + (hash(ix, iy+1) * (1-u) + hash(ix+1, iy+1) * u) * v
    }
    val pixels = IntArray(edge * edge)
    for (y in 0 until edge) for (x in 0 until edge) {
        val nx = x.toFloat() / edge; val ny = y.toFloat() / edge
        var frequency = 3f; var amplitude = .55f; var cloud = 0f
        repeat(5) { cloud += noise(nx * frequency, ny * frequency) * amplitude; frequency *= 2f; amplitude *= .5f }
        val edgeFade = (sin(nx * PI) * sin(ny * PI)).coerceAtLeast(0.0).toFloat()
        val opacity = ((cloud - .32f).coerceAtLeast(0f) * edgeFade * 85).toInt().coerceIn(0, 55)
        pixels[y*edge+x] = android.graphics.Color.argb(opacity, 55 + (cloud*25).toInt(), 42 + (ny*35).toInt(), 110 + (cloud*40).toInt())
    }
    val texture = Bitmap.createBitmap(pixels, edge, edge, Bitmap.Config.ARGB_8888).asImageBitmap()
    synchronized(nebulaTextures) { nebulaTextures.put(edge, texture) }
    return texture
}

@Composable
internal fun CosmicBackground(
    modifier: Modifier = Modifier,
    summary: Float = 0f,
    style: CosmicEnvironmentStyle = CosmicEnvironmentStyle(),
    interaction: CosmicInteraction = remember { CosmicInteraction() },
    entranceSeconds: (() -> Float)? = null,
    onTexturesReady: (() -> Unit)? = null,
    reduceMotion: Boolean = false,
) {
    val reduced = rememberReducedMotion() || reduceMotion
    val renderingEnabled = LocalCosmicRenderingEnabled.current
    val owner = LocalLifecycleOwner.current
    var active by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> active = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val context = LocalContext.current
    val low = remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }
    val styles = remember(style, low) {
        listOf(style.mainGalaxy.copy(density = if (low) 14000 else style.mainGalaxy.density)) + style.distantGalaxies
    }
    fun buildGalaxy(i:Int,galaxy:GalaxyStyle):GalaxyRenderer {
        val textureIndex=if(style.sharedGalaxyTexture) 0 else i
        val texture=style.galaxyTextureResources?.getOrNull(textureIndex)?.let {
            CachedCosmicTextures.load(context.resources,it,if(low&&textureIndex==0) 2 else 1)
        }
        return GalaxyRenderer(if(style.sharedGalaxyTexture) styles.first() else galaxy,42+textureIndex,textureOverride=texture,
            textureEdge=if(textureIndex==0) style.textureEdge?.let {if(low) minOf(it,384) else it} ?: if(low) 560 else 840 else 256)
    }
    val immediate=remember(styles,low,style.asyncTextures,style.textureEdge,style.sharedGalaxyTexture,style.galaxyTextureResources) {if(style.asyncTextures) emptyList() else styles.mapIndexed(::buildGalaxy)}
    val generated by produceState(immediate,styles,low,style.asyncTextures,style.textureEdge,style.sharedGalaxyTexture,style.galaxyTextureResources) {
        if(style.asyncTextures) value=withContext(Dispatchers.Default) {
            styles.mapIndexed {i,galaxy->
                ensureActive()
                buildGalaxy(i,galaxy)
            }
        }
    }
    val galaxies=if(style.asyncTextures) generated else immediate
    val nebulaEdge=style.nebulaTextureEdge ?: if(low) 192 else 384
    fun loadNebula()=style.nebulaTextureResource?.let {
        CachedCosmicTextures.load(context.resources,it,if(low&&nebulaEdge>192) 2 else 1)
    } ?: nebulaTexture(nebulaEdge)
    val immediateNebula=remember(nebulaEdge,style.asyncTextures,style.nebulaTextureResource) {if(style.asyncTextures) null else loadNebula()}
    val generatedNebula by produceState(immediateNebula,nebulaEdge,style.asyncTextures,style.nebulaTextureResource) {
        if(style.asyncTextures) value=withContext(Dispatchers.Default) {loadNebula()}
    }
    val nebula=if(style.asyncTextures) generatedNebula else immediateNebula
    LaunchedEffect(galaxies,nebula) {if(galaxies.size==styles.size&&nebula!=null) onTexturesReady?.invoke()}
    val stars = remember(style.starCount, low) {
        val random = Random(84)
        val palette = listOf(Starlight, Color(0xFFB4BED8), SpaceLavender, Color(0xFFB6C9EF), Color(0xFFF2F0EA))
        List(if (low) style.starCount / 2 else style.starCount) { i ->
            val clustered = i % 5 == 0
            EnvironmentStar(
                if (clustered) (.25f + random.nextFloat()*.45f) else random.nextFloat(),
                if (clustered) (.10f + random.nextFloat()*.32f) else random.nextFloat(),
                .30f + random.nextFloat() * (if (i%3 == 2) .7f else .35f),
                random.nextFloat()*6.28f, .35f+random.nextFloat()*.8f,
                .20f+random.nextFloat()*.5f, palette[random.nextInt(palette.size)], i%3,
            )
        }
    }
    val comets = remember(style.maxComets, style.cometIntervalSeconds, low) { CometSystem(if (low) minOf(2, style.maxComets) else style.maxComets, style.cometIntervalSeconds) }
    var time by remember { mutableFloatStateOf(0f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    // Reading these frame values only inside Canvas invalidates drawing, not the review UI.
    LaunchedEffect(active, reduced, renderingEnabled) {
        if (reduced) { shift = Offset.Zero; return@LaunchedEffect }
        if (!active || !renderingEnabled) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { now ->
            val dt = ((now-previous)/1_000_000_000f).coerceIn(0f, .05f)
            previous = now
            time += dt
            shift += (interaction.target - shift) * (1 - exp(-dt*4f))
        }
    }
    Canvas(modifier.clipToBounds()) {
        if(!renderingEnabled) return@Canvas
        val t = if (reduced) 0f else time
        val entrance=entranceSeconds?.invoke()
        fun reveal(value:Float):Float {val p=value.coerceIn(0f,1f);return p*p*(3-2*p)}
        val universeAlpha=if(entrance==null) 1f else reveal((entrance-.2f)/1.1f)
        fun entering(style:GalaxyStyle)=if(entrance==null) style else style.copy(radius=style.radius*(.72f+.28f*reveal(entrance/3f)),brightness=style.brightness*reveal((entrance-.2f)/1.8f))
        val movement = if (reduced) Offset.Zero else Offset(shift.x * style.parallaxX * density, shift.y * style.parallaxY * density)
        if(entrance==null) drawRect(Brush.verticalGradient(listOf(Color(0xFF05061C), Color(0xFF080C22), Color(0xFF071A2C))))
        else {
            drawRect(Color(0xFF060817))
            drawRect(Brush.linearGradient(listOf(Color(0xFF08091E),Color(0xFF0B0D23),Color(0xFF071626)),Offset.Zero,Offset(size.width,size.height)),alpha=universeAlpha*.8f)
            fun atmosphere(x:Float,y:Float,radius:Float,color:Color,opacity:Float) {
                val center=Offset(size.width*x,size.height*y)+movement*.2f
                val breath=if(reduced) 1f else .92f+.08f*sin(t*.65f+x*3f)
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha=opacity*universeAlpha*breath),Color.Transparent),center,size.width*radius),size.width*radius,center)
            }
            atmosphere(.85f,.22f,.62f,Color(0xFF59359B),.14f)
            atmosphere(.12f,.70f,.58f,Color(0xFF2E4585),.13f)
        }
        val nebulaShift = movement * .13f
        nebula?.let {drawImage(it, alpha=universeAlpha, dstOffset = IntOffset(nebulaShift.x.toInt(), nebulaShift.y.toInt()), dstSize = IntSize(size.width.toInt(), size.height.toInt()))}
        fun starLayer(layer: Int) {
            val depth = when (layer) { 0 -> .24f; 1 -> .47f; else -> .82f }
            stars.forEachIndexed { index, star ->
                if (star.layer != layer) return@forEachIndexed
                val at = Offset(star.x*size.width, star.y*size.height) + movement*depth
                val arrival=if(entrance==null) 1f else reveal((entrance-.2f-star.phase/6.28f*.7f)/.65f)
                val opacity = star.opacity * arrival * (if (reduced) .85f else .75f+.25f*sin(t*star.frequency+star.phase))
                if (layer == 2 && index%19 == 2) {
                    drawCircle(Brush.radialGradient(listOf(star.color.copy(alpha = opacity*.17f), Color.Transparent), at, 5*density), 5*density, at)
                    drawLine(star.color.copy(alpha = opacity*.5f), at-Offset(3*density, 0f), at+Offset(3*density, 0f), .4f*density)
                    drawLine(star.color.copy(alpha = opacity*.5f), at-Offset(0f, 3*density), at+Offset(0f, 3*density), .4f*density)
                }
                drawCircle(star.color.copy(alpha = opacity), star.radius*density, at)
            }
        }
        starLayer(0)
        for (index in 1 until galaxies.size) {
            val depth = style.galaxyDepths?.getOrNull(index) ?: (.12f + index*.035f)
            val drift = if (reduced) Offset.Zero else Offset(sin(t*.09f+index*2f),cos(t*.07f+index))*style.galaxyDriftDp*density
            galaxies[index].draw(this, entering(styles[index]), t, movement*depth+drift)
        }
        starLayer(1)
        val float = if (reduced) 0f else sin(t*.18f)*2.5f*density
        if(galaxies.isNotEmpty()) galaxies[0].draw(this, entering(styles[0]), t, movement*(style.galaxyDepths?.firstOrNull() ?: 1f)+Offset(0f, float))
        starLayer(2)
        if (!reduced && active) {
            comets.advance(t, size.width/density, size.height/density)
            comets.particles.forEach { comet ->
                val age = t-comet.born
                if (age < 0f || age > comet.life) return@forEach
                val fade = min((age/.25f).coerceIn(0f, 1f), ((comet.life-age)/.6f).coerceIn(0f, 1f)) * comet.brightness
                val head = Offset((comet.x+comet.vx*age)*density, (comet.y+comet.vy*age)*density)
                val velocity = Offset(comet.vx, comet.vy)
                val direction = velocity / velocity.getDistance()
                val end = head-direction*comet.trail*density
                val trail = Brush.linearGradient(listOf(Color.Transparent, comet.color.copy(alpha = fade*.75f)), end, head)
                drawLine(trail, end, head, 5*density, StrokeCap.Round, alpha = .10f)
                drawLine(trail, end, head, 1.2f*density, StrokeCap.Round)
                drawCircle(Brush.radialGradient(listOf(comet.color.copy(alpha = fade*.5f), Color.Transparent), head, 6*density), 6*density, head)
                drawCircle(comet.color.copy(alpha = fade), 1.1f*density, head)
                repeat(7) { index ->
                    val fraction = (index+1)/8f
                    val residual = head-direction*comet.trail*density*fraction + Offset(0f, sin(index*2.4f)*density*2)
                    drawCircle(comet.color.copy(alpha = fade*(1-fraction)*.35f), .45f*density, residual)
                }
            }
        }
        // Continuous falloff protects the existing headline and action without adding a panel.
        if(entrance==null) drawRect(Brush.verticalGradient(0f to Color.Transparent, .36f to Color.Transparent, .62f to Color(0xB005061C), 1f to Color(0xE605061C)))
        drawRect(Color(0xFF05061C).copy(alpha = summary*.68f))
        if(entrance!=null) drawRect(Color(0xFF060817).copy(alpha=1f-universeAlpha))
    }
}

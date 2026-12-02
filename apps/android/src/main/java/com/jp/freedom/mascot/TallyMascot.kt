package com.jp.freedom.mascot

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jp.freedom.ui.rememberReducedMotion
import com.jp.freedom.ui.FocusTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.abs

/** Interfaz pública del personaje: el estado y la velocidad controlan su rig. */
@Composable
fun Mascota(estado: EstadoMascota, velocidad: Float = 0f, modifier: Modifier = Modifier) {
    val dimensions=if(modifier==Modifier)Modifier.size(240.dp,156.dp) else modifier
    MascotaCanvas(estado,velocidad,dimensions.semantics {
        contentDescription="Tally, el cometa"
        stateDescription=estado.name.lowercase()
    },rememberReducedMotion())
}

/** Adaptador de los eventos existentes: no cambia las acciones de las pantallas. */
@Composable
fun TallyMascot(
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    mood: MascotMood = MascotMood.CURIOUS,
    reaction: MascotReaction? = null,
    eventKey: String? = null,
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val context=LocalContext.current.applicationContext
    val history=remember(context){context.getSharedPreferences("tally-mascot",Context.MODE_PRIVATE)}
    var playing by remember { mutableStateOf<MascotReaction?>(null) }
    var seenKey by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    var reactionTime by remember { mutableFloatStateOf(0f) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,_->resumed=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(reaction,eventKey,resumed,visible){
        if(!resumed||!visible||reaction==null||eventKey==null||seenKey==eventKey)return@LaunchedEffect
        seenKey=eventKey
        val events=MascotEventHistory(history.getString("events","").orEmpty().split('\n').filter{it.isNotEmpty()})
        if(events.claim(eventKey)){history.edit().putString("events",events.snapshot().joinToString("\n")).apply();playing=reaction;reactionTime=0f}
    }
    // Sólo la reacción breve necesita este reloj; el rig tiene su propio reloj de dibujo.
    LaunchedEffect(playing,resumed,visible,reducedMotion){
        val active=playing?:return@LaunchedEffect
        if(!resumed||!visible)return@LaunchedEffect
        if(reducedMotion){delay((active.seconds*1000).toLong());playing=null;return@LaunchedEffect}
        var last=withFrameNanos{it}
        while(playing==active){val now=withInfiniteAnimationFrameNanos{it};reactionTime+=((now-last)/1_000_000_000f).coerceIn(0f,.05f);last=now;if(reactionTime>=active.seconds)playing=null}
    }
    val base=when(mood){
        MascotMood.CURIOUS,MascotMood.RESTING->EstadoMascota.REPOSO
        MascotMood.HAPPY->EstadoMascota.FELIZ
        MascotMood.THINKING,MascotMood.SURPRISED->EstadoMascota.SORPRENDIDA
        MascotMood.FOCUSED->EstadoMascota.ESTUDIANDO
        MascotMood.SLEEPING->EstadoMascota.DURMIENDO
    }
    val state=when(playing){null->base;MascotReaction.LAUNCH->EstadoMascota.CORRIENDO;else->EstadoMascota.FELIZ}
    MascotaCanvas(state,if(playing==MascotReaction.LAUNCH)1.4f else 0f,
        modifier.width(size*1.65f).height(size).testTag("tally-mascot").semantics {
            contentDescription="Tally, your comet companion"
            stateDescription=playing?.name?.lowercase()?:mood.description
        }.clickable(enabled=mood!=MascotMood.SLEEPING,role=Role.Button,onClickLabel="Greet Tally"){
            if(playing==null&&mood!=MascotMood.SLEEPING){playing=MascotReaction.WAVE;reactionTime=0f}
        },reducedMotion,playing!=null){visible=it}
}

@Composable
private fun MascotaCanvas(
    estado: EstadoMascota,
    velocidad: Float,
    modifier: Modifier,
    reducedMotion: Boolean,
    react: Boolean=true,
    onVisibility: (Boolean)->Unit={},
) {
    val context=LocalContext.current.applicationContext
    val assets by produceState<RigAssets?>(null,context){value=withContext(Dispatchers.IO){RigAssets.load(context)}}
    val rig=remember(assets){assets?.let{CometRig(it)}}
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val view=LocalView.current
    val window=remember(view){
        var current: Context=view.context
        while(current is ContextWrapper&&current !is Activity)current=current.baseContext
        (current as? Activity)?.window
    }
    var resumed by remember{mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    var visible by remember{mutableStateOf(false)}
    var drawTick by remember{mutableIntStateOf(0)}
    SideEffect { rig?.target(estado,velocidad,react);rig?.update(0f,reducedMotion) }
    DisposableEffect(window,resumed,visible){
        if(window==null||!resumed||!visible)return@DisposableEffect onDispose{}
        // Solicitud local a esta ventana, no un cambio en los ajustes del teléfono.
        // Al salir se restaura su preferencia previa. Evita gastar 90/120 frames
        // por segundo cuando el presupuesto diseñado para el rig es de 60 fps.
        val oldRate=window.attributes.preferredRefreshRate
        val oldMode=window.attributes.preferredDisplayModeId
        val display=view.display;val current=display?.mode
        val mode=display?.supportedModes?.firstOrNull{it.physicalWidth==current?.physicalWidth&&it.physicalHeight==current.physicalHeight&&abs(it.refreshRate-RigConfig.TARGET_FRAME_RATE)<.1f}
        val requested=window.attributes;requested.preferredRefreshRate=RigConfig.TARGET_FRAME_RATE
        if(mode!=null)requested.preferredDisplayModeId=mode.modeId
        window.attributes=requested
        onDispose{val restored=window.attributes;restored.preferredRefreshRate=oldRate;restored.preferredDisplayModeId=oldMode;window.attributes=restored}
    }
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,_->resumed=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(rig,estado,velocidad,resumed,visible,reducedMotion,react){
        val renderer=rig?:return@LaunchedEffect
        renderer.target(estado,velocidad,react)
        if(!resumed||!visible)return@LaunchedEffect
        if(reducedMotion){renderer.update(0f,true);drawTick++;return@LaunchedEffect}
        var last=withFrameNanos{it}
        while(true){val now=withInfiniteAnimationFrameNanos{it};renderer.update((now-last)/1_000_000_000f,false);last=now;drawTick++}
    }
    Canvas(modifier.onGloballyPositioned{coordinates->
        val bounds=coordinates.boundsInWindow()
        val inViewport=bounds.width>0f&&bounds.height>0f&&bounds.overlaps(Rect(0f,0f,view.width.toFloat(),view.height.toFloat()))
        if(visible!=inViewport){visible=inViewport;onVisibility(inViewport)}
    }){
        // La lectura del reloj está en dibujo: no recompone la pantalla a cada frame.
        @Suppress("UNUSED_VARIABLE") val frame=drawTick
        val renderer=rig?:return@Canvas
        drawIntoCanvas{target->
            val native=target.nativeCanvas
            val fit=min(size.width/RigConfig.VIEW_WIDTH,size.height/RigConfig.VIEW_HEIGHT)
            native.save();native.translate((size.width-RigConfig.VIEW_WIDTH*fit)/2f+RigConfig.ORIGIN_X*fit,(size.height-RigConfig.VIEW_HEIGHT*fit)/2f+RigConfig.ORIGIN_Y*fit);native.scale(fit,fit)
            android.os.Trace.beginSection("TallyRig.draw")
            try{renderer.draw(native)}finally{android.os.Trace.endSection();native.restore()}
        }
    }
}

/** Vista interactiva de desarrollo; no añade una página a la app de producción. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MascotaPreviewControls(initial: EstadoMascota=EstadoMascota.ESTUDIANDO) {
    var estado by remember{mutableStateOf(initial)}
    var velocidad by remember{mutableFloatStateOf(1f)}
    Surface(color=MaterialTheme.colorScheme.background){
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)){
            Text("Tally",style=MaterialTheme.typography.headlineMedium)
            Mascota(estado,velocidad,Modifier.fillMaxWidth().height(240.dp).testTag("mascota-preview"))
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                EstadoMascota.entries.forEach{value->FilterChip(selected=estado==value,onClick={estado=value},label={Text(value.name.lowercase().replaceFirstChar{it.uppercase()})})}
            }
            Text("Velocidad: %.1f".format(velocidad))
            Slider(value=velocidad,onValueChange={velocidad=it},valueRange=0f..2f)
        }
    }
}

@Preview(name="Tally · rig y estados",widthDp=390,heightDp=680)
@Composable
private fun MascotaInteractivePreview(){FocusTheme{MascotaPreviewControls()}}

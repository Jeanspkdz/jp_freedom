package com.jp.freedom.mascot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import org.json.JSONObject
import kotlin.math.*

/** Estados públicos de la mascota. Estudio conserva la pose con libro aprobada. */
enum class EstadoMascota { REPOSO, FELIZ, HABLANDO, TRISTE, SORPRENDIDA, CORRIENDO, ESTUDIANDO, DURMIENDO }

/** Parámetros compartidos con la muestra de fase 2, en coordenadas del PNG. */
internal object RigConfig {
    const val WIDTH = 525f
    const val HEIGHT = 336f
    const val VIEW_WIDTH = 600f
    const val VIEW_HEIGHT = 390f
    const val ORIGIN_X = 35f
    const val ORIGIN_Y = 20f
    const val STEP = 1f / 120f
    const val MAX_FRAME_DELTA = .05f
    const val MESH_COLUMNS = 44
    const val MESH_ROWS = 14
    const val MAX_PARTICLES = 90
    const val TAIL_AMPLITUDE = .018f
    const val RUN_TAIL_AMPLITUDE = .026f
    const val STUDY_GAZE_DOWN = 6f
    const val STUDY_NEAR_INWARD = 2.5f
    const val STUDY_FAR_INWARD = 5f
    const val STUDY_HEAD_TILT = .065f
    const val CYCLE_SECONDS = 9.8f
    const val TARGET_FRAME_RATE = 60f
    const val BODY_BOB_FREQUENCY = 2.7f
    const val BODY_BOB_AMPLITUDE = 3.1f
    const val ARM_AMPLITUDE = .075f
    const val RUN_ARM_AMPLITUDE = .10f
    const val HEAD_PHASE_LAG = .045f
    const val HAPPY_ANTICIPATION_SECONDS = .16f
    const val HAPPY_JUMP_SECONDS = .65f
    const val HAPPY_JUMP_HEIGHT = 23f
    const val PARTICLE_IDLE_RATE = 5f
    const val PARTICLE_SPEED_RATE = 37f
    const val STUDY_HAND_ANGLE = .55f
    const val STUDY_HAND_SCALE_X = .60f
    const val STUDY_HAND_SCALE_Y = .72f
    const val STUDY_HAND_OFFSET_X = 174f
    const val STUDY_HAND_OFFSET_Y = 8f
}

internal data class RigPart(val bitmap: Bitmap, val x: Float, val y: Float, val pivotX: Float, val pivotY: Float)

/** La decodificación ocurre una vez fuera del hilo principal. Las texturas son inmutables. */
internal class RigAssets private constructor(val parts: Map<String, RigPart>) {
    companion object {
        @Volatile private var cached: RigAssets? = null
        fun load(context: Context): RigAssets = cached ?: synchronized(this) {
            cached ?: run {
                val json = JSONObject(context.assets.open("tally/rig.json").bufferedReader().use { it.readText() }).getJSONObject("parts")
                val options = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
                val parts = json.keys().asSequence().associateWith { name ->
                    val entry = json.getJSONObject(name)
                    val bitmap = context.assets.open("tally/${entry.getString("file")}").use { requireNotNull(BitmapFactory.decodeStream(it, null, options)) }
                    val pivot = entry.getJSONArray("pivot")
                    RigPart(bitmap, entry.getDouble("x").toFloat(), entry.getDouble("y").toFloat(), pivot.getDouble(0).toFloat(), pivot.getDouble(1).toFloat())
                }
                RigAssets(parts).also { cached = it }
            }
        }
    }
}

internal class CometRig(private val assets: RigAssets) {
    private class Spring(var x: Float = 0f, val frequency: Float = 3.8f, val damping: Float = .78f) {
        var v = 0f
        fun advance(target: Float, dt: Float) { val w = frequency * 2f * PI.toFloat(); v += ((target-x)*w*w-2f*damping*w*v)*dt; x += v*dt }
    }
    private class Spark { var life=0f; var x=0f; var y=0f; var vx=0f; var vy=0f; var phase=0f; var size=1f; var length=1f; var type=1 }
    private class ReadingEye(val iris: RigPart, val sclera: RigPart, val mask: RigPart) {
        val bounds=RectF(iris.x,iris.y,iris.x+iris.bitmap.width,iris.y+iris.bitmap.height)
    }
    private val bodyY=Spring(frequency=3.2f)
    private val bodyAngle=Spring(frequency=2.5f)
    private val headAngle=Spring(frequency=2.15f)
    private val headY=Spring(frequency=2.7f)
    private val arm=Spring(frequency=3.5f)
    private val backArm=Spring(frequency=3.1f)
    private val star=Spring(frequency=2.9f)
    private val gazeX=Spring(frequency=3.7f)
    private val gazeY=Spring(frequency=3.4f)
    private val speed=Spring(frequency=1.8f,damping=.9f)
    private val tail=Array(8) { Spring(frequency=3.8f-it*.23f) }
    private val wisps=Array(3) { Spring(frequency=3.3f-it*.34f) }
    private val emotions=Array(8) { Spring(if(it==0) 1f else 0f,3.1f,.92f) }
    private val sparks=Array(RigConfig.MAX_PARTICLES) { Spark() }
    private val random=java.util.Random(15291)
    private val poses=HashMap<String,FloatArray>()
    private val identity=floatArrayOf(1f,0f,0f,1f,0f,0f)
    private val mesh=FloatArray((RigConfig.MESH_COLUMNS+1)*(RigConfig.MESH_ROWS+1)*2)
    private val eyeMatrix=FloatArray(6)
    private val pupilMatrix=FloatArray(6)
    private val extraMatrix=FloatArray(6)
    private val androidMatrix=Matrix()
    private val matrixValues=FloatArray(9).apply { this[8]=1f }
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val eyePaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val eyeLayerPaint=Paint()
    private val screen=PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    private val maskMode=PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    private val page=Path()
    private val pagePaint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(255,244,224) }
    private val pageStroke=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.rgb(255,208,141);style=Paint.Style.STROKE;strokeWidth=.6f }
    private val bookRect=RectF(318f,183f,502f,306f)
    private val readingEyes=Array(2) { i -> val side=if(i==0) "izquierdo" else "derecho"; ReadingEye(part("lectura_${side}_iris"),part("lectura_${side}_sclera"),part("lectura_${side}_mask")) }
    var state: EstadoMascota=EstadoMascota.REPOSO; private set
    private var age=0f
    private var time=0f
    private var accumulator=0f
    private var emission=0f
    private var reduced=false
    private var velocity=0f
    private var entryReaction=true
    private var initialized=false
    private var poseX=0f
    private var poseY=0f
    private val tailNames=arrayOf("estela_01_base","estela_02","estela_03","estela_04","estela_05","estela_06","estela_07","estela_08_punta")
    private val wispNames=arrayOf("mechon_superior","mechon_medio","mechon_inferior")
    private val cuts=floatArrayOf(525f,310f,268f,226f,184f,142f,100f,58f,0f)
    private val wispParents=arrayOf("estela_01_base","estela_02","estela_03")
    private val blinkTimes=floatArrayOf(.78f,3.82f,6.26f,8.92f)
    init { updatePose() }

    private fun part(name: String)=assets.parts.getValue(name)
    private fun pose(name: String)=poses.getOrPut(name) { identity.copyOf() }
    private fun smooth(v: Float): Float { val x=v.coerceIn(0f,1f);return x*x*(3f-2f*x) }
    private fun e(index: Int)=emotions[index].x.coerceIn(0f,1f)
    fun target(estado: EstadoMascota, velocidad: Float, react: Boolean=true) {
        if(state!=estado || react&&!entryReaction){state=estado;age=0f}
        entryReaction=react;velocity=if(velocidad.isFinite())velocidad.coerceIn(0f,2f) else 0f
        // Al aparecer, muestra ya la pose solicitada; las transiciones posteriores
        // conservan sus resortes. Evita un primer fotograma sin libro en estudio.
        if(!initialized){initialized=true;for(i in emotions.indices)emotions[i].x=if(i==state.ordinal)1f else 0f;gazeY.x=if(state==EstadoMascota.ESTUDIANDO)RigConfig.STUDY_GAZE_DOWN else 0f;updatePose()}
    }

    fun update(delta: Float, reduceMotion: Boolean) {
        reduced=reduceMotion
        if(reduced) {
            for(i in emotions.indices){emotions[i].x=if(i==state.ordinal)1f else 0f;emotions[i].v=0f}
            gazeY.x=if(state==EstadoMascota.ESTUDIANDO)RigConfig.STUDY_GAZE_DOWN else 0f
            updatePose();return
        }
        accumulator+=delta.coerceIn(0f,RigConfig.MAX_FRAME_DELTA)
        while(accumulator>=RigConfig.STEP){step(RigConfig.STEP);accumulator-=RigConfig.STEP}
        updatePose()
    }
    private fun step(dt: Float) {
        time+=dt;age+=dt
        for(i in emotions.indices)emotions[i].advance(if(i==state.ordinal)1f else 0f,dt)
        val happy=e(1);val talk=e(2);val sad=e(3);val surprise=e(4);val run=e(5);val study=e(6)
        var reaction=0f
        if(entryReaction&&state==EstadoMascota.FELIZ)reaction=if(age<RigConfig.HAPPY_ANTICIPATION_SECONDS)5f*sin(age/RigConfig.HAPPY_ANTICIPATION_SECONDS*PI.toFloat()) else -RigConfig.HAPPY_JUMP_HEIGHT*sin(((age-RigConfig.HAPPY_ANTICIPATION_SECONDS)/RigConfig.HAPPY_JUMP_SECONDS).coerceIn(0f,1f)*PI.toFloat())
        if(entryReaction&&state==EstadoMascota.SORPRENDIDA)reaction=if(age<.11f)3f*sin(age/.11f*PI.toFloat()) else -10f*exp(-max(0f,age-.11f)*6f)
        speed.advance(if(state==EstadoMascota.CORRIENDO)velocity*smooth(age/.7f) else 0f,dt)
        val v=max(0f,speed.x)
        bodyY.advance(sin(time*RigConfig.BODY_BOB_FREQUENCY)*RigConfig.BODY_BOB_AMPLITUDE+sin(time*1.13f+.6f)*1.2f+reaction+sad*9f+run*sin(time*8.3f)*2f,dt)
        bodyAngle.advance(sin(time*2.1f)*.014f-v*.055f+sad*.025f+surprise*.018f,dt)
        headAngle.advance(sin((time-RigConfig.HEAD_PHASE_LAG)*2.8f)*.010f-bodyAngle.v*.014f+talk*sin(time*7.1f)*.008f+sad*.025f+study*(RigConfig.STUDY_HEAD_TILT+sin(time*2.1f)*.009f),dt)
        headY.advance(sin((time-.12f)*2.7f)*.65f-bodyY.v*.012f+sad*.8f,dt)
        arm.advance(sin(time*(3.4f+v*2.4f)+.7f)*(RigConfig.ARM_AMPLITUDE+v*RigConfig.RUN_ARM_AMPLITUDE)-happy*.065f+sad*.1f+surprise*.13f,dt)
        backArm.advance(sin(time*(3.1f+v*2.1f)+2.2f)*(.07f+v*.10f)-surprise*.17f,dt)
        star.advance(sin(time*2.6f+.9f)*.033f+happy*.045f-surprise*.04f,dt)
        gazeX.advance(if(study>.3f)sin(time*2.5f)*.55f else sin(time*.81f)*.65f+run*.7f,dt)
        gazeY.advance(if(study>.3f)RigConfig.STUDY_GAZE_DOWN else sin(time*.61f+.9f)*.45f+sad*.55f,dt)
        for(i in tail.indices) {
            val previous=if(i==0)bodyAngle else tail[i-1]
            val wave=sin(time*(3.3f+v*1.8f)-i*.48f)*(RigConfig.TAIL_AMPLITUDE+v*RigConfig.RUN_TAIL_AMPLITUDE)*(if(i==0).55f else 1f)
            tail[i].advance(wave+sin(time*1.57f-i*.72f)*.005f-previous.v*.017f,dt)
        }
        for(i in wisps.indices)wisps[i].advance(sin(time*(3.8f+i*.54f+v)-i*1.9f)*(.022f+v*.027f)-tail[i].v*.018f,dt)
        for(p in sparks)if(p.life>0f){p.life-=dt;p.x+=p.vx*dt;p.y+=p.vy*dt;p.vy+=sin(time*3f+p.phase)*8f*dt}
        updatePose()
        emission+=dt*(RigConfig.PARTICLE_IDLE_RATE+v*RigConfig.PARTICLE_SPEED_RATE)
        while(emission>=1f) {
            emission-=1f;val p=sparks.firstOrNull { it.life<=0f }?:break
            project(pose("estela_07"),70f+random.nextFloat()*70f,230f+random.nextFloat()*35f)
            p.x=poseX;p.y=poseY;p.vx=-(22f+v*70f)*(.65f+random.nextFloat()*.6f);p.vy=(random.nextFloat()-.5f)*20f
            p.life=.55f+random.nextFloat()*.65f;p.phase=random.nextFloat()*6.28f;p.size=1.2f+random.nextFloat()*1.6f;p.length=1f+v*2.1f;p.type=random.nextInt(3)+1
        }
    }
    // Transformaciones afines encadenadas; los arrays se reutilizan cada fotograma.
    private fun transform(out: FloatArray,p: FloatArray,x: Float,y: Float,angle: Float=0f,sx: Float=1f,sy: Float=1f,dx: Float=0f,dy: Float=0f) {
        val c=cos(angle);val s=sin(angle);val a=c*sx;val b=s*sx;val cc=-s*sy;val d=c*sy
        val tx=x+dx-a*x-cc*y;val ty=y+dy-b*x-d*y
        val p0=p[0];val p1=p[1];val p2=p[2];val p3=p[3];val p4=p[4];val p5=p[5]
        out[0]=p0*a+p2*b;out[1]=p1*a+p3*b;out[2]=p0*cc+p2*d;out[3]=p1*cc+p3*d;out[4]=p0*tx+p2*ty+p4;out[5]=p1*tx+p3*ty+p5
    }
    private fun project(m: FloatArray,x: Float,y: Float){poseX=m[0]*x+m[2]*y+m[4];poseY=m[1]*x+m[3]*y+m[5]}
    private fun updatePose() {
        val amount=if(reduced)0f else 1f;val t=if(reduced)0f else time;val v=if(reduced)0f else max(0f,speed.x)
        val study=e(6);val sad=e(3);val surprise=e(4)
        val breath=sin(t*2.35f)*.005f*amount;val squash=(bodyY.v*.00045f).coerceIn(-.022f,.022f)*amount
        val shake=if(state==EstadoMascota.SORPRENDIDA)sin(age*35f)*exp(-age*7f)*2.3f*amount else 0f
        val body=pose("cuerpo");transform(body,identity,385f,216f,bodyAngle.x*amount,1f+breath+squash+v*.012f,1f-breath-squash-v*.008f,shake,bodyY.x*amount)
        val head=pose("cabeza");transform(head,body,385f,207f,headAngle.x*amount,dy=headY.x*amount)
        for(i in tail.indices){val name=tailNames[i];val p=part(name);transform(pose(name),if(i==0)body else pose(tailNames[i-1]),p.pivotX,p.pivotY,tail[i].x*amount)}
        for(i in wisps.indices){val p=part(wispNames[i]);transform(pose(wispNames[i]),pose(wispParents[i]),p.pivotX,p.pivotY,wisps[i].x*amount)}
        transform(pose("bracito"),head,344f,211f,arm.x*amount*(1f-study)-study*.48f,1f-study*.24f,1f-study*.16f,sin(t*3.1f)*.25f*amount+study*12f,study*15f)
        transform(pose("bracito_trasero"),body,483f,149f,backArm.x*amount)
        transform(pose("libro"),body,407f,245f,sin(t*2.1f+.5f)*.014f*amount,dy=sin(t*2.8f+.4f)*.7f*amount)
        transform(pose("mano_estudio_derecha"),head,312f,216f,RigConfig.STUDY_HAND_ANGLE+backArm.x*.12f*amount,RigConfig.STUDY_HAND_SCALE_X,RigConfig.STUDY_HAND_SCALE_Y,RigConfig.STUDY_HAND_OFFSET_X,RigConfig.STUDY_HAND_OFFSET_Y+sin(t*2.8f+.4f)*.7f*amount)
        val pulse=1f+(sin(t*4.3f)*.028f+surprise*.09f)*amount
        transform(pose("estrella"),head,393f,96f,star.x*amount,pulse,pulse)
        for(i in 0..1){val side=if(i==0)"izquierdo" else "derecho";val p=part("ojo_${side}_abierto");transform(pose("ojo_${side}_abierto"),head,p.pivotX,p.pivotY,sy=1f+surprise*.08f-sad*.13f,sx=1f+surprise*.035f)}
    }
    private fun skin(x: Float,y: Float) {
        var i=0;while(i<7&&x<cuts[i+1])i++
        project(pose(tailNames[i]),x,y);var px=poseX;var py=poseY
        for(j in 1..7)if(abs(x-cuts[j])<=18f){
            val weight=smooth((x-cuts[j]+18f)/36f);project(pose(tailNames[j]),x,y);val lx=poseX;val ly=poseY
            project(pose(tailNames[j-1]),x,y);px=lx*(1f-weight)+poseX*weight;py=ly*(1f-weight)+poseY*weight;break
        }
        for(j in 0..2){
            val weight=when(j){0->exp(-(((x-265f)/108f).pow(2)+((y-24f)/34f).pow(2)))*smooth((390f-x)/130f);1->exp(-(((x-220f)/83f).pow(2)+((y-63f)/29f).pow(2)))*smooth((326f-x)/100f);else->exp(-(((x-210f)/67f).pow(2)+((y-263f)/26f).pow(2)))*smooth((270f-x)/75f)}
            if(weight<.001f)continue
            project(pose(wispNames[j]),x,y);val wx=poseX;val wy=poseY;project(pose(wispParents[j]),x,y);px+=(wx-poseX)*weight;py+=(wy-poseY)*weight
        }
        poseX=px;poseY=py
    }
    private fun concat(canvas: Canvas,m: FloatArray) {
        matrixValues[0]=m[0];matrixValues[1]=m[2];matrixValues[2]=m[4];matrixValues[3]=m[1];matrixValues[4]=m[3];matrixValues[5]=m[5]
        androidMatrix.setValues(matrixValues);canvas.concat(androidMatrix)
    }
    private fun drawPart(canvas: Canvas,p: RigPart,m: FloatArray,alpha: Float=1f) {
        if(alpha<.002f)return
        canvas.save();concat(canvas,m);paint.alpha=(alpha.coerceIn(0f,1f)*255).roundToInt();canvas.drawBitmap(p.bitmap,p.x,p.y,paint);canvas.restore()
    }
    private fun layer(canvas: Canvas,name: String,m: FloatArray=pose("cabeza"),alpha: Float=1f)=drawPart(canvas,part(name),m,alpha)
    private fun readingEye(canvas: Canvas,index: Int,m: FloatArray,alpha: Float) {
        if(alpha<.002f)return
        // Composición en GPU con bitmaps inmutables: evita reescribir y subir
        // una textura mutable por ojo en cada frame, que puede bloquear el render.
        val eye=readingEyes[index];canvas.save();concat(canvas,m)
        eyeLayerPaint.alpha=(alpha.coerceIn(0f,1f)*255).roundToInt();canvas.saveLayer(eye.bounds,eyeLayerPaint)
        eyePaint.alpha=255;eyePaint.xfermode=null;canvas.drawBitmap(eye.sclera.bitmap,eye.iris.x,eye.iris.y,eyePaint)
        val dx=gazeX.x*(if(index==0)1f else .7f)+if(index==0)RigConfig.STUDY_NEAR_INWARD else -RigConfig.STUDY_FAR_INWARD
        val px=eye.iris.x+eye.iris.pivotX;val py=eye.iris.y+eye.iris.pivotY
        canvas.save();canvas.translate(px+dx,py+gazeY.x);canvas.scale(.85f,.82f);canvas.translate(-px,-py);canvas.drawBitmap(eye.iris.bitmap,eye.iris.x,eye.iris.y,eyePaint);canvas.restore()
        eyePaint.xfermode=maskMode;canvas.drawBitmap(eye.mask.bitmap,eye.iris.x,eye.iris.y,eyePaint);eyePaint.xfermode=null;canvas.restore();canvas.restore()
    }
    fun draw(canvas: Canvas) {
        val t=if(reduced)0f else time;val amount=if(reduced)0f else 1f;val study=e(6);val happy=e(1);val sad=e(3);val surprise=e(4);val sleep=e(7)
        val body=pose("cuerpo");val head=pose("cabeza");val v=if(reduced)0f else max(0f,speed.x)
        paint.xfermode=null
        if(!reduced)for(p in sparks)if(p.life>0f){
            val bitmap=part("chispa_morada_${p.type}").bitmap;canvas.save();canvas.translate(p.x,p.y);canvas.rotate(-10.3f);canvas.scale(p.size*.22f*p.length,p.size*.22f)
            paint.alpha=(min(1f,p.life*3f)*.68f*255).roundToInt();canvas.drawBitmap(bitmap,-bitmap.width/2f,-bitmap.height/2f,paint);canvas.restore()
        }
        val glow=.16f+(sin(t*2.4f)*.045f+.16f*v)*amount
        paint.xfermode=screen;layer(canvas,"glow_estela",pose(tailNames[0]),glow);paint.xfermode=null
        var at=0
        for(y in 0..RigConfig.MESH_ROWS)for(x in 0..RigConfig.MESH_COLUMNS){skin(x*RigConfig.WIDTH/RigConfig.MESH_COLUMNS,y*RigConfig.HEIGHT/RigConfig.MESH_ROWS);mesh[at++]=poseX;mesh[at++]=poseY}
        paint.alpha=255;canvas.drawBitmapMesh(part("estela_malla").bitmap,RigConfig.MESH_COLUMNS,RigConfig.MESH_ROWS,mesh,0,null,0,paint)
        layer(canvas,"bracito_trasero",pose("bracito_trasero"),1f-study);layer(canvas,"bracito_raiz",pose("bracito"),1f-study)
        layer(canvas,"respaldo_cuerpo",body,1f-study);layer(canvas,"cuerpo",body,1f-study);layer(canvas,"cabeza",head,1f-study)
        layer(canvas,"respaldo_estudio",body,study);layer(canvas,"cuerpo_estudio",body,study);layer(canvas,"cabeza_estudio",head,study)
        val cheek=part("mejilla_izquierda");transform(extraMatrix,head,cheek.pivotX,cheek.pivotY,sx=1f+happy*.04f,sy=1f+happy*.03f)
        layer(canvas,"mejilla_izquierda",extraMatrix,.73f+happy*.27f+surprise*.2f-sad*.2f);layer(canvas,"mejilla_derecha",head,.76f+happy*.24f+surprise*.2f-sad*.2f)
        layer(canvas,"estrella",pose("estrella"));paint.xfermode=screen;layer(canvas,"brillo_estrella",pose("estrella"),.28f+happy*.3f+surprise*.5f+sin(t*4.3f)*.15f);paint.xfermode=null
        for(i in 0..1){
            val side=if(i==0)"izquierdo" else "derecho";val feminine=if(i==0)"izquierda" else "derecha";val eye="ojo_${side}_abierto";val p=part(eye)
            var closed=0f
            if(!reduced)for(start in blinkTimes){val d=t%RigConfig.CYCLE_SECONDS-start-(if(i==0)0f else .018f);if(d>=0f&&d<.17f)closed=max(closed,sin(d/.17f*PI.toFloat()))}
            val joy=happy*smooth((age-.19f)/.15f)*(1f-smooth((age-.83f)/.2f))
            val open=(1f-joy)*(1f-smooth((closed-.75f)/.2f))*(1f-sleep)
            transform(eyeMatrix,pose(eye),p.pivotX,p.pivotY,sy=max(.08f,1f-closed*.94f))
            layer(canvas,eye,eyeMatrix,open*(1f-study))
            transform(pupilMatrix,eyeMatrix,p.pivotX,p.pivotY,dx=gazeX.x*(if(i==0)1f else .7f)+(if(i==0)RigConfig.STUDY_NEAR_INWARD else -RigConfig.STUDY_FAR_INWARD)*study,dy=gazeY.x)
            layer(canvas,"pupila_$feminine",pupilMatrix,open*(1f-study));transform(extraMatrix,pupilMatrix,p.pivotX,p.pivotY,dx=sin(t*1.9f)*.15f*amount)
            layer(canvas,"brillo_ojo_$side",extraMatrix,open*(1f-study));readingEye(canvas,i,eyeMatrix,open*study)
            layer(canvas,"ojo_${side}_feliz",head,joy*(1f-sleep));layer(canvas,"ojo_${side}_cerrado",head,max(sleep,(1f-joy)*smooth((closed-.65f)/.3f)));layer(canvas,"parpado_${side}_cansado",head,sad*.72f)
        }
        transform(extraMatrix,head,354f,114f,sad*-.15f+surprise*-.08f,dy=-surprise*2f+sad*.4f);layer(canvas,"ceja_izquierda",extraMatrix)
        transform(extraMatrix,head,453f,101f,sad*.12f,dy=-surprise*2f);layer(canvas,"ceja_derecha",extraMatrix,sad*.6f+surprise*.55f)
        layer(canvas,"boca_neutra",head,(e(0)+study+sleep).coerceIn(0f,1f));layer(canvas,"boca_feliz",head,(happy+e(5)).coerceIn(0f,1f));layer(canvas,"boca_triste",head,sad)
        transform(extraMatrix,head,425f,172f,sx=1f+sin(t*4f)*.025f*amount,sy=1f+sin(t*4f+.3f)*.05f*amount);layer(canvas,"boca_sorprendida",extraMatrix,surprise)
        val syllable=(sin(t*18f)+sin(t*10.7f+.5f)*.45f+1.45f)/2.9f;val mouth=if(syllable>.65f)"a" else if(syllable>.30f)"b" else "c"
        transform(extraMatrix,head,425f,172f,dy=sin(t*6.4f)*.45f*amount);layer(canvas,"boca_hablando_$mouth",extraMatrix,e(2))
        if(study>.002f){
            canvas.save();concat(canvas,pose("libro"));paint.alpha=(study*255).roundToInt();canvas.drawBitmap(part("libro_textura").bitmap,null,bookRect,paint)
            val phase=(t*.62f)%1f;val turn=smooth((phase-.12f)/.65f)
            if(!reduced&&phase>.12f&&phase<.77f){val swing=cos(turn*PI.toFloat());val height=sin(turn*PI.toFloat())*14f;page.reset();page.moveTo(410f,225f);page.cubicTo(410f+swing*24f,208f-height,410f+swing*52f,201f-height,410f+swing*77f,200f);page.quadTo(410f+swing*60f,209f,410f,225f);page.close();pagePaint.alpha=(study*255).roundToInt();pageStroke.alpha=pagePaint.alpha;canvas.drawPath(page,pagePaint);canvas.drawPath(page,pageStroke)}
            canvas.restore();layer(canvas,"mano_estudio_derecha",pose("mano_estudio_derecha"),study)
        }
        layer(canvas,"bracito",pose("bracito"));paint.xfermode=screen;layer(canvas,"glow_cuerpo",body,glow*.48f*(1f-study));paint.xfermode=null
    }
}

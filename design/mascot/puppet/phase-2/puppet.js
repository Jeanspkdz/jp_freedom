/* Tally: prueba independiente de fase 2. Sin dependencias ni integración en la app. */
(() => {
  'use strict';
  const C = Object.freeze({
    WIDTH: 1000, HEIGHT: 600, SCALE: 1.32, OFFSET_X: 143, OFFSET_Y: 64,
    STEP: 1 / 120, DURATION: 9.8, STATE_SECONDS: 1.4, MAX_PARTICLES: 90,
    TAIL_AMPLITUDE: .018, RUN_TAIL_AMPLITUDE: .026, HEAD_LAG: .045,
    ARM_AMPLITUDE: .075, RUN_ARM_AMPLITUDE: .10, GAZE_DISTANCE: 1.0,
    STUDY_GAZE_DOWN: 6, STUDY_GAZE_INWARD: 2.5, STUDY_FAR_GAZE_INWARD: 5, STUDY_HEAD_TILT: .065,
  });
  const STATES = ['REPOSO', 'FELIZ', 'HABLANDO', 'TRISTE', 'SORPRENDIDA', 'CORRIENDO', 'ESTUDIANDO'];
  const LABELS = ['Reposo', 'Feliz', 'Hablando', 'Triste', 'Sorprendida', 'Corriendo', 'Estudiando'];
  const canvas = document.querySelector('canvas'), ctx = canvas.getContext('2d', { alpha: false });
  const assets = new Map(), studyEyes=new Map(), meta = window.TALLY_ASSETS.manifest.layers;
  let tailTexture, tailMesh=[],tailSurface,gl,tailProgram,tailBuffer,tailVertices;
  const reducedQuery = matchMedia('(prefers-reduced-motion: reduce)');
  let reduced = reducedQuery.matches, background = '#10182b', automatic = true;
  let running = true, lastFrame = 0, accumulator = 0, simTime = 0, loopTime = 0;
  let current = 0, stateAge = 0, speedInput = 1, pointer = null, seed = 15291;
  let raf = 0;
  let bookImage;
  const performanceSamples = [], intervals = [], errors = [];
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const smooth = t => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
  const rand = () => { seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0; return seed / 4294967296; };
  const spring = (x = 0, frequency = 3.8, damping = .78) => ({ x, v: 0, frequency, damping });
  function advance(s, target, dt) {
    const w = s.frequency * Math.PI * 2;
    s.v += ((target - s.x) * w * w - 2 * s.damping * w * s.v) * dt;
    s.x += s.v * dt;
  }
  let bodyY, bodyAngle, headAngle, headY, arm, backArm, star, gazeX, gazeY, speed, tail, wisps, emotion;
  const particles = Array.from({ length: C.MAX_PARTICLES }, () => ({ life: 0 }));
  let emission = 0, emitted = 0, draws = 0;
  const pose = new Map();
  function reset() {
    simTime = 0; loopTime = 0; current = 0; stateAge = 0; accumulator = 0; seed = 15291;
    bodyY = spring(0, 3.2); bodyAngle = spring(0, 2.5); headAngle = spring(0, 2.15);
    headY = spring(0, 2.7); arm = spring(0, 3.5); backArm = spring(0, 3.1);
    star = spring(0, 2.9); gazeX = spring(0, 3.7); gazeY = spring(0, 3.4); speed = spring(0, 1.8, .9);
    tail = Array.from({ length: 8 }, (_, i) => spring(0, 3.8 - i * .23, .78));
    wisps = Array.from({ length: 3 }, (_, i) => spring(0, 3.3 - i * .34));
    emotion = STATES.map((_, i) => spring(i === 0 ? 1 : 0, 3.1, .92));
    for (const p of particles) p.life = 0;
    emission = 0; emitted = 0;
  }
  reset();

  // Matrices afines en coordenadas del PNG original; cada pieza hereda su padre.
  const identity = () => [1, 0, 0, 1, 0, 0];
  function multiply(a, b) {
    return [a[0]*b[0]+a[2]*b[1],a[1]*b[0]+a[3]*b[1],a[0]*b[2]+a[2]*b[3],a[1]*b[2]+a[3]*b[3],a[0]*b[4]+a[2]*b[5]+a[4],a[1]*b[4]+a[3]*b[5]+a[5]];
  }
  function transform(parent, pivot, angle = 0, sx = 1, sy = 1, dx = 0, dy = 0) {
    const c = Math.cos(angle), s = Math.sin(angle), [x, y] = pivot;
    return multiply(parent, [c*sx,s*sx,-s*sy,c*sy,x+dx-c*sx*x+s*sy*y,y+dy-s*sx*x-c*sy*y]);
  }
  const point = (m, x, y) => [m[0]*x+m[2]*y+m[4],m[1]*x+m[3]*y+m[5]];
  const tailName=i=>i===0?'estela_01_base':i===7?'estela_08_punta':`estela_0${i+1}`;
  // Skinning sólo de la estela: cada vértice mezcla las dos articulaciones
  // vecinas. Las piezas conservan pivote y física propios, sin costuras abiertas.
  function skinVertex(x,y){
    const cuts=window.TALLY_ASSETS.manifest.tailCutsX;
    let index=0;while(index<7&&x<cuts[index+1])index++;
    for(let joint=1;joint<8;joint++){
      const distance=x-cuts[joint];if(Math.abs(distance)>18)continue;
      const w=smooth((distance+18)/36),left=point(pose.get(tailName(joint)),x,y),right=point(pose.get(tailName(joint-1)),x,y);
      return addWispMotion([left[0]*(1-w)+right[0]*w,left[1]*(1-w)+right[1]*w],x,y);
    }
    return addWispMotion(point(pose.get(tailName(index)),x,y),x,y);
  }
  function addWispMotion(p,x,y){
    // Tres huesos adicionales para los mechones. Su influencia se desvanece
    // hacia la raíz, evitando una grieta entre la llama y la estela principal.
    const influences=[
      Math.exp(-(((x-265)/108)**2+((y-24)/34)**2))*smooth((390-x)/130),
      Math.exp(-(((x-220)/83)**2+((y-63)/29)**2))*smooth((326-x)/100),
      Math.exp(-(((x-210)/67)**2+((y-263)/26)**2))*smooth((270-x)/75),
    ];
    ['mechon_superior','mechon_medio','mechon_inferior'].forEach((name,i)=>{
      if(influences[i]<.001)return;
      const moved=point(pose.get(name),x,y),base=point(pose.get(meta[`${name}.png`].parent),x,y);
      p[0]+=(moved[0]-base[0])*influences[i];p[1]+=(moved[1]-base[1])*influences[i];
    });return p;
  }
  function drawTail(){
    let offset=0;
    for(const cell of tailMesh){
      const [x,y,w,h]=cell;
      for(const [sx,sy]of [[x,y],[x+w,y],[x,y+h],[x+w,y+h],[x,y+h],[x+w,y]]){
        const p=skinVertex(sx,sy);tailVertices[offset++]=p[0];tailVertices[offset++]=p[1];tailVertices[offset++]=sx/525;tailVertices[offset++]=sy/336;
      }
    }
    gl.clear(gl.COLOR_BUFFER_BIT);gl.bindBuffer(gl.ARRAY_BUFFER,tailBuffer);gl.bufferSubData(gl.ARRAY_BUFFER,0,tailVertices);gl.drawArrays(gl.TRIANGLES,0,tailVertices.length/4);
    ctx.drawImage(tailSurface,-80,-60);
    draws++;
  }
  function prepareTailGPU(){
    // Una malla compartida evita grietas y acumulación de alfa en las uniones.
    // La composición final sigue en Canvas 2D; sólo esta superficie usa WebGL.
    gl=tailSurface.getContext('webgl',{alpha:true,premultipliedAlpha:true,antialias:false,preserveDrawingBuffer:true});
    if(!gl)throw new Error('Activa la aceleración gráfica del navegador para ver la estela articulada');
    const shader=(type,source)=>{const s=gl.createShader(type);gl.shaderSource(s,source);gl.compileShader(s);if(!gl.getShaderParameter(s,gl.COMPILE_STATUS))throw new Error(gl.getShaderInfoLog(s));return s;};
    tailProgram=gl.createProgram();
    gl.attachShader(tailProgram,shader(gl.VERTEX_SHADER,'attribute vec2 position; attribute vec2 uv; varying vec2 tex; void main(){vec2 p=(position+vec2(80.0,60.0))/vec2(700.0,480.0);gl_Position=vec4(p.x*2.0-1.0,1.0-p.y*2.0,0.0,1.0);tex=uv;}'));
    gl.attachShader(tailProgram,shader(gl.FRAGMENT_SHADER,'precision mediump float; varying vec2 tex; uniform sampler2D image; void main(){gl_FragColor=texture2D(image,tex);}'));
    gl.linkProgram(tailProgram);if(!gl.getProgramParameter(tailProgram,gl.LINK_STATUS))throw new Error(gl.getProgramInfoLog(tailProgram));gl.useProgram(tailProgram);
    tailVertices=new Float32Array(tailMesh.length*6*4);tailBuffer=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,tailBuffer);gl.bufferData(gl.ARRAY_BUFFER,tailVertices.byteLength,gl.DYNAMIC_DRAW);
    for(const [name,start]of [['position',0],['uv',8]]){const at=gl.getAttribLocation(tailProgram,name);gl.enableVertexAttribArray(at);gl.vertexAttribPointer(at,2,gl.FLOAT,false,16,start);}
    gl.bindTexture(gl.TEXTURE_2D,gl.createTexture());gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,tailTexture);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);gl.clearColor(0,0,0,0);gl.viewport(0,0,700,480);
  }
  function setState(value, manual = true) {
    const next = typeof value === 'number' ? value : STATES.indexOf(value);
    if (next < 0 || next >= STATES.length) throw new Error('Estado desconocido');
    if (manual) automatic = false;
    if (next !== current) { current = next; stateAge = 0; }
    if(manual&&!running){for(let i=0;i<36;i++)step(C.STEP);draw();updateTimeline();}
    syncControls();
  }
  function step(dt) {
    simTime += dt;
    if (automatic) {
      loopTime += dt;
      if (loopTime >= C.DURATION) loopTime -= C.DURATION;
      const next = Math.min(STATES.length-1, Math.floor((loopTime + 1e-7) / C.STATE_SECONDS));
      if (next !== current) setState(next, false);
    }
    stateAge += dt;
    emotion.forEach((s, i) => advance(s, i === current ? 1 : 0, dt));
    const happy = emotion[1].x, talk = emotion[2].x, sad = emotion[3].x;
    const surprised = emotion[4].x, run = emotion[5].x;
    const study=emotion[6].x;
    const amount = reduced ? .16 : 1;
    const local = stateAge;
    // Anticipación comprimida, salto y asentamiento; el resorte conserva el seguimiento.
    let reaction = 0;
    if (current === 1) reaction = local < .16 ? 5 * Math.sin(local / .16 * Math.PI) : -23 * Math.sin(clamp((local-.16)/.65,0,1)*Math.PI);
    if (current === 4) reaction = local < .11 ? 3 * Math.sin(local/.11*Math.PI) : -10 * Math.exp(-Math.max(0,local-.11)*6);
    advance(speed, current === 5 ? speedInput * smooth(local/.7) : 0, dt);
    const velocity = Math.max(0, speed.x);
    const bob = Math.sin(simTime*2.7)*3.1 + Math.sin(simTime*1.13+.6)*1.2;
    advance(bodyY, amount*(bob + reaction + sad*9 + run*Math.sin(simTime*8.3)*2), dt);
    advance(bodyAngle, amount*(Math.sin(simTime*2.1)*.014 - velocity*.055 + sad*.025 + surprised*.018), dt);
    advance(headAngle, amount*(Math.sin((simTime-C.HEAD_LAG)*2.8)*.010 - bodyAngle.v*.014 + talk*Math.sin(simTime*7.1)*.008 + sad*.025+study*(C.STUDY_HEAD_TILT+Math.sin(simTime*2.1)*.009)), dt);
    advance(headY, amount*(Math.sin((simTime-.12)*2.7)*.65-bodyY.v*.012+sad*.8), dt);
    advance(arm, amount*(Math.sin(simTime*(3.4+velocity*2.4)+.7)*(C.ARM_AMPLITUDE+velocity*C.RUN_ARM_AMPLITUDE) - happy*.065 + sad*.1 + surprised*.13), dt);
    advance(backArm, amount*(Math.sin(simTime*(3.1+velocity*2.1)+2.2)*(.07+velocity*.10) - surprised*.17), dt);
    advance(star, amount*(Math.sin(simTime*2.6+.9)*.033+happy*.045-surprised*.04), dt);
    const gaze = study>.3?[Math.sin(simTime*2.5)*.55,C.STUDY_GAZE_DOWN]:pointer ?? [Math.sin(simTime*.81)*.65+run*.7,Math.sin(simTime*.61+.9)*.45+sad*.55];
    advance(gazeX, gaze[0]*C.GAZE_DISTANCE, dt); advance(gazeY, gaze[1]*C.GAZE_DISTANCE, dt);
    // Ondas con retraso progresivo + reacción a la aceleración de la pieza anterior.
    tail.forEach((s, i) => {
      const previous = i ? tail[i-1] : bodyAngle;
      const phase = simTime*(3.3+velocity*1.8)-i*.48;
      const wave = Math.sin(phase)*(C.TAIL_AMPLITUDE+velocity*C.RUN_TAIL_AMPLITUDE)*(i ? 1 : .55);
      const secondary = Math.sin(simTime*1.57-i*.72)*.005;
      advance(s, amount*(wave+secondary-previous.v*.017), dt);
    });
    wisps.forEach((s,i) => advance(s,amount*(Math.sin(simTime*(3.8+i*.54+velocity)-i*1.9)*(.022+velocity*.027)-tail[i].v*.018),dt));
    for (const p of particles) {
      if (p.life <= 0) continue;
      p.life -= dt; p.x += p.vx*dt; p.y += p.vy*dt;
      p.vy += Math.sin(simTime*3+p.phase)*8*dt;
    }
    emission += dt*(reduced ? 1 : 5+velocity*37);
    updatePose();
    while (emission >= 1) {
      emission--;
      const p = particles.find(p => p.life <= 0); if (!p) break;
      const m = pose.get('estela_07');
      const origin = point(m, 70+rand()*70, 230+rand()*35);
      Object.assign(p,{x:origin[0],y:origin[1],vx:-(22+velocity*70)*( .65+rand()*.6),vy:(rand()-.5)*20,
        life:.55+rand()*.65,maxLife:1.2,phase:rand()*6.28,size:1.2+rand()*1.6,length:1+velocity*2.1,type:Math.floor(rand()*3)+1});
      emitted++;
    }
  }
  function updatePose() {
    const t=simTime,a=reduced?.16:1,v=Math.max(0,speed.x),sad=emotion[3].x,surprise=emotion[4].x,study=clamp(emotion[6].x,0,1);
    const breath = Math.sin(t*2.35)*.005*a;
    const squash = clamp(bodyY.v*.00045,-.022,.022)*a;
    const shake=current===4?Math.sin(stateAge*35)*Math.exp(-stateAge*7)*2.3*a:0;
    const body=transform(identity(),[385,216],bodyAngle.x,1+breath+squash+v*.012,1-breath-squash-v*.008,shake,bodyY.x);
    pose.set('cuerpo',body);
    pose.set('cabeza',transform(body,[385,207],headAngle.x,1,1,0,headY.x));
    for (let i=0;i<8;i++) {
      const name=i===0?'estela_01_base':i===7?'estela_08_punta':`estela_0${i+1}`;
      const parent=i===0?body:pose.get(i===1?'estela_01_base':`estela_0${i}`);
      pose.set(name,transform(parent,meta[`${name}.png`].pivot,tail[i].x));
    }
    ['mechon_superior','mechon_medio','mechon_inferior'].forEach((name,i)=>pose.set(name,transform(pose.get(meta[`${name}.png`].parent),meta[`${name}.png`].pivot,wisps[i].x)));
    const head=pose.get('cabeza');
    pose.set('bracito',transform(head,[344,211],arm.x*(1-study)-study*.48,1-study*.24,1-study*.16,Math.sin(t*3.1)*.25*a+study*12,study*15));
    pose.set('bracito_raiz',pose.get('bracito'));
    pose.set('bracito_trasero',transform(body,[483,149],backArm.x));
    pose.set('libro',transform(body,[407,245],Math.sin(t*2.1+.5)*.014*a,1,1,0,Math.sin(t*2.8+.4)*.7*a));
    pose.set('mano_estudio_derecha',transform(head,[312,216],.55+backArm.x*.12,.60,.72,174,8+Math.sin(t*2.8+.4)*.7*a));
    const pulse=1+(Math.sin(t*4.3)*.028+surprise*.09)*a;
    pose.set('estrella',transform(head,[393,96],star.x,pulse,pulse));
    for (const side of ['izquierdo','derecho']) {
      const p=side==='izquierdo'?[372,153]:[453,129];
      pose.set(`ojo_${side}_abierto`,transform(head,p,0,1+surprise*.035,1+surprise*.08-sad*.13));
      pose.set(`pupila_${side==='izquierdo'?'izquierda':'derecha'}`,transform(pose.get(`ojo_${side}_abierto`),p,0,1,1,gazeX.x*(side==='izquierdo'?1:.7)+(side==='izquierdo'?C.STUDY_GAZE_INWARD:-C.STUDY_FAR_GAZE_INWARD)*study,gazeY.x));
    }
  }
  // Los bitmaps se recortan una sola vez al cargar; no hay filtros ni recortes por fotograma.
  function layer(name, matrix = pose.get('cabeza'), alpha = 1, extra = null) {
    if (alpha < .002) return;
    const a=assets.get(name); if (!a) throw new Error(`Falta la pieza ${name}`);
    let m=matrix;if(extra)m=transform(matrix,extra.pivot??meta[`${name}.png`].pivot,extra.angle??0,extra.sx??1,extra.sy??1,extra.dx??0,extra.dy??0);
    ctx.save();ctx.transform(...m);ctx.globalAlpha=clamp(alpha,0,1);ctx.drawImage(a.image,a.x,a.y);ctx.restore();draws++;
  }
  function readingEye(side,matrix,alpha){
    if(alpha<.002)return;
    const eye=studyEyes.get(side),g=eye.surface.getContext('2d');
    g.setTransform(1,0,0,1,0,0);g.globalCompositeOperation='source-over';g.clearRect(0,0,eye.surface.width,eye.surface.height);g.drawImage(eye.sclera,0,0);
    // Iris original más bajo dentro de su misma silueta. La franja superior
    // clara permite leer la dirección de la mirada, sin mover sólo el reflejo.
    const dx=gazeX.x*(side==='izquierdo'?1:.7)+(side==='izquierdo'?C.STUDY_GAZE_INWARD:-C.STUDY_FAR_GAZE_INWARD);
    g.save();g.translate(eye.pivot[0]+dx,eye.pivot[1]+gazeY.x);g.scale(.85,.82);g.translate(-eye.pivot[0],-eye.pivot[1]);g.drawImage(eye.iris,0,0);g.restore();
    g.globalCompositeOperation='destination-in';g.drawImage(eye.mask,0,0);g.globalCompositeOperation='source-over';
    layer(`ojo_lectura_${side}`,matrix,alpha);
  }
  function draw() {
    const started=performance.now();draws=0;updatePose();
    ctx.setTransform(1,0,0,1,0,0);ctx.globalAlpha=1;ctx.globalCompositeOperation='source-over';
    ctx.fillStyle=background;ctx.fillRect(0,0,C.WIDTH,C.HEIGHT);
    ctx.save();ctx.translate(C.OFFSET_X,C.OFFSET_Y);ctx.scale(C.SCALE,C.SCALE);
    const t=simTime,amount=reduced?.16:1,happy=clamp(emotion[1].x,0,1),talk=clamp(emotion[2].x,0,1),sad=clamp(emotion[3].x,0,1),surprise=clamp(emotion[4].x,0,1),run=clamp(emotion[5].x,0,1);
    // Partículas detrás del personaje; emisión y longitud dependen de velocidad.
    for(const p of particles)if(p.life>0){
      const opacity=Math.min(1,p.life*3)*.68,asset=assets.get(`chispa_morada_${p.type}`);
      ctx.save();ctx.translate(p.x,p.y);ctx.rotate(-.18);ctx.scale(p.size*.22*p.length,p.size*.22);
      ctx.globalAlpha=opacity;ctx.drawImage(asset.image,-asset.image.width/2,-asset.image.height/2);ctx.restore();draws++;
    }
    const glow=.16+(Math.sin(t*2.4)*.045+.16*Math.max(0,speed.x))*amount;
    ctx.save();ctx.globalCompositeOperation='screen';layer('glow_estela',pose.get('estela_01_base'),glow);ctx.restore();
    drawTail();
    const study=clamp(emotion[6].x,0,1);
    layer('bracito_trasero',pose.get('bracito_trasero'),1-study);layer('bracito_raiz',pose.get('bracito_raiz'),1-study);
    layer('respaldo_cuerpo',pose.get('cuerpo'),1-study);
    layer('cuerpo',pose.get('cuerpo'),1-study);layer('cabeza',pose.get('cabeza'),1-study);
    layer('respaldo_estudio',pose.get('cuerpo'),study);layer('cuerpo_estudio',pose.get('cuerpo'),study);layer('cabeza_estudio',pose.get('cabeza'),study);
    const head=pose.get('cabeza');
    layer('mejilla_izquierda',head,.73+happy*.27+surprise*.2-sad*.2,{sx:1+happy*.04,sy:1+happy*.03});
    layer('mejilla_derecha',head,.76+happy*.24+surprise*.2-sad*.2);
    layer('estrella',pose.get('estrella'));
    ctx.save();ctx.globalCompositeOperation='screen';layer('brillo_estrella',pose.get('estrella'),.28+happy*.3+surprise*.5+Math.sin(t*4.3)*.15);ctx.restore();
    // Parpadeo no periódico a la vez que el habla; cada ojo tiene un pequeño desfase.
    const blinkAt=[.78,3.82,6.26,8.92];
    const blink=(side)=>{
      let closure=0;const cycle=t%C.DURATION,offset=side==='izquierdo'?0:.018;
      for(const at of blinkAt){const d=cycle-at-offset;if(d>=0&&d<.17)closure=Math.max(closure,Math.sin(d/.17*Math.PI));}
      return closure;
    };
    for(const side of ['izquierdo','derecho']){
      const fem=side==='izquierdo'?'izquierda':'derecha',eye=`ojo_${side}_abierto`,p=meta[`${eye}.png`].pivot;
      const closed=blink(side),joy=happy*smooth((stateAge-.19)/.15)*(1-smooth((stateAge-.83)/.2));
      const openAlpha=(1-joy)*(1-smooth((closed-.75)/.2));
      const eyeM=transform(pose.get(eye),p,0,1,Math.max(.08,1-closed*.94));
      layer(eye,eyeM,openAlpha*(1-study));
      const pupilM=transform(eyeM,p,0,1,1,gazeX.x*(side==='izquierdo'?1:.7)+(side==='izquierdo'?C.STUDY_GAZE_INWARD:-C.STUDY_FAR_GAZE_INWARD)*study,gazeY.x);
      layer(`pupila_${fem}`,pupilM,openAlpha*(1-study));
      layer(`brillo_ojo_${side}`,transform(pupilM,p,0,1,1,Math.sin(t*1.9)*.15*amount,0),openAlpha*(1-study));
      readingEye(side,eyeM,openAlpha*study);
      layer(`ojo_${side}_feliz`,head,joy);
      layer(`ojo_${side}_cerrado`,head,(1-joy)*smooth((closed-.65)/.3));
      layer(`parpado_${side}_cansado`,head,sad*.72);
    }
    layer('ceja_izquierda',head,1,{angle:sad*-.15+surprise*-.08,dy:-surprise*2+sad*.4});
    layer('ceja_derecha',head,sad*.6+surprise*.55,{angle:sad*.12,dy:-surprise*2});
    // Transiciones con pesos de resorte; el habla elige tres dibujos independientes.
    const rest=clamp(emotion[0].x,0,1),neutral=clamp(rest+study,0,1);
    layer('boca_neutra',head,neutral);
    layer('boca_feliz',head,clamp(happy+run,0,1));
    layer('boca_triste',head,sad);
    layer('boca_sorprendida',head,surprise,{sx:1+Math.sin(t*4)*.025*amount,sy:1+Math.sin(t*4+.3)*.05*amount});
    const syllable=(Math.sin(t*18)+Math.sin(t*10.7+.5)*.45+1.45)/2.9;
    const mouth=syllable>.65?'a':syllable>.30?'b':'c';
    layer(`boca_hablando_${mouth}`,head,talk,{dy:Math.sin(t*6.4)*.45*amount});
    // El libro se mueve con el cuerpo; los brazos quedan por delante para
    // sostenerlo. Una hoja curva cruza el pliegue en su propio ritmo.
    if(study>.002){
      ctx.save();ctx.transform(...pose.get('libro'));ctx.globalAlpha=study;
      ctx.drawImage(bookImage,318,183,184,123);
      const phase=(t*.62)%1,turn=smooth(clamp((phase-.12)/.65,0,1));
      if(phase>.12&&phase<.77){
        const swing=Math.cos(turn*Math.PI),height=Math.sin(turn*Math.PI)*(reduced?2:14);
        ctx.fillStyle='#fff4e0';ctx.strokeStyle='#ffd08d';ctx.lineWidth=.6;
        ctx.beginPath();ctx.moveTo(410,225);ctx.bezierCurveTo(410+swing*24,208-height,410+swing*52,201-height,410+swing*77,200);ctx.quadraticCurveTo(410+swing*60,209,410,225);ctx.fill();ctx.stroke();
      }
      ctx.restore();
      layer('mano_estudio_derecha',pose.get('mano_estudio_derecha'),study);
    }
    layer('bracito',pose.get('bracito'));
    ctx.save();ctx.globalCompositeOperation='screen';layer('glow_cuerpo',pose.get('cuerpo'),glow*.48*(1-study));ctx.restore();
    // Reacciones breves: destellos sobre la estrella, sin cubrir la cara.
    if((happy>.3||surprise>.3)&&stateAge<1.2){
      const strength=Math.sin(clamp(stateAge/1.2,0,1)*Math.PI)*(happy+surprise)*amount;
      for(let i=0;i<3;i++){
        const angle=-1.9+i*.6,center=point(head,405,65);
        ctx.save();ctx.translate(center[0]+Math.cos(angle)*(24+stateAge*10),center[1]+Math.sin(angle)*(22+stateAge*9));ctx.rotate(angle+Math.PI/2);
        ctx.globalAlpha=strength*.8;ctx.strokeStyle='#ffd08d';ctx.lineWidth=3;ctx.lineCap='round';ctx.beginPath();ctx.moveTo(0,-3);ctx.lineTo(0,3);ctx.stroke();ctx.restore();
      }
    }
    ctx.restore();
    ctx.fillStyle=background==='#fff4e0'?'#402d55':'#e5d6ff';ctx.font='500 22px system-ui';ctx.fillText(LABELS[current],64,548);
    ctx.font='14px system-ui';ctx.fillStyle=background==='#fff4e0'?'#63578a':'#b4bed8';
    ctx.fillText(current===5?`Velocidad ${speedInput.toFixed(1)}×`:'Tally · muestra de movimiento',64,574);
    // Marcas discretas de posición dentro de la secuencia exportada.
    for(let i=0;i<STATES.length;i++){ctx.fillStyle=i===current?'#c9b5ff':background==='#fff4e0'?'#c2b4d4':'#34415d';ctx.beginPath();ctx.arc(850+i*14,553,i===current?3:2,0,Math.PI*2);ctx.fill();}
    performanceSamples.push(performance.now()-started);if(performanceSamples.length>1800)performanceSamples.shift();
  }
  function frame(now) {
    if(!running||document.hidden){lastFrame=now;raf=requestAnimationFrame(frame);return;}
    const delta=lastFrame?Math.min((now-lastFrame)/1000,.08):0;lastFrame=now;
    if(delta>0){intervals.push(delta*1000);if(intervals.length>1800)intervals.shift();}
    accumulator+=delta;while(accumulator>=C.STEP){step(C.STEP);accumulator-=C.STEP;}
    draw();updateTimeline();raf=requestAnimationFrame(frame);
  }
  function syncControls(){
    document.querySelectorAll('[data-state]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.state===STATES[current])));
    const auto=document.querySelector('#sequence');if(auto)auto.setAttribute('aria-pressed',String(automatic));
  }
  function updateTimeline(){
    const label=document.querySelector('#state-name');if(label)label.textContent=LABELS[current];
    const time=document.querySelector('#time');if(time)time.textContent=`${loopTime.toFixed(1)} / ${C.DURATION} s`;
    syncControls();
  }
  function seek(seconds){
    const saved=automatic;automatic=true;reset();
    const steps=Math.round(clamp(seconds,0,C.DURATION-.001)/C.STEP);
    for(let i=0;i<steps;i++)step(C.STEP);
    automatic=saved;draw();updateTimeline();
  }
  function metrics(){
    const stats=values=>{const a=values.slice().sort((x,y)=>x-y);return {samples:a.length,mean:a.reduce((s,x)=>s+x,0)/Math.max(a.length,1),p95:a[Math.floor(a.length*.95)]??0,max:a.at(-1)??0};};
    return {renderMs:stats(performanceSamples),frameIntervalMs:stats(intervals),drawCalls:draws,activeParticles:particles.filter(p=>p.life>0).length,emittedParticles:emitted,reducedMotion:reduced,state:STATES[current],time:simTime,pose:Object.fromEntries(pose),tailRenderer:'webgl',tailMeshCells:tailMesh.length,gpuError:gl?.getError(),errors};
  }
  const ready=Promise.all(Object.entries(window.TALLY_ASSETS.images).map(async([name,src])=>{
    const image=new Image();image.src=src;await image.decode();const bounds=meta[`${name}.png`].bounds;
    const [x,y,x1,y1]=bounds,off=document.createElement('canvas');off.width=x1-x;off.height=y1-y;
    off.getContext('2d').drawImage(image,x,y,x1-x,y1-y,0,0,off.width,off.height);
    assets.set(name,{image:off,x,y});
  })).then(async()=>{
    for(const side of ['izquierdo','derecho']){
      const fem=side==='izquierdo'?'izquierda':'derecha',original=assets.get(`ojo_${side}_abierto`);
      const make=()=>Object.assign(document.createElement('canvas'),{width:original.image.width,height:original.image.height});
      const iris=make(),ig=iris.getContext('2d');
      for(const name of [`ojo_${side}_abierto`,`pupila_${fem}`,`brillo_ojo_${side}`]){const a=assets.get(name);ig.drawImage(a.image,a.x-original.x,a.y-original.y);}
      // Máscara del contorno oscuro real, sin incluir el halo de piel del recorte.
      const w=iris.width,h=iris.height,pixels=ig.getImageData(0,0,w,h).data,core=new Uint8Array(w*h),outside=new Uint8Array(w*h),queue=[];
      for(let i=0;i<core.length;i++)core[i]=pixels[i*4+3]>128&&pixels[i*4]<190&&pixels[i*4+1]<150?1:0;
      const enqueue=i=>{if(!core[i]&&!outside[i]){outside[i]=1;queue.push(i);}};
      for(let x=0;x<w;x++){enqueue(x);enqueue((h-1)*w+x);}for(let y=0;y<h;y++){enqueue(y*w);enqueue(y*w+w-1);}
      for(let at=0;at<queue.length;at++){const i=queue[at],x=i%w,y=Math.floor(i/w);if(x)enqueue(i-1);if(x<w-1)enqueue(i+1);if(y)enqueue(i-w);if(y<h-1)enqueue(i+w);}
      const mask=make(),mg=mask.getContext('2d'),shape=mg.createImageData(w,h);
      for(let i=0;i<core.length;i++)if(!outside[i])shape.data.set([255,255,255,255],i*4);
      mg.putImageData(shape,0,0);const soft=make(),softContext=soft.getContext('2d');softContext.filter='blur(.4px)';softContext.drawImage(mask,0,0);
      ig.globalCompositeOperation='destination-in';ig.drawImage(soft,0,0);ig.globalCompositeOperation='source-over';
      const sclera=make(),sg=sclera.getContext('2d');sg.drawImage(soft,0,0);sg.globalCompositeOperation='source-in';
      const color=sg.createLinearGradient(0,0,0,sclera.height);color.addColorStop(0,'#eadbfb');color.addColorStop(1,'#b49ad6');sg.fillStyle=color;sg.fillRect(0,0,sclera.width,sclera.height);
      const surface=make(),pivot=meta[`ojo_${side}_abierto.png`].pivot;
      studyEyes.set(side,{iris,sclera,surface,mask:soft,pivot:[pivot[0]-original.x,pivot[1]-original.y]});
      assets.set(`ojo_lectura_${side}`,{image:surface,x:original.x,y:original.y});
    }
    const bookSource=new Image();bookSource.src=window.TALLY_ASSETS.book;await bookSource.decode();
    bookImage=document.createElement('canvas');bookImage.width=368;bookImage.height=246;
    bookImage.getContext('2d').drawImage(bookSource,0,0,368,246);
    // Solapes de movimiento: se prolonga cada tira con textura vecina, conservando
    // los recortes aprobados. Sólo se prepara una vez; evita grietas al rotar.
    const expand=document.createElement('canvas');expand.width=525;expand.height=336;
    const eg=expand.getContext('2d');
    const hiddenTail=new Image();hiddenTail.src=window.TALLY_ASSETS.hiddenTail;await hiddenTail.decode();
    // La parte de estela tapada por el brazo no existe en el PNG original.
    // La placa oculta aprobada la prolonga antes de aplicar las articulaciones.
    const tailRoot=document.createElement('canvas');tailRoot.width=525;tailRoot.height=336;
    const tr=tailRoot.getContext('2d');tr.drawImage(hiddenTail,0,0,525,336);tr.globalCompositeOperation='destination-in';
    tr.save();tr.translate(280,224);tr.scale(1,.8);const rootFade=tr.createRadialGradient(0,0,37,0,0,50);rootFade.addColorStop(0,'white');rootFade.addColorStop(1,'transparent');tr.fillStyle=rootFade;tr.fillRect(-55,-55,110,110);tr.restore();eg.drawImage(tailRoot,0,0);
    eg.save();eg.clip(new Path2D('M 390 61 C 433 64 474 99 484 137 C 501 178 474 219 439 238 C 413 255 375 257 340 246 C 303 238 281 211 277 176 C 269 143 283 111 307 91 C 332 71 359 59 390 61 Z'));eg.drawImage(hiddenTail,0,0,525,336);eg.restore();
    const tailNames=Array.from({length:8},(_,i)=>i===0?'estela_01_base':i===7?'estela_08_punta':`estela_0${i+1}`);
    for(const name of tailNames.slice().reverse()){const a=assets.get(name);eg.drawImage(a.image,a.x,a.y);}
    // Reemplazar el borde residual con pintura continua y máscara suave,
    // sin un parche rectangular que quede expuesto al mover ambos brazos.
    eg.drawImage(tailRoot,0,0);
    for(const name of ['mechon_superior','mechon_medio','mechon_inferior']){const a=assets.get(name);eg.drawImage(a.image,a.x,a.y);}
    eg.clearRect(480,112,45,82);
    tailTexture=document.createElement('canvas');tailTexture.width=525;tailTexture.height=336;tailTexture.getContext('2d').drawImage(expand,0,0);
    tailSurface=document.createElement('canvas');tailSurface.width=700;tailSurface.height=480;
    const tailPixels=eg.getImageData(0,0,525,336).data;
    for(let y=0;y<336;y+=24)for(let x=0;x<525;x+=12){
      const w=Math.min(12,525-x),h=Math.min(24,336-y);let visible=false;
      for(let yy=y;yy<y+h&&!visible;yy++)for(let xx=x;xx<x+w;xx++)if(tailPixels[(yy*525+xx)*4+3]){visible=true;break;}
      if(visible)tailMesh.push([x,y,w,h]);
    }
    prepareTailGPU();
    // Piel completa detrás de la articulación superior, con margen interior en
    // las uniones. La cara y los brazos siguen siendo piezas independientes.
    for(const name of ['cuerpo','cabeza']){
      const a=assets.get(name),g=a.image.getContext('2d');g.clearRect(250-a.x,202-a.y,31,52);
    }
    eg.clearRect(0,0,525,336);
    for(const name of ['cuerpo','cabeza']){const a=assets.get(name);eg.drawImage(a.image,a.x,a.y);}
    const backing=document.createElement('canvas');backing.width=525;backing.height=336;
    const bg=backing.getContext('2d');
    for(const [dx,dy]of [[-1,0],[1,0],[0,-1],[0,1]])bg.drawImage(expand,dx,dy);
    bg.drawImage(expand,0,0);assets.set('respaldo_cuerpo',{image:backing,x:0,y:0});
    const cleanSkin=new Image();cleanSkin.src=window.TALLY_ASSETS.hiddenSkin;await cleanSkin.decode();
    const studySkin=document.createElement('canvas');studySkin.width=525;studySkin.height=336;
    const sg=studySkin.getContext('2d');sg.drawImage(expand,0,0);
    const skinPatch=(kind)=>{
      const p=document.createElement('canvas');p.width=525;p.height=336;const pg=p.getContext('2d');pg.drawImage(cleanSkin,0,0,525,336);pg.globalCompositeOperation='destination-in';
      if(kind==='arm'){pg.save();pg.translate(312,224);pg.scale(1,.7);const fade=pg.createRadialGradient(0,0,40,0,0,72);fade.addColorStop(0,'white');fade.addColorStop(1,'transparent');pg.fillStyle=fade;pg.fillRect(-80,-80,160,160);pg.restore();}
      else{const fade=pg.createLinearGradient(450,0,478,0);fade.addColorStop(0,'transparent');fade.addColorStop(1,'white');pg.fillStyle=fade;pg.fillRect(450,115,75,110);}
      sg.drawImage(p,0,0);
    };
    skinPatch('arm');skinPatch('rear');
    sg.globalCompositeOperation='destination-in';sg.fillStyle='white';sg.fill(new Path2D('M 390 61 C 433 64 474 99 484 137 C 501 178 474 219 439 238 C 413 255 375 257 340 246 C 303 238 281 211 277 176 C 269 143 283 111 307 91 C 332 71 359 59 390 61 Z'));
    const studyBacking=document.createElement('canvas');studyBacking.width=525;studyBacking.height=336;const sb=studyBacking.getContext('2d');
    for(const [dx,dy]of [[-2,0],[2,0],[0,-2],[0,2],[0,0]])sb.drawImage(studySkin,dx,dy);
    assets.set('respaldo_estudio',{image:studyBacking,x:0,y:0});
    for(const [name,y,h]of [['cuerpo_estudio',196,140],['cabeza_estudio',0,216]]){
      const p=document.createElement('canvas');p.width=525;p.height=336;p.getContext('2d').drawImage(studySkin,0,y,525,h,0,y,525,h);assets.set(name,{image:p,x:0,y:0});
    }
    // La raíz pertenece al brazo: se prolonga su pintura lavanda por detrás
    // de la cabeza, sin añadir una cuña de piel sobre el contorno de la cara.
    const originalRear=assets.get('bracito_trasero');
    // La mano que sujeta la tapa necesita una silueta completa. El brazo
    // trasero incluye una raíz oculta rectangular, que no debe quedar al frente.
    // Se refleja la aleta delantera original, conservando su pintura y borde suave.
    const frontHand=assets.get('bracito'),readingHand=document.createElement('canvas');
    readingHand.width=525;readingHand.height=336;const handContext=readingHand.getContext('2d');
    handContext.translate(624,0);handContext.scale(-1,1);handContext.drawImage(frontHand.image,frontHand.x,frontHand.y);
    assets.set('mano_estudio_derecha',{image:readingHand,x:0,y:0});
    const rearSource=document.createElement('canvas');rearSource.width=525;rearSource.height=336;
    rearSource.getContext('2d').drawImage(originalRear.image,originalRear.x,originalRear.y);
    const rearPixels=rearSource.getContext('2d').getImageData(0,0,525,336).data;
    const extendedRear=document.createElement('canvas');extendedRear.width=525;extendedRear.height=336;
    const er=extendedRear.getContext('2d');
    for(let y=130;y<187;y++){
      const sampleY=Math.min(176,y);let sampleX=480;
      while(sampleX<505&&rearPixels[(sampleY*525+sampleX)*4+3]<220)sampleX++;
      if(sampleX===505)continue;
      er.globalAlpha=y<179?1:1-smooth((y-179)/8);
      er.drawImage(rearSource,sampleX,sampleY,1,1,459,y,sampleX-459+2,1);
    }
    er.globalAlpha=1;er.drawImage(rearSource,0,0);assets.set('bracito_trasero',{image:extendedRear,x:0,y:0});
    draw();document.querySelector('#loading').hidden=true;document.querySelector('#controls').hidden=false;
    document.querySelectorAll('[data-state]').forEach(button=>button.addEventListener('click',()=>setState(button.dataset.state)));
    document.querySelector('#sequence').addEventListener('click',()=>{automatic=true;reset();running=true;lastFrame=0;document.querySelector('#pause').textContent='Pausar';syncControls();});
    document.querySelector('#pause').addEventListener('click',e=>{running=!running;lastFrame=0;e.target.textContent=running?'Pausar':'Reanudar';});
    document.querySelector('#speed').addEventListener('input',e=>{speedInput=Number(e.target.value);document.querySelector('#speed-value').textContent=`${speedInput.toFixed(1)}×`;setState('CORRIENDO');});
    document.querySelector('#light').addEventListener('change',e=>{background=e.target.checked?'#fff4e0':'#10182b';draw();});
    document.querySelector('#reduced').checked=reduced;
    document.querySelector('#reduced').addEventListener('change',e=>{reduced=e.target.checked;draw();});
    reducedQuery.addEventListener('change',e=>{reduced=e.matches;document.querySelector('#reduced').checked=reduced;});
    canvas.addEventListener('pointermove',e=>{const r=canvas.getBoundingClientRect();pointer=[clamp((e.clientX-r.left-r.width*.65)/(r.width*.3),-1,1),clamp((e.clientY-r.top-r.height*.45)/(r.height*.4),-1,1)];});
    canvas.addEventListener('pointerleave',()=>{pointer=null;});
    document.addEventListener('visibilitychange',()=>{lastFrame=0;accumulator=0;});
    syncControls();raf=requestAnimationFrame(frame);
  }).catch(error=>{errors.push(error.message);document.querySelector('#loading').textContent=`No se pudo cargar Tally: ${error.message}. Abre de nuevo el archivo HTML completo.`;throw error;});
  window.TallyPuppet={ready,constants:C,states:STATES,setState,seek,draw,metrics,
    pause(){running=false;lastFrame=0;},play(){running=true;lastFrame=0;},
    setSpeed(value){speedInput=clamp(value,0,2);},setReduced(value){reduced=Boolean(value);},setBackground(value){background=value;draw();},
    resetMetrics(){performanceSamples.length=0;intervals.length=0;},
    advance(seconds){for(let i=0;i<Math.round(seconds/C.STEP);i++)step(C.STEP);draw();},
    useSequence(){automatic=true;reset();},snapshot(type='image/png',quality=.92){return canvas.toDataURL(type,quality);},
  };
})();

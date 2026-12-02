// Verificación real en Chrome local: carga file://, interacción, render y grabación.
import assert from 'node:assert/strict';
import {spawn} from 'node:child_process';
import {mkdtemp,readFile,writeFile,mkdir,rm} from 'node:fs/promises';
import {join} from 'node:path';
import {tmpdir} from 'node:os';
import {pathToFileURL} from 'node:url';
const root=import.meta.dirname,out=join(root,'exports');await mkdir(out,{recursive:true});
const profile=await mkdtemp(join(tmpdir(),'Tally-motion-review-'));
const browser=spawn(process.env.CHROME_PATH??'C:/Program Files/Google/Chrome/Application/chrome.exe',[
  '--headless=new','--no-first-run','--no-default-browser-check','--remote-debugging-port=0',
  '--disable-background-timer-throttling','--disable-renderer-backgrounding','--disable-backgrounding-occluded-windows',
  '--autoplay-policy=no-user-gesture-required',`--user-data-dir=${profile}`,'about:blank'],{windowsHide:true,stdio:'ignore'});
const wait=async read=>{const end=Date.now()+25000;while(Date.now()<end){try{const r=await read();if(r)return r;}catch{}await new Promise(r=>setTimeout(r,100));}throw new Error('Chrome no respondió');};
let socket;
try{
  const port=await wait(async()=>Number((await readFile(join(profile,'DevToolsActivePort'),'utf8')).split('\n')[0]));
  const target=await fetch(`http://127.0.0.1:${port}/json/new?about:blank`,{method:'PUT'}).then(r=>r.json());
  socket=new WebSocket(target.webSocketDebuggerUrl);await new Promise((resolve,reject)=>{socket.addEventListener('open',resolve,{once:true});socket.addEventListener('error',reject,{once:true});});
  let sequence=0;const pending=new Map(),browserErrors=[];
  socket.addEventListener('message',event=>{const m=JSON.parse(event.data);if(m.method==='Runtime.exceptionThrown')browserErrors.push(m.params.exceptionDetails);if(!m.id)return;const p=pending.get(m.id);pending.delete(m.id);if(m.error)p.reject(new Error(m.error.message));else p.resolve(m.result);});
  const cdp=(method,params={})=>new Promise((resolve,reject)=>{const id=++sequence;const timeout=setTimeout(()=>{pending.delete(id);reject(new Error(`Tiempo excedido: ${method}`));},45000);pending.set(id,{resolve:value=>{clearTimeout(timeout);resolve(value);},reject:error=>{clearTimeout(timeout);reject(error);}});socket.send(JSON.stringify({id,method,params}));});
  const evaluate=async expression=>{const result=await cdp('Runtime.evaluate',{expression,awaitPromise:true,returnByValue:true});if(result.exceptionDetails)throw new Error(JSON.stringify(result.exceptionDetails));return result.result.value;};
  await cdp('Runtime.enable');
  await cdp('Emulation.setDeviceMetricsOverride',{width:1200,height:1020,deviceScaleFactor:1,mobile:false});
  await cdp('Page.navigate',{url:pathToFileURL(join(root,'tally-motion.html')).href});
  await wait(()=>evaluate('Boolean(window.TallyPuppet)'));
  await evaluate('TallyPuppet.ready.then(()=>{TallyPuppet.pause();return true;})');
  const baseline=await evaluate('TallyPuppet.metrics()');assert.deepEqual(baseline.errors,[]);
  const frames=[];
  const states=await evaluate('TallyPuppet.states'),duration=await evaluate('TallyPuppet.constants.DURATION'),frameCount=Math.round(duration*60);
  for(let i=0;i<states.length;i++){
    const time=i*1.4+(i===6?.85:.65);
    const frame=await evaluate(`(()=>{TallyPuppet.seek(${time});return {image:TallyPuppet.snapshot(),metrics:TallyPuppet.metrics()};})()`);
    assert.equal(frame.metrics.state,states[i]);
    await writeFile(join(out,`estado-${i+1}.png`),Buffer.from(frame.image.split(',')[1],'base64'));frames.push(frame);
  }
  const board=await evaluate(`(async()=>{const frames=${JSON.stringify(frames.map(f=>f.image))};const c=document.createElement('canvas');c.width=2000;c.height=600;const g=c.getContext('2d');g.fillStyle='#10182b';g.fillRect(0,0,c.width,c.height);for(let i=0;i<frames.length;i++){const image=new Image();image.src=frames[i];await image.decode();g.drawImage(image,(i%4)*500,Math.floor(i/4)*300,500,300);}return c.toDataURL('image/png');})()`);
  await writeFile(join(out,'todos-los-estados.png'),Buffer.from(board.split(',')[1],'base64'));
  // Cada botón debe seleccionar su estado, y el control de pausa debe congelar el tiempo.
  for(const state of states){
    const selected=await evaluate(`(()=>{document.querySelector('[data-state="${state}"]').click();TallyPuppet.advance(.3);return TallyPuppet.metrics().state;})()`);assert.equal(selected,state);
  }
  const speedMetrics=[];
  for(const value of [0,2]){
    const stats=await evaluate(`(()=>{TallyPuppet.useSequence();TallyPuppet.setSpeed(${value});TallyPuppet.setState('CORRIENDO');TallyPuppet.advance(1.2);return TallyPuppet.metrics();})()`);speedMetrics.push(stats);
  }
  assert.ok(speedMetrics[1].emittedParticles>speedMetrics[0].emittedParticles,'La carrera rápida debe emitir más chispas');
  const slider=await evaluate('(()=>{const input=document.querySelector("#speed");input.value="1.7";input.dispatchEvent(new Event("input",{bubbles:true}));return {state:TallyPuppet.metrics().state,label:document.querySelector("#speed-value").textContent};})()');
  assert.equal(slider.state,'CORRIENDO');assert.equal(slider.label,'1.7×');
  const pausedTime=await evaluate('TallyPuppet.pause();TallyPuppet.metrics().time');await new Promise(r=>setTimeout(r,120));assert.equal(await evaluate('TallyPuppet.metrics().time'),pausedTime);
  const poseA=frames[0].metrics.pose,poseB=frames[5].metrics.pose;
  const readingPose=frames[6].metrics.pose,readingGaze={};
  for(const [side,feminine,pivot]of [['izquierdo','izquierda',[372,153]],['derecho','derecha',[453,129]]]){
    const at=(m)=>[m[0]*pivot[0]+m[2]*pivot[1]+m[4],m[1]*pivot[0]+m[3]*pivot[1]+m[5]];
    const eye=at(readingPose[`ojo_${side}_abierto`]),iris=at(readingPose[`pupila_${feminine}`]);
    const offset=[iris[0]-eye[0],iris[1]-eye[1]];readingGaze[side]=offset;
    assert.ok(offset[1]>4,'En estudio los iris deben dirigirse hacia las páginas inferiores');
    assert.ok(side==='izquierdo'?offset[0]>0:offset[0]<0,'Cada ojo debe converger hacia el libro');
  }
  for(const name of ['cuerpo','cabeza','bracito','bracito_trasero','estrella','estela_01_base','estela_08_punta','mechon_superior','pupila_izquierda'])assert.notDeepEqual(poseA[name],poseB[name],`Pieza inmóvil: ${name}`);
  await evaluate('TallyPuppet.useSequence();TallyPuppet.setSpeed(1);TallyPuppet.seek(9.25);');
  await cdp('Page.enable');const desktop=await cdp('Page.captureScreenshot',{format:'png'});await writeFile(join(out,'vista-escritorio.png'),Buffer.from(desktop.data,'base64'));
  await cdp('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});
  const mobile=await evaluate('({width:innerWidth,scroll:document.documentElement.scrollWidth})');assert.ok(mobile.scroll<=mobile.width,'No debe haber desbordamiento horizontal en móvil');
  const mobileShot=await cdp('Page.captureScreenshot',{format:'png'});await writeFile(join(out,'vista-movil.png'),Buffer.from(mobileShot.data,'base64'));
  await cdp('Emulation.setDeviceMetricsOverride',{width:768,height:1024,deviceScaleFactor:1,mobile:false});
  assert.equal(await evaluate('document.documentElement.scrollWidth<=innerWidth'),true);
  await cdp('Emulation.setEmulatedMedia',{features:[{name:'prefers-reduced-motion',value:'reduce'}]});
  await new Promise(r=>setTimeout(r,100));assert.equal(await evaluate('TallyPuppet.metrics().reducedMotion'),true);
  await evaluate('TallyPuppet.seek(9.25);TallyPuppet.setBackground("#fff4e0");');
  const light=await evaluate('TallyPuppet.snapshot()');await writeFile(join(out,'fondo-claro.png'),Buffer.from(light.split(',')[1],'base64'));
  await cdp('Emulation.setEmulatedMedia',{features:[{name:'prefers-reduced-motion',value:'no-preference'}]});
  await cdp('Emulation.setDeviceMetricsOverride',{width:1200,height:1020,deviceScaleFactor:1,mobile:false});
  await evaluate('TallyPuppet.setReduced(false);TallyPuppet.setBackground("#10182b");TallyPuppet.setSpeed(1);');
  let recording=null,videoMetadata=null;
  if(process.argv.includes('--record')){
    // Exportación determinista a 60 fps: ningún fotograma depende de la cadencia
    // del escritorio. FFmpeg local recibe JPEG por pipe; no se instala software.
    const ffmpeg=process.env.FFMPEG_PATH??join(root,'../../../../../..','.scratch/media-tools/node_modules/.pnpm/@ffmpeg-installer+win32-x64@4.1.0/node_modules/@ffmpeg-installer/win32-x64/ffmpeg.exe');
    const output=join(out,'tally-movimiento.mp4');
    const encoder=spawn(ffmpeg,['-y','-f','image2pipe','-vcodec','mjpeg','-framerate','60','-i','pipe:0','-an','-c:v','libx264','-preset','medium','-crf','19','-pix_fmt','yuv420p','-movflags','+faststart',output],{windowsHide:true,stdio:['pipe','ignore','pipe']});
    let encoderLog='';encoder.stderr.on('data',b=>encoderLog+=b);let encoderError;encoder.on('error',error=>encoderError=error);
    const encoded=new Promise((resolve,reject)=>{encoder.on('exit',code=>code===0?resolve():reject(new Error(`FFmpeg ${code}: ${encoderLog}`)));encoder.on('error',reject);});
    await evaluate('TallyPuppet.pause();TallyPuppet.useSequence();');
    for(let index=0;index<frameCount;index++){
      const image=await evaluate(`(()=>{${index?'TallyPuppet.advance(1/60);':'TallyPuppet.draw();'}return TallyPuppet.snapshot('image/jpeg',.96);})()`);
      if(encoderError)throw encoderError;
      if(!encoder.stdin.write(Buffer.from(image.split(',')[1],'base64')))await new Promise(resolve=>encoder.stdin.once('drain',resolve));
    }
    encoder.stdin.end();await encoded;
    // Vista dedicada para revisar el libro, la mirada y varios pasos de hoja.
    const studyEncoder=spawn(ffmpeg,['-y','-f','image2pipe','-vcodec','mjpeg','-framerate','60','-i','pipe:0','-an','-c:v','libx264','-preset','medium','-crf','19','-pix_fmt','yuv420p','-movflags','+faststart',join(out,'tally-estudiando.mp4')],{windowsHide:true,stdio:['pipe','ignore','pipe']});
    let studyLog='';studyEncoder.stderr.on('data',b=>studyLog+=b);
    const studyEncoded=new Promise((resolve,reject)=>{studyEncoder.on('exit',code=>code===0?resolve():reject(new Error(studyLog)));studyEncoder.on('error',reject);});
    await evaluate("TallyPuppet.useSequence();TallyPuppet.setState('ESTUDIANDO');TallyPuppet.advance(.6);");
    for(let i=0;i<300;i++){
      const frame=await evaluate("(()=>{TallyPuppet.advance(1/60);return TallyPuppet.snapshot('image/jpeg',.96);})()");
      if(!studyEncoder.stdin.write(Buffer.from(frame.split(',')[1],'base64')))await new Promise(resolve=>studyEncoder.stdin.once('drain',resolve));
    }
    studyEncoder.stdin.end();await studyEncoded;
    // Medir también la ejecución en tiempo real, por separado del vídeo exportado.
    await evaluate('TallyPuppet.useSequence();TallyPuppet.resetMetrics();TallyPuppet.play();');await new Promise(r=>setTimeout(r,3200));
    const bytes=await readFile(output);recording={mime:'video/mp4',bytes:bytes.length,metrics:await evaluate('TallyPuppet.metrics()')};
    const videoSource=`data:video/mp4;base64,${bytes.toString('base64')}`;
    videoMetadata=await evaluate(`new Promise((resolve,reject)=>{const v=document.createElement('video');v.preload='auto';v.onloadedmetadata=()=>resolve({duration:v.duration,width:v.videoWidth,height:v.videoHeight});v.onerror=()=>reject(new Error('Vídeo no decodificable'));v.src=${JSON.stringify(videoSource)};})`);
    assert.equal(videoMetadata.width,1000);assert.equal(videoMetadata.height,600);
    assert.ok(videoMetadata.duration>=9.4&&videoMetadata.duration<=10.1,`Duración incorrecta: ${videoMetadata.duration}`);
    console.log(`Vídeo MP4: ${recording.bytes} bytes, ${videoMetadata.duration.toFixed(2)} s`);
  }else{await evaluate('TallyPuppet.play()');await new Promise(r=>setTimeout(r,3000));}
  const perf=recording?.metrics??await evaluate('TallyPuppet.metrics()');
  assert.deepEqual(browserErrors,[],'Chrome no debe registrar errores de ejecución');assert.equal(perf.gpuError,0,'La malla no debe generar errores WebGL');
  assert.ok(perf.renderMs.p95<16.67,`El render p95 supera el presupuesto: ${perf.renderMs.p95}`);
  const report={phase:2,status:'passed',browser:await cdp('Browser.getVersion'),standaloneFile:true,states:frames.map(f=>f.metrics.state),independentPoseChanges:true,
    speedEmission:{stopped:speedMetrics[0].emittedParticles,fast:speedMetrics[1].emittedParticles},readingGaze,speedSliderChecked:true,pauseChecked:true,mobileNoOverflow:true,intermediateNoOverflow:true,reducedMotionChecked:true,
    performance:perf,video:recording?{mime:recording.mime,bytes:recording.bytes,fps:60,frames:frameCount,...videoMetadata}:null,browserErrors};
  await writeFile(join(out,'verification.json'),JSON.stringify(report,null,2)+'\n');
  console.log(JSON.stringify({status:report.status,renderMs:perf.renderMs,frameIntervalMs:perf.frameIntervalMs,states:report.states,video:report.video},null,2));
}finally{socket?.close();browser.kill();if(browser.exitCode===null)await new Promise(done=>browser.once('exit',done));await rm(profile,{recursive:true,force:true}).catch(()=>{});}

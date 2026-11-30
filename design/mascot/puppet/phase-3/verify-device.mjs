// Capturas y medidas del teléfono real. Las pulsaciones usan bounds del árbol UI.
import {execFileSync} from 'node:child_process';
import {mkdir,writeFile,rm} from 'node:fs/promises';
import {resolve,join} from 'node:path';
const root=import.meta.dirname,repo=resolve(root,'../../../../../..'),output=join(repo,'artifacts/puppet-phase3');await mkdir(output,{recursive:true});
const adb=process.env.ADB_PATH??join(process.env.LOCALAPPDATA??'','Android/Sdk/platform-tools/adb.exe');
const attached=execFileSync(adb,['devices'],{windowsHide:true}).toString().split(/\r?\n/).filter(line=>/\sdevice$/.test(line.trim())).map(line=>line.trim().split(/\s+/)[0]);
const serial=process.env.ANDROID_SERIAL??(attached.length===1?attached[0]:null);
if(!serial)throw new Error('Define ANDROID_SERIAL cuando haya varios dispositivos');
const call=(...args)=>execFileSync(adb,['-s',serial,...args],{windowsHide:true,maxBuffer:20*1024*1024});
const shell=(...args)=>call('shell',...args).toString().trim();
const pause=ms=>new Promise(r=>setTimeout(r,ms));
const capture=async name=>writeFile(join(output,`${name}.png`),call('exec-out','screencap','-p'));
const tree=()=>call('exec-out','uiautomator','dump','/dev/tty').toString();
const tapText=text=>{
  const xml=tree();const nodes=xml.match(/<node\b[^>]+>/g)??[];
  const node=nodes.find(n=>n.includes(`text="${text}"`));if(!node)throw new Error(`No aparece ${text} en el árbol UI`);
  const bounds=node.match(/bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/);if(!bounds)throw new Error('Sin bounds');
  shell('input','tap',String((Number(bounds[1])+Number(bounds[3]))/2),String((Number(bounds[2])+Number(bounds[4]))/2));
};
const originalFont=shell('settings','get','system','font_scale');
const animations=shell('settings','get','global','animator_duration_scale');
// Android aplica escalado no lineal a los titulares; comprobar texto de cuerpo.
const labelBounds=()=>{
  const node=(tree().match(/<node\b[^>]+>/g)??[]).find(n=>n.includes('text="Estudiando"'));
  const b=node?.match(/bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/);
  if(!b)throw new Error('No se ve la etiqueta de estudio');return {width:Number(b[3])-Number(b[1]),height:Number(b[4])-Number(b[2])};
};
async function waitForLabel(predicate){
  const until=Date.now()+20000;while(Date.now()<until){try{const b=labelBounds();if(predicate(b))return b;}catch{}await pause(300);}throw new Error('El cambio de fuente no llegó al contenido visible');
}
async function accessibilityCaptures(){
  const base=labelBounds();let large;let reducedIdleFrames;
  try{
    shell('settings','put','system','font_scale','1.3');
    large=await waitForLabel(b=>b.width>base.width*1.15);await pause(300);await capture('estudiando-font-1.3');
    // Aislar la segunda condición: fuente original, movimiento reducido.
    shell('settings','put','system','font_scale',originalFont);
    await waitForLabel(b=>Math.abs(b.width-base.width)<base.width*.05);
    shell('settings','put','global','animator_duration_scale','0');await pause(700);
    shell('dumpsys','gfxinfo','com.jp.freedom','reset');await pause(1000);
    reducedIdleFrames=Number(shell('dumpsys','gfxinfo','com.jp.freedom').match(/Total frames rendered: (\d+)/)?.[1]);
    await capture('estudiando-reduced-motion');
    const result={originalFont,largeFontSetting:'1.3',baseLabelBoundsPx:base,largeLabelBoundsPx:large,reducedMotionFont:originalFont,reducedMotionIdleFrames:reducedIdleFrames};
    await writeFile(join(output,'accessibility.json'),JSON.stringify(result,null,2)+'\n');console.log(JSON.stringify(result,null,2));return result;
  }finally{shell('settings','put','system','font_scale',originalFont);shell('settings','put','global','animator_duration_scale',animations);}
}
if(process.argv.includes('--accessibility-only')){
  shell('am','start','-W','-f','0x14000000','-n','com.jp.freedom/.MainActivity');
  shell('am','start','-W','-n','com.jp.freedom/.mascot.MascotPreviewActivity','--es','state','ESTUDIANDO');await pause(1500);
  await accessibilityCaptures();process.exit(0);
}
try{
  shell('am','start','-W','-f','0x14000000','-n','com.jp.freedom/.MainActivity');await pause(1000);
  await capture('main-launch');
  shell('am','start','-W','-n','com.jp.freedom/.mascot.MascotPreviewActivity','--es','state','ESTUDIANDO');await pause(1200);
  const names=['Reposo','Feliz','Hablando','Triste','Sorprendida','Corriendo','Estudiando','Durmiendo'];
  for(const name of names){tapText(name);await pause(850);await capture(name.toLowerCase());}
  tapText('Estudiando');await pause(600);shell('dumpsys','gfxinfo','com.jp.freedom','reset');await pause(5000);
  const stats=shell('dumpsys','gfxinfo','com.jp.freedom','framestats');await writeFile(join(output,'reading-framestats.txt'),stats);
  const sinceNs=Number(stats.match(/Stats since: (\d+)ns/)?.[1]);
  let columns=null;const durations=[];const starts=[];
  for(const line of stats.split(/\r?\n/)){
    if(line.startsWith('Flags,')&&line.includes('FrameCompleted')){columns=line.split(',');continue;}
    if(!columns||!/^\d+,/.test(line))continue;
    const row=line.split(',');if(Number(row[0])!==0)continue;
    const start=Number(row[columns.indexOf('IntendedVsync')]),end=Number(row[columns.indexOf('FrameCompleted')]);
    if(start>=sinceNs&&end>start&&end-start<1e9){durations.push((end-start)/1e6);starts.push(start);}
  }
  durations.sort((a,b)=>a-b);const q=p=>durations[Math.min(durations.length-1,Math.floor(durations.length*p))];
  const sortedStarts=[...new Set(starts)].sort((a,b)=>a-b);
  const intervals=sortedStarts.slice(1).map((value,i)=>(value-sortedStarts[i])/1e6).filter(value=>value>0&&value<1000).sort((a,b)=>a-b);
  const totalFrames=Number(stats.match(/Total frames rendered: (\d+)/)?.[1]);
  const since=Number(stats.match(/Stats since: (\d+)ns/)?.[1]),uptime=Number(stats.match(/Uptime: (\d+)/)?.[1])*1e6;
  const report={device:serial,model:shell('getprop','ro.product.model'),states:names,sampledFrames:durations.length,renderedFramesInWindow:totalFrames,estimatedFramesPerSecond:totalFrames/((uptime-since)/1e9),completionLatencyMs:{p50:q(.5),p95:q(.95),max:durations.at(-1)},frameIntervalMs:{p50:intervals[Math.floor(intervals.length*.5)],p95:intervals[Math.floor(intervals.length*.95)],max:intervals.at(-1)},osJank:stats.match(/Janky frames: [^\r\n]+/)?.[0],animatorDurationScale:animations,fontScaleOriginal:originalFont};
  if(!durations.length)throw new Error('No se recogieron fotogramas nativos');
  await writeFile(join(output,'performance.json'),JSON.stringify(report,null,2)+'\n');console.log(JSON.stringify(report,null,2));
  report.reducedMotionIdleFrames=(await accessibilityCaptures()).reducedMotionIdleFrames;
  await writeFile(join(output,'performance.json'),JSON.stringify(report,null,2)+'\n');
}finally{
  shell('settings','put','system','font_scale',originalFont);shell('settings','put','global','animator_duration_scale',animations);
}
shell('am','start','-W','-f','0x14000000','-n','com.jp.freedom/.MainActivity','--es','com.jp.freedom.extra.BLOCKED_REASON','focus_block');await pause(1900);
if(tree().includes('text="App blocked during focus time"'))await capture('blocked-live');
else{await rm(join(output,'blocked-live.png'),{force:true});await writeFile(join(output,'blocked-live-context.json'),JSON.stringify({captured:false,reason:'La política actual del teléfono no mantiene una pantalla de bloqueo activa; el componente se verifica mediante las pruebas nativas con fixtures.'},null,2));}

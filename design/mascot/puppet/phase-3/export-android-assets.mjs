// Exporta las texturas ya preparadas de la muestra aprobada, sin redibujar Tally.
import {readFile,writeFile,mkdir,mkdtemp,rm} from 'node:fs/promises';
import {spawn} from 'node:child_process';
import {join,resolve} from 'node:path';
import {tmpdir} from 'node:os';
import {pathToFileURL} from 'node:url';
import {createHash} from 'node:crypto';
const root=import.meta.dirname,repo=resolve(root,'../../../..');
const output=join(repo,'apps/android/src/main/assets/tally');await mkdir(output,{recursive:true});
const source=await readFile(join(root,'../phase-2/tally-motion.html'),'utf8');
const injection=`window.exportTallyRig=()=>{const parts={};for(const [name,a]of assets){if(name.startsWith('ojo_lectura_'))continue;parts[name]={data:a.image.toDataURL('image/png'),x:a.x,y:a.y};}parts.estela_malla={data:tailTexture.toDataURL('image/png'),x:0,y:0};parts.libro_textura={data:bookImage.toDataURL('image/png'),x:0,y:0};for(const [side,e]of studyEyes){const a=assets.get('ojo_'+side+'_abierto');for(const k of ['iris','sclera','mask'])parts['lectura_'+side+'_'+k]={data:e[k].toDataURL('image/png'),x:a.x,y:a.y,pivot:e.pivot};}return {parts,metadata:meta};};window.TallyPuppet={ready`;
if(!source.includes('window.TallyPuppet={ready'))throw new Error('La muestra cambió su interfaz de exportación');
const temporary=await mkdtemp(join(tmpdir(),'Tally-android-export-'));
const html=join(temporary,'export.html');await writeFile(html,source.replace('window.TallyPuppet={ready',injection));
const browser=spawn(process.env.CHROME_PATH??'C:/Program Files/Google/Chrome/Application/chrome.exe',['--headless=new','--no-first-run','--remote-debugging-port=0',`--user-data-dir=${join(temporary,'profile')}`,'about:blank'],{windowsHide:true,stdio:'ignore'});
const wait=async fn=>{const end=Date.now()+25000;while(Date.now()<end){try{const r=await fn();if(r)return r;}catch{}await new Promise(r=>setTimeout(r,100));}throw new Error('Chrome no respondió');};
let socket;
try{
  const port=await wait(async()=>Number((await readFile(join(temporary,'profile/DevToolsActivePort'),'utf8')).split('\n')[0]));
  const tab=await fetch(`http://127.0.0.1:${port}/json/new?${encodeURIComponent(pathToFileURL(html).href)}`,{method:'PUT'}).then(r=>r.json());
  socket=new WebSocket(tab.webSocketDebuggerUrl);await new Promise(r=>socket.addEventListener('open',r,{once:true}));
  let id=0;const pending=new Map();socket.addEventListener('message',e=>{const m=JSON.parse(e.data);if(m.id){const p=pending.get(m.id);pending.delete(m.id);m.error?p.reject(m.error):p.resolve(m.result);}});
  const evaluate=expression=>new Promise((resolve,reject)=>{const seq=++id;pending.set(seq,{resolve:r=>r.exceptionDetails?reject(r.exceptionDetails):resolve(r.result.value),reject});socket.send(JSON.stringify({id:seq,method:'Runtime.evaluate',params:{expression,awaitPromise:true,returnByValue:true}}));});
  await wait(()=>evaluate('Boolean(window.TallyPuppet)'));await evaluate('TallyPuppet.ready.then(()=>{TallyPuppet.pause();return true;})');
  const rig=await evaluate('exportTallyRig()'),manifest={sourceSha256:createHash('sha256').update(source).digest('hex'),width:525,height:336,parts:{}};
  for(const [name,{data,...part}]of Object.entries(rig.parts)){
    const file=`${name}.png`;await writeFile(join(output,file),Buffer.from(data.split(',')[1],'base64'));
    manifest.parts[name]={file,...part,pivot:part.pivot??rig.metadata[`${name}.png`]?.pivot??[0,0]};
  }
  await writeFile(join(output,'rig.json'),JSON.stringify(manifest,null,2)+'\n');
  console.log(`Exportadas ${Object.keys(manifest.parts).length} texturas de la muestra aprobada a Android`);
}finally{socket?.close();browser.kill();if(browser.exitCode===null)await new Promise(r=>browser.once('exit',r));if(resolve(temporary).startsWith(resolve(tmpdir(),'Tally-android-export-')))await rm(temporary,{recursive:true,force:true}).catch(()=>{});}

// Comprobar el MP4 real decodificado, no sólo los parámetros del exportador.
import assert from 'node:assert/strict';
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';
import {readFile,writeFile,mkdir} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {join} from 'node:path';
const run=promisify(execFile),root=import.meta.dirname,repo=join(root,'../../../../../..');
const ffmpeg=process.env.FFMPEG_PATH??join(repo,'.scratch/media-tools/node_modules/.pnpm/@ffmpeg-installer+win32-x64@4.1.0/node_modules/@ffmpeg-installer/win32-x64/ffmpeg.exe');
const video=join(root,'exports/tally-movimiento.mp4');
const {stderr}=await run(ffmpeg,['-hide_banner','-i',video,'-f','null','-'],{windowsHide:true,maxBuffer:4*1024*1024});
const counts=[...stderr.matchAll(/frame=\s*(\d+)/g)].map(m=>Number(m[1]));
assert.equal(counts.at(-1),576,'El archivo debe decodificar 576 fotogramas');
assert.match(stderr,/\b60 fps\b/,'El MP4 debe declarar 60 fps');
assert.match(stderr,/1000x600/,'La resolución debe ser 1000 × 600');
const artifacts=join(repo,'artifacts/puppet-phase2');await mkdir(artifacts,{recursive:true});
await run(ffmpeg,['-y','-i',video,'-vf',"select='eq(n,39)+eq(n,135)+eq(n,231)+eq(n,327)+eq(n,423)+eq(n,519)',scale=500:300,tile=3x2",'-frames:v','1',join(artifacts,'video-decoded-states.png')],{windowsHide:true,maxBuffer:4*1024*1024});
const files={};
for(const name of ['puppet.js','template.html','tally-motion.html','exports/tally-movimiento.mp4']){
  const bytes=await readFile(join(root,name));files[name]={bytes:bytes.length,sha256:createHash('sha256').update(bytes).digest('hex')};
}
const report={phase:2,status:'passed',decodedFrames:576,fps:60,durationSeconds:9.6,width:1000,height:600,files};
await writeFile(join(root,'exports/video-check.json'),JSON.stringify(report,null,2)+'\n');
console.log(JSON.stringify(report,null,2));

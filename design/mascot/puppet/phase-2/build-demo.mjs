// Genera un único HTML autónomo: se abre por file:// y no necesita servidor.
import {readFile,writeFile} from 'node:fs/promises';
import {join} from 'node:path';
const root=import.meta.dirname,phase1=join(root,'../phase-1');
const manifest=JSON.parse(await readFile(join(phase1,'manifest.json'),'utf8'));
const images={};
for(const [name,info] of Object.entries(manifest.layers)){
  if(info.kind==='assembly'||info.kind==='guide')continue;
  images[name.slice(0,-4)]=`data:image/png;base64,${(await readFile(join(phase1,info.file))).toString('base64')}`;
}
const script=await readFile(join(root,'puppet.js'),'utf8');
const hiddenTail=`data:image/png;base64,${(await readFile(join(phase1,'raw/estela_completa.png'))).toString('base64')}`;
const book=`data:image/png;base64,${(await readFile(join(root,'assets/libro-estudio.png'))).toString('base64')}`;
const hiddenSkin=`data:image/png;base64,${(await readFile(join(phase1,'raw/cuerpo.png'))).toString('base64')}`;
const html=(await readFile(join(root,'template.html'),'utf8')).replace('/*ASSETS*/',`window.TALLY_ASSETS=${JSON.stringify({manifest,images,hiddenTail,hiddenSkin,book})};`).replace('/*PUPPET*/',script);
await writeFile(join(root,'tally-motion.html'),html);
console.log(`HTML autónomo: ${Object.keys(images).length} piezas, ${(Buffer.byteLength(html)/1024/1024).toFixed(2)} MiB`);

// Valida que Android recibe las texturas de la muestra aprobada y conserva alfa.
import assert from 'node:assert/strict';
import {readFile,readdir,writeFile} from 'node:fs/promises';
import {createHash} from 'node:crypto';
import {join,resolve} from 'node:path';
const root=import.meta.dirname,repo=resolve(root,'../../../..'),assets=join(repo,'apps/android/src/main/assets/tally');
const rig=JSON.parse(await readFile(join(assets,'rig.json'),'utf8'));
const approved=await readFile(join(root,'../phase-2/tally-motion.html'));
assert.equal(rig.sourceSha256,createHash('sha256').update(approved).digest('hex'),'Las piezas deben proceder de la muestra aprobada');
let decodedBytes=0;
for(const [name,part]of Object.entries(rig.parts)){
  const png=await readFile(join(assets,part.file));assert.equal(png.subarray(1,4).toString(),'PNG',name);
  const width=png.readUInt32BE(16),height=png.readUInt32BE(20);assert.equal(png[25],6,`${name}: requiere alfa RGBA`);
  assert.ok(width>0&&height>0);assert.ok([part.x,part.y,...part.pivot].every(Number.isFinite),name);
  decodedBytes+=width*height*4;
}
for(const required of ['estela_malla','respaldo_estudio','mano_estudio_derecha','libro_textura','lectura_izquierdo_iris','lectura_derecho_mask'])assert.ok(rig.parts[required],required);
assert.deepEqual((await readdir(assets)).filter(f=>f.endsWith('.png')).sort(),Object.values(rig.parts).map(p=>p.file).sort());
assert.ok(decodedBytes<16*1024*1024,'Las texturas decodificadas deben caber en el presupuesto de 16 MiB');
const report={status:'passed',phase:3,textures:Object.keys(rig.parts).length,sourceSha256:rig.sourceSha256,estimatedRgbaBytes:decodedBytes,rgbaPng:true};
await writeFile(join(root,'assets-check.json'),JSON.stringify(report,null,2)+'\n');console.log(JSON.stringify(report,null,2));

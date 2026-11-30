// Comprueba los PNG exportados desde disco, sin depender del preparador ni de sus máscaras.
import assert from 'node:assert/strict';
import { readFile, readdir, writeFile } from 'node:fs/promises';
import { inflateSync } from 'node:zlib';
import { createHash } from 'node:crypto';
import { join } from 'node:path';

const root=import.meta.dirname, manifest=JSON.parse(await readFile(join(root,'manifest.json'),'utf8'));
const decode=async path=>{
  const bytes=await readFile(path);assert.equal(bytes.subarray(1,4).toString(),'PNG');
  let width,height,type,depth,interlace;const idat=[];
  for(let offset=8;offset<bytes.length;) {
    const length=bytes.readUInt32BE(offset),kind=bytes.subarray(offset+4,offset+8).toString(),data=bytes.subarray(offset+8,offset+8+length);
    if(kind==='IHDR'){width=data.readUInt32BE(0);height=data.readUInt32BE(4);depth=data[8];type=data[9];interlace=data[12];}
    if(kind==='IDAT')idat.push(data);offset+=length+12;
  }
  assert.equal(depth,8);assert.equal(interlace,0);assert.ok(type===6||type===2);
  const bpp=type===6?4:3,stride=width*bpp,packed=inflateSync(Buffer.concat(idat)),pixels=new Uint8Array(width*height*4);
  let previous=new Uint8Array(stride),position=0;
  const paeth=(a,b,c)=>{const p=a+b-c,pa=Math.abs(p-a),pb=Math.abs(p-b),pc=Math.abs(p-c);return pa<=pb&&pa<=pc?a:pb<=pc?b:c;};
  for(let y=0;y<height;y++) {
    const filter=packed[position++],row=new Uint8Array(stride);
    for(let x=0;x<stride;x++) {
      const left=x>=bpp?row[x-bpp]:0,up=previous[x],corner=x>=bpp?previous[x-bpp]:0;
      const predictor=filter===0?0:filter===1?left:filter===2?up:filter===3?Math.floor((left+up)/2):paeth(left,up,corner);
      row[x]=(packed[position++]+predictor)&255;
    }
    for(let x=0;x<width;x++) {const i=(y*width+x)*4;pixels[i]=row[x*bpp];pixels[i+1]=row[x*bpp+1];pixels[i+2]=row[x*bpp+2];pixels[i+3]=bpp===4?row[x*bpp+3]:255;}
    previous=row;
  }
  return {width,height,pixels};
};
const sourceBytes=await readFile(join(root,manifest.source.file));
assert.equal(createHash('sha256').update(sourceBytes).digest('hex'),manifest.source.sha256,'El original debe quedar intacto');
const original=await decode(join(root,manifest.source.file)),decoded=new Map();
for(const [name,info] of Object.entries(manifest.layers)) {
  const image=await decode(join(root,info.file));decoded.set(name,image);
  assert.equal(image.width,manifest.canvas.width,name);assert.equal(image.height,manifest.canvas.height,name);
  let visible=0,transparent=0;for(let i=3;i<image.pixels.length;i+=4){if(image.pixels[i])visible++;else transparent++;}
  assert.ok(visible>0,`${name} no puede estar vacío`);assert.ok(transparent>0,`${name} requiere transparencia real`);
  assert.equal(visible,info.visiblePixels,name);
  if(info.kind!=='assembly') {
    assert.equal(info.pivot.length,2,name);assert.ok(info.pivot.every((v,i)=>v>=0&&v<=[image.width,image.height][i]),name);
    if(info.parent)assert.ok(manifest.layers[`${info.parent}.png`],`${name}: padre inexistente`);
  }
}
const diskNames=(await readdir(join(root,'layers'))).filter(name=>name.endsWith('.png')).sort();
assert.deepEqual(diskNames,Object.keys(manifest.layers).sort(),'No debe haber capas antiguas fuera del manifiesto');
assert.equal(Object.values(manifest.layers).filter(info=>info.kind==='tail_segment').length,8);
assert.equal(Object.values(manifest.layers).filter(info=>info.kind==='loose_wisp').length,3);
for(const [name,info] of Object.entries(manifest.layers)) {
  const visited=new Set([name]);let parent=info.parent;
  while(parent){assert.ok(!visited.has(`${parent}.png`),`Ciclo de pivotes: ${name}`);visited.add(`${parent}.png`);parent=manifest.layers[`${parent}.png`].parent;}
}
const count=original.width*original.height,accumulated=new Float64Array(count*4);
for(const name of manifest.stack) {
  const image=decoded.get(`${name}.png`);assert.ok(image,name);
  for(let i=0;i<count;i++) {
    const at=i*4,a=image.pixels[at+3]/255;
    for(let k=0;k<3;k++) accumulated[at+k]=image.pixels[at+k]*a+accumulated[at+k]*(1-a);
    accumulated[at+3]=a+accumulated[at+3]*(1-a);
  }
}
let badAlpha=0,changedOpaque=0,maxPremultipliedDelta=0,maxAlphaDelta=0;
for(let i=0;i<count;i++) {
  const at=i*4,a=original.pixels[at+3]/255;
  const alphaDelta=Math.abs(original.pixels[at+3]-accumulated[at+3]*255);maxAlphaDelta=Math.max(maxAlphaDelta,alphaDelta);if(alphaDelta>1)badAlpha++;
  let changed=false;for(let k=0;k<3;k++){const delta=Math.abs(original.pixels[at+k]*a-accumulated[at+k]);maxPremultipliedDelta=Math.max(maxPremultipliedDelta,delta);if(delta>1.1)changed=true;}
  if(changed&&original.pixels[at+3]===255)changedOpaque++;
}
assert.equal(badAlpha,0,'La composición debe conservar la silueta y transparencia originales');
assert.equal(changedOpaque,0,'Los píxeles visibles opacos deben conservar sus colores originales');
assert.ok(maxPremultipliedDelta<=1.1,'Sólo se admite redondeo subpíxel del codificador PNG en bordes transparentes');
const report={status:'passed',phase:1,canvas:manifest.canvas,pngFiles:decoded.size,defaultIndependentPieces:manifest.stack.length,tailSegments:8,looseWisps:3,sourceSha256:manifest.source.sha256,sourceUnchanged:true,changedOpaquePixels:changedOpaque,changedAlphaPixels:badAlpha,maxPremultipliedChannelDelta:maxPremultipliedDelta,maxAlphaDelta,animationImplemented:false,androidIntegrationChanged:false};
await writeFile(join(root,'validation.json'),JSON.stringify(report,null,2)+'\n');
console.log(JSON.stringify(report,null,2));

// Fase 1 solamente: recortes de píxeles originales y reconstrucción de áreas ocultas.
// No hay bucle de animación ni integración con Android en este preparador.
import { readFile, writeFile, mkdir, readdir, mkdtemp, rm } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { spawn } from 'node:child_process';
import { createHash } from 'node:crypto';
import { join, resolve } from 'node:path';
import { tmpdir } from 'node:os';

const root = import.meta.dirname;
const original = await readFile(join(root, 'source/tally_comet.png'));
const bodyPlate = await readFile(join(root, 'raw/cuerpo.png'));
const tailPlate = await readFile(join(root, 'raw/estela_completa.png'));
const png = bytes => `data:image/png;base64,${bytes.toString('base64')}`;
const sourceHash = createHash('sha256').update(original).digest('hex');
const payload = { original:png(original), bodyPlate:png(bodyPlate), tailPlate:png(tailPlate) };

async function preparePuppet(input) {
  const load = src => new Promise((done, fail) => { const image = new Image(); image.onload=()=>done(image); image.onerror=fail; image.src=src; });
  const [original, bodyPlate, tailPlate] = await Promise.all([input.original,input.bodyPlate,input.tailPlate].map(load));
  const W=original.width, H=original.height, N=W*H;
  const canvas=()=>Object.assign(document.createElement('canvas'), {width:W,height:H});
  const sourceCanvas=canvas(), sourceContext=sourceCanvas.getContext('2d',{willReadFrequently:true});
  sourceContext.drawImage(original,0,0);
  const source=sourceContext.getImageData(0,0,W,H).data;
  const platePixels=image=>{const c=canvas(),g=c.getContext('2d');g.drawImage(image,0,0,W,H);return g.getImageData(0,0,W,H).data;};
  const cleanPlate=platePixels(bodyPlate), tailPaint=platePixels(tailPlate);
  const mask=draw=>{const c=canvas(),g=c.getContext('2d');g.fillStyle='white';draw(g);const rgba=g.getImageData(0,0,W,H).data;return Uint8Array.from({length:N},(_,i)=>rgba[i*4+3]>127?1:0);};
  const path=d=>mask(g=>g.fill(new Path2D(d)));
  const ellipse=(x,y,rx,ry,angle=0)=>mask(g=>{g.beginPath();g.ellipse(x,y,rx,ry,angle,0,Math.PI*2);g.fill();});
  const union=(...masks)=>Uint8Array.from({length:N},(_,i)=>masks.some(m=>m[i])?1:0);
  const intersection=(a,b)=>Uint8Array.from({length:N},(_,i)=>a[i]&&b[i]?1:0);
  const insideBody=path('M 390 61 C 433 64 474 99 484 137 C 501 178 474 219 439 238 C 413 255 375 257 340 246 C 303 238 281 211 277 176 C 269 143 283 111 307 91 C 332 71 359 59 390 61 Z');
  const star=ellipse(394,96,25,27,-.2);
  // Primero se limpia una zona algo mayor que el rasgo. Después se conserva en
  // la cabeza la piel cuya diferencia con esa reconstrucción es imperceptible.
  const nearEye=ellipse(372,153,25,30,-.40), farEye=ellipse(453,129,17,26,-.30);
  // Se conservan las luces blancas encerradas en el interior de los ojos.
  const nearShine=ellipse(377,140,6.8,8.5,-.42),farShine=ellipse(452,120,4.4,6.4,-.35);
  const nearPupil=ellipse(369,147,12,15,-.35),farPupil=ellipse(452,128,7.5,12,-.3);
  const eyeMask=union(nearEye,farEye,nearShine,farShine);
  const pupilMask=intersection(union(nearPupil,farPupil),eyeMask);
  const shineMask=intersection(union(nearShine,farShine),eyeMask);
  const brow=ellipse(354,114,8,4,-.70);
  const mouth=ellipse(425,170,27,28,-.3);
  const cheeks=union(ellipse(365,185,23,13,-.32),ellipse(466,153,14,17,.35));
  const frontArm=mask(g=>{const p=new Path2D('M 272 216 C 285 200 310 185 329 185 C 349 184 359 198 356 211 C 353 228 329 239 306 243 C 286 246 269 239 268 230 C 267 224 269 219 272 216 Z');g.fill(p);g.strokeStyle='white';g.lineWidth=6;g.stroke(p);});
  const backArm=path('M 479 128 C 493 119 506 127 507 139 C 512 154 499 174 483 181 L 475 168 Z');
  const wisps=[
    path('M 201 10 C 260 14 325 25 380 48 L 389 65 C 322 47 270 31 234 24 L 201 17 Z'),
    path('M 149 45 C 191 25 237 37 274 54 C 296 64 309 76 320 91 L 301 100 C 272 79 241 68 217 62 C 193 57 171 54 149 51 Z'),
    path('M 170 272 C 191 249 214 239 233 232 L 257 234 L 244 249 C 218 252 194 261 170 272 Z'),
  ];
  const names=['estela_01_base','estela_02','estela_03','estela_04','estela_05','estela_06','estela_07','estela_08_punta',
    'mechon_superior','mechon_medio','mechon_inferior','cuerpo','cabeza','bracito_trasero','bracito',
    'estrella','ojos_abiertos','pupilas','brillos_ojos','cejas','boca_feliz','mejillas'];
  const index=Object.fromEntries(names.map((name,i)=>[name,i]));
  const owner=new Uint8Array(N), cuts=[525,310,268,226,184,142,100,58,0];
  for(let i=0;i<N;i++) {
    const x=i%W,y=Math.floor(i/W);
    let id=cuts.findIndex((right,j)=>j<8&&x<right&&x>=cuts[j+1]);
    id=Math.max(0,id);
    wisps.forEach((m,j)=>{if(m[i]) id=index[names[8+j]];});
    if(insideBody[i]) id=y>=216?index.cuerpo:index.cabeza;
    if(backArm[i]) id=index.bracito_trasero;
    if(frontArm[i]) id=index.bracito;
    if(cheeks[i]) id=index.mejillas;
    if(mouth[i]) id=index.boca_feliz;
    if(brow[i]) id=index.cejas;
    if(eyeMask[i]) id=index.ojos_abiertos;
    if(pupilMask[i]) id=index.pupilas;
    if(shineMask[i]) id=index.brillos_ojos;
    if(star[i]) id=index.estrella;
    owner[i]=id;
  }
  const initialOwnership=new Uint8Array(owner);
  const parts=Object.fromEntries(names.map(name=>[name,new Uint8ClampedArray(N*4)]));
  for(let i=0;i<N;i++) if(source[i*4+3]) parts[names[owner[i]]].set(source.subarray(i*4,i*4+4),i*4);

  // Piel oculta: difusión de los colores vecinos; los píxeles visibles quedan intactos.
  const skinHoles=new Uint8Array(N), skin=new Float32Array(source);
  const faceNames=['estrella','ojos_abiertos','pupilas','brillos_ojos','cejas','boca_feliz','mejillas','bracito'];
  for(let i=0;i<N;i++) if(insideBody[i]&&source[i*4+3]===255&&faceNames.includes(names[owner[i]])) {
    skinHoles[i]=1;
    for(let k=0;k<3;k++) skin[i*4+k]=cleanPlate[i*4+k];
  }
  const holes=Array.from({length:N},(_,i)=>i).filter(i=>skinHoles[i]);
  for(let iteration=0;iteration<1000;iteration++) for(const i of holes) {
    if(i<W||i>=N-W||i%W===0||i%W===W-1) continue;
    for(let k=0;k<3;k++) skin[i*4+k]=(skin[(i-1)*4+k]+skin[(i+1)*4+k]+skin[(i-W)*4+k]+skin[(i+W)*4+k])*.25;
  }
  // Un borde de piel no debe convertirse en un parche rígido que acompañe al ojo.
  // Los rasgos retienen los píxeles con contraste; la piel original vuelve a su pieza.
  for(const i of holes) {
    const contrast=Math.max(...[0,1,2].map(k=>Math.abs(source[i*4+k]-skin[i*4+k])));
    if(contrast<=4)owner[i]=Math.floor(i/W)>=216?index.cuerpo:index.cabeza;
  }
  // Se eliminan motas de piel desconectadas del rasgo. Los contornos se obtienen
  // del componente de color conectado y se amplían sólo un píxel para su borde.
  const contour=(region,test,seedX,seedY)=>{
    const candidate=Uint8Array.from({length:N},(_,i)=>region[i]&&test(i)?1:0);
    let seed=-1,distance=Infinity;
    for(let i=0;i<N;i++)if(candidate[i]){const d=(i%W-seedX)**2+(Math.floor(i/W)-seedY)**2;if(d<distance){distance=d;seed=i;}}
    const connected=new Uint8Array(N),queue=[];
    if(seed>=0){connected[seed]=1;queue.push(seed);}
    for(let at=0;at<queue.length;at++){const i=queue[at];for(const j of [i-1,i+1,i-W,i+W])if(j>=0&&j<N&&Math.abs(j%W-i%W)<=1&&candidate[j]&&!connected[j]){connected[j]=1;queue.push(j);}}
    if(!queue.length)return connected;
    const xs=queue.map(i=>i%W),ys=queue.map(i=>Math.floor(i/W));
    const x0=Math.max(0,Math.min(...xs)-1),x1=Math.min(W-1,Math.max(...xs)+1),y0=Math.max(0,Math.min(...ys)-1),y1=Math.min(H-1,Math.max(...ys)+1);
    const outside=new Uint8Array(N),flood=[y0*W+x0];outside[flood[0]]=1;
    for(let at=0;at<flood.length;at++){const i=flood[at];for(const j of [i-1,i+1,i-W,i+W]){const x=j%W,y=Math.floor(j/W);if(j>=0&&j<N&&x>=x0&&x<=x1&&y>=y0&&y<=y1&&!connected[j]&&!outside[j]){outside[j]=1;flood.push(j);}}}
    for(let y=y0;y<=y1;y++)for(let x=x0;x<=x1;x++)if(!outside[y*W+x])connected[y*W+x]=1;
    const expanded=new Uint8Array(connected);
    for(let i=0;i<N;i++)if(connected[i])for(const d of [-W-1,-W,-W+1,-1,1,W-1,W,W+1]){const j=i+d;if(j>=0&&j<N&&Math.abs(j%W-i%W)<=1&&region[j])expanded[j]=1;}
    return expanded;
  };
  const trueEyes=union(contour(nearEye,i=>source[i*4]<200&&source[i*4+1]<135,372,153),contour(farEye,i=>source[i*4]<200&&source[i*4+1]<135,453,129));
  const trueMouth=contour(mouth,i=>source[i*4+1]<165&&((source[i*4]<180&&source[i*4+1]<120)||(source[i*4]>170&&source[i*4]-source[i*4+1]>55&&source[i*4+2]<190)),425,170);
  const trueStar=contour(star,i=>source[i*4]>239&&source[i*4+1]>204&&source[i*4+2]<219,393,96);
  const trueBrow=contour(brow,i=>source[i*4]<185&&source[i*4+1]<145&&source[i*4+2]-source[i*4]>15,354,114);
  const trueCheeks=union(contour(cheeks,i=>i%W<412&&source[i*4]>225&&source[i*4+1]<195&&source[i*4]-source[i*4+1]>52,366,185),contour(cheeks,i=>i%W>=412&&source[i*4]>225&&source[i*4+1]<195&&source[i*4]-source[i*4+1]>52,466,153));
  const refine=(region,actual,id)=>{for(let i=0;i<N;i++)if(region[i]&&source[i*4+3]===255){if(actual[i])owner[i]=id;else if(owner[i]===id)owner[i]=Math.floor(i/W)>=216?index.cuerpo:index.cabeza;}};
  refine(star,trueStar,index.estrella);refine(mouth,trueMouth,index.boca_feliz);refine(brow,trueBrow,index.cejas);refine(cheeks,trueCheeks,index.mejillas);
  for(let i=0;i<N;i++)if(eyeMask[i]&&source[i*4+3]===255){
    if(trueEyes[i])owner[i]=shineMask[i]?index.brillos_ojos:pupilMask[i]?index.pupilas:index.ojos_abiertos;
    else if([index.ojos_abiertos,index.pupilas,index.brillos_ojos].includes(owner[i]))owner[i]=Math.floor(i/W)>=216?index.cuerpo:index.cabeza;
  }
  const armCore=path('M 272 216 C 285 200 310 185 329 185 C 349 184 359 198 356 211 C 353 228 329 239 306 243 C 286 246 269 239 268 230 C 267 224 269 219 272 216 Z');
  const core=new Uint8Array(N);
  for(const i of holes) {
    let id=initialOwnership[i];
    if(trueEyes[i])id=shineMask[i]?index.brillos_ojos:pupilMask[i]?index.pupilas:index.ojos_abiertos;
    else if(trueMouth[i])id=index.boca_feliz;
    else if(trueStar[i])id=index.estrella;
    else if(trueBrow[i])id=index.cejas;
    else if(armCore[i])id=index.bracito;
    else if(trueCheeks[i])id=index.mejillas;
    else if([index.ojos_abiertos,index.pupilas,index.brillos_ojos].includes(id))id=index.ojos_abiertos;
    owner[i]=id;
    core[i]=trueEyes[i]||trueMouth[i]||trueStar[i]||trueBrow[i]||trueCheeks[i]||armCore[i]?1:0;
  }
  for(const pixels of Object.values(parts))pixels.fill(0);
  for(let i=0;i<N;i++)if(source[i*4+3])parts[names[owner[i]]].set(source.subarray(i*4,i*4+4),i*4);
  // Desmatizado: se reconstruye toda la piel bajo el rasgo, incluido su halo.
  // El núcleo conserva RGB originales; el borde transparente compensa la piel
  // limpia para reproducir el mismo color al volver a ensamblar las piezas.
  for(const i of holes) if(!core[i]) {
    let minimumAlpha=0,contrast=0;
    for(let k=0;k<3;k++){
      const foreground=source[i*4+k],background=Math.round(skin[i*4+k]);
      contrast=Math.max(contrast,Math.abs(foreground-background));
      const needed=foreground>background?(foreground-background)/Math.max(1,255-background):(background-foreground)/Math.max(1,background);
      minimumAlpha=Math.max(minimumAlpha,needed);
    }
    if(contrast===0){parts[names[owner[i]]].fill(0,i*4,i*4+4);continue;}
    const alphaByte=minimumAlpha>.9?255:Math.min(255,Math.max(128,Math.ceil(minimumAlpha*255)+1)),alpha=alphaByte/255;
    const rgba=[0,1,2].map(k=>Math.round((source[i*4+k]-(1-alpha)*Math.round(skin[i*4+k]))/alpha));
    putPixel(parts[names[owner[i]]],i,[...rgba,alphaByte]);
  }
  function putPixel(pixels,i,rgba){pixels.set(rgba,i*4);}
  const put=(part,i,rgba)=>parts[part].set(rgba,i*4);
  const opaqueSkin=i=>[Math.round(skin[i*4]),Math.round(skin[i*4+1]),Math.round(skin[i*4+2]),255];
  for(const i of holes)put(Math.floor(i/W)>=216?'cuerpo':'cabeza',i,opaqueSkin(i));
  // La unión cuerpo/cabeza y el cuello de la estela se prolongan sólo detrás de píxeles opacos.
  for(let i=0;i<N;i++) {
    const x=i%W,y=Math.floor(i/W);
    if(source[i*4+3]!==255) continue;
    if(insideBody[i]&&y>=196&&y<216&&x>322&&x<443) put('cuerpo',i,opaqueSkin(i));
    if(insideBody[i]&&x>=298&&x<405&&y>99&&y<219) put('estela_01_base',i,[tailPaint[i*4],tailPaint[i*4+1],tailPaint[i*4+2],255]);
    // Raíz del brazo trasero, oculta por cabeza/cuerpo.
    if(insideBody[i]&&x>=464&&x<480&&y>=136&&y<168&&!backArm[i]) {
      const sample=(Math.max(138,Math.min(160,y))*W+493)*4;
      put('bracito_trasero',i,[source[sample],source[sample+1],source[sample+2],255]);
    }
  }
  // Solapes ocultos de 8 px entre segmentos: quedan debajo del segmento padre.
  for(let j=1;j<8;j++) for(let i=0;i<N;i++) {
    const x=i%W;
    if(x>=cuts[j]&&x<cuts[j]+8&&owner[i]===j-1&&source[i*4+3]===255) put(names[j],i,[source[i*4],source[i*4+1],source[i*4+2],255]);
  }
  const wispRoots=[[354,48,12],[292,83,14],[237,242,12]];
  wispRoots.forEach(([x,y,r],j)=>{
    const root=ellipse(x,y,r,r);
    for(let i=0;i<N;i++) if(root[i]&&owner[i]===index[names[8+j]]&&source[i*4+3]===255)
      put(names[j],i,[tailPaint[i*4],tailPaint[i*4+1],tailPaint[i*4+2],255]);
  });
  // Iris debajo de pupilas y reflejos: permite desplazar la mirada sin dejar agujeros.
  for(let i=0;i<N;i++) if((owner[i]===index.pupilas||owner[i]===index.brillos_ojos)&&source[i*4+3]===255) {
    const y=Math.floor(i/W), near=nearEye[i]||nearShine[i], f=Math.max(0,Math.min(1,(y-(near?128:107))/(near?51:44)));
    put('ojos_abiertos',i,[38+110*f,21+45*f,76+134*f,255]);
  }
  const toCanvas=pixels=>{const c=canvas();c.getContext('2d').putImageData(new ImageData(pixels,W,H),0,0);return c;};
  const bitmaps=Object.fromEntries(Object.entries(parts).map(([name,pixels])=>[name,toCanvas(pixels)]));
  const extra=(name,draw)=>{const c=canvas();draw(c.getContext('2d'));bitmaps[name]=c;};
  const armRoot=new Uint8ClampedArray(N*4), armRootMask=ellipse(351,207,16,14,-.45);
  for(let i=0;i<N;i++) if(armRootMask[i]&&insideBody[i]&&source[i*4+3]===255&&['cuerpo','cabeza'].includes(names[owner[i]])) {
    const y=Math.floor(i/W),sample=(Math.max(197,Math.min(216,y))*W+341)*4;
    armRoot.set([source[sample],source[sample+1],source[sample+2],255],i*4);
  }
  bitmaps.bracito_raiz=toCanvas(armRoot);
  const stroke=(g,d,width=2.6)=>{g.strokeStyle='#2a164c';g.lineWidth=width;g.lineCap='round';g.lineJoin='round';g.stroke(new Path2D(d));};
  extra('ojos_cerrados',g=>{stroke(g,'M 354 152 Q 370 168 388 151',2.8);stroke(g,'M 442 124 Q 453 137 464 124',2.5);});
  extra('ojos_felices',g=>{stroke(g,'M 354 155 Q 369 136 388 151',2.8);stroke(g,'M 442 128 Q 452 113 464 123',2.5);});
  extra('parpados_cansados',g=>{stroke(g,'M 353 146 Q 370 154 390 144',3);stroke(g,'M 441 121 Q 451 124 465 116',2.8);});
  extra('boca_neutra',g=>stroke(g,'M 411 171 Q 425 174 440 164',2.4));
  extra('boca_triste',g=>stroke(g,'M 411 179 Q 424 164 440 169',2.7));
  extra('boca_sorprendida',g=>{g.save();g.translate(425,173);g.rotate(-.25);const fill=g.createLinearGradient(0,-12,0,12);fill.addColorStop(0,'#281044');fill.addColorStop(1,'#76396d');g.fillStyle=fill;g.beginPath();g.ellipse(0,0,8,12,0,0,Math.PI*2);g.fill();g.restore();});
  extra('boca_hablando_a',g=>g.drawImage(bitmaps.boca_feliz,400,146,50,50,401,151,47,38));
  extra('boca_hablando_b',g=>g.drawImage(bitmaps.boca_feliz,400,146,50,50,406,158,36,24));
  extra('boca_hablando_c',g=>g.drawImage(bitmaps.boca_feliz,400,146,50,50,409,161,29,18));
  extra('ceja_derecha',g=>stroke(g,'M 444 103 Q 451 96 460 99',2));
  // Cada ojo, pupila, reflejo y mejilla tiene su propia textura y pivote.
  // Las versiones en pareja se conservan como guías, pero no se dibujan duplicadas.
  const split=(sourceName,leftName,rightName,splitX)=>{
    const src=bitmaps[sourceName];
    extra(leftName,g=>g.drawImage(src,0,0,splitX,H,0,0,splitX,H));
    extra(rightName,g=>g.drawImage(src,splitX,0,W-splitX,H,splitX,0,W-splitX,H));
  };
  split('ojos_abiertos','ojo_izquierdo_abierto','ojo_derecho_abierto',412);
  split('pupilas','pupila_izquierda','pupila_derecha',412);
  split('brillos_ojos','brillo_ojo_izquierdo','brillo_ojo_derecho',412);
  split('ojos_cerrados','ojo_izquierdo_cerrado','ojo_derecho_cerrado',412);
  split('ojos_felices','ojo_izquierdo_feliz','ojo_derecho_feliz',412);
  split('parpados_cansados','parpado_izquierdo_cansado','parpado_derecho_cansado',412);
  split('mejillas','mejilla_izquierda','mejilla_derecha',412);
  bitmaps.ceja_izquierda=bitmaps.cejas;
  // Luz adicional separada: el brillo pintado original no se borra ni se recolorea.
  // Estas emisiones opcionales están apagadas en la comparación neutral.
  extra('glow_cuerpo',g=>{g.filter='blur(5px)';g.globalAlpha=.20;g.drawImage(bitmaps.cuerpo,0,0);g.drawImage(bitmaps.cabeza,0,0);});
  extra('glow_estela',g=>{g.filter='blur(4px)';g.globalAlpha=.22;for(const name of names.slice(0,11))g.drawImage(bitmaps[name],0,0);});
  extra('brillo_estrella',g=>{g.filter='blur(3px)';g.globalAlpha=.45;g.drawImage(bitmaps.estrella,0,0);});
  for(let j=0;j<3;j++) extra(`chispa_morada_${j+1}`,g=>{
    const x=262,y=168,r=3+j*1.5;g.save();g.translate(x,y);g.shadowColor='#c995ff';g.shadowBlur=3+j;
    const fill=g.createRadialGradient(0,0,0,0,0,r);fill.addColorStop(0,'#fff4e0');fill.addColorStop(.4,'#e5d6ff');fill.addColorStop(1,'#a78ce5');g.fillStyle=fill;
    g.fill(new Path2D(`M 0 ${-r} Q 1 -1 ${r} 0 Q 1 1 0 ${r} Q -1 1 ${-r} 0 Q -1 -1 0 ${-r} Z`));g.restore();
  });
  const stack=['estela_08_punta','estela_07','estela_06','estela_05','estela_04','estela_03','estela_02','estela_01_base',
    'mechon_superior','mechon_medio','mechon_inferior','bracito_trasero','bracito_raiz','cuerpo','cabeza','mejilla_izquierda','mejilla_derecha','estrella',
    'ojo_izquierdo_abierto','ojo_derecho_abierto','pupila_izquierda','pupila_derecha','brillo_ojo_izquierdo','brillo_ojo_derecho','ceja_izquierda','boca_feliz','bracito'];
  const assembled=canvas(), assembledContext=assembled.getContext('2d',{willReadFrequently:true});
  for(const name of stack) assembledContext.drawImage(bitmaps[name],0,0);
  const assembledData=assembledContext.getImageData(0,0,W,H).data;
  let different=0,maxDelta=0,sum=0,opaqueChanged=0;
  for(let i=0;i<N;i++) {
    let changed=false;
    const a=source[i*4+3]/255,b=assembledData[i*4+3]/255;
    for(let k=0;k<3;k++) {const d=Math.abs(source[i*4+k]*a-assembledData[i*4+k]*b);if(d>1.1) changed=true;maxDelta=Math.max(maxDelta,d);sum+=d;}
    if(Math.abs(source[i*4+3]-assembledData[i*4+3])>1) changed=true;
    if(changed) {different++;if(source[i*4+3]===255) opaqueChanged++;}
  }
  const inspect=c=>{const rgba=c.getContext('2d').getImageData(0,0,W,H).data;let visible=0,transparent=0,x0=W,y0=H,x1=-1,y1=-1;for(let i=0;i<N;i++){const a=rgba[i*4+3];if(a){visible++;x0=Math.min(x0,i%W);x1=Math.max(x1,i%W);y0=Math.min(y0,Math.floor(i/W));y1=Math.max(y1,Math.floor(i/W));}else transparent++;}return {visiblePixels:visible,transparentPixels:transparent,bounds:x1<0?null:[x0,y0,x1+1,y1+1]};};
  const pivots={cuerpo:[385,216],cabeza:[385,174],bracito:[344,211],bracito_trasero:[483,149],estrella:[393,96],ojos_abiertos:[411,144],pupilas:[411,144],brillos_ojos:[411,144],cejas:[354,114],ceja_derecha:[453,101],mejillas:[414,170],boca_feliz:[425,172],
    mechon_superior:[354,48],mechon_medio:[292,83],mechon_inferior:[237,242],glow_cuerpo:[385,168],glow_estela:[315,164],brillo_estrella:[393,96],ceja_izquierda:[354,114],bracito_raiz:[344,211]};
  for(const name of Object.keys(bitmaps)) {
    if(/^(ojo_|pupila_|brillo_ojo_|parpado_)/.test(name)&&name.includes('izquierd'))pivots[name]=[372,153];
    if(/^(ojo_|pupila_|brillo_ojo_|parpado_)/.test(name)&&name.includes('derech'))pivots[name]=[453,129];
    if(name==='mejilla_izquierda')pivots[name]=[366,185];
    if(name==='mejilla_derecha')pivots[name]=[466,153];
  }
  const chainPivots=[[315,164],[284,170],[242,185],[200,206],[158,235],[116,260],[74,287],[32,310]];
  names.slice(0,8).forEach((name,i)=>pivots[name]=chainPivots[i]);
  const files={};
  for(const [name,c] of Object.entries(bitmaps)) {
    const guide=['ojos_abiertos','pupilas','brillos_ojos','cejas','mejillas','ojos_cerrados','ojos_felices','parpados_cansados'].includes(name);
    const kind=guide?'guide':name.startsWith('estela_')?'tail_segment':name.startsWith('mechon_')?'loose_wisp':name.startsWith('boca_')?'mouth':name.startsWith('chispa_')?'particle':name.startsWith('ojo_')||name.startsWith('parpado_')?'eye':name.startsWith('pupila_')?'pupil':name.startsWith('mejilla_')?'cheek':name.startsWith('glow_')||name==='brillo_estrella'?'light':name;
    const order=stack.indexOf(name), stats=inspect(c);
    const parent=name==='cuerpo'?null:name==='cabeza'?'cuerpo':kind==='tail_segment'?(name===names[0]?'cuerpo':names[names.indexOf(name)-1]):name==='mechon_superior'?'estela_01_base':name==='mechon_medio'?'estela_02':name==='mechon_inferior'?'estela_03':name==='bracito_trasero'?'cuerpo':name==='bracito_raiz'?'bracito':name==='glow_cuerpo'?'cuerpo':name==='glow_estela'?'estela_01_base':name==='brillo_estrella'?'estrella':kind==='particle'?'estela_08_punta':name.startsWith('pupila_')||name.startsWith('brillo_ojo_')?`ojo_${name.includes('izquierd')?'izquierdo':'derecho'}_abierto`:'cabeza';
    const reconstructed=['cuerpo','cabeza','estela_01_base','bracito_trasero','bracito_raiz','ojos_abiertos','ojo_izquierdo_abierto','ojo_derecho_abierto'].includes(name)||kind==='tail_segment';
    const created=kind==='particle'||kind==='light'||name.includes('cerrado')||(name.includes('feliz')||name.includes('felices'))&&name!=='boca_feliz'||name.includes('cansado')||name==='ceja_derecha'||kind==='mouth'&&name!=='boca_feliz';
    files[`${name}.png`]={data:c.toDataURL('image/png'),kind,pivot:pivots[name]??(kind==='mouth'?[425,172]:kind==='particle'?[262,168]:[411,144]),parent,defaultVisible:order>=0,drawOrder:order,provenance:created?'reconstruccion_por_codigo':reconstructed?'pixeles_originales_con_relleno_oculto':'recorte_de_pixeles_originales',...stats};
  }
  files['ensamblado_feliz.png']={data:assembled.toDataURL('image/png'),kind:'assembly',...inspect(assembled)};
  return {width:W,height:H,files,stack,cuts,validation:{differentPixels:different,opaqueChangedPixels:opaqueChanged,maxPremultipliedChannelDelta:maxDelta,meanPremultipliedChannelDelta:sum/(N*3),sourceVisiblePixels:Array.from({length:N},(_,i)=>source[i*4+3]>0?1:0).reduce((a,b)=>a+b,0),hiddenSkinPixels:holes.length},source:input.original};
}

const cache=join(process.env.LOCALAPPDATA??'', 'ms-playwright');
const installed=await readdir(cache).catch(()=>[]);
const chromePath=process.env.CHROME_PATH ?? installed.filter(name=>/^chromium-\d+$/.test(name)).map(name=>join(cache,name,'chrome-win64/chrome.exe')).find(existsSync)
  ?? 'C:/Program Files/Google/Chrome/Application/chrome.exe';
const profile=await mkdtemp(join(tmpdir(),'Tally-layer-preparation-'));
const browser=spawn(chromePath,['--headless=new','--disable-gpu','--no-first-run','--remote-debugging-port=0',`--user-data-dir=${profile}`,'about:blank'],{windowsHide:true,stdio:'ignore'});
const wait=async read=>{const until=Date.now()+20_000;while(Date.now()<until){try{const value=await read();if(value)return value;}catch{}await new Promise(r=>setTimeout(r,100));}throw new Error('Chrome did not become ready');};
let socket;
try {
  const port=await wait(async()=>Number((await readFile(join(profile,'DevToolsActivePort'),'utf8')).split('\n')[0]));
  const target=await fetch(`http://127.0.0.1:${port}/json/new?about:blank`,{method:'PUT'}).then(r=>r.json());
  socket=new WebSocket(target.webSocketDebuggerUrl);await new Promise((done,fail)=>{socket.addEventListener('open',done,{once:true});socket.addEventListener('error',fail,{once:true});});
  let sequence=0;const pending=new Map();
  socket.addEventListener('message',event=>{const m=JSON.parse(event.data);if(!m.id)return;const p=pending.get(m.id);pending.delete(m.id);if(m.error)p.reject(new Error(m.error.message));else p.resolve(m.result);});
  const cdp=(method,params={})=>new Promise((done,fail)=>{const id=++sequence;pending.set(id,{resolve:done,reject:fail});socket.send(JSON.stringify({id,method,params}));});
  const run=await cdp('Runtime.evaluate',{expression:`(${preparePuppet.toString()})(${JSON.stringify(payload)})`,awaitPromise:true,returnByValue:true});
  if(run.exceptionDetails) throw new Error(JSON.stringify(run.exceptionDetails));
  const result=run.result.value;
  await mkdir(join(root,'layers'),{recursive:true});
  const manifest={phase:1,status:'pending-user-review',canvas:{width:result.width,height:result.height},source:{file:'source/tally_comet.png',sha256:sourceHash},stack:result.stack,tailCutsX:result.cuts,layers:{},validation:result.validation};
  for(const [name,{data,...metadata}] of Object.entries(result.files)) {
    await writeFile(join(root,'layers',name),Buffer.from(data.split(',')[1],'base64'));
    manifest.layers[name]={file:`layers/${name}`,...metadata};
  }
  await writeFile(join(root,'manifest.json'),JSON.stringify(manifest,null,2)+'\n');
  console.log(JSON.stringify({canvas:manifest.canvas,layers:Object.keys(manifest.layers).length,validation:manifest.validation},null,2));
} finally {socket?.close();browser.kill();if(browser.exitCode===null)await new Promise(done=>browser.once('exit',done));await rm(profile,{recursive:true,force:true}).catch(()=>{});}

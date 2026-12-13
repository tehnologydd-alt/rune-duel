import fs from 'node:fs';
function refine(input,kind){
 const d=new DataView(input.buffer,input.byteOffset,input.byteLength),len=d.getUint32(12,true),j=JSON.parse(Array.from(input.slice(20,20+len),v=>String.fromCharCode(v)).join("")),old=input.slice(28+len,28+len+d.getUint32(20+len,true));
 if(j.asset.generator!=="Rune Duel "+kind+" art pass 1")throw Error("Unexpected source "+j.asset.generator);
 const originalNodes=JSON.stringify(j.nodes), originalPositions=j.meshes.flatMap(m=>m.primitives.map(p=>p.attributes.POSITION));
 const bin=[];const oldViews=j.bufferViews;
 // Preserve accessor indexes and exact geometry. Drop unused first-pass PNG payloads.
 const referenced=new Set(j.accessors.map(a=>a.bufferView));
 j.bufferViews=oldViews.map((v,i)=>{if(!referenced.has(i))return null;while(bin.length%4)bin.push(0);const offset=bin.length;for(const n of old.slice(v.byteOffset||0,(v.byteOffset||0)+v.byteLength))bin.push(n);return {...v,byteOffset:offset}});
 function view(bytes,target){while(bin.length%4)bin.push(0);const offset=bin.length;for(const n of bytes)bin.push(n);const v={buffer:0,byteOffset:offset,byteLength:bytes.length};if(target)v.target=target;j.bufferViews.push(v);return j.bufferViews.length-1}
 function read(i){const a=j.accessors[i],v=j.bufferViews[a.bufferView],n=a.count*(a.type==="VEC2"?2:3);return Array.from(new Float32Array(new Uint8Array(bin.slice(v.byteOffset+(a.byteOffset||0),v.byteOffset+(a.byteOffset||0)+n*4)).buffer))}
 function uvAttr(a){j.accessors.push({bufferView:view(new Uint8Array(new Float32Array(a).buffer),34962),componentType:5126,count:a.length/2,type:"VEC2"});return j.accessors.length-1}
 const N=256,TAU=Math.PI*2,clamp=(x,a=0,b=1)=>Math.max(a,Math.min(b,x)),mix=(a,b,t)=>a+(b-a)*t;
 function hash(x,y,s){let v=Math.imul(x+173,374761393)^Math.imul(y+281,668265263)^Math.imul(s+11,1274126177);v=Math.imul(v^(v>>>13),1274126177);return ((v^(v>>>16))>>>0)/4294967295}
 // Periodic noise, so repeated UV tiles don't expose a texture boundary.
 function noise(x,y,cells,s){const fx=x*cells/N,fy=y*cells/N,ix=Math.floor(fx),iy=Math.floor(fy);let u=fx-ix,v=fy-iy;u=u*u*(3-2*u);v=v*v*(3-2*v);const h=(a,b)=>hash((a%cells+cells)%cells,(b%cells+cells)%cells,s);return mix(mix(h(ix,iy),h(ix+1,iy),u),mix(h(ix,iy+1),h(ix+1,iy+1),u),v)}
 function fb(x,y,s){return .51*noise(x,y,4,s)+.26*noise(x,y,11,s+1)+.14*noise(x,y,27,s+2)+.06*noise(x,y,63,s+3)+.03*noise(x,y,113,s+4)}
 function voronoi(x,y,cells,s){let X=x*cells/N+(noise(x,y,8,s+3)-.5)*.7,Y=y*cells/N+(noise(x,y,9,s+4)-.5)*.7,first=99,second=99,id=0;for(let i=Math.floor(X)-1;i<=Math.floor(X)+1;i++)for(let k=Math.floor(Y)-1;k<=Math.floor(Y)+1;k++){let a=(i%cells+cells)%cells,b=(k%cells+cells)%cells,d=(X-i-hash(a,b,s))**2+(Y-k-hash(a,b,s+1))**2;if(d<first){second=first;first=d;id=hash(a,b,s+2)}else if(d<second)second=d}return [Math.sqrt(second)-Math.sqrt(first),id]}
 // PNG encoder with real zlib/DEFLATE compression (fixed Huffman and LZ77).
 const be=n=>[n>>>24&255,n>>>16&255,n>>>8&255,n&255];
 function crc(a){let c=0xffffffff;for(const v of a){c^=v;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0)}return (c^0xffffffff)>>>0}
 function zlib(raw){
  const out=[0x78,0x01];let buf=0,bits=0;
  function put(v,n){buf|=v<<bits;bits+=n;while(bits>=8){out.push(buf&255);buf>>>=8;bits-=8}}
  function rev(v,n){let x=0;for(let i=0;i<n;i++)x=(x<<1)|((v>>>i)&1);return x}
  function lit(v){if(v<=143)put(rev(48+v,8),8);else if(v<=255)put(rev(400+v-144,9),9);else if(v<=279)put(rev(v-256,7),7);else put(rev(192+v-280,8),8)}
  const lb=[3,4,5,6,7,8,9,10,11,13,15,17,19,23,27,31,35,43,51,59,67,83,99,115,131,163,195,227,258],le=[0,0,0,0,0,0,0,0,1,1,1,1,2,2,2,2,3,3,3,3,4,4,4,4,5,5,5,5,0];
  const db=[1,2,3,4,5,7,9,13,17,25,33,49,65,97,129,193,257,385,513,769,1025,1537,2049,3073,4097,6145,8193,12289,16385,24577],de=[0,0,0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7,8,8,9,9,10,10,11,11,12,12,13,13];
  function match(n,dist){let l=lb.length-1;while(lb[l]>n)l--;lit(257+l);put(n-lb[l],le[l]);let k=db.length-1;while(db[k]>dist)k--;put(rev(k,5),5);put(dist-db[k],de[k])}
  put(1,1);put(1,2);const head=new Int32Array(65536);head.fill(-1);
  const h=i=>((raw[i]*251+raw[i+1])*251+raw[i+2])&65535;
  for(let i=0;i<raw.length;){let n=0,dist=0;if(i+2<raw.length){const key=h(i),p=head[key];head[key]=i;if(p>=0&&(dist=i-p)<=32768){let limit=Math.min(258,raw.length-i);while(n<limit&&raw[p+n]===raw[i+n])n++}}
   if(n>=3){match(n,dist);for(let k=1;k<n&&i+k+2<raw.length;k++)head[h(i+k)]=i+k;i+=n}else{lit(raw[i]);i++}}
  lit(256);if(bits)out.push(buf&255);let A=1,B=0;for(const v of raw){A=(A+v)%65521;B=(B+A)%65521}out.push(...be((B<<16)|A));return out
 }
 function png(pixel){const raw=new Uint8Array(N*(1+N*3));let prev=new Uint8Array(N*3),at=0;for(let y=0;y<N;y++){const row=new Uint8Array(N*3);for(let x=0;x<N;x++){let p=pixel(x,y);for(let q=0;q<3;q++)row[3*x+q]=Math.round(clamp(p[q],0,255))}
   // Paeth-like selectable horizontal or vertical predictor.
   let sub=0,up=0;for(let k=0;k<row.length;k++){let a=(row[k]-(k>=3?row[k-3]:0))&255,b=(row[k]-prev[k])&255;sub+=Math.min(a,256-a);up+=Math.min(b,256-b)}
   const mode=sub<up?1:2;raw[at++]=mode;for(let k=0;k<row.length;k++)raw[at++]=(row[k]-(mode===1?(k>=3?row[k-3]:0):prev[k]))&255;prev=row}
  function chunk(n,b){const c=Array.from(n,x=>x.charCodeAt(0)).concat(b);return be(b.length).concat(c,be(crc(c)))}
  return [137,80,78,71,13,10,26,10].concat(chunk("IHDR",be(N).concat(be(N),[8,2,0,0,0])),chunk("IDAT",zlib(raw)),chunk("IEND",[]))
 }
 j.images=[];j.textures=[];j.samplers=[{magFilter:9729,minFilter:9987,wrapS:10497,wrapT:10497}];
 function tex(name,pixel){const data=png(pixel);j.images.push({name,bufferView:view(data),mimeType:"image/png"});j.textures.push({source:j.images.length-1,sampler:0});return j.textures.length-1}
 // Bake coherent albedo, height-derived tangent normals and roughness.
 function surface(name,field,strength){
  const heights=new Float32Array(N*N),rough=new Float32Array(N*N),metal=new Float32Array(N*N),colors=new Uint8Array(N*N*3);
  for(let y=0;y<N;y++)for(let x=0;x<N;x++){let i=y*N+x,v=field(x,y);heights[i]=v.h;rough[i]=v.r;metal[i]=v.m||0;for(let k=0;k<3;k++)colors[i*3+k]=Math.round(clamp(v.c[k],0,255))}
  const idx=(x,y)=>((y+N)%N)*N+(x+N)%N;
  const a=tex(name+" / base color",(x,y)=>{let i=3*idx(x,y);return [colors[i],colors[i+1],colors[i+2]]});
  const n=tex(name+" / tangent normal",(x,y)=>{let dx=(heights[idx(x+1,y)]-heights[idx(x-1,y)])*strength,dy=(heights[idx(x,y+1)]-heights[idx(x,y-1)])*strength,l=Math.hypot(dx,dy,1);return [127.5-127.5*dx/l,127.5-127.5*dy/l,127.5+127.5/l]});
  const r=tex(name+" / roughness metalness",(x,y)=>{let i=idx(x,y);return [255,rough[i]*255,metal[i]*255]});return {a,n,r}
 }
 function material(i,maps,factor,normalScale){const m=j.materials[i],p=m.pbrMetallicRoughness;p.baseColorTexture={index:maps.a};p.baseColorFactor=factor;p.roughnessFactor=1;p.metallicFactor=1;p.metallicRoughnessTexture={index:maps.r};m.normalTexture={index:maps.n,scale:normalScale}}
 if(kind==="guardian"){
  const stone=surface("Fractured weathered stone",(x,y)=>{const [edge,id]=voronoi(x,y,7,21),n=fb(x,y,37),fine=noise(x,y,92,18),crack=1-clamp(edge/.075),chip=clamp((noise(x,y,33,44)-.67)*3.5)*clamp(1-edge/.23),grain=fb(x,y,61);let v=142+57*n+19*(id-.5)+18*(fine-.5)-69*crack-35*chip;let moss=clamp((noise(x,y,5,76)-.60)*1.8);return {c:[v*(1-.13*moss),v*(1+.04*moss),v*(.99-.13*moss)],h:.47*n+.12*grain+.05*fine-.27*crack-.15*chip,r:clamp(.78+.15*crack+.09*(1-n)),m:0}},2.7);
  const iron=surface("Pitted forged iron",(x,y)=>{let n=fb(x,y,17),p=clamp((.34-noise(x,y,51,12))*4),s=clamp((noise(x*2,y*.15,71,31)-.83)*6),rust=clamp((noise(x,y,9,45)-.62)*2.4),v=132+68*n+32*s-49*p;return {c:[v+22*rust,v-12*rust,v-25*rust],h:.19*n-.19*p+.055*s,r:clamp(.46+.32*rust+.19*p),m:clamp(.83-.65*rust)}},1.8);
  const bronze=surface("Worn engraved bronze",(x,y)=>{let n=fb(x,y,51),ox=clamp((noise(x,y,8,32)-.54)*2.3),v=188+37*n,groove=Math.exp(-Math.pow(Math.sin(TAU*x/N*4+Math.sin(TAU*y/N*3))/.11,2));return {c:[mix(v,85,ox)-22*groove,mix(v*.76,133,ox)-15*groove,mix(v*.43,122,ox)],h:.14*n-.085*groove-.10*ox,r:.36+.39*ox,m:.82-.55*ox}},1.7);
  material(0,stone,[.60,.65,.67,1],.80);material(1,stone,[.86,.84,.80,1],.90);material(2,iron,[.55,.59,.62,1],.65);material(3,bronze,[.92,.82,.67,1],.65);
 }else if(kind==="witch"){
  const cloth=surface("Velvet and fine woven fibers",(x,y)=>{let n=fb(x,y,11),weave=Math.cos(TAU*x/4)*Math.cos(TAU*y/4),v=168+42*n+9*weave;return {c:[v,v*.97,v*1.04],h:.10*n+.022*weave,r:.85+.09*n}},1.4);
  const brocade=surface("Silver frost embroidered damask",(x,y)=>{let u=(x%64)-32,v=(y%64)-32,r=Math.hypot(u,v),theta=Math.atan2(v,u),petal=Math.abs(r-(15+6*Math.cos(6*theta))),snow=Math.min(Math.abs(u),Math.abs(.5*u+.866*v),Math.abs(.5*u-.866*v)),line=Math.max(clamp(1-petal/1.5),r<11?clamp(1-snow/1.25):0),n=fb(x,y,21),base=150+47*n;return {c:[mix(base*.81,225,line),mix(base*.83,222,line),mix(base,235,line)],h:.075*n+.13*line,r:.87-.24*line,m:.30*line}},1.9);
  const metal=surface("Antique jewelry and engraved silver",(x,y)=>{let n=fb(x,y,31),pat=clamp((noise(x,y,13,31)-.64)*2.2),v=184+48*n;return {c:[v-22*pat,v-15*pat,v-6*pat],h:.08*n-.055*pat,r:.34+.34*pat,m:.80-.38*pat}},1.2);
  const ice=surface("Fractured translucent-looking ice",(x,y)=>{let [e,id]=voronoi(x,y,5,62),f=1-clamp(e/.05),n=fb(x,y,55),v=160+74*n+21*id;return {c:[v-30+30*f,v+3+22*f,v+22],h:.13*n-.12*f,r:.24+.20*f}},2.0);
  const leather=surface("Fine grain leather",(x,y)=>{let [e]=voronoi(x,y,35,9),n=fb(x,y,19),h=clamp(e/.13),v=151+56*n+19*h;return {c:[v,v*.93,v*.86],h:.11*n+.04*h,r:.70+.18*n}},1.5);
  material(0,cloth,[.18,.09,.30,1],.5);material(1,cloth,[.35,.16,.46,1],.5);material(2,brocade,[.48,.35,.65,1],.65);material(3,metal,[.91,.74,.43,1],.35);material(7,leather,[.34,.25,.38,1],.55);material(8,metal,[.58,.66,.76,1],.35);material(10,metal,[.87,.92,.98,1],.35);material(6,ice,[.38,.79,.98,1],.65);
  // Separate subtle face and anisotropic-looking hair color, not noisy normals.
  const skin=tex("Soft skin color",(x,y)=>{let n=fb(x,y,14),v=224+16*n;return [v,v*.96,v*.94]});
  const hair=tex("Fine flowing hair color",(x,y)=>{let a=Math.sin(TAU*x/5+1.5*Math.sin(TAU*y/N*2)),n=noise(x,y,11,39),v=139+61*n+14*a;return [v*.94,v*.97,v]});
  j.materials[4].pbrMetallicRoughness.baseColorTexture={index:skin};j.materials[4].pbrMetallicRoughness.baseColorFactor=[.84,.69,.62,1];
  j.materials[5].pbrMetallicRoughness.baseColorTexture={index:hair};j.materials[5].pbrMetallicRoughness.baseColorFactor=[.24,.17,.22,1];
 }else{
  const scales=surface("Overlapping reptile scutes",(x,y)=>{let best=9,shade=.5,tip=0;for(let row=Math.floor(y/16)-1;row<=Math.floor(y/16)+1;row++){let off=(row&1)*8;for(let col=Math.floor((x-off)/16)-1;col<=Math.floor((x-off)/16)+1;col++){let u=(x-off-16*col-8)/8,v=(y-row*16-8)/9,dist=Math.max(Math.abs(u)*.94,Math.abs(v+.08)*.72+Math.abs(u)*.48);if(dist<best){best=dist;shade=hash((col%16+16)%16,(row%16+16)%16,23);tip=v}}}let h=clamp((1-best)*4.2),n=fb(x,y,91),v=77+117*h+35*n+27*(shade-.5)+12*tip*h;return {c:[v,v*.94,v*.88],h:.37*h+.12*n+.075*tip*h,r:.77-.27*h+.13*n,m:0}},3.1);
  const belly=surface("Overlapping abdominal plates",(x,y)=>{let f=(y+.8*Math.sin(TAU*x/N*2))%32;if(f<0)f+=32;let edge=clamp(Math.min(f,32-f)/3),n=fb(x,y,81),v=121+77*edge+26*n;return {c:[v,v*.96,v*.86],h:.25*edge+.15*n+.07*f/32,r:.65+.18*(1-edge)}},2.0);
  const membrane=surface("Leathery wing membrane with capillaries",(x,y)=>{let n=fb(x,y,52),a=Math.abs(Math.sin(TAU*(x*3+y*5)/N+1.6*Math.sin(TAU*y/N))),b=Math.abs(Math.sin(TAU*(x*8-y*3)/N+2.0*noise(x,y,8,62))),vein=Math.exp(-a*a*90),cap=Math.exp(-b*b*180),v=136+65*n-33*vein-16*cap;return {c:[v,v*.89,v*.82],h:.20*n+.09*vein+.036*cap,r:.77+.14*n}},2.3);
  const horn=surface("Striated keratin and horn growth rings",(x,y)=>{let n=fb(x,y,11),ring=.5+.5*Math.cos(TAU*y/24+.7*Math.sin(TAU*x/N*3)),grain=noise(x*3,y*.12,28,33),v=167+48*n+23*ring+16*grain;return {c:[v,v*.95,v*.85],h:.13*n+.075*ring+.04*grain,r:.57+.19*n}},1.6);
  material(0,scales,[.42,.13,.07,1],.82);material(1,scales,[.78,.26,.12,1],.82);material(2,belly,[.83,.47,.22,1],.65);material(3,membrane,[.51,.16,.11,1],.62);material(4,scales,[.52,.18,.09,1],.72);material(5,horn,[.88,.71,.45,1],.65);material(6,horn,[.97,.87,.66,1],.65);material(9,scales,[.64,.23,.12,1],.82);
 }
 // One UV coordinate system per triangle; use cylindrical wrap for rounded
 // forms and stable planar projection for hard plates. No geometry edits.
 function uvFor(p,n,mode){
  const out=[];let min=[Infinity,Infinity,Infinity],max=[-Infinity,-Infinity,-Infinity];for(let i=0;i<p.length;i++){let k=i%3;min[k]=Math.min(min[k],p[i]);max[k]=Math.max(max[k],p[i])}
  const normalized=(v,k)=>(v-min[k])/Math.max(.0001,max[k]-min[k]);
  for(let i=0;i<p.length;i+=9){
   if(mode==="planar"){const a=[0,0,0];for(let k=0;k<3;k++)for(let q=0;q<3;q++)a[q]+=Math.abs(n[i+k*3+q]);let axis=a.indexOf(Math.max(...a));const axes=axis===0?[2,1]:axis===1?[0,2]:[0,1];for(let k=0;k<3;k++)out.push(normalized(p[i+k*3+axes[0]],axes[0]),normalized(p[i+k*3+axes[1]],axes[1]));}
   else if(mode==="wing"){for(let k=0;k<3;k++)out.push(normalized(p[i+k*3+2],2),normalized(p[i+k*3+1],1))}
   else {let axis=mode==="z"?2:1,radial=axis===2?[0,1]:[0,2],u=[];for(let k=0;k<3;k++){let q=i+k*3;u.push(Math.atan2(p[q+radial[1]],p[q+radial[0]])/TAU+.5)}if(Math.max(...u)-Math.min(...u)>.5)u=u.map(v=>v<.5?v+1:v);for(let k=0;k<3;k++)out.push(u[k],normalized(p[i+k*3+axis],axis))}
  }return out
 }
 const cache=new Map();
 for(let i=0;i<j.meshes.length;i++)for(const p of j.meshes[i].primitives){const a=p.attributes,m=j.materials[p.material];if(!m.pbrMetallicRoughness.baseColorTexture)continue;
  let mode=kind==="guardian"?"planar":kind==="witch"?(i===11||i===15?"planar":i===10||i===12||i===13||i===14?"y":i===4||i===5?"z":"y"):(i>=14&&i<=17?"wing":"y");
  if(kind==="dragon"&&i<10&&[0,1,2,9].includes(i))mode="z";
  const k=[a.POSITION,a.NORMAL,mode].join(":");if(!cache.has(k))cache.set(k,uvAttr(uvFor(read(a.POSITION),read(a.NORMAL),mode)));a.TEXCOORD_0=cache.get(k)
 }
 // Remove dropped buffer-view slots and remap references, retaining accessors.
 const remap=new Map(),compact=[];for(let i=0;i<j.bufferViews.length;i++)if(j.bufferViews[i]){remap.set(i,compact.length);compact.push(j.bufferViews[i])}
 for(const a of j.accessors)a.bufferView=remap.get(a.bufferView);for(const im of j.images)im.bufferView=remap.get(im.bufferView);j.bufferViews=compact;
 if(originalNodes!==JSON.stringify(j.nodes)||JSON.stringify(originalPositions)!==JSON.stringify(j.meshes.flatMap(m=>m.primitives.map(p=>p.attributes.POSITION))))throw Error("Geometry or joints changed");
 while(bin.length%4)bin.push(0);j.buffers[0].byteLength=bin.length;j.asset.generator="Rune Duel "+kind+" material pass 2";
 const js=Array.from(JSON.stringify(j),x=>x.charCodeAt(0));while(js.length%4)js.push(32);const out=new Uint8Array(28+js.length+bin.length),v=new DataView(out.buffer);[0x46546c67,2,out.length,js.length,0x4e4f534a].forEach((n,i)=>v.setUint32(i*4,n,true));out.set(js,20);v.setUint32(20+js.length,bin.length,true);v.setUint32(24+js.length,0x004e4942,true);out.set(bin,28+js.length);
 return {out,stats:{kind,bytes:out.length,textures:j.textures.length,normalMaterials:j.materials.filter(m=>m.normalTexture).length,nodes:j.nodes.length,meshCount:j.meshes.length,uvLayouts:cache.size}}
}
const [kind,input,output]=process.argv.slice(2);if(!kind||!input||!output)throw Error('Usage: node scripts/refine_materials.mjs guardian|witch|dragon input.glb.b64 output.glb.b64');const {out,stats}=refine(Buffer.from(fs.readFileSync(input,'utf8'),'base64'),kind);fs.writeFileSync(output,Buffer.from(out).toString('base64')+'\n');console.log(stats);

import fs from 'node:fs';
function detailWitch(input){
 const d=new DataView(input.buffer,input.byteOffset,input.byteLength),len=d.getUint32(12,true),j=JSON.parse(Array.from(input.slice(20,20+len),c=>String.fromCharCode(c)).join("")),bin=Array.from(input.slice(28+len,28+len+d.getUint32(20+len,true)));
 if(j.textures)throw Error("Already detailed");
 const before=j.nodes.map(n=>JSON.parse(JSON.stringify(n)));
 function view(data,target){while(bin.length%4)bin.push(0);let off=bin.length;for(const v of data)bin.push(v);const b={buffer:0,byteOffset:off,byteLength:data.length};if(target)b.target=target;j.bufferViews.push(b);return j.bufferViews.length-1}
 function attr(a,w,position=false){let x={bufferView:view(new Uint8Array(new Float32Array(a).buffer),34962),componentType:5126,count:a.length/w,type:w===2?"VEC2":"VEC3"};if(position){x.min=[Infinity,Infinity,Infinity];x.max=[-Infinity,-Infinity,-Infinity];for(let i=0;i<a.length;i++){x.min[i%3]=Math.min(x.min[i%3],a[i]);x.max[i%3]=Math.max(x.max[i%3],a[i])}}j.accessors.push(x);return j.accessors.length-1}
 function read(i){const v=j.bufferViews[j.accessors[i].bufferView];return Array.from(new Float32Array(new Uint8Array(bin.slice(v.byteOffset,v.byteOffset+v.byteLength)).buffer))}
 const be=n=>[n>>>24&255,n>>>16&255,n>>>8&255,n&255];
 function crc(a){let c=0xffffffff;for(const v of a){c^=v;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0)}return (c^0xffffffff)>>>0}
 function png(w,h,pixel){const raw=[];for(let y=0;y<h;y++){raw.push(0);for(let x=0;x<w;x++)raw.push(...pixel(x,y).map(v=>Math.round(Math.min(255,Math.max(0,v)))))}
 const z=[120,1];let A=1,B=0;for(let i=0;i<raw.length;i+=65535){let n=Math.min(65535,raw.length-i),m=(~n)&65535;z.push(i+n===raw.length?1:0,n&255,n>>>8,m&255,m>>>8);for(let k=i;k<i+n;k++){let v=raw[k];z.push(v);A=(A+v)%65521;B=(B+A)%65521}}z.push(...be((B<<16)|A));
 function chunk(n,b){let c=Array.from(n,x=>x.charCodeAt(0)).concat(b);return be(b.length).concat(c,be(crc(c)))}
 return [137,80,78,71,13,10,26,10].concat(chunk("IHDR",be(w).concat(be(h),[8,2,0,0,0])),chunk("IDAT",z),chunk("IEND",[]))}
 function hash(x,y,s){let v=Math.imul(x+173,374761393)^Math.imul(y+281,668265263)^Math.imul(s+11,1274126177);v=Math.imul(v^(v>>>13),1274126177);return ((v^(v>>>16))>>>0)/4294967295}
 function noise(x,y,scale,seed){let fx=x/scale,fy=y/scale,ix=Math.floor(fx),iy=Math.floor(fy),u=fx-ix,v=fy-iy;u=u*u*(3-2*u);v=v*v*(3-2*v);return (hash(ix,iy,seed)*(1-u)+hash(ix+1,iy,seed)*u)*(1-v)+(hash(ix,iy+1,seed)*(1-u)+hash(ix+1,iy+1,seed)*u)*v}
 function weave(x,y){return 187+20*noise(x,y,13,31)+9*Math.cos(x*Math.PI/2)*Math.cos(y*Math.PI/2)+13*(hash(x,y,8)-.5)}
 j.images=[];j.textures=[];j.samplers=[{magFilter:9729,minFilter:9987,wrapS:10497,wrapT:10497}];
 function tex(name,pixel){j.images.push({name,bufferView:view(png(128,128,pixel)),mimeType:"image/png"});j.textures.push({source:j.images.length-1,sampler:0});return j.textures.length-1}
 const velvet=tex("Velvet woven threads",(x,y)=>{let v=weave(x,y);return [v*.94,v*.96,v*1.10]});
 const brocade=tex("Frost embroidered brocade",(x,y)=>{let v=weave(x,y),u=x%32-16,w=y%32-16,r=Math.hypot(u,w),line=Math.min(Math.abs(u),Math.abs(w),Math.abs(u-w)*.707,Math.abs(u+w)*.707),f=(r<12&&line<1.1)||Math.abs(r-11)<.7;return f?[193,202,222]:[v*.82,v*.87,v*1.09]});
 const gold=tex("Engraved antique silver gold",(x,y)=>{let v=180+55*noise(x,y,12,11)-18*(hash(x,y,4)<.08);let k=Math.abs(Math.sin((x+y)*.13)*Math.sin((x-y)*.13));return [v+15*k,v*.94+8*k,v*.78+12*k]});
 const skin=tex("Subtle skin tone",(x,y)=>{let v=230+12*noise(x,y,19,41)+5*(hash(x,y,3)-.5);return [v,v*.98,v*.97]});
 const hair=tex("Fine hair strands",(x,y)=>{let v=154+75*noise(x+3*Math.sin(y*.08),y*.08,2,61)+12*Math.sin(x*2);return [v*.9,v*.94,v]});
 const ice=tex("Fractured ice crystal",(x,y)=>{let n=noise(x,y,9,77),line=Math.abs(Math.sin(x*.19+y*.09+noise(x,y,16,91)*5));return [120+90*n+38*(line<.12),170+70*n,220+35*n]});
 const mrCloth=tex("Cloth roughness",(x,y)=>[255,200+42*noise(x,y,9,32),0]);
 const mrMetal=tex("Metal roughness and metalness",(x,y)=>[255,90+80*noise(x,y,12,57),178+52*noise(x,y,6,58)]);
 const map=[velvet,velvet,brocade,gold,skin,hair,ice,velvet,gold],factors=[[.13,.065,.23,1],[.30,.13,.40,1],[.40,.28,.55,1],[.66,.48,.23,1],[.79,.62,.55,1],[.18,.13,.18,1],[.35,.76,.98,1],[.25,.17,.29,1],[.32,.39,.49,1]];
 for(let i=0;i<j.materials.length;i++){const m=j.materials[i],p=m.pbrMetallicRoughness;p.baseColorFactor=factors[i];p.baseColorTexture={index:map[i]};if([0,1,2,7].includes(i)){p.roughnessFactor=1;p.metallicFactor=0;p.metallicRoughnessTexture={index:mrCloth}}if([3,8].includes(i)){p.roughnessFactor=1;p.metallicFactor=1;p.metallicRoughnessTexture={index:mrMetal}}if(i===6){p.roughnessFactor=.30;m.emissiveFactor=[.08,.36,.70]}}
 const unit=a=>{const l=Math.hypot(...a)||1;return a.map(v=>v/l)};
 function smooth(p,n){const sums=new Map(),key=(i)=>p.slice(i,i+3).map(v=>Math.round(v*100000)).join(",");for(let i=0;i<p.length;i+=3){const k=key(i),a=sums.get(k)||[0,0,0];for(let q=0;q<3;q++)a[q]+=n[i+q];sums.set(k,a)}const out=[];for(let i=0;i<p.length;i+=3)out.push(...unit(sums.get(key(i))));return out}
 function uvs(p,n,mode){const out=[];let y0=Infinity,y1=-Infinity;for(let i=1;i<p.length;i+=3){y0=Math.min(y0,p[i]);y1=Math.max(y1,p[i])}for(let i=0;i<p.length;i+=9){let us=[];for(let k=0;k<3;k++){const q=i+3*k;us.push(Math.atan2(p[q+2],p[q])/(2*Math.PI)+.5)}if(Math.max(...us)-Math.min(...us)>.5)us=us.map(v=>v<.5?v+1:v);for(let k=0;k<3;k++){let q=i+k*3;if(mode==="cylinder")out.push(us[k],(p[q+1]-y0)/Math.max(.001,y1-y0));else{let a=Math.abs(n[q]),b=Math.abs(n[q+1]),c=Math.abs(n[q+2]);out.push((a>=b&&a>=c?p[q+2]:p[q])+.5,(b>=a&&b>=c?p[q+2]:p[q+1])+.5)}}}return out}
 // Rebuild the two closed skirt surfaces from their existing cross sections,
 // with Catmull-Rom circumferential interpolation and more vertical rings.
 function skirt(p){const rings=new Map();for(let i=0;i<p.length;i+=3){const v=p.slice(i,i+3),k=v[1].toFixed(5),r=rings.get(k)||new Map();r.set(v.map(x=>x.toFixed(5)).join(","),v);rings.set(k,r)}let rows=[...rings.values()].map(r=>[...r.values()].sort((a,b)=>Math.atan2(a[2],a[0])-Math.atan2(b[2],b[0]))).sort((a,b)=>a[0][1]-b[0][1]);if(rows.some(r=>r.length!==rows[0].length))throw Error("Unequal skirt rings");const N=rows[0].length,M=N*3,K=(rows.length-1)*4;
 function cat(a,b,c,d,t){return .5*((2*b)+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t*t*t)}
 function ring(row,u){let x=u*N,k=Math.floor(x),t=x-k;return [0,1,2].map(i=>cat(row[(k+N-1)%N][i],row[k%N][i],row[(k+1)%N][i],row[(k+2)%N][i],t))}
 const grid=[];for(let k=0;k<=K;k++){const a=Math.min(rows.length-2,Math.floor(k/4)),t=k/4-a;grid.push(Array.from({length:M},(_,i)=>{const x=ring(rows[a],i/M),y=ring(rows[a+1],i/M);return x.map((v,q)=>v+(y[q]-v)*t)}))}
 const pos=[],nor=[];function tri(a,b,c){const u=b.map((v,i)=>v-a[i]),v=c.map((v,i)=>v-a[i]),n=unit([u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]]);for(const q of [a,b,c]){pos.push(...q);nor.push(...n)}}
 for(let k=0;k<K;k++)for(let i=0;i<M;i++){let z=(i+1)%M;tri(grid[k][i],grid[k+1][i],grid[k+1][z]);tri(grid[k][i],grid[k+1][z],grid[k][z])}return [pos,smooth(pos,nor)]}
 const beforeTriangles=j.meshes.reduce((s,m)=>s+j.accessors[m.primitives[0].attributes.POSITION].count/3,0);
 for(let i=0;i<j.meshes.length;i++){const a=j.meshes[i].primitives[0].attributes;let p=read(a.POSITION),n=read(a.NORMAL);if([12,13,14].includes(i)){[p,n]=skirt(p);a.POSITION=attr(p,3,true)}else if(i!==6){n=smooth(p,n)}a.NORMAL=attr(n,3);a.TEXCOORD_0=attr(uvs(p,n,i>=9?"cylinder":"planar"),2)}
 const node=n=>{const x=j.nodes.find(v=>v.name===n);if(!x)throw Error(n);return x};
 function add(n,parent,t,s,m,angle=0){const v={name:n,translation:t,scale:s,mesh:m};if(angle)v.rotation=[0,0,Math.sin(angle*Math.PI/360),Math.cos(angle*Math.PI/360)];const i=j.nodes.push(v)-1;node(parent).children.push(i)}
 // Add a separate muted rose material for lips, pale silver jewelry and
 // a dark iris surround without altering the approved hand geometry.
 function duplicateMesh(i,name,material){const p=JSON.parse(JSON.stringify(j.meshes[i]));p.name=name;p.primitives[0].material=material;j.meshes.push(p);return j.meshes.length-1}
 j.materials.push({name:"Cold rose lips",doubleSided:true,pbrMetallicRoughness:{baseColorFactor:[.37,.15,.20,1],metallicFactor:0,roughnessFactor:.75}});const lips=duplicateMesh(4,"Rose lips",9);
 j.materials.push({name:"Silver frost jewelry",pbrMetallicRoughness:{baseColorFactor:[.63,.72,.81,1],metallicFactor:.72,roughnessFactor:.39}});const silver=duplicateMesh(3,"Silver setting",10);
 node("Lips").mesh=lips;
 for(const side of [-1,1]){
  add("Witch brow "+side,"RDJ_Head",[side*.068,.180,.181],[.075,.013,.024],5,side*-10);
  add("Witch upper lash "+side,"RDJ_Head",[side*.068,.159,.191],[.065,.009,.015],5,side*4);
  add("Witch cheek contour "+side,"RDJ_Head",[side*.086,.090,.152],[.075,.08,.045],4,side*12);
  add("Silver earring "+side,"RDJ_Head",[side*.141,.048,.106],[.023,.085,.025],silver);
  add("Ice earring "+side,"RDJ_Head",[side*.141,.004,.112],[.034,.049,.026],6);
  add("Shoulder frost clasp "+side,"RDJ_Torso",[side*.235,.477,.121],[.072,.072,.025],silver);
  add("Shoulder ice clasp "+side,"RDJ_Torso",[side*.235,.477,.142],[.044,.046,.022],6);
  const k=side<0?"L":"R";
  add(k+" cuff jewel","RDJ_"+k+"Forearm",[0,-.275,.096],[.064,.058,.026],6);
  add(k+" cuff silver line","RDJ_"+k+"Forearm",[0,-.229,.084],[.145,.021,.032],silver)
 }
 add("Bodice silver setting","RDJ_Torso",[0,.39,.139],[.143,.164,.042],silver);
 add("Belt silver setting","RDJ_Torso",[0,.07,.150],[.126,.15,.035],silver);
 add("Hood silver crest","RDJ_Head",[0,.35,.171],[.081,.12,.030],silver);
 // Additional crystal facets are on the staff itself, not on the hand.
 for(let i=0;i<4;i++){const a=i*Math.PI/2;add("Staff silver bead "+i,"StaffGrip",[.10*Math.cos(a),.67,.10*Math.sin(a)],[.036,.047,.036],silver)}
 for(let i=0;i<before.length;i++){const a=before[i],b=j.nodes[i];for(const key of ["name","translation","rotation","scale"])if(JSON.stringify(a[key])!==JSON.stringify(b[key]))throw Error("Existing transform changed "+a.name);if(a.children&&!a.children.every((v,k)=>b.children[k]===v))throw Error("Existing child changed")}
 while(bin.length%4)bin.push(0);j.buffers[0].byteLength=bin.length;j.asset.generator="Rune Duel witch art pass 1";
 const js=Array.from(JSON.stringify(j),x=>x.charCodeAt(0));while(js.length%4)js.push(32);
 const out=new Uint8Array(28+js.length+bin.length),v=new DataView(out.buffer);[0x46546c67,2,out.length,js.length,0x4e4f534a].forEach((n,i)=>v.setUint32(i*4,n,true));out.set(js,20);v.setUint32(20+js.length,bin.length,true);v.setUint32(24+js.length,0x004e4942,true);out.set(bin,28+js.length);
 return {out,stats:{nodes:j.nodes.length,meshes:j.meshes.length,textures:j.textures.length,bytes:out.length,joints:j.nodes.filter(n=>n.name.startsWith("RDJ_")).length,beforeTriangles,afterTriangles:j.meshes.reduce((s,m)=>s+j.accessors[m.primitives[0].attributes.POSITION].count/3,0)}}
}
const [input,output]=process.argv.slice(2);if(!input||!output)throw Error('Usage: node scripts/detail_witch.mjs baseline.glb.b64 output.glb.b64');const {out,stats}=detailWitch(Buffer.from(fs.readFileSync(input,'utf8'),'base64'));fs.writeFileSync(output,Buffer.from(out).toString('base64')+'\n');console.log(stats);

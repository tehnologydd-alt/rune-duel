import fs from 'node:fs';
function detailDragon(input){
 const d=new DataView(input.buffer,input.byteOffset,input.byteLength),len=d.getUint32(12,true),j=JSON.parse(Array.from(input.slice(20,20+len),c=>String.fromCharCode(c)).join("")),bin=Array.from(input.slice(28+len,28+len+d.getUint32(20+len,true)));
 if(j.textures)throw Error("Already detailed");
 const before=j.nodes.map(n=>JSON.parse(JSON.stringify(n)));
 function view(data,target){while(bin.length%4)bin.push(0);let off=bin.length;for(const v of data)bin.push(v);const b={buffer:0,byteOffset:off,byteLength:data.length};if(target)b.target=target;j.bufferViews.push(b);return j.bufferViews.length-1}
 function attr(a,w,position=false){const x={bufferView:view(new Uint8Array(new Float32Array(a).buffer),34962),componentType:5126,count:a.length/w,type:w===2?"VEC2":"VEC3"};if(position){x.min=[Infinity,Infinity,Infinity];x.max=[-Infinity,-Infinity,-Infinity];for(let i=0;i<a.length;i++){x.min[i%3]=Math.min(x.min[i%3],a[i]);x.max[i%3]=Math.max(x.max[i%3],a[i])}}j.accessors.push(x);return j.accessors.length-1}
 function read(i){const v=j.bufferViews[j.accessors[i].bufferView];return Array.from(new Float32Array(new Uint8Array(bin.slice(v.byteOffset,v.byteOffset+v.byteLength)).buffer))}
 const be=n=>[n>>>24&255,n>>>16&255,n>>>8&255,n&255];
 function crc(a){let c=0xffffffff;for(const v of a){c^=v;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0)}return (c^0xffffffff)>>>0}
 function png(w,h,pixel){const raw=[];for(let y=0;y<h;y++){raw.push(0);for(let x=0;x<w;x++)raw.push(...pixel(x,y).map(v=>Math.round(Math.min(255,Math.max(0,v)))))}
 const z=[120,1];let A=1,B=0;for(let i=0;i<raw.length;i+=65535){let n=Math.min(65535,raw.length-i),m=(~n)&65535;z.push(i+n===raw.length?1:0,n&255,n>>>8,m&255,m>>>8);for(let k=i;k<i+n;k++){let v=raw[k];z.push(v);A=(A+v)%65521;B=(B+A)%65521}}z.push(...be((B<<16)|A));
 function chunk(n,b){let c=Array.from(n,x=>x.charCodeAt(0)).concat(b);return be(b.length).concat(c,be(crc(c)))}
 return [137,80,78,71,13,10,26,10].concat(chunk("IHDR",be(w).concat(be(h),[8,2,0,0,0])),chunk("IDAT",z),chunk("IEND",[]))}
 function hash(x,y,s){let v=Math.imul(x+173,374761393)^Math.imul(y+281,668265263)^Math.imul(s+11,1274126177);v=Math.imul(v^(v>>>13),1274126177);return ((v^(v>>>16))>>>0)/4294967295}
 function noise(x,y,scale,seed){let fx=x/scale,fy=y/scale,ix=Math.floor(fx),iy=Math.floor(fy),u=fx-ix,v=fy-iy;u=u*u*(3-2*u);v=v*v*(3-2*v);return (hash(ix,iy,seed)*(1-u)+hash(ix+1,iy,seed)*u)*(1-v)+(hash(ix,iy+1,seed)*(1-u)+hash(ix+1,iy+1,seed)*u)*v}
 const unit=a=>{const l=Math.hypot(...a)||1;return a.map(v=>v/l)},sub=(a,b)=>a.map((v,i)=>v-b[i]),cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
 const clamp=(x,a=0,b=1)=>Math.min(b,Math.max(a,x));
 function scaleHeight(x,y){let best=4;for(let r=Math.floor(y/12)-1;r<=Math.floor(y/12)+1;r++){let off=(r&1)*8;for(let c=Math.floor((x-off)/16)-1;c<=Math.floor((x-off)/16)+1;c++){const u=(x-off-16*c-8)/8,v=(y-r*12-6)/7.2,dist=Math.max(Math.abs(u)*.90,Math.abs(v)*.75+(Math.abs(u)*.42));best=Math.min(best,dist)}}return clamp((1-best)*4.6)*(.70+.30*clamp(1-best))}
 function membraneHeight(x,y){const v=Math.abs(Math.sin(x*.075+y*.10+1.4*Math.sin(y*.041)));const fine=Math.abs(Math.sin(x*.23-y*.12+2*noise(x,y,25,81)));return .25*noise(x,y,18,23)+.14*Math.exp(-v*v*20)+.055*Math.exp(-fine*fine*36)}
 j.images=[];j.textures=[];j.samplers=[{magFilter:9729,minFilter:9987,wrapS:10497,wrapT:10497}];
 function tex(name,pixel){j.images.push({name,bufferView:view(png(128,128,pixel)),mimeType:"image/png"});j.textures.push({source:j.images.length-1,sampler:0});return j.textures.length-1}
 const scales=tex("Overlapping reptile scales",(x,y)=>{let h=scaleHeight(x,y),n=noise(x,y,20,7),v=74+129*h+29*n+13*(hash(x,y,17)-.5);return [v, v*.91, v*.86]});
 const belly=tex("Layered belly scutes",(x,y)=>{let f=y%25,edge=Math.min(f,25-f),v=135+88*clamp(edge/4)+20*noise(x,y,11,8);return [v,v*.94,v*.84]});
 const wings=tex("Weathered wing membrane and branching veins",(x,y)=>{let h=membraneHeight(x,y),n=noise(x,y,27,31),v=128+99*n-105*h;return [v*1.06,v*.92,v*.85]});
 const horn=tex("Keratin grain and growth bands",(x,y)=>{let v=186+36*noise(x,y,14,57)+15*Math.sin(y*.32+noise(x,y,14,18)*1.5)+10*noise(x,y,3,24);return [v,v*.96,v*.86]});
 const rough=tex("Scale roughness",(x,y)=>[255,155+72*(1-scaleHeight(x,y))+18*noise(x,y,12,56),4]);
 const wingR=tex("Membrane roughness",(x,y)=>[255,174+60*noise(x,y,13,32),0]);
 function normalTex(name,height,strength){return tex(name,(x,y)=>{const n=unit([-strength*(height(x+1,y)-height(x-1,y)),-strength*(height(x,y+1)-height(x,y-1)),1]);return n.map(v=>127.5+127.5*v)})}
 const scaleN=normalTex("Scale surface normal",scaleHeight,1.5),wingN=normalTex("Membrane vein normal",membraneHeight,2.6);
 const map=[scales,scales,belly,wings,scales,horn,horn,null,null,scales];
 const colors=[[.32,.083,.045,1],[.65,.20,.085,1],[.67,.35,.15,1],[.40,.10,.07,1],[.46,.14,.075,1],[.77,.59,.34,1],[.88,.77,.55,1],[1,.42,.03,1],[.052,.012,.009,1],[.52,.19,.09,1]];
 for(let i=0;i<j.materials.length;i++){const m=j.materials[i],p=m.pbrMetallicRoughness;p.baseColorFactor=colors[i];if(map[i]!=null)p.baseColorTexture={index:map[i]};p.metallicFactor=0;p.roughnessFactor=i===7?.45:i===5||i===6?.58:.82;if([0,1,4,9].includes(i)){p.metallicFactor=1;p.roughnessFactor=1;p.metallicRoughnessTexture={index:rough};m.normalTexture={index:scaleN,scale:.70}}if(i===3){p.roughnessFactor=1;p.metallicRoughnessTexture={index:wingR};m.normalTexture={index:wingN,scale:.55}}}
 function smooth(p,n){const sums=new Map(),key=i=>p.slice(i,i+3).map(v=>Math.round(v*100000)).join(",");for(let i=0;i<p.length;i+=3){let a=sums.get(key(i))||[0,0,0];for(let q=0;q<3;q++)a[q]+=n[i+q];sums.set(key(i),a)}let out=[];for(let i=0;i<p.length;i+=3)out.push(...unit(sums.get(key(i))));return out}
 function gridSurface(rows,N){let p=[],n=[];function tri(a,b,c){const raw=cross(sub(b,a),sub(c,a));if(Math.hypot(...raw)<1e-10)return;const z=unit(raw);for(const v of [a,b,c]){p.push(...v);n.push(...z)}}for(let k=0;k<rows.length-1;k++)for(let i=0;i<N;i++){const q=(i+1)%N;tri(rows[k][i],rows[k+1][i],rows[k+1][q]);tri(rows[k][i],rows[k+1][q],rows[k][q])}return [p,smooth(p,n)]}
 function sphere(){const N=28,M=18,rows=[];for(let k=0;k<=M;k++){let a=-Math.PI/2+Math.PI*k/M;rows.push(Array.from({length:N},(_,i)=>{let t=i*2*Math.PI/N;return [.5*Math.cos(a)*Math.cos(t),.5*Math.sin(a),.5*Math.cos(a)*Math.sin(t)]}))}const [p,n]=gridSurface(rows,N);return [p,p.map(v=>v*2)]}
 function tube(p,curved=false){const rings=new Map();for(let i=0;i<p.length;i+=3){let y=p[i+1],key=y.toFixed(5),r=rings.get(key)||{y,radius:0};r.radius=Math.max(r.radius,Math.hypot(p[i],p[i+2]));rings.set(key,r)}const source=[...rings.values()].sort((a,b)=>a.y-b.y),lo=source[0].y,hi=source[source.length-1].y,N=curved?20:28,K=12,rows=[];for(let k=0;k<=K;k++){let y=lo+(hi-lo)*k/K,idx=Math.max(0,Math.min(source.length-2,source.findIndex(v=>v.y>=y)-1));if(k===K)idx=source.length-2;const a=source[idx],b=source[idx+1],f=clamp((y-a.y)/(b.y-a.y)),r=a.radius+(b.radius-a.radius)*f,offset=curved?(hi-lo)*.15*(k/K)**2:0;rows.push(Array.from({length:N},(_,i)=>{let t=2*Math.PI*i/N;return [r*Math.cos(t),y,r*Math.sin(t)+offset]}))}return gridSurface(rows,N)}
 function wing(p){const out=[],norm=[];const N=5;for(let q=0;q<p.length;q+=9){const a=p.slice(q,q+3),b=p.slice(q+3,q+6),c=p.slice(q+6,q+9),base=unit(cross(sub(b,a),sub(c,a)));function at(i,k){const u=i/N,v=k/N,w=1-u-v;return a.map((x,h)=>x*w+b[h]*u+c[h]*v+base[h]*.018*27*u*v*w)}function tri(a,b,c){const n=unit(cross(sub(b,a),sub(c,a)));for(const v of [a,b,c]){out.push(...v);norm.push(...n)}}for(let i=0;i<N;i++)for(let k=0;k<N-i;k++){tri(at(i,k),at(i+1,k),at(i,k+1));if(i+k<N-1)tri(at(i+1,k),at(i+1,k+1),at(i,k+1))}}return [out,smooth(out,norm)]}
 function uvs(p,wingMode){let out=[],lo=Infinity,hi=-Infinity;for(let i=1;i<p.length;i+=3){lo=Math.min(lo,p[i]);hi=Math.max(hi,p[i])}for(let i=0;i<p.length;i+=9){let us=[];for(let k=0;k<3;k++){let q=i+3*k;us.push(Math.atan2(p[q+2],p[q])/(2*Math.PI)+.5)}if(Math.max(...us)-Math.min(...us)>.5)us=us.map(v=>v<.5?v+1:v);for(let k=0;k<3;k++){let q=i+k*3;out.push(wingMode?p[q+2]+1:us[k],wingMode?p[q+1]+1.15:(p[q+1]-lo)/Math.max(.001,hi-lo))}}return out}
 const oldTriangles=j.meshes.reduce((s,m)=>s+j.accessors[m.primitives[0].attributes.POSITION].count/3,0);
 const sphereData=sphere(),sPos=attr(sphereData[0],3,true),sNor=attr(sphereData[1],3),sUV=attr(uvs(sphereData[0],false),2);
 for(let i=0;i<j.meshes.length;i++){let m=j.meshes[i],a=m.primitives[0].attributes;if(i<10){a.POSITION=sPos;a.NORMAL=sNor;a.TEXCOORD_0=sUV;continue}let p=read(a.POSITION),n;if(i===10||i===11)[p,n]=tube(p,true);else if(i>=14&&i<=17)[p,n]=wing(p);else [p,n]=tube(p);a.POSITION=attr(p,3,true);a.NORMAL=attr(n,3);a.TEXCOORD_0=attr(uvs(p,i>=14&&i<=17),2)}
 const node=n=>{const x=j.nodes.find(v=>v.name===n);if(!x)throw Error(n);return x};
 function add(n,parent,t,s,m,rotation){const v={name:n,translation:t,scale:s,mesh:m};if(rotation)v.rotation=rotation;const i=j.nodes.push(v)-1;node(parent).children.push(i)}
 // Small raised scutes follow the same joint as the surface beneath.
 const zrot=a=>[0,0,Math.sin(a/2),Math.cos(a/2)];
 for(let side of [-1,1]){
  add("Nostril slit "+side,"RDJ_Head",[side*.085,.083,.479],[.061,.032,.022],8,zrot(side*.35));
  add("Eye pupil "+side,"RDJ_Head",[side*.216,.078,.248],[.015,.048,.012],8);
  add("Eye brow ridge "+side,"RDJ_Head",[side*.168,.174,.19],[.19,.055,.18],9,zrot(side*.22));
  for(let k=0;k<3;k++)add("Cheek armored scute "+side+" "+k,"RDJ_Head",[side*(.202+k*.014),.018+k*.038,.035-k*.055],[.10,.066,.12],9);
  for(let k=0;k<4;k++)add("Muzzle scute "+side+" "+k,"RDJ_Head",[side*(.115+k*.014),.067,.205+k*.055],[.078,.039,.081],9);
  for(let k=0;k<5;k++)add("Flank scute "+side+" "+k,"RDJ_Body",[side*.385,.205,-.52+k*.25],[.115,.13,.20],9,zrot(side*.25));
 }
 for(const joint of ["NeckBase","NeckTop"]){for(let k=0;k<3;k++)for(let side of [-1,1])add(joint+" side scale "+side+" "+k,"RDJ_"+joint,[side*(joint==="NeckBase"?.235:.18),-.09-k*.145,.055],[.10,.12,.13],9)}
 for(const leg of ["FL","FR","HL","HR"]){for(let k=0;k<3;k++)add(leg+" shin scute "+k,"RDJ_"+leg+"Lower",[0,-.08-k*.13,.123],[.17,.10,.065],9)}
 for(let k=1;k<=4;k++){const radius=.22-(k-1)*.046;add("Tail dorsal small spine "+k,"RDJ_Tail"+k,[0,-.28,radius*.88],[.34,.35,.34],10,[Math.sin(-Math.PI/4),0,0,Math.cos(Math.PI/4)])}
 for(let i=0;i<before.length;i++){const a=before[i],b=j.nodes[i];for(const key of ["name","translation","rotation","scale","mesh"])if(JSON.stringify(a[key])!==JSON.stringify(b[key]))throw Error("Existing transform changed "+a.name);if(a.children&&!a.children.every((v,k)=>b.children[k]===v))throw Error("Existing child changed")}
 while(bin.length%4)bin.push(0);j.buffers[0].byteLength=bin.length;j.asset.generator="Rune Duel dragon art pass 1";
 const js=Array.from(JSON.stringify(j),x=>x.charCodeAt(0));while(js.length%4)js.push(32);
 const out=new Uint8Array(28+js.length+bin.length),v=new DataView(out.buffer);[0x46546c67,2,out.length,js.length,0x4e4f534a].forEach((n,i)=>v.setUint32(i*4,n,true));out.set(js,20);v.setUint32(20+js.length,bin.length,true);v.setUint32(24+js.length,0x004e4942,true);out.set(bin,28+js.length);
 return {out,stats:{nodes:j.nodes.length,meshes:j.meshes.length,textures:j.textures.length,bytes:out.length,joints:j.nodes.filter(n=>n.name.startsWith("RDJ_")).length,oldTriangles,newTriangles:j.meshes.reduce((s,m)=>s+j.accessors[m.primitives[0].attributes.POSITION].count/3,0),renderedTriangles:j.nodes.reduce((s,n)=>s+(n.mesh==null?0:j.accessors[j.meshes[n.mesh].primitives[0].attributes.POSITION].count/3),0)}}
}
const [input,output]=process.argv.slice(2);if(!input||!output)throw Error('Usage: node scripts/detail_dragon.mjs baseline.glb.b64 output.glb.b64');const {out,stats}=detailDragon(Buffer.from(fs.readFileSync(input,'utf8'),'base64'));fs.writeFileSync(output,Buffer.from(out).toString('base64')+'\n');console.log(stats);

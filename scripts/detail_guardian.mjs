import fs from 'node:fs';
function detailGuardian(input){
 const d=new DataView(input.buffer,input.byteOffset,input.byteLength),len=d.getUint32(12,true),j=JSON.parse(Array.from(input.slice(20,20+len),c=>String.fromCharCode(c)).join("")),bin=Array.from(input.slice(28+len,28+len+d.getUint32(20+len,true)));
 if(j.textures)throw Error("Already detailed; use baseline");
 const before=j.nodes.map(n=>JSON.parse(JSON.stringify(n)));
 function view(data,target){while(bin.length%4)bin.push(0);const off=bin.length;for(const v of data)bin.push(v);const b={buffer:0,byteOffset:off,byteLength:data.length};if(target)b.target=target;j.bufferViews.push(b);return j.bufferViews.length-1}
 function attr(a,w,position=false){const x={bufferView:view(new Uint8Array(new Float32Array(a).buffer),34962),componentType:5126,count:a.length/w,type:w===2?"VEC2":"VEC3"};if(position){x.min=[0,1,2].map(k=>Math.min(...a.filter((_,i)=>i%3===k)));x.max=[0,1,2].map(k=>Math.max(...a.filter((_,i)=>i%3===k)))}j.accessors.push(x);return j.accessors.length-1}
 function read(i){const v=j.bufferViews[j.accessors[i].bufferView];return Array.from(new Float32Array(new Uint8Array(bin.slice(v.byteOffset,v.byteOffset+v.byteLength)).buffer))}
 function uv(p,n){const out=[];for(let i=0;i<p.length;i+=3){const a=Math.abs(n[i]),b=Math.abs(n[i+1]),c=Math.abs(n[i+2]);out.push((a>=b&&a>=c?p[i+2]:p[i])+.5,(b>=a&&b>=c?p[i+2]:p[i+1])+.5)}return out}
 const be=n=>[n>>>24&255,n>>>16&255,n>>>8&255,n&255];
 function crc(a){let c=0xffffffff;for(const v of a){c^=v;for(let i=0;i<8;i++)c=(c>>>1)^((c&1)?0xedb88320:0)}return (c^0xffffffff)>>>0}
 function png(w,h,pixel){const raw=[];for(let y=0;y<h;y++){raw.push(0);for(let x=0;x<w;x++)raw.push(...pixel(x,y).map(v=>Math.round(Math.min(255,Math.max(0,v)))))}
 const z=[120,1];let A=1,B=0;for(let i=0;i<raw.length;i+=65535){const n=Math.min(65535,raw.length-i),m=(~n)&65535;z.push(i+n===raw.length?1:0,n&255,n>>>8,m&255,m>>>8);for(let k=i;k<i+n;k++){let v=raw[k];z.push(v);A=(A+v)%65521;B=(B+A)%65521}}z.push(...be((B<<16)|A));
 function chunk(n,b){let c=Array.from(n,x=>x.charCodeAt(0)).concat(b);return be(b.length).concat(c,be(crc(c)))}
 return [137,80,78,71,13,10,26,10].concat(chunk("IHDR",be(w).concat(be(h),[8,2,0,0,0])),chunk("IDAT",z),chunk("IEND",[]))}
 function hash(x,y,s){let v=Math.imul(x+173,374761393)^Math.imul(y+281,668265263)^Math.imul(s+11,1274126177);v=Math.imul(v^(v>>>13),1274126177);return ((v^(v>>>16))>>>0)/4294967295}
 function noise(x,y,scale,seed){let fx=x/scale,fy=y/scale,ix=Math.floor(fx),iy=Math.floor(fy),u=fx-ix,v=fy-iy;u=u*u*(3-2*u);v=v*v*(3-2*v);return (hash(ix,iy,seed)*(1-u)+hash(ix+1,iy,seed)*u)*(1-v)+(hash(ix,iy+1,seed)*(1-u)+hash(ix+1,iy+1,seed)*u)*v}
 function field(x,y,s){return .5*noise(x,y,30,s)+.27*noise(x,y,11,s+1)+.15*noise(x,y,4,s+2)+.08*hash(x,y,s+3)}
 function crack(x,y){let X=x/24+noise(x,y,14,53)*.38,Y=y/24+noise(x,y,18,54)*.38,a=1e6,b=1e6;for(let i=Math.floor(X)-1;i<=Math.floor(X)+1;i++)for(let k=Math.floor(Y)-1;k<=Math.floor(Y)+1;k++){let d=(X-i-hash(i,k,5))**2+(Y-k-hash(i,k,6))**2;if(d<a){b=a;a=d}else if(d<b)b=d}return Math.max(0,1-(Math.sqrt(b)-Math.sqrt(a))/.047)}
 j.images=[];j.textures=[];j.samplers=[{magFilter:9729,minFilter:9987,wrapS:10497,wrapT:10497}];
 function texture(name,pixel){j.images.push({name,bufferView:view(png(96,96,pixel)),mimeType:"image/png"});j.textures.push({source:j.images.length-1,sampler:0});return j.textures.length-1}
 const slate=texture("Weathered slate",(x,y)=>{let v=158+89*field(x,y,31)-65*crack(x+14,y-7);return [v*.93,v,v*1.04]});
 const stone=texture("Cracked granite",(x,y)=>{let v=170+83*field(x,y,8)-81*crack(x,y)+15*(hash(x,y,19)-.5);return [v*.95,v,v*1.015]});
 const iron=texture("Scratched iron",(x,y)=>{let v=172+69*field(x,y,13)+(hash(x+Math.floor(y/6),0,41)>.96?23:0)-(noise(x,y,3,16)<.22?36:0);return [v*.93,v,v*1.04]});
 const bronze=texture("Oxidized bronze",(x,y)=>{let v=175+75*field(x,y,22),p=Math.max(0,(noise(x,y,13,21)-.61)*2.3);return [v*(1-.48*p),v*(1-.09*p),v*(.89+.15*p)]});
 const rockMR=texture("Stone roughness",(x,y)=>[255,211+32*field(x,y,32),3]);
 const ironMR=texture("Iron roughness metalness",(x,y)=>[255,106+89*field(x,y,61),153+65*field(x,y,62)]);
 const bronzeMR=texture("Bronze roughness metalness",(x,y)=>[255,121+102*field(x,y,71),130+91*field(x,y,72)]);
 const factors=[[.37,.40,.41,1],[.52,.54,.52,1],[.38,.40,.42,1],[.72,.48,.22,1]];
 for(let i=0;i<4;i++)j.materials[i].pbrMetallicRoughness={baseColorFactor:factors[i],baseColorTexture:{index:[slate,stone,iron,bronze][i]},metallicFactor:1,roughnessFactor:1,metallicRoughnessTexture:{index:[rockMR,rockMR,ironMR,bronzeMR][i]}};
 for(const m of j.meshes)for(const p of m.primitives)if(p.material<4)p.attributes.TEXCOORD_0=attr(uv(read(p.attributes.POSITION),read(p.attributes.NORMAL)),2);
 function plate(name,material,outline){const rings=[[-.5,.85],[-.425,1],[.425,1],[.5,.85]].map(([z,s])=>outline.map(([x,y])=>[x*s,y*s,z])),pos=[],norm=[];
 function tri(a,b,c){const u=b.map((v,i)=>v-a[i]),v=c.map((v,i)=>v-a[i]);let n=[u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]],l=Math.hypot(...n);if(l<1e-8)return;n=n.map(x=>x/l);for(const p of [a,b,c]){pos.push(...p);norm.push(...n)}}
 for(let k=0;k<3;k++)for(let i=0;i<outline.length;i++){let q=(i+1)%outline.length;tri(rings[k][i],rings[k][q],rings[k+1][q]);tri(rings[k][i],rings[k+1][q],rings[k+1][i])}
 for(let i=1;i<outline.length-1;i++){tri(rings[0][0],rings[0][i+1],rings[0][i]);tri(rings[3][0],rings[3][i],rings[3][i+1])}
 j.meshes.push({name,primitives:[{attributes:{POSITION:attr(pos,3,true),NORMAL:attr(norm,3),TEXCOORD_0:attr(uv(pos,norm),2)},material}]});return j.meshes.length-1}
 const oct=[[-.32,-.5],[.32,-.5],[.5,-.32],[.5,.32],[.32,.5],[-.32,.5],[-.5,.32],[-.5,-.32]],shield=[[-.5,-.10],[0,-.5],[.5,-.10],[.5,.31],[.30,.5],[-.30,.5],[-.5,.31]],chest=[[-.29,-.5],[.29,-.5],[.46,-.20],[.5,.35],[.27,.5],[-.27,.5],[-.5,.35],[-.46,-.20]];
 const iMesh=plate("Beveled iron armor",2,oct),bMesh=plate("Beveled bronze trim",3,oct),hammer=plate("Carved granite hammer",1,oct),shieldI=plate("Shield iron frame",2,shield),shieldS=plate("Shield stone inset",1,shield),chestI=plate("Chest armor",2,chest);
 const node=n=>{const x=j.nodes.find(v=>v.name===n);if(!x)throw Error(n);return x};
 function add(n,parent,t,s,m,rot=0){const v={name:n,translation:t,scale:s,mesh:m};if(rot){const a=rot*Math.PI/360;v.rotation=[0,0,Math.sin(a),Math.cos(a)]}const i=j.nodes.push(v)-1;node(parent).children.push(i)}
 node("Breastplate").mesh=chestI;node("Shield").mesh=shieldI;node("ShieldFace").mesh=shieldS;node("HammerHead").mesh=hammer;
 for(const side of ["L","R"]){const d=side==="L"?-1:1;
 add(side+" shoulder metal face","RDJ_"+side+"UpperArm",[d*.055,-.015,.205],[.30,.18,.065],iMesh);
 add(side+" shoulder bronze trim","RDJ_"+side+"UpperArm",[d*.055,-.015,.245],[.26,.042,.018],bMesh);
 add(side+" bracer plate","RDJ_"+side+"Forearm",[0,-.17,.157],[.205,.24,.048],iMesh);
 add(side+" bracer upper trim","RDJ_"+side+"Forearm",[0,-.077,.186],[.205,.025,.020],bMesh);
 add(side+" shin armor","RDJ_"+side+"Shin",[0,-.23,.15],[.19,.30,.053],iMesh);
 add(side+" shin engraving","RDJ_"+side+"Shin",[0,-.21,.182],[.038,.18,.015],bMesh);
 add(side+" brow armor","RDJ_Head",[d*.104,.205,.202],[.155,.055,.038],iMesh,d*-9);
 add(side+" cheek stone","RDJ_Head",[d*.14,.062,.158],[.105,.15,.095],0,d*10);
 add(side+" chest border","RDJ_Torso",[d*.248,.39,.306],[.034,.33,.025],bMesh,d*-12);
 add(side+" belt stud","RDJ_Torso",[d*.19,.03,.279],[.075,.075,.04],bMesh);
 add(side+" hammer endplate","HammerGrip",[d*.213,.56,0],[.057,.25,.30],iMesh)}
 add("Central forehead crest","RDJ_Head",[0,.274,.172],[.075,.11,.045],bMesh);
 add("Nose ridge","RDJ_Head",[0,.105,.202],[.073,.13,.07],0);
 add("Chest core setting","RDJ_Torso",[0,.40,.325],[.225,.26,.035],bMesh);
 add("Shield crown band","RDJ_RForearm",[0,.085,.362],[.32,.037,.025],bMesh);
 add("Shield lower band","RDJ_RForearm",[0,-.38,.349],[.19,.037,.022],bMesh);
 add("Hammer front engraving","HammerGrip",[0,.56,.169],[.34,.19,.016],bMesh);
 for(let i=0;i<before.length;i++){const a=before[i],b=j.nodes[i];for(const key of ["name","translation","rotation","scale"])if(JSON.stringify(a[key])!==JSON.stringify(b[key]))throw Error("Existing transform changed "+a.name);if(a.children&&!a.children.every((v,k)=>b.children[k]===v))throw Error("Existing child changed")}
 while(bin.length%4)bin.push(0);j.buffers[0].byteLength=bin.length;j.asset.generator="Rune Duel guardian art pass 1";
 const js=Array.from(JSON.stringify(j),x=>x.charCodeAt(0));while(js.length%4)js.push(32);
 const out=new Uint8Array(28+js.length+bin.length),v=new DataView(out.buffer);[0x46546c67,2,out.length,js.length,0x4e4f534a].forEach((n,i)=>v.setUint32(i*4,n,true));out.set(js,20);v.setUint32(20+js.length,bin.length,true);v.setUint32(24+js.length,0x004e4942,true);out.set(bin,28+js.length);
 return {out,stats:{nodes:j.nodes.length,meshes:j.meshes.length,textures:j.textures.length,bytes:out.length,joints:j.nodes.filter(n=>n.name.startsWith("RDJ_")).length}}
}
const [input,output]=process.argv.slice(2); if(!input||!output)throw Error('Usage: node scripts/detail_guardian.mjs baseline.glb.b64 output.glb.b64');
const {out,stats}=detailGuardian(Buffer.from(fs.readFileSync(input,'utf8'),'base64')); fs.writeFileSync(output,Buffer.from(out).toString('base64')+'\n'); console.log(stats);

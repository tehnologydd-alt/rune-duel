"""Bake original dragon artwork into the build-time GLB, never rewrite it on Android."""
import base64, copy, hashlib, io, json, math, struct, zipfile
from pathlib import Path

NAMES = ["head_idle","jaw_open","torso_front","torso_back","torso_side_left","torso_side_right","neck_01","neck_02","foreleg_01","hindleg_01","claw_01","tail_base","tail_segment_02","tail_tip","wing_left","wing_right"]
ROOT = Path(__file__).resolve().parents[1]
PARTS = [ROOT / "art-source" / f"dragon-art.part{i:02d}" for i in range(10)]
PACK_SHA = "ba10d7b35ee93499e38db6d0b1b3bd347bb522efe232e425eb5aca1cf0ee3c01"

def source():
    raw = b"".join(p.read_bytes() for p in PARTS)
    assert hashlib.sha256(raw).hexdigest() == PACK_SHA, "Dragon atlas corrupted"
    with zipfile.ZipFile(io.BytesIO(raw)) as z:
        assert z.testzip() is None
        manifest = json.loads(z.read("manifest.json"))
        assert (manifest["size"],manifest["tile"],manifest["padding"]) == (1024,256,8)
        assert [manifest["tiles"][n]["index"] for n in NAMES] == list(range(16))
        color,emission = z.read("base_color.png"),z.read("emissive.png")
    for png in (color,emission):
        assert png[:8] == b"\x89PNG\r\n\x1a\n"
        assert struct.unpack_from(">2I5B",png,16)==(1024,1024,8,2,0,0,0)
    return color,emission

def point(node,p):
    s=node.get("scale",[1,1,1]);t=node.get("translation",[0,0,0])
    q=node.get("rotation",[0,0,0,1])
    x,y,z=(p[i]*s[i] for i in range(3))
    a,b,c=2*(q[1]*z-q[2]*y),2*(q[2]*x-q[0]*z),2*(q[0]*y-q[1]*x)
    return (x+q[3]*a+q[1]*c-q[2]*b+t[0],y+q[3]*b+q[2]*a-q[0]*c+t[1],z+q[3]*c+q[0]*b-q[1]*a+t[2])


# group, front, side, back, mapping mode, material.
# The artwork is projected per anatomical region, not across the entire model.
def region(name,parent,material):
    if material in ("Ember eye","Mouth","Horn","Claw"):
        return None
    if name.startswith(("Chest ember","Glowing eye","Eye pupil","Nostril","Eye socket")):
        return None
    if parent.endswith("VisibleMembrane"):
        left=parent.startswith("L")
        tile=14 if left else 15
        if name.endswith("membrane"):
            return (name,tile,tile,tile,"wing","membrane")
        if "wing spar" in name:
            return (name,tile,tile,tile,"spar","scale")
        return (name,4,4,3,"scute","scale")
    if parent=="RDJ_Head":
        if name=="Skull" or name=="Muzzle":
            return ("head",0,0,3,"head","scale")
        if name=="Neck head transition":
            return (name,6,6,7,"neck","scale")
        return (name,0,0,3,"scute","scale")
    if parent=="RDJ_Jaw":
        return (name,1,1,1,"jaw","scale")
    if parent=="RDJ_Body":
        if name=="Chest":return ("chest",2,4,3,"chest","chest")
        if name in ("Ribcage","Hips"):return ("body",2,4,3,"body","scale")
        if name=="Belly":return ("belly",6,6,7,"neck","scale")
        if name.startswith("Chest armor"):
            return (name,2,4,3,"chest plate","scale")
        return (name,4,4,3,"scute","scale")
    if parent in ("RDJ_NeckBase","RDJ_NeckTop"):
        tile=6 if parent.endswith("Base") else 7
        return (parent,tile,tile,tile,"neck","scale")
    if parent.startswith("RDJ_Tail"):
        tile=11 if parent.endswith("1") else 13 if name=="Tail pointed tip" else 12
        return (parent,tile,tile,tile,"tail","scale")
    for leg in ("FL","FR","HL","HR"):
        if parent.startswith("RDJ_"+leg):
            tile=10 if parent.endswith("Paw") else 8 if leg.startswith("F") else 9
            mode="paw" if tile==10 else "upper leg" if parent.endswith("Upper") else "lower leg"
            return (parent,tile,tile,tile,mode,"scale")
    return None

def bake_dragon(encoded):
    raw=base64.b64decode(encoded)
    magic,version,total,n,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    m=json.loads(raw[20:20+n]);length,bt=struct.unpack_from("<2I",raw,20+n)
    assert bt==0x004e4942 and 28+n+length==len(raw)
    original=raw[28+n:];binary=bytearray(original)
    nodes=m["nodes"];meshes=m["meshes"];accessors=m["accessors"];views=m["bufferViews"]
    before=copy.deepcopy(nodes);old_mesh_count=len(meshes);old_view_count=len(views);old_acc_count=len(accessors)
    parents={c:i for i,node in enumerate(nodes) for c in node.get("children",[])}
    assert m["asset"]["extras"]["dragonSculptPass"]==1
    def append(data,target=None):
        binary.extend(b"\0"*((-len(binary))%4))
        v={"buffer":0,"byteOffset":len(binary),"byteLength":len(data)}
        if target:v["target"]=target
        views.append(v);binary.extend(data);return len(views)-1
    def get_positions(i):
        a=accessors[i];v=views[a["bufferView"]];count=a["count"]
        assert a["type"]=="VEC3" and a["componentType"]==5126 and not a.get("sparse")
        stride=v.get("byteStride",12);offset=v.get("byteOffset",0)+a.get("byteOffset",0)
        assert stride>=12 and offset+(count-1)*stride+12<=len(original)
        return [struct.unpack_from("<3f",original,offset+j*stride) for j in range(count)]
    color,emission=source()
    sampler=len(m["samplers"]);m["samplers"].append({"magFilter":9729,"minFilter":9987,"wrapS":33071,"wrapT":33071})
    def texture(name,png):
        image=len(m["images"]);m["images"].append({"name":name,"mimeType":"image/png","bufferView":append(png)})
        i=len(m["textures"]);m["textures"].append({"source":image,"sampler":sampler});return i
    col=texture("Dragon original artwork color atlas",color)
    em=texture("Dragon original artwork emissive atlas",emission)
    materials=m["materials"]
    def material(category,roughness,emission_factor):
        i=len(materials)
        materials.append({"name":"Original dragon "+category+" baked","alphaMode":"OPAQUE","doubleSided":True,
            "pbrMetallicRoughness":{"baseColorTexture":{"index":col},"baseColorFactor":[1,1,1,1],"metallicFactor":0,"roughnessFactor":roughness},
            "emissiveTexture":{"index":em},"emissiveFactor":emission_factor})
        return i
    baked={"scale":material("scales",.82,[0,0,0]),"chest":material("ember chest",.84,[.85,.48,.20]),"membrane":material("wing membrane",.94,[0,0,0])}
    entries=[];bounds={}
    for i,node in enumerate(nodes):
        if "mesh" not in node or i not in parents:continue
        mesh=meshes[node["mesh"]];assert len(mesh["primitives"])==1
        p=mesh["primitives"][0]
        spec=region(node["name"],nodes[parents[i]]["name"],materials[p["material"]]["name"])
        if spec is None:continue
        assert "indices" not in p and p.get("mode",4)==4 and "matrix" not in node
        positions=get_positions(p["attributes"]["POSITION"]);assert len(positions)%3==0
        coords=[point(node,v) for v in positions]
        bounds.setdefault(spec[0],[]).extend(coords)
        entries.append((i,mesh,p,spec,coords))
    extents={k:([min(p[i] for p in v) for i in range(3)],[max(p[i] for p in v) for i in range(3)]) for k,v in bounds.items()}
    def norm(x,lo,hi):return min(1,max(0,(x-lo)/max(hi-lo,1e-6)))
    def atlas_uv(tile,u,v):
        return ((tile%4*256+8.5+239*u)/1024,(tile//4*256+8.5+239*v)/1024)
    for i,mesh,p,spec,coords in entries:
        group,front,side,back,mode,category=spec;lo,hi=extents[group];uv=[]
        for j in range(0,len(coords),3):
            a,b,c=coords[j:j+3]
            u=[b[k]-a[k] for k in range(3)];v=[c[k]-a[k] for k in range(3)]
            nx,ny,nz=u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]
            side_face=abs(nx)>abs(nz)*1.1
            tile=side if side_face else front if nz>=0 else back
            for x,y,z in (a,b,c):
                X,Y,Z=norm(x,lo[0],hi[0]),norm(y,lo[1],hi[1]),norm(z,lo[2],hi[2])
                h=(1-Z if nx<0 else Z) if side_face else (X if nz>=0 else 1-X)
                vertical=1-Y
                if mode=="wing":
                    # Wing membranes are in the local YZ plane. Each wing has
                    # inner and outer sections with matching atlas boundary.
                    tile=front
                    inner="Inner" in group
                    u0,u1=(.48,1) if inner else (0,.48)
                    h=u0+(u1-u0)*Y
                    if tile==15:h=1-h
                    vertical=1-Z
                elif mode=="spar":
                    tile=front;h=.35+.30*Y;vertical=.06+.25*(1-Z)
                elif mode=="head":
                    # The source head is a lateral portrait, facing left.
                    # Avoid painting a second eye across the front of the skull.
                    if side_face:
                        tile=0;h=1-Z;vertical=.12+.76*(1-Y)
                    elif nz>=0:
                        tile=0;h=.13+.19*X;vertical=.40+.48*(1-Y)
                    else:
                        tile=3;h=.26+.48*X;vertical=.10+.75*(1-Y)
                elif mode=="jaw":
                    tile=1;h=1-Z;vertical=.55+.40*(1-Y)
                elif mode=="chest plate":
                    tile=2;h=(.15+.24*X) if nodes[i]["translation"][0]<0 else (.61+.24*X);vertical=.16+.60*(1-Y)
                elif mode in ("body","chest"):
                    if side_face:tile=4 if nx<0 else 5;h=1-Z
                    elif abs(ny)>max(abs(nx),abs(nz))*1.4:tile=3;h=X;vertical=1-Z
                    elif mode=="body" and nz>=0:tile=4;h=.22+.55*X
                elif mode=="neck":
                    tile=front;h=.08+.84*h
                elif mode in ("upper leg","lower leg"):
                    # Match the joint seam between consecutive limb regions.
                    # Use a consistent width at front and back; side faces
                    # sample the middle of the scale field rather than an edge.
                    tile=front
                    h=.12+.76*(Z if side_face else X)
                    vertical=(.06+.44*(1-Y)) if mode=="upper leg" else (.50+.44*(1-Y))
                elif mode=="paw":
                    tile=10;h=X;vertical=1-Z
                elif mode=="tail":
                    tile=front;h=1-Z;vertical=.12+.78*(1-Y)
                elif mode=="scute":
                    h=.30+.40*h;vertical=.12+.60*(1-Y)
                uv.extend(atlas_uv(tile,h,vertical))
        assert len(uv)==len(coords)*2 and all(math.isfinite(v) and 0<v<1 for v in uv)
        view=append(struct.pack("<"+"f"*len(uv),*uv),34962)
        ai=len(accessors);accessors.append({"bufferView":view,"componentType":5126,"count":len(coords),"type":"VEC2"})
        new=copy.deepcopy(mesh);prim=new["primitives"][0]
        prim["attributes"]["TEXCOORD_0"]=ai;prim["material"]=baked[category]
        nodes[i]["mesh"]=len(meshes);meshes.append(new)
        assert prim["attributes"]["POSITION"]==p["attributes"]["POSITION"]
        assert prim["attributes"]["NORMAL"]==p["attributes"]["NORMAL"]
    assert len(entries)>=100 and {"head","chest","body","LInner membrane","LOuter membrane","RInner membrane","ROuter membrane"}<=set(bounds)
    assert len(nodes)==len(before)==240 and len(meshes)==old_mesh_count+len(entries)
    for a,b in zip(before,nodes):
        assert {k:v for k,v in a.items() if k!="mesh"}=={k:v for k,v in b.items() if k!="mesh"}
    assert binary[:len(original)]==original and len(views)==old_view_count+2+len(entries)
    assert len(accessors)==old_acc_count+len(entries)
    m["asset"]["extras"]["dragonArtworkBake"]={"version":1,"mappedNodes":len(entries),"regions":sorted(bounds),"sourceSha256":PACK_SHA}
    binary.extend(b"\0"*((-len(binary))%4));m["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(m,separators=(",",":")).encode();js+=b" "*((-len(js))%4)
    out=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bt)+binary
    print(f"dragon original artwork: {len(entries)} mapped nodes, {len(bounds)} regions; original geometry, normals, rig and animation transforms preserved")
    return base64.b64encode(out).decode()+"\n"

"""Bake original guardian artwork into the build-time GLB, never rewrite it on Android."""
import base64, copy, hashlib, io, json, math, struct, zipfile
from pathlib import Path

NAMES = ["head_idle","head_side","torso_front","torso_back","shoulder_left","shoulder_right","arm_01","arm_03","leg_front_left","leg_front_right","leg_side_left","leg_side_right","shield","hammer","core_crystal","hand_fist_01"]
ROOT = Path(__file__).resolve().parents[1]
PARTS = [ROOT / "art-source" / f"guardian-art.part{i:02d}" for i in range(4)]
PACK_SHA = "2aa54c4c8c96486ee793b6c2e21b1ed9c63cbe64fab9f5da2f12c995b3802ecf"

def source():
    raw = b"".join(p.read_bytes() for p in PARTS)
    assert hashlib.sha256(raw).hexdigest() == PACK_SHA, "Guardian atlas corrupted"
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

# (shared local region, front image, side image, back image, vertical crop)
def region(name,parent):
    if name=="Core": return ("core",14,14,14,0,1)
    if parent=="RDJ_Head": return ("head",0,1,1,0,1)
    if parent=="RDJ_Torso": return ("torso",2,3,3,0,1)
    if "shield" in name.lower(): return ("shield",12,12,3,0,1)
    if parent=="HammerWeapon":
        if name=="HammerShaft":return ("hammer shaft",13,13,13,.29,.80)
        # The hammer head occupies only the top of the original sprite.
        return ("hammer head",13,13,13,0,.255)
    if parent=="HammerGrip" or parent in ("RDJ_LHand","RDJ_RHand"): return (parent,15,15,15,0,1)
    for side,offset in (("L",0),("R",1)):
        if parent=="RDJ_"+side+"UpperArm":
            if "shoulder" in name.lower() or "pauldron" in name.lower():return (side+"shoulder",4+offset,4+offset,4+offset,0,1)
            return (side+"upper",6+offset,6+offset,6+offset,.28,.57)
        if parent=="RDJ_"+side+"Forearm":return (side+"forearm",6+offset,6+offset,6+offset,.48,.90)
        if parent=="RDJ_"+side+"Thigh":return (side+"thigh",8+offset,10+offset,10+offset,0,.32)
        if parent=="RDJ_"+side+"Shin":return (side+"shin",8+offset,10+offset,10+offset,.32,.79)
        if parent=="RDJ_"+side+"Foot":return (side+"foot",8+offset,10+offset,10+offset,.79,1)
    return None

def bake_guardian(encoded):
    raw=base64.b64decode(encoded)
    magic,version,total,n,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    m=json.loads(raw[20:20+n]);length,bt=struct.unpack_from("<2I",raw,20+n)
    assert bt==0x004e4942 and 28+n+length==len(raw)
    original=raw[28+n:];binary=bytearray(original)
    nodes=m["nodes"]; meshes=m["meshes"]; accessors=m["accessors"];views=m["bufferViews"]
    before=copy.deepcopy(nodes);old_mesh_count=len(meshes);old_view_count=len(views);old_acc_count=len(accessors)
    parents={c:i for i,node in enumerate(nodes) for c in node.get("children",[])}
    assert m["asset"]["extras"]["guardianSurfacePass"]==2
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
    col=texture("Guardian original artwork color atlas",color)
    em=texture("Guardian original artwork emissive atlas",emission)
    materials=m["materials"]
    def material(name,emission_factor):
        i=len(materials)
        materials.append({"name":name,"alphaMode":"OPAQUE",
            "pbrMetallicRoughness":{"baseColorTexture":{"index":col},"baseColorFactor":[1,1,1,1],"metallicFactor":0,"roughnessFactor":.87},
            "emissiveTexture":{"index":em},"emissiveFactor":emission_factor})
        return i
    atlas=material("Original guardian artwork baked", [.58,.80,1])
    core=material("Original guardian core baked",[.9,1,1])
    entries=[];bounds={}
    for i,node in enumerate(nodes):
        if "mesh" not in node or i not in parents:continue
        spec=region(node["name"],nodes[parents[i]]["name"])
        if spec is None:continue
        mesh=meshes[node["mesh"]]
        assert len(mesh["primitives"])==1
        p=mesh["primitives"][0]
        if materials[p["material"]]["name"]=="Rune Light" and node["name"]!="Core":continue
        assert "indices" not in p and p.get("mode",4)==4 and "matrix" not in node
        positions=get_positions(p["attributes"]["POSITION"])
        assert len(positions)%3==0
        coords=[point(node,v) for v in positions]
        group=spec[0];bounds.setdefault(group,[]).extend(coords)
        entries.append((i,mesh,p,spec,coords))
    extents={k:([min(p[i] for p in v) for i in range(3)],[max(p[i] for p in v) for i in range(3)]) for k,v in bounds.items()}
    def norm(x,lo,hi):return min(1,max(0,(x-lo)/max(hi-lo,1e-6)))
    def atlas_uv(tile,u,v):
        # Keep half-texel inside the 8px padded tile; glTF V=0 at top.
        return ((tile%4*256+8.5+239*u)/1024,(tile//4*256+8.5+239*v)/1024)
    for i,mesh,p,spec,coords in entries:
        group,front,side,back,y0,y1=spec;lo,hi=extents[group];uv=[]
        for j in range(0,len(coords),3):
            a,b,c=coords[j:j+3]
            u=[b[k]-a[k] for k in range(3)];v=[c[k]-a[k] for k in range(3)]
            nx,ny,nz=u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]
            # One atlas tile per existing triangle. No triangle splitting or culling changes.
            cap=abs(ny)>max(abs(nx),abs(nz))*1.5
            side_face=abs(nx)>abs(nz)*1.20
            tile=side if side_face else front if nz>=0 else back
            for x,y,z in (a,b,c):
                h=norm(z,lo[2],hi[2]) if side_face else norm(x,lo[0],hi[0])
                if (side_face and nx>0) or (not side_face and nz<0):h=1-h
                vertical=y0+(y1-y0)*(1-norm(y,lo[1],hi[1]))
                if group=="hammer shaft":
                    # Artwork shaft is a narrow central strip, not the full head width.
                    h=.43+.14*h
                    if cap:vertical=.77+.03*norm(z,lo[2],hi[2])
                elif group=="hammer head":
                    # Each end face uses its corresponding metal band.
                    if side_face:h=(.76 if nx>0 else .035)+.20*h
                    if cap:vertical=.02+.065*norm(z,lo[2],hi[2]) if ny>0 else .19+.055*norm(z,lo[2],hi[2])
                elif group.endswith(("thigh","shin","foot")) and cap:
                    # End faces have little vertical extent. Give them a finite
                    # two-dimensional patch instead of a collapsed UV line.
                    h=.18+.64*norm(x,lo[0],hi[0])
                    edge=y0 if ny>0 else y1
                    direction=1 if ny>0 else -1
                    vertical=edge+direction*.06*norm(z,lo[2],hi[2])
                uv.extend(atlas_uv(tile,h,vertical))
        assert len(uv)==len(coords)*2 and all(math.isfinite(v) and 0<v<1 for v in uv)
        view=append(struct.pack("<"+"f"*len(uv),*uv),34962)
        ai=len(accessors);accessors.append({"bufferView":view,"componentType":5126,"count":len(coords),"type":"VEC2"})
        new=copy.deepcopy(mesh);prim=new["primitives"][0]
        prim["attributes"]["TEXCOORD_0"]=ai;prim["material"]=core if group=="core" else atlas
        nodes[i]["mesh"]=len(meshes);meshes.append(new)
        assert prim["attributes"]["POSITION"]==p["attributes"]["POSITION"]
        assert prim["attributes"]["NORMAL"]==p["attributes"]["NORMAL"]
    assert len(entries)>=50 and {"head","torso","shield","hammer head","hammer shaft","core"}<=set(bounds)
    assert len(nodes)==len(before)==118 and len(meshes)==old_mesh_count+len(entries)
    for a,b in zip(before,nodes):
        assert {k:v for k,v in a.items() if k!="mesh"}=={k:v for k,v in b.items() if k!="mesh"}
    assert binary[:len(original)]==original and len(views)==old_view_count+2+len(entries)
    assert len(accessors)==old_acc_count+len(entries)
    m["asset"]["extras"]["guardianArtworkBake"]={"version":2,"mappedNodes":len(entries),"regions":sorted(bounds),"sourceSha256":PACK_SHA}
    binary.extend(b"\0"*((-len(binary))%4));m["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(m,separators=(",",":")).encode();js+=b" "*((-len(js))%4)
    out=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bt)+binary
    print(f"guardian original artwork: {len(entries)} mapped nodes, {len(bounds)} regions, preserved geometry, rig and weapon transforms")
    return base64.b64encode(out).decode()+"\n"

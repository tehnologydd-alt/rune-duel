"""Bake original witch artwork into the build-time GLB, never rewrite it on Android."""
import base64, copy, hashlib, io, json, math, struct, zipfile
from pathlib import Path

NAMES = ["face","hair_front","hair_back","hood_front","hood_side","bodice","bodice_back","belt","robe_front","robe_side","cape","upper_arm","forearm","hand","staff_shaft","staff_head"]
ROOT = Path(__file__).resolve().parents[1]
PARTS = [ROOT / "art-source" / f"witch-art.part{i:02d}" for i in range(7)]
PACK_SHA = "c273f3d46bb3e9b3d4f7bf1e92138194f1f69546452162c1d696ea79f6780976"

def source():
    raw = b"".join(p.read_bytes() for p in PARTS)
    assert hashlib.sha256(raw).hexdigest() == PACK_SHA, "Witch atlas corrupted"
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

# Cosmetic pass in local joint space; the 11 animated joints and staff socket
# retain their original transforms. The original face artwork already includes
# eyes, brows and mouth, so the old protruding proxy facial parts are buried.
FACE_PROXY=("Nose","Lips","Eye-1","Eye1","Iris-1","Iris1","Witch brow -1","Witch brow 1",
            "Witch upper lash -1","Witch upper lash 1","Witch cheek contour -1","Witch cheek contour 1")

def sculpt_witch(encoded):
    raw=base64.b64decode(encoded)
    magic,version,total,n,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    m=json.loads(raw[20:20+n]);length,bt=struct.unpack_from("<2I",raw,20+n)
    assert bt==0x004e4942 and 28+n+length==len(raw)
    binary=bytearray(raw[28+n:])
    nodes=m["nodes"];names={node["name"]:node for node in nodes}
    rig=copy.deepcopy({name:node for name,node in names.items() if name.startswith("RDJ_") or name=="StaffGrip"})
    grip=copy.deepcopy({name:node for name,node in names.items() if name.startswith(("LFinger","LThumb","Staff finger wrap")) or name=="Ice crystal"})
    assert len(nodes)==106 and len(rig)==12
    def scale(name,x,y,z):
        node=names[name]
        node["scale"]=[a*b for a,b in zip(node.get("scale",[1,1,1]),(x,y,z))]
    for i in names["RDJ_Head"]["children"]:
        node=nodes[i]
        if "mesh" not in node: continue
        scale(node["name"],.88,.91,.91)
        x,y,z=node.get("translation",[0,0,0])
        node["translation"]=[x*.88,.13+(y-.13)*.91,z*.91]
    scale("Face",.94,1.01,.91)
    for name in FACE_PROXY:
        # Keep the nodes for compatibility but completely inside the head.
        names[name]["translation"]=[0,.13,.035]
        names[name]["scale"]=[.001,.001,.001]
    scale("Open hood",1.12,1.04,1.06)
    for name in ("Hood crest","Hood silver crest","Hood rune"):
        scale(name,.72,.76,.70)
    # Reduce the head inside the hood, not the hood itself.
    # 0.72 / 0.90 = 0.80: visible head is 20% smaller than v0.10.13.
    head_factor=.72
    neck_pivot=-.08
    hood_parts={name for name in names if name=="Open hood" or name.startswith("Hood ")}
    hood_before=copy.deepcopy({name:names[name] for name in hood_parts})
    for i in names["RDJ_Head"]["children"]:
        node=nodes[i]
        if "mesh" not in node or node["name"] in FACE_PROXY or node["name"] in hood_parts:continue
        scale(node["name"],head_factor,head_factor,head_factor)
        x,y,z=node.get("translation",[0,0,0])
        node["translation"]=[x*head_factor,neck_pivot+(y-neck_pivot)*head_factor,z*head_factor]
    assert all(names[name]==before for name,before in hood_before.items())
    # Keep the v0.10.14 cranial scale, but reduce the facial oval separately.
    # Keep the smaller facial oval, but lift it clear of the neck scarf.
    # The previous chin pivot placed the painted mouth behind the collar.
    face_factor=.85
    scale("Face",face_factor,face_factor,.92)
    face=names["Face"]
    face["translation"]=[0,.180,.030]
    # The scalp and curved side locks meet at the crown. Their meshes are
    # generated below; the facial width and head joint remain unchanged.
    names["Hair back"]["translation"]=[0,.207,-.022]
    names["Hair back"]["scale"]=[.218,.286,.168]
    # Original artwork hood_01/02: a close crown, a pointed embroidered brow,
    # and flared fabric at the shoulders. Re-shape the actual cloth, not the
    # head or the animated joint. Move the existing border with the cloth.
    hood_node=names["Open hood"]
    hs=hood_node["scale"]
    def hood_shape(x,y,z):
        # Keep a tall fabric crown, swept backwards at the tip. Open the
        # rim laterally and roll it behind the hair; do not shrink the hood.
        k=max(0,min(1,(y+.09)/.64))
        front=max(0,min(1,z/.15))
        side=min(1,abs(x)/.16)
        width=.86+.11*front*side-.08*k*k
        height=-.09+.60*k
        # Open the rim at temple height; keep the crown and shoulder flare.
        temple=math.exp(-((y-.24)/.16)**2)
        width+=.13*front*side*temple
        arch=.044*front*math.exp(-(x/.145)**2)*math.exp(-((y-.40)/.16)**2)
        height+=arch
        depth=z-.074*front*side-.085*k*k-.024*front*temple
        return (x*width,height,depth)
    def hood_point(x,y,z):
        p=hood_shape(x/hs[0],y/hs[1],z/hs[2])
        return [p[i]*hs[i] for i in range(3)]
    for name in hood_parts-{"Open hood"}:
        node=names[name]
        node["translation"]=hood_point(*node["translation"])
        if name.startswith("Hood edge"):
            # The gold embroidery is in the original artwork. Remove the
            # protruding oval proxy beads without removing their rig nodes.
            node["scale"]=[.001,.001,.001]
        else:
            scale(name,.82,.78,.85)
    def sculpt_hood():
        mesh=copy.deepcopy(m["meshes"][hood_node["mesh"]])
        p=mesh["primitives"][0];attrs=p["attributes"]
        def read(index):
            a=m["accessors"][index];v=m["bufferViews"][a["bufferView"]]
            start=v.get("byteOffset",0)+a.get("byteOffset",0)
            return [struct.unpack_from("<3f",binary,start+i*v.get("byteStride",12)) for i in range(a["count"])]
        def write(values,position=False):
            binary.extend(b"\0"*((-len(binary))%4))
            payload=struct.pack("<"+"f"*(len(values)*3),*(c for p in values for c in p))
            vi=len(m["bufferViews"])
            m["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(payload),"target":34962})
            binary.extend(payload)
            a={"bufferView":vi,"componentType":5126,"count":len(values),"type":"VEC3"}
            if position:
                a["min"]=[min(p[i] for p in values) for i in range(3)]
                a["max"]=[max(p[i] for p in values) for i in range(3)]
            m["accessors"].append(a)
            return len(m["accessors"])-1
        positions=read(attrs["POSITION"]);normals=read(attrs["NORMAL"])
        new_pos=[];new_norm=[]
        def cross(a,b):
            return (a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0])
        for p,n in zip(positions,normals):
            new_pos.append(hood_shape(*p))
            # Cofactor normal transform for the non-uniform deformation.
            e=.0001;cols=[]
            for axis in range(3):
                a=list(p);b=list(p);a[axis]+=e;b[axis]-=e
                a=hood_shape(*a);b=hood_shape(*b)
                cols.append(tuple((a[i]-b[i])/(2*e) for i in range(3)))
            cof=[cross(cols[1],cols[2]),cross(cols[2],cols[0]),cross(cols[0],cols[1])]
            q=[sum(n[j]*cof[j][i] for j in range(3)) for i in range(3)]
            length=math.sqrt(sum(x*x for x in q))
            new_norm.append(tuple(x/length for x in q) if length>1e-9 else n)
        assert .50<=max(p[1] for p in new_pos)<=.53
        attrs["POSITION"]=write(new_pos,True)
        attrs["NORMAL"]=write(new_norm)
        mesh["name"]="Witch open swept fabric hood"
        hood_node["mesh"]=len(m["meshes"]);m["meshes"].append(mesh)
    sculpt_hood()

    for name in ("Fitted bodice","Collar","Belt","Neck scarf joint"):
        scale(name,.92,1,.94)
    for name in ("Pleated upper robe","Flowing lower robe","Hem"):
        scale(name,.91,1,.96)
    scale("Flowing mantle",.90,.98,.96)
    for side in "LR":
        for name in (side+"Sleeve",side+"Elbow",side+"Forearm sleeve",side+"Cuff"):
            scale(name,.88,1,.88)
    scale("Staff shaft",.86,1,.86)
    for name in ("Staff collar","Staff base"):
        scale(name,.82,.88,.82)
    for name in names:
        if name.startswith(("Crystal prong","Staff silver bead")):scale(name,.76,.86,.76)
        if name in ("Belt jewel","Bodice jewel") or name.startswith(("Shoulder ice clasp","Ice earring")) or name.endswith(" cuff jewel"):
            scale(name,.52,.62,.60)
    for name in ("Bodice silver setting","Belt silver setting"):
        scale(name,.72,.78,.72)

    # Replace the rounded proxy meshes with closed, tapered cross-sections.
    # Dimensions are in joint-local units; node centers, rotations, grip
    # and animated joint transforms are unchanged. Ends overlap at the joints.
    def straight_mesh(name,rings,segments=16,centers=None,mesh_label="straight tapered profile"):
        node=names[name]
        old=m["meshes"][node["mesh"]]["primitives"][0]
        pos=[];nor=[];uv=[]
        ymin,ymax=rings[0][0],rings[-1][0]
        def unit(p):
            l=math.sqrt(sum(x*x for x in p))
            return tuple(x/l for x in p)
        def vertex(i,j):
            y,rx,rz=rings[i]
            theta=2*math.pi*j/segments
            c,s=math.cos(theta),math.sin(theta)
            before=rings[max(0,i-1)];after=rings[min(len(rings)-1,i+1)]
            dx=(after[1]-before[1])/(after[0]-before[0])
            dz=(after[2]-before[2])/(after[0]-before[0])
            cx,cz=(0,0) if centers is None else centers[i]
            sx,sz=0,0
            if centers is not None:
                left=centers[max(0,i-1)];right=centers[min(len(rings)-1,i+1)]
                sx=(right[0]-left[0])/(after[0]-before[0])
                sz=(right[1]-left[1])/(after[0]-before[0])
            n=unit((c/rx,-dx*c*c/rx-dz*s*s/rz-sx*c/rx-sz*s/rz,s/rz))
            return ((cx+rx*c,y,cz+rz*s),n,(j/segments,(ymax-y)/(ymax-ymin)))
        def emit(v):
            p,n,t=v;pos.extend(p);nor.extend(n);uv.extend(t)
        def tri(a,b,c):
            for v in (a,b,c):emit(v)
        for i in range(len(rings)-1):
            for j in range(segments):
                a,b,c,d=vertex(i,j),vertex(i+1,j),vertex(i+1,j+1),vertex(i,j+1)
                tri(a,b,c);tri(a,c,d)
        for i,sign in ((0,-1),(len(rings)-1,1)):
            y,rx,rz=rings[i]
            cx,cz=(0,0) if centers is None else centers[i]
            center=((cx,y,cz),(0,sign,0),(.5,.5))
            def cap(j):
                p,_,_=vertex(i,j)
                return (p,(0,sign,0),(.5+(p[0]-cx)/(2*rx),.5+(p[2]-cz)/(2*rz)))
            for j in range(segments):
                if sign<0:tri(center,cap(j),cap(j+1))
                else:tri(center,cap(j+1),cap(j))
        def attr(values,dim,position=False):
            binary.extend(b"\0"*((-len(binary))%4))
            payload=struct.pack("<"+"f"*len(values),*values)
            vi=len(m["bufferViews"])
            m["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(payload),"target":34962})
            binary.extend(payload)
            a={"bufferView":vi,"componentType":5126,"count":len(values)//dim,"type":"VEC3" if dim==3 else "VEC2"}
            if position:
                a["min"]=[min(values[i::dim]) for i in range(dim)]
                a["max"]=[max(values[i::dim]) for i in range(dim)]
            m["accessors"].append(a)
            return len(m["accessors"])-1
        attrs={"POSITION":attr(pos,3,True),"NORMAL":attr(nor,3),"TEXCOORD_0":attr(uv,2)}
        node["mesh"]=len(m["meshes"])
        node["scale"]=[1,1,1]
        m["meshes"].append({"name":name+" "+mesh_label,"primitives":[{"attributes":attrs,"material":old["material"]}]})
    # Curved, tapered silver locks sweep from a center part around the temples.
    # Each is a single continuous volume, not a separate oval beside the face.
    hair_rings=[(.012,.007,.007),(.040,.018,.013),(.085,.023,.020),
                (.135,.028,.023),(.190,.031,.027),(.238,.033,.024),
                (.277,.030,.021),(.308,.020,.014),(.326,.006,.006)]
    hair_centers=[(.091,.061),(.108,.079),(.110,.088),(.102,.103),
                  (.100,.105),(.091,.101),(.066,.093),(.040,.071),(.012,.043)]
    for name,sign in (("Hair strand-1",-1),("Hair strand1",1)):
        names[name]["translation"]=[0,0,0]
        straight_mesh(name,hair_rings,20,[(sign*x,z) for x,z in hair_centers],
                      "continuous curved silver lock")
    for side in "LR":
        straight_mesh(side+"Sleeve",[
            (-.205,.067,.066),(-.17,.070,.069),(-.055,.080,.075),(.12,.088,.084),(.185,.078,.076)])
        straight_mesh(side+"Elbow",[
            (-.082,.064,.064),(-.045,.067,.066),(.040,.068,.067),(.078,.068,.067)])
        straight_mesh(side+"Forearm sleeve",[
            (-.184,.052,.045),(-.145,.053,.047),(-.025,.061,.057),(.11,.066,.063),(.182,.064,.064)])
        straight_mesh(side+"Cuff",[
            (-.068,.056,.049),(-.050,.061,.053),(.038,.062,.054),(.068,.059,.052)])
        # Flatten palms front-to-back. Broad knuckles taper to the wrist;
        # the existing left gripping fingers remain untouched.
        if side=="L":
            rings=[(-.10,.056,.032),(-.075,.074,.038),(-.020,.076,.037),(.055,.058,.033),(.098,.051,.031)]
        else:
            rings=[(-.102,.049,.023),(-.075,.064,.027),(-.025,.066,.029),(.050,.054,.026),(.086,.046,.025)]
        straight_mesh(side+"Palm",rings)
    # Free-hand fingers and thumb get short, flattened tapered segments too.
    # Keep every existing finger center/rotation and preserve staff grip.
    for name in ("RFinger0","RFinger1","RFinger2","RFinger3","RThumb"):
        x,y,z=names[name]["scale"]
        straight_mesh(name,[(-y*.5,x*.32,z*.26),(-y*.34,x*.46,z*.34),(y*.27,x*.46,z*.36),(y*.5,x*.40,z*.31)],12)

    # Sculpt torn, layered hems in the existing dense skirt mesh. A common
    # displacement field on the lower robe and its trim prevents open seams.
    # Preserve triangle topology and transform normals with the Jacobian.
    def deform(name,amp,bottom,span,lobes,face=False):
        node=names[name];mesh=m["meshes"][node["mesh"]]
        assert len(mesh["primitives"])==1
        prim=mesh["primitives"][0];attrs=prim["attributes"]
        def read(i):
            a=m["accessors"][i];v=m["bufferViews"][a["bufferView"]]
            assert a["type"]=="VEC3" and a["componentType"]==5126
            start=v.get("byteOffset",0)+a.get("byteOffset",0)
            return [struct.unpack_from("<3f",binary,start+j*v.get("byteStride",12)) for j in range(a["count"])]
        def write(values,position):
            payload=struct.pack("<"+"f"*(len(values)*3),*(x for p in values for x in p))
            binary.extend(b"\0"*((-len(binary))%4))
            view=len(m["bufferViews"])
            m["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(payload),"target":34962})
            binary.extend(payload)
            a={"bufferView":view,"componentType":5126,"count":len(values),"type":"VEC3"}
            if position:
                a["min"]=[min(p[i] for p in values) for i in range(3)]
                a["max"]=[max(p[i] for p in values) for i in range(3)]
            m["accessors"].append(a)
            return len(m["accessors"])-1
        def dy(x,y,z):
            angle=math.atan2(z/.65,x)
            # Uneven, pointed fabric panels, rather than a straight circular hem.
            wave=(.5+.5*math.sin(lobes*angle+.25*math.sin(3*angle)))**1.4
            ramp=max(0,min(1,(bottom+span-y)/span))
            return amp*wave*ramp*ramp
        def facial_depth(x,y,z):
            # Smooth localized relief: bridge, nose tip, recessed eye sockets,
            # cheekbones and chin. Fade at the silhouette; no extra facial meshes.
            front=max(0,min(1,z/.32))**2
            def g(cx,cy,wx,wy):
                return math.exp(-((x-cx)/wx)**2-((y-cy)/wy)**2)
            nose=.105*g(0,.005,.105,.16)+.055*g(0,-.075,.105,.075)
            eyes=-.047*(g(-.22,.15,.13,.085)+g(.22,.15,.13,.085))
            cheeks=.025*(g(-.25,-.035,.15,.12)+g(.25,-.035,.15,.12))
            chin=.035*g(0,-.34,.19,.10)
            return front*(nose+eyes+cheeks+chin)
        pos=read(attrs["POSITION"]);nor=read(attrs["NORMAL"])
        changed=[];normal=[];e=.0001
        field=facial_depth if face else dy
        for (x,y,z),(nx,ny,nz) in zip(pos,nor):
            f=field(x,y,z)
            fx=(field(x+e,y,z)-field(x-e,y,z))/(2*e)
            fy=(field(x,y+e,z)-field(x,y-e,z))/(2*e)
            fz=(field(x,y,z+e)-field(x,y,z-e))/(2*e)
            if face:
                c=nz/max(.35,1+fz);a=nx-fx*c;b=ny-fy*c
                changed.append((x,y,z+f))
            else:
                b=ny/max(.35,1+fy);a=nx-fx*b;c=nz-fz*b
                changed.append((x,y+f,z))
            length=math.sqrt(a*a+b*b+c*c)
            normal.append((a/length,b/length,c/length) if length>1e-9 else (nx,ny,nz))
        assert len(pos)==len(changed)==len(normal)
        axis=2 if face else 1
        assert max(abs(a[axis]-b[axis]) for a,b in zip(pos,changed))>.03
        new=copy.deepcopy(mesh);new["name"]=mesh["name"]+(" refined facial relief" if face else " sculpted hem")
        new["primitives"][0]["attributes"]["POSITION"]=write(changed,True)
        new["primitives"][0]["attributes"]["NORMAL"]=write(normal,False)
        node["mesh"]=len(m["meshes"]);m["meshes"].append(new)
    deform("Face",0,0,1,1,face=True)
    deform("Pleated upper robe",.065,-.64,.27,7)
    deform("Flowing lower robe",.145,-.65,.42,9)
    deform("Hem",.145,-.65,.42,9)
    # Shorten the cape's rectangular trailing edge into uneven fabric points.
    deform("Flowing mantle",.14,-1.4,.45,5)
    assert all(names[k]==v for k,v in rig.items())
    assert all(names[k]==v for k,v in grip.items())
    # Original costume stones are amethyst jewelry, not light sources.
    # Reassign the shared crystal proxy mesh before the staff is baked separately.
    materials=m["materials"]
    old_crystal=next(i for i,mat in enumerate(materials) if mat["name"]=="Ice crystal")
    materials[old_crystal]["emissiveFactor"]=[0,0,0]
    jewel=len(materials)
    materials.append({"name":"Witch non-emissive amethyst jewelry","doubleSided":True,
        "pbrMetallicRoughness":{"baseColorFactor":[.31,.075,.43,1],"metallicFactor":.12,"roughnessFactor":.48},
        "emissiveFactor":[0,0,0]})
    for mesh in m["meshes"]:
        for primitive in mesh["primitives"]:
            if primitive["material"]==old_crystal:
                primitive["material"]=jewel
    m["asset"].setdefault("extras",{})["witchSculptPass"]=2
    m["asset"]["extras"]["witchHeadScale"]=head_factor
    m["asset"]["extras"]["witchStraightArms"]=1
    m["asset"]["extras"]["witchHoodPreserved"]=True  # original node scale, sculpted mesh
    m["asset"]["extras"]["witchHoodShape"]=2
    m["asset"]["extras"]["witchFaceFactor"]=face_factor
    m["asset"]["extras"]["witchExposedHair"]=True
    m["asset"]["extras"]["witchHeadDetailPass"]=1
    binary.extend(b"\0"*((-len(binary))%4));m["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(m,separators=(",",":")).encode();js+=b" "*((-len(js))%4)
    out=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bt)+binary
    print("witch sculpt: narrower head, hidden duplicate facial proxies, torn robe and cape, preserved animated rig and staff grip")
    return base64.b64encode(out).decode()+"\n"

# Shared projection groups in local joint space, with material categories.
def region(name,parent):
    if parent=="RDJ_Head":
        if name in FACE_PROXY:return None
        if name=="Face":return ("face",0,0,2,.12,.94,"skin")
        if name=="Hair back": return ("hair back",2,2,2,0,1,"hair")
        if name.startswith("Hair strand"): return (name,2,2,2,.08,.94,"hair")
        if name=="Open hood" or name.startswith("Hood edge") or name in ("Hood crest","Hood silver crest"):
            return ("hood",3,4,4,0,1,"cloth")
        return None
    if parent=="RDJ_Torso":
        if name=="Neck":return None
        if name in ("Belt","Belt silver setting"):return ("belt",7,7,7,0,.56,"metal")
        if name=="Fitted bodice" or name in ("Collar","Neck scarf joint") or name.startswith(("Embroidery","Shoulder trim","Bodice silver setting","Shoulder frost clasp")):
            return ("bodice",5,6,6,0,1,"armor")
        return None
    if parent=="RDJ_SkirtUpper":return ("robe upper",8,9,10,.05,.65,"cloth")
    if parent=="RDJ_SkirtLower":return ("robe lower",8,9,10,.53,1,"cloth")
    if parent=="RDJ_Cape":return ("cape",10,10,10,0,1,"cloth")
    for side in "LR":
        if parent=="RDJ_"+side+"UpperArm":return (side+" upper arm",11,11,11,0,1,"armor")
        if parent=="RDJ_"+side+"Forearm":
            if "jewel" in name:return None
            return (side+" forearm",12,12,12,0,1,"armor")
        if parent=="RDJ_"+side+"Hand":return (side+" palm",13,13,13,.08,.86,"skin")
    if parent=="StaffGrip":
        if name=="Staff shaft":return ("staff shaft",14,14,14,0,1,"wood")
        if name=="Ice crystal":return ("staff crystal",15,15,15,.24,.76,"crystal")
        if name=="Staff base":return ("staff base",14,14,14,.82,1,"metal")
        if name=="Staff collar" or name.startswith(("Crystal prong","Staff silver bead")):
            return ("staff head",15,15,15,0,1,"metal")
        if name.startswith(("LFinger","LThumb","Staff finger wrap")):
            return ("gripping fingers",13,13,13,.04,.54,"skin")
    return None

def bake_witch(encoded):
    encoded=sculpt_witch(encoded)
    raw=base64.b64decode(encoded)
    magic,version,total,n,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    m=json.loads(raw[20:20+n]);length,bt=struct.unpack_from("<2I",raw,20+n)
    assert bt==0x004e4942 and 28+n+length==len(raw)
    original=raw[28+n:];binary=bytearray(original)
    nodes=m["nodes"]; meshes=m["meshes"]; accessors=m["accessors"];views=m["bufferViews"]
    before=copy.deepcopy(nodes);old_mesh_count=len(meshes);old_view_count=len(views);old_acc_count=len(accessors)
    parents={c:i for i,node in enumerate(nodes) for c in node.get("children",[])}
    assert m["asset"]["generator"]=="Rune Duel witch material pass 3"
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
    col=texture("Witch original artwork color atlas",color)
    em=texture("Witch original artwork emissive atlas",emission)
    materials=m["materials"]
    def material(category,roughness,metal,emission_factor):
        i=len(materials)
        materials.append({"name":"Original witch "+category+" baked","alphaMode":"OPAQUE","doubleSided":True,
            "pbrMetallicRoughness":{"baseColorTexture":{"index":col},"baseColorFactor":[1,1,1,1],"metallicFactor":metal,"roughnessFactor":roughness},
            "emissiveTexture":{"index":em},"emissiveFactor":emission_factor})
        return i
    baked={category:material(category,roughness,metal,ef) for category,roughness,metal,ef in (
        ("skin",.86,0,[0,0,0]),("hair",.90,0,[0,0,0]),("cloth",.91,0,[0,0,0]),
        ("armor",.72,.12,[0,0,0]),("metal",.62,.22,[0,0,0]),
        ("wood",.86,0,[0,0,0]),("crystal",.40,0,[.85,1,1]))}
    entries=[];bounds={}
    for i,node in enumerate(nodes):
        if "mesh" not in node or i not in parents:continue
        spec=region(node["name"],nodes[parents[i]]["name"])
        if spec is None:continue
        mesh=meshes[node["mesh"]]
        assert len(mesh["primitives"])==1
        p=mesh["primitives"][0]
        # Unmapped jewelry and original magic accents retain their own materials.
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
        group,front,side,back,y0,y1,category=spec;lo,hi=extents[group];uv=[]
        for j in range(0,len(coords),3):
            a,b,c=coords[j:j+3]
            u=[b[k]-a[k] for k in range(3)];v=[c[k]-a[k] for k in range(3)]
            nx,ny,nz=u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]
            # One atlas tile per existing triangle. No triangle splitting or culling changes.
            cap=abs(ny)>max(abs(nx),abs(nz))*1.5
            side_face=abs(nx)>abs(nz)*1.20
            tile=side if side_face else front if nz>=0 else back
            if group=="face":
                # All front and cheek triangles share one continuous projection.
                # Only the rear hemisphere uses the hair tile.
                tile=front if (a[2]+b[2]+c[2])/3 >= (lo[2]+hi[2])*.5 else back
            for x,y,z in (a,b,c):
                h=norm(z,lo[2],hi[2]) if side_face else norm(x,lo[0],hi[0])
                if (side_face and nx>0) or (not side_face and nz<0):h=1-h
                vertical=y0+(y1-y0)*(1-norm(y,lo[1],hi[1]))
                if group=="face":
                    # Avoid normal-dependent flips and jumps through the cheeks,
                    # eyelids and lip line. Keep UV continuous on the visible face.
                    h=.055+.89*norm(x,lo[0],hi[0])
                    if tile==back:h=1-h
                elif group=="staff shaft":
                    # Use the central shaft crop, with the same upright direction on each face.
                    h=.35+.30*h
                    if cap:vertical=.94+.05*norm(z,lo[2],hi[2])
                elif group.startswith("Hair strand"):
                    # Sample uninterrupted silver fibers rather than projecting
                    # the full U-shaped hair sprite onto a narrow lock.
                    h=(.22+.22*h) if group.endswith("-1") else (.56+.22*h)
                elif cap and group in ("belt","staff base","staff head","staff crystal"):
                    h=.12+.76*norm(x,lo[0],hi[0])
                    vertical=y0+(y1-y0)*(.18+.55*norm(z,lo[2],hi[2]))
                uv.extend(atlas_uv(tile,h,vertical))
        assert len(uv)==len(coords)*2 and all(math.isfinite(v) and 0<v<1 for v in uv)
        view=append(struct.pack("<"+"f"*len(uv),*uv),34962)
        ai=len(accessors);accessors.append({"bufferView":view,"componentType":5126,"count":len(coords),"type":"VEC2"})
        new=copy.deepcopy(mesh);prim=new["primitives"][0]
        prim["attributes"]["TEXCOORD_0"]=ai;prim["material"]=baked[category]
        nodes[i]["mesh"]=len(meshes);meshes.append(new)
        assert prim["attributes"]["POSITION"]==p["attributes"]["POSITION"]
        assert prim["attributes"]["NORMAL"]==p["attributes"]["NORMAL"]
    assert len(entries)>=50 and {"face","hood","bodice","robe upper","robe lower","cape","staff shaft","staff crystal"}<=set(bounds)
    assert len(nodes)==len(before)==106 and len(meshes)==old_mesh_count+len(entries)
    for a,b in zip(before,nodes):
        assert {k:v for k,v in a.items() if k!="mesh"}=={k:v for k,v in b.items() if k!="mesh"}
    assert binary[:len(original)]==original and len(views)==old_view_count+2+len(entries)
    assert len(accessors)==old_acc_count+len(entries)
    m["asset"].setdefault("extras",{})["witchArtworkBake"]={"version":3,"mappedNodes":len(entries),"regions":sorted(bounds),"sourceSha256":PACK_SHA}
    binary.extend(b"\0"*((-len(binary))%4));m["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(m,separators=(",",":")).encode();js+=b" "*((-len(js))%4)
    out=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bt)+binary
    print(f"witch original artwork: {len(entries)} mapped nodes, {len(bounds)} regions, preserved geometry, rig and weapon transforms")
    return base64.b64encode(out).decode()+"\n"

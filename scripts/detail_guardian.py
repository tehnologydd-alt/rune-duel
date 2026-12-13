"""Stone fracture maps: shared color, normal and emissive detail, generated in UV space."""
import base64, json, math, random, struct, zlib

def detail_guardian(encoded, decode_rgb, png_chunk):
    raw=base64.b64decode(encoded)
    magic,version,total,n,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    m=json.loads(raw[20:20+n])
    size,bt=struct.unpack_from("<2I",raw,20+n)
    assert bt==0x004e4942 and len(raw)==28+n+size
    binary=bytearray(raw[28+n:])
    assert m["asset"]["extras"]["guardianSculptPass"]==2
    stone=[x for x in m["materials"] if x["name"] in ("Slate","Granite")]
    assert len(stone)==2
    def read_texture(idx):
        view=m["bufferViews"][m["images"][m["textures"][idx]["source"]]["bufferView"]]
        return decode_rgb(bytes(binary[view["byteOffset"]:view["byteOffset"]+view["byteLength"]]))
    color=read_texture(stone[0]["pbrMetallicRoughness"]["baseColorTexture"]["index"])
    normals=read_texture(stone[0]["normalTexture"]["index"])
    W=256
    rng=random.Random(4107)
    seeds=[(x*32+rng.uniform(7,25),y*32+rng.uniform(7,25),rng.random()) for y in range(8) for x in range(8)]
    depth=[]; glow=[]; weather=[]
    # Periodic jittered cells; use distance to the bisector, not distance to a cell center.
    for y in range(W):
        for x in range(W):
            u=x+2.2*math.sin(y*.15)+1.1*math.sin((x+y)*.37)
            v=y+1.9*math.sin(x*.17)+1.2*math.sin((x-y)*.29)
            gx,gy=math.floor(u/32),math.floor(v/32)
            near=[]
            for dy in (-1,0,1):
                for dx in (-1,0,1):
                    ix,iy=gx+dx,gy+dy
                    sx,sy,seed=seeds[(iy%8)*8+ix%8]
                    sx+=256*(ix//8);sy+=256*(iy//8)
                    near.append(((u-sx)**2+(v-sy)**2,sx,sy,seed))
            a,b=sorted(near)[:2]
            d=(b[0]-a[0])/(2*math.hypot(a[1]-b[1],a[2]-b[2]))
            groove=math.exp(-(d/1.05)**2) * (.32+.68*max(a[3],b[3])) if (a[3]+b[3])%1>.53 else 0
            # Most fractures are dark. Only selected veins carry cold magic.
            active=(a[3]+b[3])%1>.89
            luminous=math.exp(-(d/.54)**2) if active else 0
            depth.append(groove)
            glow.append(luminous)
            weather.append(max(0,math.sin(x*.055+math.sin(y*.07)*1.8)*math.cos(y*.067+x*.021))*.085)
    base=bytearray(); normal=bytearray(); emission=bytearray()
    def clamp(x):return max(0,min(255,round(x)))
    def dep(x,y):return depth[(y%W)*W+x%W]
    for y in range(W):
        for x in range(W):
            i=y*W+x;k=i*3
            d=depth[i];e=glow[i];moss=weather[i]
            lip=max(0,dep(x-2,y)-d)*.13
            for c in range(3):
                old=color[k+c]*.48+(148+15*math.sin(x*.047+math.sin(y*.058)*1.8)+8*math.cos(y*.079+x*.052)+rng.uniform(-5,5))*.52
                tint=(.91,1.08,.76)[c]
                base.append(clamp(old*(1-.43*d+lip*.55)*(1-moss)+old*tint*moss+e*(2,9,18)[c]))
                emission.append(clamp(e*(12,94,225)[c]))
            nx=(normals[k]-127.5)/127.5*.42 + .55*(dep(x+1,y)-dep(x-1,y))
            ny=(normals[k+1]-127.5)/127.5*.42 - .55*(dep(x,y+1)-dep(x,y-1))
            nz=max(.15,(normals[k+2]-127.5)/127.5)
            l=math.sqrt(nx*nx+ny*ny+nz*nz)
            normal.extend(clamp(127.5+127.5*a/l) for a in (nx,ny,nz))
    assert sum(v>80 for v in emission[2::3])>30
    assert sum(v>80 for v in emission[2::3])<W*W//20
    def append_texture(name,pixels):
        rows=b"".join(b"\0"+pixels[y*W*3:(y+1)*W*3] for y in range(W))
        png=bytes.fromhex("89504e470d0a1a0a")+png_chunk(b"IHDR",struct.pack(">2I5B",W,W,8,2,0,0,0))+png_chunk(b"IDAT",zlib.compress(rows,9))+png_chunk(b"IEND",b"")
        binary.extend(b"\0"*((-len(binary))%4))
        view=len(m["bufferViews"])
        m["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(png)})
        binary.extend(png)
        image=len(m["images"]);m["images"].append({"name":name,"mimeType":"image/png","bufferView":view})
        index=len(m["textures"]);m["textures"].append({"source":image,"sampler":0})
        return index
    b=append_texture("Guardian weathered fracture color",base)
    nrm=append_texture("Guardian carved fracture normal",normal)
    em=append_texture("Guardian selective blue fracture emission",emission)
    for mat in stone:
        mat["pbrMetallicRoughness"]["baseColorTexture"]={"index":b}
        mat["pbrMetallicRoughness"]["baseColorFactor"]=[.83,.82,.76,1] if mat["name"]=="Granite" else [.69,.70,.65,1]
        mat["normalTexture"]={"index":nrm,"scale":.72}
        mat["emissiveTexture"]={"index":em}
        mat["emissiveFactor"]=[.24,.48,.74]
    nodes={x["name"]:x for x in m["nodes"]}
    # Replace the broad shield lamp with a small focal jewel and four thin rune strokes.
    nodes["ShieldRune"]["scale"]=[.035,.066,.022]
    nodes["ShieldRune"]["translation"]=[0,-.095,.413]
    for k,(x,y,a) in enumerate(((-.039,-.049,-.68),(.039,-.049,.68),(-.039,-.142,.68),(.039,-.142,-.68))):
        node=nodes["Shield rune branch "+str(k)]
        node.update(translation=[x,y,.414],scale=[.019,.119,.015],rotation=[0,0,math.sin(a/2),math.cos(a/2)])
    # Chest crystal becomes narrower; the surrounding stone remains visible.
    nodes["Core"]["scale"]=[.094,.192,.060]
    nodes["Chest core setting"]["scale"]=[.175,.245,.050]
    m["asset"]["extras"]["guardianSurfacePass"]=2
    binary.extend(b"\0"*((-len(binary))%4))
    m["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(m,separators=(",",":")).encode()
    js+=b" "*((-len(js))%4)
    result=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bt)+binary
    print("guardian: three aligned fracture maps, weathered stone and narrow shield rune")
    return base64.b64encode(result).decode()+"\n"

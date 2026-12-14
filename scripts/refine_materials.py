"""Reproducible final materials; never modify the source assets."""
import argparse, base64, json, shutil, struct, zlib
from pathlib import Path
from sculpt_dragon import sculpt_dragon
from sculpt_guardian import sculpt_guardian
from detail_guardian import detail_guardian
from bake_guardian_art import bake_guardian
from bake_witch_art import bake_witch
from bake_dragon_art import bake_dragon

CONFIG = {
 "guardian":{"Slate":(0,1,.95,.78),"Granite":(0,1,.98,.8),"Dark Iron":(.8,.85,.68,.58),"Bronze":(.92,.86,.6,.5)},
 "witch":{"Velvet":(0,1,.56,.48),"Purple cloth":(0,.97,.53,.46),"Brocade":(.15,.95,.7,.58),"Gold":(.92,.8,.37,.42),"Ice crystal":(.2,.76,.72,.5),"Leather":(0,.95,.62,.6),"Steel":(.88,.8,.36,.42),"Silver frost jewelry":(.92,.72,.36,.4)},
 "dragon":{"Deep scales":(0,.89,.94,.72),"Crimson scales":(0,.85,.91,.68),"Belly plates":(0,.95,.73,.68),"Wing membrane":(0,1,.7,.6),"Wing veins":(0,.94,.78,.64),"Horn":(0,.9,.73,.58),"Claw":(0,.79,.7,.5),"Ridge":(0,.89,.92,.72)}
}
SIG=bytes.fromhex("89504e470d0a1a0a")
def chunk(tag,data):
    return struct.pack(">I",len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data))
def rgb(png):
    assert png[:8]==SIG
    assert struct.unpack_from(">2I5B",png,16)==(256,256,8,2,0,0,0)
    compressed=bytearray()
    i=8
    while i<len(png):
        n,tag=struct.unpack_from(">I4s",png,i)
        data=png[i+8:i+8+n]
        assert zlib.crc32(tag+data)==struct.unpack_from(">I",png,i+8+n)[0]
        if tag==b"IDAT": compressed.extend(data)
        i+=n+12
    raw=zlib.decompress(compressed)
    assert len(raw)==256*769
    out=bytearray(256*768)
    for y in range(256):
        mode=raw[y*769]
        assert 0<=mode<=4
        for x in range(768):
            i=y*768+x
            a=out[i-3] if x>=3 else 0
            b=out[i-768] if y else 0
            c=out[i-771] if y and x>=3 else 0
            p=a+b-c
            pa,pb,pc=abs(p-a),abs(p-b),abs(p-c)
            pred=(0,a,b,(a+b)//2,a if pa<=pb and pa<=pc else b if pb<=pc else c)[mode]
            out[i]=(raw[y*769+x+1]+pred)&255
    return out
def cavity(png):
    normals=rgb(png)
    def sample(x,y,k): return (normals[((y%256)*256+x%256)*3+k]-128)/127
    rows=bytearray()
    for y in range(128):
        rows.append(0)
        for x in range(128):
            value=0
            for dy in (0,1):
                for dx in (0,1):
                    u,v=2*x+dx,2*y+dy
                    div=sample(u+1,v,0)-sample(u-1,v,0)-sample(u,v+1,1)+sample(u,v-1,1)
                    value+=max(0,-div)
            rows.append(round(255-min(100,value/4*90)))
    values=[v for i,v in enumerate(rows) if i%129]
    assert 155<=min(values)<max(values)<=255
    return SIG+chunk(b"IHDR",struct.pack(">2I5B",128,128,8,0,0,0,0))+chunk(b"IDAT",zlib.compress(rows,9))+chunk(b"IEND",b"")
def pad(data,byte=b"\0"):
    return data+byte*((-len(data))%4)
def refine(source,kind):
    raw=base64.b64decode(source)
    magic,version,total,n,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    m=json.loads(raw[20:20+n])
    assert m["asset"]["generator"]==f"Rune Duel {kind} material pass 2"
    length,bt=struct.unpack_from("<2I",raw,20+n)
    assert bt==0x004e4942 and 28+n+length==len(raw)
    original=raw[28+n:]
    binary=bytearray(original)
    assert len(binary)%4==0
    view_count=len(m["bufferViews"])
    geometry=json.dumps([m[k] for k in ("nodes","meshes","accessors","bufferViews")])
    maps,seen={},set()
    for mat in m["materials"]:
        name=mat["name"]
        pbr=mat["pbrMetallicRoughness"]
        if name not in CONFIG[kind]:
            if kind=="witch" and name in ("Skin","Hair"):
                pbr["roughnessFactor"]=.73 if name=="Skin" else .78
            continue
        seen.add(name)
        index=mat["normalTexture"]["index"]
        if index not in maps:
            tex=m["textures"][index]
            image=m["images"][tex["source"]]
            view=m["bufferViews"][image["bufferView"]]
            start=view["byteOffset"]
            png=cavity(original[start:start+view["byteLength"]])
            vi=len(m["bufferViews"])
            m["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(png)})
            binary.extend(pad(png))
            ii=len(m["images"])
            m["images"].append({"name":image["name"].replace("tangent normal","micro cavity AO"),"mimeType":"image/png","bufferView":vi})
            maps[index]=len(m["textures"])
            m["textures"].append({"source":ii,"sampler":tex["sampler"]})
        metal,rough,normal,strength=CONFIG[kind][name]
        pbr["metallicFactor"],pbr["roughnessFactor"]=metal,rough
        mat["normalTexture"]["scale"]=normal
        mat["occlusionTexture"]={"index":maps[index],"strength":strength}
    assert seen==set(CONFIG[kind])
    assert len(maps)=={"guardian":3,"witch":5,"dragon":4}[kind]
    assert geometry==json.dumps([m["nodes"],m["meshes"],m["accessors"],m["bufferViews"][:view_count]])
    assert binary[:len(original)]==original
    m["asset"]["generator"]=f"Rune Duel {kind} material pass 3"
    m["buffers"][0]["byteLength"]=len(binary)
    js=pad(json.dumps(m,separators=(",",":")).encode(),b" ")
    glb=struct.pack("<5I",magic,2,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bt)+binary
    print(f"{kind}: {len(seen)} materials and {len(maps)} cavity maps; original geometry and textures preserved")
    return base64.b64encode(glb).decode()+"\n"
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--source",type=Path,required=True)
    parser.add_argument("--output",type=Path,required=True)
    args=parser.parse_args()
    src,dst=args.source.resolve(),args.output.resolve()
    assert src.is_dir() and src!=dst and src not in dst.parents and dst not in src.parents
    if dst.exists(): shutil.rmtree(dst)
    shutil.copytree(src,dst)
    for kind in CONFIG:
        path=Path("models")/f"{kind}_prototype.glb.b64"
        result=refine((src/path).read_text(),kind)
        if kind=="dragon": result=bake_dragon(sculpt_dragon(result))
        if kind=="guardian": result=bake_guardian(detail_guardian(sculpt_guardian(result),rgb,chunk))
        if kind=="witch": result=bake_witch(result)
        (dst/path).write_text(result,encoding="ascii")
if __name__=="__main__": main()

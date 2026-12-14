"""Install the two approved, animated AI models into generated Android assets."""
import argparse
import hashlib
import json
import struct
import zipfile
from pathlib import Path
from heavy_dragon import heavy_dragon

MODELS = {
    "witch_rigged.glb": ("ed406f38d1fff531a0ce15efa9733734d8ed3fa80d70f0f70a6109bf65ffee95", 19, 16112, {"idle","walk","attack","cast","guard","hit","death"}),
    "dragon_rigged.glb": ("1e38c4ada91a4f40988206fc60627872ec1addd330eaaa5af28052f6843bb244", 31, 49992, {"idle","walk","attack","cast","guard","hit","death","roar","fly"}),
}

def validate(name, data):
    digest, joints, triangles, clips = MODELS[name]
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"{name}: unexpected SHA-256, refusing to install an unverified model")
    magic, version, size, json_size, tag = struct.unpack_from("<5I", data)
    assert (magic,version,size,tag)==(0x46546c67,2,len(data),0x4e4f534a)
    m = json.loads(data[20:20+json_size])
    length, tag = struct.unpack_from("<2I", data, 20+json_size)
    assert tag==0x004e4942 and 28+json_size+length==len(data)
    assert len(m["skins"])==1 and len(m["skins"][0]["joints"])==joints
    assert {a["name"] for a in m["animations"]}==clips
    assert all(a["channels"] and a["samplers"] for a in m["animations"])
    acc=m["accessors"]
    for view in m["bufferViews"]:
        assert view.get("byteOffset",0)+view["byteLength"]<=length
    count=0
    for node in m["nodes"]:
        if "mesh" not in node: continue
        for p in m["meshes"][node["mesh"]]["primitives"]:
            attrs=p["attributes"]
            assert {"POSITION","NORMAL","TEXCOORD_0"}<=attrs.keys()
            count+=acc[p["indices"]]["count"]//3
            if "skin" in node:
                assert {"JOINTS_0","WEIGHTS_0"}<=attrs.keys()
                assert acc[attrs["POSITION"]]["count"]==acc[attrs["JOINTS_0"]]["count"]==acc[attrs["WEIGHTS_0"]]["count"]
    assert count==triangles,(name,count,triangles)
    assert all("bufferView" in im and "uri" not in im for im in m["images"])
    if name.startswith("witch"):
        names={n.get("name"):i for i,n in enumerate(m["nodes"])}
        assert names["StaffGrip"] in m["nodes"][names["LHand"]]["children"]
    print(f"{name}: verified {joints} bones, {count} triangles, {len(clips)} clips")

def install(pack, output):
    if not pack.exists():
        print("Imported character archive not installed; keeping legacy models.")
        return
    with zipfile.ZipFile(pack) as z:
        assert len(z.namelist())==2 and set(z.namelist())==set(MODELS)
        assets={}
        for name in MODELS:
            assert z.getinfo(name).file_size<16_000_000
            data=z.read(name)
            validate(name,data)
            assets[name]=heavy_dragon(data) if name=="dragon_rigged.glb" else data
    output.mkdir(parents=True,exist_ok=True)
    for name,data in assets.items():
        (output/name).write_bytes(data)
    print("Both imported characters installed; guardian and legacy assets retained.")

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("--pack",type=Path,required=True)
    p.add_argument("--output",type=Path,required=True)
    a=p.parse_args()
    install(a.pack,a.output)

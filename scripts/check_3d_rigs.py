import base64
import json
import math
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("app/src/main/assets/models")
for kind in ("guardian", "witch", "dragon"):
    data = base64.b64decode((ROOT / f"{kind}_prototype.glb.b64").read_text())
    magic, version, length, size, tag = struct.unpack_from("<5I", data)
    assert (magic, version, length, tag) == (0x46546C67, 2, len(data), 0x4E4F534A), kind
    model = json.loads(data[20:20 + size])
    nodes = model["nodes"]
    parents = {}
    for i, node in enumerate(nodes):
        for c in node.get("children", []):
            assert c not in parents, (kind, c, "multiple parents")
            parents[c] = i
    names = {n["name"]: i for i, n in enumerate(nodes)}
    assert len(names) == len(nodes), (kind, "duplicate names")
    seen = set()
    def visit(i):
        assert i not in seen, (kind, "cycle")
        seen.add(i)
        for c in nodes[i].get("children", []):
            visit(c)
    for root in model["scenes"][model["scene"]]["nodes"]:
        visit(root)
    assert len(seen) == len(nodes), (kind, "orphan nodes")
    expected = {}
    def chain(*parts):
        expected.update(zip(parts[1:], parts))
    if kind != "dragon":
        chain("Torso", "Head")
        for side in "LR":
            chain("Torso", side + "UpperArm", side + "Forearm", side + "Hand")
            if kind == "guardian":
                chain(side + "Thigh", side + "Shin", side + "Foot")
        if kind == "witch":
            chain("Torso", "SkirtUpper", "SkirtLower")
            chain("Torso", "Cape")
        grip = "HammerGrip" if kind == "guardian" else "StaffGrip"
        shaft = "HammerShaft" if kind == "guardian" else "Staff shaft"
        assert parents[names[grip]] == names["RDJ_LHand"]
        weapon = "HammerWeapon" if kind == "guardian" else grip
        assert parents[names[shaft]] == names[weapon]
        socket = nodes[names[grip]]
        assert socket["translation"] == [0, -.075, .065]
        angle = math.radians(120 if kind == "guardian" else 8)
        assert abs(socket["rotation"][2] - math.sin(angle / 2)) < .00001
        assert abs(socket["rotation"][3] - math.cos(angle / 2)) < .00001
        if kind == "guardian":
            thumb = nodes[names["Hammer thumb"]]["translation"]
            assert thumb[0] * math.sin(angle) + thumb[1] * math.cos(angle) > .06
            assert parents[names[weapon]] == names[grip]
            assert nodes[names[weapon]]["rotation"] == [0, 0, 1, 0]
            assert nodes[names[weapon]]["translation"] == [0, 0, 0]
            assert -0.56 * math.cos(angle) > 0
            for part in ("HammerHead", "HammerInlay", "L hammer endplate", "R hammer endplate", "Hammer front engraving"):
                assert parents[names[part]] == names[weapon]
            assert parents[names["Hammer thumb"]] == names[grip]
            for i in range(4):
                assert parents[names[f"Hammer curved knuckle {i}"]] == names[grip]
        for i in range(4):
            finger = f"Hammer grip finger {i}" if kind == "guardian" else f"LFinger{i}"
            assert parents[names[finger]] == names[grip]
        tip = nodes[names["HammerInlay" if kind == "guardian" else "Ice crystal"]]["translation"]
        expected_tip = [0, .56, .17] if kind == "guardian" else [0, .825, 0]
        assert all(abs(x-y)<.00001 for x,y in zip(tip,expected_tip))
        assert abs(nodes[names[shaft]]["translation"][0]) < .001
        assert abs(nodes[names[shaft]]["translation"][2]) < .001
    else:
        chain("Body", "NeckBase", "NeckTop", "Head", "Jaw")
        chain("Body", "Tail1", "Tail2", "Tail3", "Tail4")
        assert parents[names["Tail pointed tip"]] == names["RDJ_Tail4"]
        for side in "LR":
            chain("Body", side + "Wing", side + "WingTip")
            for joint in (side+"Wing", side+"WingTip"):
                membrane = nodes[names[joint+"VisibleMembrane"]]
                assert abs(membrane["rotation"][1]) > .6
        for leg in ("FL", "FR", "HL", "HR"):
            chain("Body", leg+"Upper", leg+"Lower", leg+"Paw")
    for child, parent in expected.items():
        assert parents[names["RDJ_"+child]] == names["RDJ_"+parent], (kind, child, parent)
    assert len([name for name in names if name.startswith("RDJ_")]) == {"guardian":14,"witch":11,"dragon":25}[kind]
    generator = model["asset"].get("generator", "")
    sculpted = kind == "dragon" and model["asset"].get("extras", {}).get("dragonSculptPass") == 1
    guardian_sculpted = kind == "guardian" and model["asset"].get("extras", {}).get("guardianSculptPass") in (1,2)
    guardian_ornate = guardian_sculpted and model["asset"]["extras"]["guardianSculptPass"] == 2
    final_materials = generator == f"Rune Duel {kind} material pass 3"
    refined = final_materials or generator == f"Rune Duel {kind} material pass 2"
    if refined or generator == f"Rune Duel {kind} art pass 1":
        texture_count, resolution = ({"guardian": 9, "witch": 17, "dragon": 12}[kind], 256) if refined else ((7, 96) if kind == "guardian" else (8, 128))
        if final_materials:
            texture_count += {"guardian": 3, "witch": 5, "dragon": 4}[kind]
        guardian_surface = guardian_sculpted and model["asset"].get("extras", {}).get("guardianSurfacePass") in (1,2)
        if guardian_surface:
            texture_count += 3
            for mat in model["materials"]:
                if mat["name"] in ("Slate", "Granite"):
                    for ref, expected in ((mat["pbrMetallicRoughness"]["baseColorTexture"], "Guardian weathered fracture color"), (mat["normalTexture"], "Guardian carved fracture normal"), (mat["emissiveTexture"], "Guardian selective blue fracture emission")):
                        assert model["images"][model["textures"][ref["index"]]["source"]]["name"] == expected
                    assert mat["emissiveFactor"] == ([.24,.48,.74] if guardian_ornate else [.32,.66,1])
            assert nodes[names["ShieldRune"]]["scale"][0] < .04
        artwork = model["asset"].get("extras", {}).get("guardianArtworkBake")
        if artwork:
            assert kind=="guardian" and artwork["version"] in (1,2) and artwork["mappedNodes"]>=50
            assert artwork["sourceSha256"]=="2aa54c4c8c96486ee793b6c2e21b1ed9c63cbe64fab9f5da2f12c995b3802ecf"
            texture_count += 2
            mapped=[n for n in nodes if "mesh" in n and model["materials"][model["meshes"][n["mesh"]]["primitives"][0]["material"]]["name"].startswith("Original guardian")]
            assert len(mapped)==artwork["mappedNodes"]
            if artwork["version"]==2:
                assert {"hammer head","hammer shaft"} <= set(artwork["regions"])
                # Validate the baked weapon UVs against the original atlas region.
                binary_start=28+size
                for name, u0,u1,v0,v1 in (("HammerShaft",.43,.57,.29,.80),("HammerHead",0,1,0,.255)):
                    node=nodes[names[name]]
                    primitive=model["meshes"][node["mesh"]]["primitives"][0]
                    a=model["accessors"][primitive["attributes"]["TEXCOORD_0"]]
                    view=model["bufferViews"][a["bufferView"]]
                    offset=binary_start+view.get("byteOffset",0)+a.get("byteOffset",0)
                    uv=[struct.unpack_from("<2f",data,offset+i*8) for i in range(a["count"])]
                    assert all(u0-1e-5<=(u*1024-256-8.5)/239<=u1+1e-5 and v0-1e-5<=(v*1024-768-8.5)/239<=v1+1e-5 for u,v in uv),name
            for node in mapped:
                p=model["meshes"][node["mesh"]]["primitives"][0]
                mat=model["materials"][p["material"]]
                assert mat["alphaMode"]=="OPAQUE" and "normalTexture" not in mat
                assert mat["pbrMetallicRoughness"]["baseColorTexture"]["index"]==texture_count-2
                assert mat["emissiveTexture"]["index"]==texture_count-1
        witch_art = model["asset"].get("extras", {}).get("witchArtworkBake")
        if witch_art:
            assert kind=="witch" and witch_art["version"] in (1,2,3) and witch_art["mappedNodes"]>=50
            assert witch_art["sourceSha256"]=="c273f3d46bb3e9b3d4f7bf1e92138194f1f69546452162c1d696ea79f6780976"
            assert {"face","hood","bodice","robe upper","robe lower","cape","staff shaft","staff crystal"}<=set(witch_art["regions"])
            texture_count+=2
            mapped=[n for n in nodes if "mesh" in n and model["materials"][model["meshes"][n["mesh"]]["primitives"][0]["material"]]["name"].startswith("Original witch ")]
            assert len(mapped)==witch_art["mappedNodes"]
            for node in mapped:
                p=model["meshes"][node["mesh"]]["primitives"][0]
                mat=model["materials"][p["material"]]
                assert mat["alphaMode"]=="OPAQUE" and mat["doubleSided"] and "normalTexture" not in mat
                assert mat["pbrMetallicRoughness"]["baseColorTexture"]["index"]==texture_count-2
                assert mat["emissiveTexture"]["index"]==texture_count-1
                acc=model["accessors"][p["attributes"]["TEXCOORD_0"]]
                view=model["bufferViews"][acc["bufferView"]]
                offset=28+size+view.get("byteOffset",0)+acc.get("byteOffset",0)
                uv=[struct.unpack_from("<2f",data,offset+i*8) for i in range(acc["count"])]
                assert all(math.isfinite(x) and 0<x<1 for pair in uv for x in pair)
                if node["name"]=="Staff shaft":
                    assert all(0.35-1e-5<=(u*1024-512-8.5)/239<=.65+1e-5 and 0<(v*1024-768)/256<1 for u,v in uv)
            assert {"Face","Open hood","Fitted bodice","Pleated upper robe","Flowing lower robe","Flowing mantle","Staff shaft","Ice crystal"} <= {n["name"] for n in mapped}
            if witch_art["version"]>=2:
                assert model["asset"]["extras"]["witchSculptPass"]==(2 if witch_art["version"]==3 else 1)
                for name in ("Nose","Lips","Eye-1","Eye1","Iris-1","Iris1"):
                    assert nodes[names[name]]["scale"]==[.001,.001,.001]
                    assert name not in {n["name"] for n in mapped}
                for name in ("Pleated upper robe","Flowing lower robe","Hem","Flowing mantle"):
                    mesh=model["meshes"][nodes[names[name]]["mesh"]]
                    assert mesh["name"].endswith("sculpted hem")
                assert nodes[names["Face"]]["scale"][0]<.28
                if "witchHeadScale" in model["asset"]["extras"]:
                    assert model["asset"]["extras"]["witchHeadScale"]==.72
                    face=nodes[names["Face"]]
                    hood=nodes[names["Open hood"]]
                    factor=model["asset"]["extras"].get("witchFaceFactor",1)
                    depth=.92 if factor==.85 else 1
                    assert all(abs(a-b)<1e-6 for a,b in zip(face["scale"],[.32*.88*.94*.72*factor,.43*.91*1.01*.72*factor,.28*.91*.91*.72*depth]))
                    if model["asset"]["extras"].get("witchHoodPreserved"):
                        assert all(abs(a-b)<1e-6 for a,b in zip(hood["scale"],[.88*1.12,.91*1.04,.91*1.06]))
                    else:
                        assert all(abs(a-b)<1e-6 for a,b in zip(hood["scale"],[.88*1.12*.90,.91*1.04*.90,.91*1.06*.90]))
                if model["asset"]["extras"].get("witchHoodShape"):
                    hood=nodes[names["Open hood"]]
                    mesh=model["meshes"][hood["mesh"]]
                    p=mesh["primitives"][0]
                    a=model["accessors"][p["attributes"]["POSITION"]]
                    if model["asset"]["extras"]["witchHoodShape"]==2:
                        assert mesh["name"]=="Witch open swept fabric hood"
                        assert .50<a["max"][1]<.53
                        assert a["min"][1]<-.08
                        assert a["max"][0]-a["min"][0]>.49
                        assert model["asset"]["extras"]["witchFaceFactor"]==.85
                        assert model["asset"]["extras"]["witchExposedHair"]
                        if model["asset"]["extras"].get("witchHeadDetailPass"):
                            assert face["translation"]==[0,.180,.030]
                            assert face["translation"][1]-face["scale"][1]/2>.05
                            for name in ("Hair strand-1","Hair strand1"):
                                lock=nodes[names[name]]
                                mesh=model["meshes"][lock["mesh"]]
                                assert mesh["name"].endswith("continuous curved silver lock")
                                assert lock["translation"]==[0,0,0] and lock["scale"]==[1,1,1]
                                a=model["accessors"][mesh["primitives"][0]["attributes"]["POSITION"]]
                                assert a["max"][1]>.32 and a["min"][1]<.02 and a["max"][2]>.12
                            for node in nodes:
                                if node["name"].startswith("Hood edge"):
                                    assert node["scale"]==[.001,.001,.001]
                        else:
                            for name,sign in (("Hair strand-1",-1),("Hair strand1",1)):
                                lock=nodes[names[name]]
                                assert lock["translation"]==[sign*.111,.045,.100]
                                assert lock["scale"]==[.070,.302,.076]
                                assert abs(lock["translation"][0])-lock["scale"][0]/2 < face["scale"][0]/2
                                assert lock["translation"][2]+lock["scale"][2]/2 > face["translation"][2]+face["scale"][2]/2
                    else:
                        assert mesh["name"]=="Witch fitted pointed fabric hood"
                        assert .32<a["max"][1]<.35
                        assert a["max"][0]-a["min"][0]<.50
                if model["asset"]["extras"].get("witchStraightArms"):
                    for side in "LR":
                        for part in ("Sleeve","Elbow","Forearm sleeve","Cuff","Palm"):
                            node=nodes[names[side+part]]
                            mesh=model["meshes"][node["mesh"]]
                            assert mesh["name"].endswith("straight tapered profile")
                            assert node["scale"]==[1,1,1]
                        palm=nodes[names[side+"Palm"]]
                        p=model["meshes"][palm["mesh"]]["primitives"][0]
                        a=model["accessors"][p["attributes"]["POSITION"]]
                        assert a["max"][2]-a["min"][2] < .65*(a["max"][1]-a["min"][1])
                    for name in ("RFinger0","RFinger1","RFinger2","RFinger3","RThumb"):
                        assert model["meshes"][nodes[names[name]]["mesh"]]["name"].endswith("straight tapered profile")
                assert abs(nodes[names["Staff shaft"]]["scale"][0]-.86)<1e-6
            if witch_art["version"]==3:
                face=nodes[names["Face"]]
                assert model["meshes"][face["mesh"]]["name"].endswith("refined facial relief")
                for node in nodes:
                    if "mesh" not in node:continue
                    for primitive in model["meshes"][node["mesh"]]["primitives"]:
                        mat=model["materials"][primitive["material"]]
                        ef=mat.get("emissiveFactor",[0,0,0])
                        if node["name"]=="Ice crystal":
                            assert max(ef)>0 and mat["name"]=="Original witch crystal baked"
                        else:
                            assert max(ef)==0, (node["name"],mat["name"],ef)
                for name in ("Belt jewel","Bodice jewel","Hood rune","L cuff jewel","R cuff jewel"):
                    primitive=model["meshes"][nodes[names[name]]["mesh"]]["primitives"][0]
                    assert model["materials"][primitive["material"]]["name"]=="Witch non-emissive amethyst jewelry"
        dragon_art=model["asset"].get("extras",{}).get("dragonArtworkBake")
        if dragon_art:
            assert kind=="dragon" and sculpted and dragon_art["version"]==1
            assert dragon_art["sourceSha256"]=="ba10d7b35ee93499e38db6d0b1b3bd347bb522efe232e425eb5aca1cf0ee3c01"
            assert dragon_art["mappedNodes"]>=100
            texture_count+=2
            mapped=[n for n in nodes if "mesh" in n and model["materials"][model["meshes"][n["mesh"]]["primitives"][0]["material"]]["name"].startswith("Original dragon ")]
            assert len(mapped)==dragon_art["mappedNodes"]
            assert {"Skull","Muzzle","Jawbone","Chest","Ribcage","LInner membrane","LOuter membrane","RInner membrane","ROuter membrane","Tail scale 1"}<={n["name"] for n in mapped}
            for node in mapped:
                p=model["meshes"][node["mesh"]]["primitives"][0]
                mat=model["materials"][p["material"]]
                assert mat["alphaMode"]=="OPAQUE" and mat["doubleSided"] and "normalTexture" not in mat
                assert mat["pbrMetallicRoughness"]["baseColorTexture"]["index"]==texture_count-2
                assert mat["emissiveTexture"]["index"]==texture_count-1
                acc=model["accessors"][p["attributes"]["TEXCOORD_0"]]
                view=model["bufferViews"][acc["bufferView"]]
                offset=28+size+view.get("byteOffset",0)+acc.get("byteOffset",0)
                uv=[struct.unpack_from("<2f",data,offset+i*8) for i in range(acc["count"])]
                assert all(math.isfinite(x) and 0<x<1 for pair in uv for x in pair)
                if node["name"].endswith("membrane"):
                    tile=14 if node["name"].startswith("L") else 15
                    assert all(int(u*4)==tile%4 and int(v*4)==tile//4 for u,v in uv)
        assert len(model["textures"]) == texture_count
        assert len(model["images"]) == texture_count
        binary_length, binary_tag = struct.unpack_from("<2I", data, 20 + size)
        assert binary_tag == 0x004E4942
        binary = data[28 + size:28 + size + binary_length]
        for image in model["images"]:
            view = model["bufferViews"][image["bufferView"]]
            start = view["byteOffset"]
            png = binary[start:start + view["byteLength"]]
            assert png[:8] == b"\x89PNG\r\n\x1a\n"
            cavity = final_materials and image.get("name", "").endswith("micro cavity AO")
            image_resolution, channels = (1024,3) if ((artwork and image.get("name","").startswith("Guardian original artwork")) or (witch_art and image.get("name","").startswith("Witch original artwork")) or (dragon_art and image.get("name","").startswith("Dragon original artwork"))) else (128, 1) if cavity else (resolution, 3)
            offset, compressed = 8, bytearray()
            while offset < len(png):
                n, tag = struct.unpack_from(">I4s", png, offset)
                chunk = png[offset + 8:offset + 8 + n]
                crc = struct.unpack_from(">I", png, offset + 8 + n)[0]
                assert zlib.crc32(tag + chunk) == crc
                if tag == b"IHDR":
                    assert struct.unpack(">2I5B", chunk) == (image_resolution, image_resolution, 8, 0 if cavity else 2, 0, 0, 0)
                elif tag == b"IDAT":
                    compressed.extend(chunk)
                offset += 12 + n
            pixels = zlib.decompress(compressed)
            assert len(pixels) == image_resolution * (image_resolution * channels + 1)
            if cavity:
                assert all(pixels[y*129] == 0 for y in range(128))
                values = [v for i,v in enumerate(pixels) if i%129]
                assert 155 <= min(values) < max(values) <= 255
        for mesh in model["meshes"]:
            for primitive in mesh["primitives"]:
                attrs = primitive["attributes"]
                mat = model["materials"][primitive["material"]]["pbrMetallicRoughness"]
                assert model["accessors"][attrs["NORMAL"]]["count"] == model["accessors"][attrs["POSITION"]]["count"]
                if "baseColorTexture" in mat:
                    assert model["accessors"][attrs["TEXCOORD_0"]]["count"] == model["accessors"][attrs["POSITION"]]["count"]
        if refined:
            assert sum("normalTexture" in m for m in model["materials"]) == {"guardian": 4, "witch": 8, "dragon": 8}[kind]
            for mat in model["materials"]:
                pbr = mat["pbrMetallicRoughness"]
                for key in ("baseColorTexture", "metallicRoughnessTexture"):
                    if key in pbr:
                        assert 0 <= pbr[key]["index"] < texture_count
                if "normalTexture" in mat:
                    assert 0 <= mat["normalTexture"]["index"] < texture_count
                    assert "baseColorTexture" in pbr and "metallicRoughnessTexture" in pbr
                    assert 0 < mat["normalTexture"].get("scale", 1) <= 1
            if final_materials:
                for mat in model["materials"]:
                    if "normalTexture" in mat:
                        ao = mat["occlusionTexture"]
                        assert 0 <= ao["index"] < texture_count and 0 < ao["strength"] <= 1
                        assert model["images"][model["textures"][ao["index"]]["source"]]["name"].endswith("micro cavity AO")
                assert sum("occlusionTexture" in m for m in model["materials"]) == {"guardian": 4, "witch": 8, "dragon": 8}[kind]
            for view in model["bufferViews"]:
                assert view.get("byteOffset", 0) % 4 == 0
                assert view.get("byteOffset", 0) + view["byteLength"] <= binary_length
            assert len(nodes) == (240 if sculpted else 118 if guardian_ornate else 110 if guardian_sculpted else {"guardian": 88, "witch": 106, "dragon": 226}[kind])
            if guardian_sculpted:
                assert model["meshes"][nodes[names["HeadStone"]]["mesh"]]["name"] == "Guardian carved cranium"
                assert model["meshes"][nodes[names["Shield"]]["mesh"]]["name"] == "Guardian shield pointed frame"
                for side in "LR":
                    for k in range(2):
                        assert parents[names[f"{side} shoulder overlapping {k}"]] == names[f"RDJ_{side}UpperArm"]
                    for k in range(3):
                        assert parents[names[f"{side} layered chest stone {k}"]] == names["RDJ_Torso"]
                for k in range(4):
                    assert parents[names[f"Shield rune branch {k}"]] == names["RDJ_RForearm"]
                if guardian_ornate:
                    assert model["meshes"][nodes[names["HammerHead"]]["mesh"]]["name"] == "Guardian carved hammer head"
                    for side in "LR":
                        for j in range(2):
                            assert parents[names[f"{side} hammer rune {j}"]] == names["HammerWeapon"]
                    for j in range(4):
                        assert parents[names[f"Shield bronze fillet {j}"]] == names["RDJ_RForearm"]
                triangles = sum(model["accessors"][p["attributes"]["POSITION"]]["count"]//3 for n in nodes if "mesh" in n for p in model["meshes"][n["mesh"]]["primitives"])
                assert triangles < 30000
            print(f"{kind}: refined 256px PBR maps, unchanged node budget")
        if kind == "dragon":
            for mat in model["materials"]:
                normal = mat.get("normalTexture")
                if normal:
                    assert 0 <= normal["index"] < texture_count
            assert sum("normalTexture" in mat for mat in model["materials"]) == (8 if refined else 5)
            # Mobile geometry budget counts each instance, not just unique meshes.
            triangles = sum(
                model["accessors"][primitive["attributes"]["POSITION"]]["count"] // 3
                for node in nodes if "mesh" in node
                for primitive in model["meshes"][node["mesh"]]["primitives"]
            )
            assert triangles < 180_000, triangles
            assert len(nodes) == (240 if sculpted else 226)
            if sculpted:
                if model["asset"].get("extras",{}).get("dragonAnatomicalProfiles"):
                    for name in ["Ribcage"]+[leg+part for leg in ("FL","FR","HL","HR") for part in ("Muscle","Shin","Foot")]:
                        node=nodes[names[name]]
                        mesh=model["meshes"][node["mesh"]]
                        assert mesh["name"]==name+" anatomical profile"
                        assert node["scale"]==[1,1,1] and node["translation"]==[0,0,0]
                        p=mesh["primitives"][0]
                        pa=model["accessors"][p["attributes"]["POSITION"]]
                        assert pa["count"]>=16*6*4
                        assert model["accessors"][p["attributes"]["NORMAL"]]["count"]==pa["count"]
                for name in ("Skull", "Muzzle", "Jawbone", "Chest"):
                    assert model["meshes"][nodes[names[name]]["mesh"]]["name"] in ("Angular skull", "Tapered upper jaw", "Armored lower jaw", "Armored chest")
                for side in (-1, 1):
                    for k in range(3):
                        for prefix in ("Chest armor", "Chest ember"):
                            assert parents[names[f"{prefix} {side} {k}"]] == names["RDJ_Body"]
                for i in (14,15,16,17):
                    assert model["meshes"][i]["name"].startswith("Scalloped wing membrane")
                    if model["asset"].get("extras",{}).get("dragonFoldingWings"):
                        p=model["meshes"][i]["primitives"][0]
                        a=model["accessors"][p["attributes"]["POSITION"]]
                        assert a["min"][2]<-.90 and a["max"][0]>.05
                        assert a["count"]>=1500
                        if i in (15,17):assert a["min"][1]<-1.40
                        else:assert a["min"][1]<=-1.03
                if model["asset"].get("extras",{}).get("dragonFoldingWings"):
                    for side in "LR":
                        for section in ("Inner","Outer"):
                            for k in range(4):
                                node=nodes[names[side+section+" wing spar"+str(k)]]
                                x,y,z=node["translation"]
                                assert abs(node["scale"][1]-2*math.hypot(y,z))<1e-6
            print(f"dragon: {triangles} instanced triangles, normal maps and mobile budget validated")
        print(f"{kind}: PBR texture payloads, UV counts and PNG checksums validated")
    print(f"{kind}: {len(nodes)} nodes, hierarchy and grips validated")

"""Guardian art pass: sculpt cosmetic geometry without modifying rig or weapon grip."""
import base64, json, math, struct

def sculpt_guardian(encoded):
    raw=base64.b64decode(encoded)
    magic,version,total,size,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    model=json.loads(raw[20:20+size])
    length,bin_tag=struct.unpack_from("<2I",raw,20+size)
    assert bin_tag==0x004e4942 and length==len(raw)-28-size
    binary=bytearray(raw[28+size:])
    nodes=model["nodes"]
    names={n["name"]:i for i,n in enumerate(nodes)}
    assert len(nodes)==88
    protected={n["name"]:json.dumps(n,sort_keys=True) for n in nodes
               if "Hammer" in n["name"] or "hammer" in n["name"] or n["name"] in ("LFist","RDJ_LHand")}
    rig={n["name"]:({k:v for k,v in n.items() if k!="children"},list(n.get("children",[])))
         for n in nodes if n["name"].startswith("RDJ_")}

    def attr(values,dim,position=False):
        assert all(math.isfinite(v) for v in values)
        while len(binary)%4: binary.append(0)
        payload=struct.pack("<"+"f"*len(values),*values)
        view=len(model["bufferViews"])
        model["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(payload),"target":34962})
        binary.extend(payload)
        a={"bufferView":view,"componentType":5126,"count":len(values)//dim,"type":"VEC3" if dim==3 else "VEC2"}
        if position:
            a["min"]=[min(values[i::dim]) for i in range(dim)]
            a["max"]=[max(values[i::dim]) for i in range(dim)]
        model["accessors"].append(a)
        return len(model["accessors"])-1

    def make(name,material,faces):
        pos,nor,uv=[],[],[]
        for tri,tex in faces:
            a,b,c=tri
            u=[b[i]-a[i] for i in range(3)];v=[c[i]-a[i] for i in range(3)]
            n=(u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0])
            length=math.sqrt(sum(t*t for t in n))
            if length<1e-10: continue
            for p,t in zip(tri,tex):
                pos.extend(p);nor.extend(i/length for i in n);uv.extend(t)
        assert pos
        m={"name":name,"primitives":[{"material":material,"attributes":{"POSITION":attr(pos,3,True),"NORMAL":attr(nor,3),"TEXCOORD_0":attr(uv,2)}}]}
        model["meshes"].append(m)
        return len(model["meshes"])-1

    def poly(name,material,contour,depths=(-.5,-.25,.22,.5),scales=(.65,1,.95,.70),ridge=.0):
        # Contour is CCW in XY. Beveled cross sections and a raised central ridge.
        assert sum(a[0]*b[1]-b[0]*a[1] for a,b in zip(contour,contour[1:]+contour[:1]))>0
        count=len(contour)
        rings=[[(x*s,y*s,z) for x,y in contour] for z,s in zip(depths,scales)]
        faces=[]
        def tri(a,b,c):
            # Dominant-plane projection avoids collapsed UVs on the bevel.
            u=[b[i]-a[i] for i in range(3)];v=[c[i]-a[i] for i in range(3)]
            n=[abs(u[1]*v[2]-u[2]*v[1]),abs(u[2]*v[0]-u[0]*v[2]),abs(u[0]*v[1]-u[1]*v[0])]
            axis=max(range(3),key=lambda i:n[i])
            axes=[i for i in range(3) if i!=axis]
            faces.append(((a,b,c),[(p[axes[0]]+.5,p[axes[1]]+.5) for p in (a,b,c)]))
        for lo,hi in zip(rings,rings[1:]):
            for i in range(count):
                j=(i+1)%count
                tri(lo[i],lo[j],hi[j]);tri(lo[i],hi[j],hi[i])
        for i in range(count):
            j=(i+1)%count
            tri((0,0,depths[0]),rings[0][j],rings[0][i])
            tri((0,0,depths[-1]+ridge),rings[-1][i],rings[-1][j])
        return make(name,material,faces)

    # The head is a broad cranium with a tapering jaw, not a box or helmet visor.
    head=[(0,-.5),(.26,-.46),(.40,-.22),(.48,.09),(.43,.31),(.25,.46),(0,.5),(-.25,.46),(-.43,.31),(-.48,.09),(-.40,-.22),(-.26,-.46)]
    chest=[(0,-.5),(.30,-.38),(.45,-.12),(.50,.23),(.34,.43),(0,.48),(-.34,.43),(-.50,.23),(-.45,-.12),(-.30,-.38)]
    slab=[(0,-.50),(.36,-.35),(.50,-.05),(.39,.33),(.09,.49),(-.28,.42),(-.48,.12),(-.43,-.29)]
    shoulder=[(-.30,-.43),(.20,-.50),(.48,-.20),(.50,.10),(.28,.36),(0,.49),(-.32,.36),(-.50,.07)]
    shield=[(0,-.50),(.24,-.32),(.42,-.05),(.48,.25),(.30,.44),(0,.50),(-.30,.44),(-.48,.25),(-.42,-.05),(-.24,-.32)]
    diamond=[(0,-.5),(.42,0),(0,.5),(-.42,0)]
    head_mesh=poly("Guardian carved cranium",1,head,scales=(.72,1,.97,.78),ridge=.10)
    chest_mesh=poly("Guardian tapered torso",1,chest,scales=(.78,1,.95,.70),ridge=.04)
    stone=poly("Guardian fractured armor slab",1,slab,ridge=.12)
    dark=poly("Guardian slate overlapping slab",0,slab,ridge=.09)
    paul=poly("Guardian curved stone pauldron",1,shoulder,ridge=.12)
    frame=poly("Guardian shield pointed frame",3,shield,ridge=.06)
    inset=poly("Guardian shield sculpted stone",1,shield,ridge=.13)
    setting=poly("Guardian diamond setting",3,diamond,ridge=.06)
    crystal=poly("Guardian luminous diamond",4,diamond,ridge=.24)
    socket=poly("Guardian eye socket",2,diamond,ridge=0)
    def change(name,**kwargs):
        nodes[names[name]].update(kwargs)
    def add(name,parent,mesh,t,s,angle=0):
        assert name not in names
        n={"name":name,"mesh":mesh,"translation":t,"scale":s}
        if angle:n["rotation"]=[0,0,math.sin(angle/2),math.cos(angle/2)]
        names[name]=len(nodes)
        nodes[names[parent]].setdefault("children",[]).append(len(nodes))
        nodes.append(n)

    change("HeadStone",mesh=head_mesh,scale=[.43,.47,.40])
    change("Jaw",mesh=dark,translation=[0,-.025,.045],scale=[.32,.18,.32])
    change("Brow",mesh=dark,translation=[0,.185,.155],scale=[.27,.055,.11])
    change("Nose ridge",mesh=stone,translation=[0,.083,.225],scale=[.073,.16,.095])
    change("Central forehead crest",mesh=stone,scale=[.085,.145,.055])
    change("Chest",mesh=chest_mesh,scale=[.98,.70,.63])
    change("Waist",mesh=dark,scale=[.58,.30,.48])
    change("Breastplate",mesh=chest_mesh,scale=[.76,.55,.15])
    change("Core",mesh=crystal,scale=[.145,.23,.075])
    change("Chest core setting",mesh=setting,scale=[.22,.30,.05])
    change("Shield",mesh=frame,scale=[.60,.78,.16])
    change("ShieldFace",mesh=inset,scale=[.51,.68,.13])
    change("ShieldRune",mesh=crystal,translation=[0,-.13,.398],scale=[.105,.21,.037])
    change("Shield crown band",mesh=dark,scale=[.27,.039,.028])
    change("Shield lower band",mesh=dark,scale=[.15,.033,.025])
    for side,sign in (("L",-1),("R",1)):
        change("Eye"+str(sign),mesh=crystal,translation=[sign*.096,.122,.221],scale=[.086,.033,.027],rotation=[0,0,math.sin(sign*.12),math.cos(sign*.12)])
        add(side+" carved eye recess","RDJ_Head",socket,[sign*.096,.122,.202],[.13,.074,.065],sign*.24)
        change(side+" brow armor",mesh=dark,translation=[sign*.10,.165,.221],scale=[.19,.052,.069])
        change(side+" cheek stone",mesh=stone,translation=[sign*.143,.038,.175],scale=[.13,.17,.13])
        add(side+" temple stone","RDJ_Head",stone,[sign*.158,.235,.123],[.13,.13,.16],sign*.18)
        change(side+"Pauldron",mesh=paul,scale=[.51,.35,.51])
        change(side+" shoulder metal face",mesh=frame,translation=[sign*.070,-.005,.226],scale=[.32,.14,.055])
        change(side+" shoulder bronze trim",mesh=dark,scale=[.26,.027,.018])
        for k in range(2):
            add(side+" shoulder overlapping "+str(k),"RDJ_"+side+"UpperArm",paul,[sign*(.072+.027*k),-.09-.075*k,.145],[.40-.045*k,.19,.24],sign*.18)
        change(side+"Bicep",mesh=dark,scale=[.30,.40,.31])
        change(side+"Gauntlet",mesh=stone,scale=[.35,.39,.37])
        change(side+" bracer plate",mesh=dark,scale=[.23,.26,.075])
        change(side+"UpperStone",mesh=stone,scale=[.37,.53,.39])
        change(side+"Knee",mesh=stone,scale=[.37,.25,.40])
        change(side+"LowerStone",mesh=stone,scale=[.32,.49,.36])
        change(side+" shin armor",mesh=stone,scale=[.24,.33,.075])
        change(side+" shin engraving",mesh=crystal,scale=[.043,.145,.025])
        change(side+"Boot",mesh=stone,scale=[.38,.17,.53])
        for k in range(3):
            y=.48-.15*k
            add(side+" layered chest stone "+str(k),"RDJ_Torso",stone,[sign*(.23-.023*k),y,.294],[.39-.045*k,.18,.105],-sign*.38)
        add(side+" hip armor","RDJ_Torso",dark,[sign*.245,-.045,.15],[.24,.22,.18],sign*.13)
        add(side+" shield edge stone","RDJ_RForearm",dark,[sign*.16,-.14,.37],[.13,.43,.065],sign*.14)
    # A line-shaped diamond rune is physically raised on the shield surface.
    # All strokes follow the forearm and are narrower than the stone border.
    for k,(x,y,angle) in enumerate(((0,.043,0),(-.053,-.025,-.62),(.053,-.025,.62),(0,-.249,0))):
        add("Shield rune branch "+str(k),"RDJ_RForearm",crystal,[x,y,.414],[.026,.105,.016],angle)
    model["materials"][4]["pbrMetallicRoughness"]["baseColorFactor"]=[.075,.40,1,1]
    model["materials"][4]["emissiveFactor"]=[.055,.32,1]
    for name,before in protected.items():
        assert json.dumps(nodes[names[name]],sort_keys=True)==before,name
    # Change cosmetic weapon surfaces only after verifying the complete original assembly.
    # Keep all original translations, rotations, grip nodes, shaft and attack socket.
    hammer_contour=[(-.5,-.25),(-.32,-.5),(.32,-.5),(.5,-.25),(.5,.25),(.32,.5),(-.32,.5),(-.5,.25)]
    hammer_stone=poly("Guardian carved hammer head",1,hammer_contour,scales=(.76,1,1,.8),ridge=.06)
    change("HammerHead",mesh=hammer_stone)
    change("HammerInlay",mesh=crystal,scale=[.095,.16,.055])
    change("Hammer front engraving",mesh=setting,scale=[.19,.22,.022])
    for sign,side in ((-1,"L"),(1,"R")):
        change(side+" hammer endplate",mesh=frame)
        for j in range(2):
            add(side+" hammer rune "+str(j),"HammerWeapon",crystal,[sign*(.11+.048*j),.56,.172],[.024,.085-.015*j,.018],sign*.36)
    for j,(x,y,angle) in enumerate(((-.185,.055,-.16),(.185,.055,.16),(-.12,-.33,-.43),(.12,-.33,.43))):
        add("Shield bronze fillet "+str(j),"RDJ_RForearm",setting,[x,y,.396],[.036,.19,.024],angle)
    for name,(before,children) in rig.items():
        n=nodes[names[name]]
        assert {k:v for k,v in n.items() if k!="children"}==before
        assert n.get("children",[])[:len(children)]==children
    assert len(nodes)==118 and len(rig)==14
    triangles=sum(model["accessors"][p["attributes"]["POSITION"]]["count"]//3 for n in nodes if "mesh" in n for p in model["meshes"][n["mesh"]]["primitives"])
    assert triangles<30000
    model["asset"].setdefault("extras",{})["guardianSculptPass"]=2
    model["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(model,separators=(",",":")).encode()
    js+=b" "*((-len(js))%4)
    result=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bin_tag)+binary
    print(f"guardian sculpt: {len(nodes)} nodes, {len(rig)} unchanged rig joints, {triangles} triangles; original weapon and grip intact")
    return base64.b64encode(result).decode()+"\n"

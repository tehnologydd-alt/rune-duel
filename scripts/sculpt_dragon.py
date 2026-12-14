"""Dragon silhouette pass. Operates on generated GLB only; all rig nodes stay intact."""
import base64
import json
import math
import struct


def sculpt_dragon(encoded):
    raw=base64.b64decode(encoded)
    magic,version,total,size,tag=struct.unpack_from("<5I",raw)
    assert (magic,version,total,tag)==(0x46546c67,2,len(raw),0x4e4f534a)
    model=json.loads(raw[20:20+size])
    length,bin_tag=struct.unpack_from("<2I",raw,20+size)
    assert bin_tag==0x004e4942 and length==len(raw)-28-size
    binary=bytearray(raw[28+size:])
    nodes=model["nodes"]
    names={n["name"]:i for i,n in enumerate(nodes)}
    rig={n["name"]:json.dumps(n,sort_keys=True) for n in nodes if n["name"].startswith("RDJ_")}
    # Snapshot original joint children separately: adding cosmetic children is allowed.
    joints={name:({k:v for k,v in nodes[names[name]].items() if k!="children"},list(nodes[names[name]].get("children",[]))) for name in rig}

    def attribute(values,dim,position=False):
        while len(binary)%4: binary.append(0)
        payload=struct.pack("<"+"f"*len(values),*values)
        view=len(model["bufferViews"])
        model["bufferViews"].append({"buffer":0,"byteOffset":len(binary),"byteLength":len(payload),"target":34962})
        binary.extend(payload)
        acc={"bufferView":view,"componentType":5126,"count":len(values)//dim,"type":"VEC3" if dim==3 else "VEC2"}
        if position:
            acc["min"]=[min(values[i::dim]) for i in range(dim)]
            acc["max"]=[max(values[i::dim]) for i in range(dim)]
        model["accessors"].append(acc)
        return len(model["accessors"])-1

    def mesh(name,material,triangles,replace=None,center=None):
        pos,norm,uv=[],[],[]
        for points,tex in triangles:
            a,b,c=points
            u=[b[i]-a[i] for i in range(3)]
            v=[c[i]-a[i] for i in range(3)]
            n=[u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]]
            l=math.sqrt(sum(x*x for x in n))
            if l<1e-9: continue
            if center is not None and sum(n[i]*((a[i]+b[i]+c[i])/3-center[i]) for i in range(3))<0:
                points=[a,c,b];tex=[tex[0],tex[2],tex[1]];n=[-x for x in n]
            for p,t in zip(points,tex):
                pos.extend(p);norm.extend(x/l for x in n);uv.extend(t)
        assert pos and all(math.isfinite(x) for x in pos+norm+uv)
        value={"name":name,"primitives":[{"material":material,"attributes":{"POSITION":attribute(pos,3,True),"NORMAL":attribute(norm,3),"TEXCOORD_0":attribute(uv,2)}}]}
        if replace is None:
            model["meshes"].append(value);return len(model["meshes"])-1
        model["meshes"][replace]=value
        return replace

    # Angular cross-sections, with a central crest and beveled flanks.
    def armored(name,material,rings):
        profile=[(0,1),(.72,.72),(1,0),(.72,-.75),(0,-1),(-.72,-.75),(-1,0),(-.72,.72)]
        rows=[[(x*rx,y*ry+cy,z) for x,y in profile] for z,rx,ry,cy in rings]
        tris=[]
        for k in range(len(rows)-1):
            for i in range(8):
                q=(i+1)%8
                a,b,c,d=rows[k][i],rows[k][q],rows[k+1][q],rows[k+1][i]
                t0,t1=i/8,(i+1)/8
                v0,v1=k/(len(rows)-1),(k+1)/(len(rows)-1)
                tris.extend([([a,b,c],[(t0,v0),(t1,v0),(t1,v1)]),([a,c,d],[(t0,v0),(t1,v1),(t0,v1)])])
        for k in (0,len(rows)-1):
            row=rows[k];mid=(0,rings[k][3],rings[k][0])
            for i in range(8):
                q=(i+1)%8
                tris.append(([mid,row[i],row[q]],[(.5,.5),((profile[i][0]+1)/2,(profile[i][1]+1)/2),((profile[q][0]+1)/2,(profile[q][1]+1)/2)]))
        return mesh(name,material,tris,center=(0,0,(rings[0][0]+rings[-1][0])/2))

    skull=armored("Angular skull",1,[(-.5,.16,.24,0),(-.30,.43,.43,0),(.03,.50,.48,.01),(.33,.35,.35,-.02),(.5,.22,.24,-.08)])
    muzzle=armored("Tapered upper jaw",1,[(-.5,.46,.40,0),(-.15,.49,.45,0),(.22,.37,.39,-.06),(.5,.24,.25,-.13)])
    jaw=armored("Armored lower jaw",0,[(-.5,.41,.41,0),(-.1,.48,.5,0),(.26,.35,.39,.04),(.5,.22,.28,.1)])
    plate=armored("Beveled scute",9,[(-.5,.14,.17,0),(-.2,.46,.44,0),(.15,.50,.47,0),(.5,.10,.14,0)])
    chest=armored("Armored chest",1,[(-.5,.38,.35,0),(-.18,.49,.50,0),(.25,.50,.46,.02),(.5,.33,.31,0)])
    glow=armored("Ember fissure",7,[(-.5,.2,.2,0),(-.1,.5,.5,0),(.5,.16,.16,0)])

    def change(name,**kwargs):
        nodes[names[name]].update(kwargs)
    def add(name,parent,mesh_index,t,s,angle=0):
        assert name not in names
        node={"name":name,"mesh":mesh_index,"translation":t,"scale":s}
        if angle: node["rotation"]=[0,0,math.sin(angle/2),math.cos(angle/2)]
        names[name]=len(nodes)
        nodes[names[parent]].setdefault("children",[]).append(len(nodes))
        nodes.append(node)

    change("Skull",mesh=skull,scale=[.57,.45,.60])
    change("Muzzle",mesh=muzzle,scale=[.42,.25,.44])
    change("Jawbone",mesh=jaw,scale=[.39,.14,.44])
    change("Chest",mesh=chest,scale=[1.02,.84,.70])
    change("Ribcage",scale=[1.02,.81,1.74])
    for side in (-1,1):
        change(f"Brow{side}",mesh=plate,translation=[side*.17,.135,.19],scale=[.25,.10,.26],rotation=[0,0,math.sin(side*.23),math.cos(side*.23)])
        change(f"Eye brow ridge {side}",mesh=plate,translation=[side*.17,.17,.19],scale=[.23,.065,.21])
        change(f"Glowing eye{side}",scale=[.076,.042,.075],translation=[side*.216,.078,.235])
        change(f"Eye pupil {side}",scale=[.012,.034,.012],translation=[side*.216,.078,.272])
        change(f"Crown horn{side}",translation=[side*.18,.16,-.13],scale=[1.10,1.60,1.10],
               rotation=[-.24,0,-side*.21,math.sqrt(1-.24**2-.21**2)])
        for k in range(3):
            change(f"Cheek armored scute {side} {k}",mesh=plate,scale=[.13,.09,.15])
        for k in range(4):
            change(f"Muzzle scute {side} {k}",mesh=plate,scale=[.074,.044,.09])
        # Smaller secondary crown horns are deliberately part of the head bone.
        add(f"Secondary crown {side}","RDJ_Head",10,[side*.25,.11,-.10],[.72,.92,.72],-side*.65)
        # Layered chest armor and visible central ember seams.
        for k in range(3):
            y=.22-k*.18
            add(f"Chest armor {side} {k}","RDJ_Body",plate,[side*(.18-.025*k),y,.90-.014*k],[.34-.035*k,.19,.15],side*.35)
            add(f"Chest ember {side} {k}","RDJ_Body",glow,[side*(.071-.012*k),y-.055,.988-.014*k],[.16,.022,.025],-side*.42)
        leg="FL" if side<0 else "FR"
        change(leg+"Muscle",scale=[.40,.51,.44])
        change(leg+"Shoulder scale",mesh=plate,scale=[.47,.31,.46])
        change(leg+"Shin",scale=[.25,.47,.29])
        for k in range(3):
            change(leg+" shin scute "+str(k),mesh=plate,scale=[.19,.11,.085])
    # Connected anatomical silhouettes: smooth elliptical sections with
    # real volume, rather than stacked ellipsoids. All lengths are in the
    # existing bone's local coordinates, preserving joint pivots.
    def profile_mesh(name,material,rings,axis="y",segments=16):
        pos,norm,uv=[],[],[]
        def orient(p):
            return p if axis=="y" else (p[0],-p[2],p[1])
        def unit(p):
            l=math.sqrt(sum(x*x for x in p))
            return tuple(x/max(l,1e-9) for x in p)
        lo,hi=rings[0][0],rings[-1][0]
        def vertex(i,j):
            y,rx,rz,cz=rings[i]
            a=2*math.pi*j/segments
            c,s=math.cos(a),math.sin(a)
            before,after=rings[max(0,i-1)],rings[min(len(rings)-1,i+1)]
            dy=after[0]-before[0]
            dx=(after[1]-before[1])/dy
            dz=(after[2]-before[2])/dy
            dc=(after[3]-before[3])/dy
            n=unit((c/rx,-dx*c*c/rx-dz*s*s/rz-dc*s/rz,s/rz))
            return orient((rx*c,y,cz+rz*s)),orient(n),(j/segments,(hi-y)/(hi-lo))
        def tri(*verts):
            for p,n,t in verts:
                pos.extend(p);norm.extend(n);uv.extend(t)
        for i in range(len(rings)-1):
            for j in range(segments):
                a,b,c,d=vertex(i,j),vertex(i+1,j),vertex(i+1,j+1),vertex(i,j+1)
                tri(a,b,c);tri(a,c,d)
        for i,sign in ((0,-1),(len(rings)-1,1)):
            y,rx,rz,cz=rings[i]
            center=orient((0,y,cz));n=orient((0,sign,0))
            for j in range(segments):
                a,_,_=vertex(i,j);b,_,_=vertex(i,j+1)
                tri((center,n,(.5,.5)),(a,n,(0,0)),(b,n,(1,0))) if sign<0 else tri((center,n,(.5,.5)),(b,n,(1,0)),(a,n,(0,0)))
        assert all(math.isfinite(x) for x in pos+norm+uv)
        model["meshes"].append({"name":name,"primitives":[{"material":material,"attributes":{
            "POSITION":attribute(pos,3,True),"NORMAL":attribute(norm,3),"TEXCOORD_0":attribute(uv,2)}}]})
        return len(model["meshes"])-1
    def fit(name,rings,material=1,axis="y"):
        change(name,mesh=profile_mesh(name+" anatomical profile",material,rings,axis),
               translation=[0,0,0],scale=[1,1,1])
    # Barrel chest and tapered flanks, with the existing chest armor over it.
    fit("Ribcage",[(-.76,.27,.24,.02),(-.60,.39,.33,.02),(-.32,.44,.38,.01),
        (.08,.49,.39,-.01),(.42,.49,.36,-.025),(.64,.38,.31,-.02),(.80,.23,.20,0)],1,"z")
    for leg in ("FL","FR","HL","HR"):
        front=leg.startswith("F")
        # Upper segment reaches into the shoulder and overlaps the elbow.
        fit(leg+"Muscle",[(-.53,.10,.11,0),(-.45,.135,.14,0),(-.31,.145,.16,.005),
             (-.16,.175 if front else .205,.19 if front else .23,.012),
             (.015,.19 if front else .22,.205 if front else .24,.015),(.10,.12,.14,.01)])
        fit(leg+"Shin",[(-.50,.081,.10,.012),(-.44,.10,.12,.01),(-.30,.11,.125,0),
             (-.13,.12,.13,-.005),(.015,.132,.14,0),(.067,.10,.105,0)])
        fit(leg+"Foot",[(-.115,.14,.19,.105),(-.105,.18,.22,.105),(-.060,.183,.215,.10),
             (.02,.14,.16,.057),(.073,.095,.10,.025)],0)
        change(leg+"Hock",scale=[.245,.245,.24])
        change(leg+"Shoulder scale",scale=[.38,.24,.36])
        for k in range(3):
            change(leg+" shin scute "+str(k),translation=[0,-.08-.13*k,.114],scale=[.17,.095,.068])
    model["asset"].setdefault("extras",{})["dragonAnatomicalProfiles"]=1

    # Larger rounded, cambered wing panels. The inner and outer panels share
    # an identical .92-unit straight hinge edge, allowing the outer panel
    # to fold around that edge without tearing the membrane.
    for index in (14,15,16,17):
        inner=index in (14,16)
        tips=[(0,-1.04,0),(0,-1.04,-.92),(0,-.59,-1.10),(0,-.16,-.85)] if inner else [
            (0,-1.42,-.06),(0,-1.22,-.55),(0,-.68,-.99),(0,0,-.92)]
        prefix=("L" if index<16 else "R")+("Inner" if inner else "Outer")
        # Refit the four existing spars to the new outline, including the
        # thicker main leading edge. No new rig nodes or changed joint pivots.
        for k,(_,y,z) in enumerate(tips):
            length=math.hypot(y,z)
            angle=math.atan2(z,y)
            diameter=(.15 if inner else .115) if k==0 else (.062 if inner else .052)
            change(prefix+" wing spar"+str(k),translation=[0,y*.5,z*.5],
                   scale=[diameter,length,diameter],rotation=[math.sin(angle/2),0,0,math.cos(angle/2)])
        tris=[]
        N=14
        for panel,(a,b) in enumerate(zip(tips,tips[1:])):
            def point(i,j):
                u,v=i/N,j/N
                f=u+v
                if f==0:return (0,0,0)
                t=v/f
                hinge=inner and panel==0
                # Rounded leading contour and shallow organic scallops.
                # The shared hinge stays exactly straight; radial edges
                # stay coincident with the spars.
                curve=0 if hinge else (.105 if not inner and panel==0 else -.075)*math.sin(math.pi*t)
                y=(a[1]*(1-t)+b[1]*t)*f*(1+curve*f)
                z=(a[2]*(1-t)+b[2]*t)*f*(1+curve*f)
                x=(0 if hinge else .105)*math.sin(math.pi*t)*math.sin(math.pi*f)
                return (x,y,z)
            # Keep the same non-indexed mesh contract for artwork baking.
            for i in range(N):
                for j in range(N-i):
                    for ids in [((i,j),(i+1,j),(i,j+1))]+([((i+1,j),(i+1,j+1),(i,j+1))] if i+j<N-1 else []):
                        pts=[point(*ij) for ij in ids]
                        tris.append((pts,[((p[2]+1.2)/1.2,(p[1]+1.5)/1.5) for p in pts]))
        mesh("Scalloped wing membrane "+str(index),3,tris,replace=index)
    model["asset"].setdefault("extras",{})["dragonFoldingWings"]=1
    # Keep existing maps; retint only dragon materials to a volcanic palette.
    colors={"Deep scales":[.24,.075,.075,1],"Crimson scales":[.47,.15,.16,1],"Belly plates":[.62,.23,.19,1],
            "Wing membrane":[.58,.12,.15,1],"Wing veins":[.28,.08,.085,1],"Ridge":[.34,.11,.12,1],
            "Horn":[.59,.43,.34,1],"Claw":[.76,.65,.53,1]}
    for m in model["materials"]:
        if m["name"] in colors: m["pbrMetallicRoughness"]["baseColorFactor"]=colors[m["name"]]
    for name,(before,children) in joints.items():
        actual=nodes[names[name]]
        assert {k:v for k,v in actual.items() if k!="children"}==before
        assert actual.get("children",[])[:len(children)]==children
    assert len(nodes)==240 and len(joints)==25
    triangles=sum(model["accessors"][p["attributes"]["POSITION"]]["count"]//3 for n in nodes if "mesh" in n for p in model["meshes"][n["mesh"]]["primitives"])
    assert triangles<180000,triangles
    model["asset"].setdefault("extras",{})["dragonSculptPass"]=1
    model["buffers"][0]["byteLength"]=len(binary)
    js=json.dumps(model,separators=(",",":")).encode()
    js+=b" "*((-len(js))%4)
    result=struct.pack("<5I",magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack("<2I",len(binary),bin_tag)+binary
    print(f"dragon sculpt: {len(nodes)} nodes, {len(joints)} unchanged rig joints, {triangles} rendered triangles")
    return base64.b64encode(result).decode()+"\n"

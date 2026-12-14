"""Retarget the approved AI dragon; preserve geometry and textures, correct front skin and animation."""
import copy, json, math, struct
from pathlib import Path

I=(0.,0.,0.,1.)
TAU=2*math.pi
WALK=9.6
ADVANCE=.144
LEGS=('LF','RH','RF','LH')
def add(a,b):return tuple(x+y for x,y in zip(a,b))
def sub(a,b):return tuple(x-y for x,y in zip(a,b))
def mul(a,k):return tuple(x*k for x in a)
def dot(a,b):return sum(x*y for x,y in zip(a,b))
def norm(a):return math.sqrt(dot(a,a))
def unit(a):return mul(a,1/max(norm(a),1e-12))
def cross(a,b):return (a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0])
def inv(q):return (-q[0],-q[1],-q[2],q[3])
def qm(a,b):
    v=add(add(mul(a[:3],b[3]),mul(b[:3],a[3])),cross(a[:3],b[:3]))
    return (*v,a[3]*b[3]-dot(a[:3],b[:3]))
def rot(q,v):return qm(qm(q,(*v,0)),inv(q))[:3]
def axis(a,d):
    h=math.radians(d)/2
    return (*mul(a,math.sin(h)),math.cos(h))
def euler(x=0,y=0,z=0):return qm(qm(axis((0,0,1),z),axis((0,1,0),y)),axis((1,0,0),x))
def between(a,b):
    a,b=unit(a),unit(b); d=dot(a,b)
    if d<-.99999:return (*unit(cross(a,(1,0,0) if abs(a[0])<.8 else (0,1,0))),0.)
    return unit((*cross(a,b),1+d))
def ease(t):
    t=max(0.,min(1.,t));return t*t*t*(10+t*(-15+6*t))
def ramp(u,a,b):return ease((u-a)/(b-a))
def env(u,a,b,c,d):return ramp(u,a,b)*(1-ramp(u,c,d))
def lerp(a,b,t):return add(a,mul(sub(b,a),t))

def heavy_dragon(data):
    magic,version,total,n,tag=struct.unpack_from('<5I',data)
    assert (magic,version,total,tag)==(0x46546c67,2,len(data),0x4e4f534a)
    m=json.loads(data[20:20+n]); size,bt=struct.unpack_from('<2I',data,20+n)
    assert bt==0x004e4942 and 28+n+size==len(data)
    old=bytes(data[28+n:]); binary=bytearray(old)
    nodes=m['nodes']; ids={v['name']:i for i,v in enumerate(nodes)}
    joints=[nodes[i]['name'] for i in m['skins'][0]['joints']]
    assert len(joints)==31 and all(nodes[ids[k]].get('rotation',list(I))==list(I) for k in joints)
    par={nodes[c]['name']:n['name'] for n in nodes for c in n.get('children',[])}
    rest={k:tuple(nodes[i].get('translation',(0,0,0))) for k,i in ids.items()}
    # Correct measured shoulder/elbow/wrist pivots on both front legs.
    for k,sign,zs in (('LF',-1,(.075,.085,.143)),('RF',1,(.090,.099,.171))):
        shoulder=(sign*.086,.143,zs[0]);elbow=(sign*.110,.079,zs[1]);paw=(sign*.112,.027,zs[2])
        for name,local in ((k+'Upper',sub(shoulder,(0,.175,.06))),
                           (k+'Lower',sub(elbow,shoulder)),(k+'Paw',sub(paw,elbow))):
            rest[name]=local;nodes[ids[name]]['translation']=list(local)
    m['materials'][0]['doubleSided']=True
    m['materials'][0]['pbrMetallicRoughness']['metallicFactor']=.55
    stable=copy.deepcopy([m[k] for k in ('nodes','images','textures')])
    def fk(q,root):
        p={'AnimationRoot':root}; r={'AnimationRoot':I}
        for k in joints:
            parent=par[k];p[k]=add(p[parent],rot(r[parent],rest[k]));r[k]=qm(r[parent],q.get(k,I))
        return p,r
    base,_=fk({},(0,0,0)); tip=(.11270561,-.01820429,-.0655257)
    def walk_root(u):return (0.,0.,ADVANCE*max(0.,min(1.,u)))
    def walk_foot(k,u):
        # Four deliberate strides, with at most one paw lifted at a time.
        # The root and each paw move exactly the same total distance.
        slot=LEGS.index(k)/16
        displacement=0.;lift=0.
        for stride in range(4):
            start=stride/4+slot
            phase=max(0.,min(1.,(u-start)/.054))
            displacement+=ADVANCE/4*ease(phase)
            lift+=.014*math.sin(math.pi*phase)**2
        return add(base[k+'Paw'],(0.,lift,displacement))
    def ik(q,root,k,target):
        p,r=fk(q,root); upper=k+'Upper'; lower=k+'Lower'; paw=k+'Paw'; parent=par[upper]
        hip=p[upper]; pr=r[parent]; goal=rot(inv(pr),sub(target,hip)); d=norm(goal)
        a,b=rest[lower],rest[paw]; la,lb=norm(a),norm(b)
        d=max(abs(la-lb)+.0002,min(la+lb-.0002,d)); direction=unit(goal)
        along=(la*la-lb*lb+d*d)/(2*d); h=math.sqrt(max(0,la*la-along*along))
        # Follow the measured neutral joint plane; do not force the elbow
        # toward an unrelated global axis or twist it at every step.
        hint=sub(a,mul(direction,dot(a,direction)))
        if norm(hint)<1e-5:hint=cross(direction,(1,0,0))
        knee=add(mul(direction,along),mul(unit(hint),h))
        q[upper]=between(a,knee)
        q[lower]=between(b,rot(inv(q[upper]),sub(mul(direction,d),knee)))
        q[paw]=inv(qm(pr,qm(q[upper],q[lower])))
    def tail(q,root,u,active):
        # One deliberate lift and strike, separated by a long resting phase.
        v=u
        lift=env(v,.25,.47,.55,.68)*active
        desired=.009+.095*lift
        for i in range(1,6):
            phase=TAU*u-(i-1)*.22
            q['Tail'+str(i)]=euler(0,(2+i*.6)*math.sin(phase)*lift,0)
        def setpitch(deg):
            for i in range(1,6):
                phase=TAU*u-(i-1)*.22
                q['Tail'+str(i)]=euler(deg*(.75+.08*i),(2+i*.6)*math.sin(phase)*lift,0)
            p,r=fk(q,root);return add(p['Tail5'],rot(r['Tail5'],tip))[1]
        lo,hi=-14.,24.
        for _ in range(16):
            mid=(lo+hi)*.5
            if setpitch(mid)<desired:lo=mid
            else:hi=mid
        setpitch((lo+hi)*.5)
    def pose(name,u):
        q={k:I for k in joints}; root=(0.,0.,0.); targets={k:base[k+'Paw'] for k in LEGS}
        if name=='idle':
            # All four feet stay planted. No rocking or flapping at rest.
            q['NeckBase']=euler(x=.8*math.sin(TAU*u*2)**2)
            tail(q,root,u,1.)
        elif name=='walk':
            _,_,z=walk_root(u)
            # Only a brief, small compression after each actual footfall.
            weight=0.
            for i in range(16):
                landing=i/16+.054
                weight=max(weight,env(u,landing-.004,landing+.002,landing+.006,landing+.008))
            root=(0.,-.003*weight,z)
            targets={k:walk_foot(k,u) for k in LEGS}
            tail(q,root,u,0.)
        elif name in ('attack','cast'):
            step=env(u,0,.21,.69,1); fire=env(u,.12,.26,.59,.84)
            root=(0,-.012*step,.080*step)
            q['Chest']=euler(x=3*fire);q['NeckBase']=euler(x=8*fire);q['NeckTop']=euler(x=11*fire);q['Head']=euler(x=7*fire);q['Jaw']=euler(x=26*fire)
            for k,delay in [('LF',0),('RF',.07),('LH',.09),('RH',.14)]:
                move=env(u,delay,.22+delay,.65+delay*.35,1)
                up=.014*math.sin(math.pi*max(0,min(1,(u-delay)/.22)))**2 if delay<u<.22+delay else 0
                targets[k]=add(targets[k],(0,up,.081*move))
        elif name=='hit':
            recoil=env(u,0,.30,.63,1); root=(0,-.015*recoil,-.095*recoil)
            q['Body']=euler(x=-4*recoil);q['Head']=euler(x=-13*recoil);q['NeckTop']=euler(x=-7*recoil)
            for k,delay in [('RH',0),('LH',.07),('RF',.16),('LF',.22)]:
                move=env(u,delay,.40+delay*.4,.67,1)
                up=.014*env(u,delay,.15+delay,.19+delay,.38+delay)
                targets[k]=add(targets[k],(0,up,-.096*move))
            # Recoil must not drive the long tail through the arena floor.
            tail(q,root,u,0.)
        elif name=='guard':
            g=env(u,0,.22,.76,1);root=(0,-.008*g,0)
            q['Head']=euler(x=5*g);q['NeckBase']=euler(x=3*g)
            for side,sgn in [('L',-1),('R',1)]:
                q[side+'Wing']=euler(y=-sgn*14*g,z=sgn*25*g)
                q[side+'WingForearm']=euler(y=-sgn*7*g,z=-sgn*7*g)
                q[side+'WingTip']=euler(z=sgn*4*g);q[side+'WingMembrane']=q[side+'WingTip']
        for k in LEGS:ik(q,root,k,targets[k])
        if name=='walk':
            p,_=fk(q,root)
            assert max(norm(sub(p[k+'Paw'],targets[k])) for k in LEGS)<.012, (u,{k:norm(sub(p[k+'Paw'],targets[k])) for k in LEGS})
        return q,root
    def attr(values,dim):
        binary.extend(b'\0'*((-len(binary))%4));raw=struct.pack('<'+'f'*len(values),*values)
        vi=len(m['bufferViews']);m['bufferViews'].append({'buffer':0,'byteOffset':len(binary),'byteLength':len(raw)});binary.extend(raw)
        a={'bufferView':vi,'componentType':5126,'count':len(values)//dim,'type':{1:'SCALAR',3:'VEC3',4:'VEC4'}[dim]}
        if dim==1:a.update(min=[min(values)],max=[max(values)])
        m['accessors'].append(a);return len(m['accessors'])-1
    # Preserve the rest mesh while rebinding the corrected joint locations.
    bind=[]
    for k in joints:
        x,y,z=base[k];bind.extend((1,0,0,0,0,1,0,0,0,0,1,0,-x,-y,-z,1))
    binary.extend(b'\0'*((-len(binary))%4));raw=struct.pack('<'+'f'*len(bind),*bind)
    vi=len(m['bufferViews']);m['bufferViews'].append({'buffer':0,'byteOffset':len(binary),'byteLength':len(raw)});binary.extend(raw)
    m['accessors'].append({'bufferView':vi,'componentType':5126,'count':len(joints),'type':'MAT4'})
    m['skins'][0]['inverseBindMatrices']=len(m['accessors'])-1
    prim=m['meshes'][0]['primitives'][0];attrs=prim['attributes']
    def read(key,fmt):
        a=m['accessors'][attrs[key]];v=m['bufferViews'][a['bufferView']]
        off=v.get('byteOffset',0)+a.get('byteOffset',0);step=struct.calcsize(fmt)
        return list(struct.iter_unpack(fmt,binary[off:off+a['count']*step]))
    pos=read('POSITION','<3f');ji=read('JOINTS_0','<4H');we=read('WEIGHTS_0','<4f')
    new_j=[];new_w=[];changed=0
    chains=[[joints.index(k+part) for part in ('Upper','Lower','Paw')] for k in ('LF','RF')]
    for p,js,ws in zip(pos,ji,we):
        values={}
        for k,w in zip(js,ws):values[k]=values.get(k,0)+w
        for chain in chains:
            total=sum(values.get(k,0) for k in chain)
            if total<.01:continue
            y=p[1];upper=ease((y-.058)/.045);paw=1-ease((y-.023)/.029);lower=max(0,1-upper-paw)
            for k,w in zip(chain,(upper,lower,paw)):values[k]=.2*values.get(k,0)+.8*total*w
            changed+=1
        top=sorted(values.items(),key=lambda kv:-kv[1])[:4];top += [(0,0.)]*(4-len(top));total=sum(w for _,w in top)
        new_j.extend(k for k,_ in top);new_w.extend(w/total for _,w in top)
    assert changed>1000
    def write_skin(key,values,fmt,ctype):
        binary.extend(b'\0'*((-len(binary))%4));raw=struct.pack('<'+fmt*len(values),*values)
        vi=len(m['bufferViews']);m['bufferViews'].append({'buffer':0,'byteOffset':len(binary),'byteLength':len(raw),'target':34962});binary.extend(raw)
        m['accessors'].append({'bufferView':vi,'componentType':ctype,'count':len(values)//4,'type':'VEC4'})
        attrs[key]=len(m['accessors'])-1
    write_skin('JOINTS_0',new_j,'H',5123);write_skin('WEIGHTS_0',new_w,'f',5126)
    durations={'idle':10.,'walk':WALK,'attack':2.2,'cast':2.2,'guard':2.2,'hit':1.1}
    for i,anim in enumerate(m['animations']):
        name=anim['name']
        if name not in durations:continue
        dur=durations[name]; steps=round(dur*30); samples=[pose(name,k/steps) for k in range(steps+1)]
        time=attr([dur*k/steps for k in range(steps+1)],1); samplers=[];channels=[]
        def track(node,path,values,dim):
            samplers.append({'input':time,'output':attr([x for v in values for x in v],dim),'interpolation':'LINEAR'})
            channels.append({'sampler':len(samplers)-1,'target':{'node':ids[node],'path':path}})
        for k in joints:
            values=[q[k] for q,_ in samples]
            for a in range(1,len(values)):
                if dot(values[a-1],values[a])<0:values[a]=mul(values[a],-1)
            assert all(abs(norm(q)-1)<1e-5 for q in values)
            track(k,'rotation',values,4)
        # Android applies the monotonic approach in world space, once.
        # Avoid counting that displacement twice in the skinned asset.
        track('AnimationRoot','translation',[(r[0],r[1],0.) if name=='walk' else r for _,r in samples],3)
        m['animations'][i]={'name':name,'samplers':samplers,'channels':channels}
        if name=='walk':
            first,last=samples[0],samples[-1]
            assert abs(last[1][2]-first[1][2]-ADVANCE)<1e-8
            assert all(abs(dot(first[0][k],last[0][k]))>.9999 for k in joints)
        if name=='idle':
            heights=[]
            for q,r in samples:
                p,rotations=fk(q,r);heights.append(add(p['Tail5'],rot(rotations['Tail5'],tip))[1])
            assert min(heights)<.018 and max(heights)>.085,(min(heights),max(heights))
    assert stable==[m[k] for k in ('nodes','images','textures')]
    assert binary[:len(old)]==old
    m['asset'].setdefault('extras',{})['heavyDragonMotion']=3
    binary.extend(b'\0'*((-len(binary))%4));m['buffers'][0]['byteLength']=len(binary)
    js=json.dumps(m,separators=(',',':')).encode();js+=b' '*((-len(js))%4)
    print('Heavy dragon v3: planted idle, one finite approach, no side sway')
    return struct.pack('<5I',magic,version,28+len(js)+len(binary),len(js),tag)+js+struct.pack('<2I',len(binary),bt)+binary

if __name__=='__main__':
    import sys
    Path(sys.argv[2]).write_bytes(heavy_dragon(Path(sys.argv[1]).read_bytes()))

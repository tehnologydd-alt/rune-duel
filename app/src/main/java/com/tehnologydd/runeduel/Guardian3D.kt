package com.tehnologydd.runeduel

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.*
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.*
import com.tehnologydd.runeduel.domain.EnemyKind
import java.nio.ByteBuffer
import kotlin.math.*

internal data class GuardianFrame3(val pose:GuardianPose3,val origin:V3,val focal:Float,val width:Float,val height:Float,val modelHeight:Float=GuardianGait.HEIGHT,val magicCharge:Float=0f,val alive:Boolean=true,val animationAttack:Float=0f,val animationGuard:Float=0f,val animationHit:Float=0f,val dragonAction:String?=null,val dragonPhase:Float=0f){
    fun project(v:V3):Offset{
        val point=origin+pose.world(v)
        val z=(-point.z).coerceAtLeast(.05f)
        return Offset(width*.5f+focal*point.x/z,height*.5f-focal*point.y/z)
    }
    val feet get()=project(V3(0f,0f,0f))
    // Project a local point vertically onto the arena floor before perspective.
    fun ground(local:V3):Offset=project(V3(local.x,-pose.travel.y,local.z))
    fun groundScale(local:V3):Float=(focal/(-(origin+pose.world(V3(local.x,-pose.travel.y,local.z))).z).coerceAtLeast(.05f))
    val rigHeight get()=(feet.y-project(V3(0f,modelHeight,0f)).y).coerceAtLeast(1f)
    val anchors get()=RigAnchors(project(pose.cast),project(pose.impact),project(pose.ward))
    fun rootMatrix():FloatArray=Bone3(origin+pose.travel,heading=pose.yaw).matrix()
    companion object {
        const val FOV=40.0
        fun create(w:Float,h:Float,time:Float,attack:Float,guard:Float,hit:Float,dead:Boolean,kind:EnemyKind=EnemyKind.GUARDIAN,windup:Float=0f,magicCharge:Float=0f):GuardianFrame3{
            val focal=h*.5f/tan((FOV*.5*PI/180).toFloat())
            val feet=ArenaPerspective.enemyFeet(w,h,kind)
            val desired=ArenaPerspective.enemyHeight(w,h,kind).coerceAtLeast(1f)
            val modelHeight=when(kind){EnemyKind.WITCH->WitchFlight.HEIGHT;EnemyKind.DRAGON->DragonGait.HEIGHT;EnemyKind.GUARDIAN->GuardianGait.HEIGHT}
            val distance=if(kind==EnemyKind.DRAGON){
                val bounds=ArenaPerspective.dragonBounds(w,h)
                max(focal*modelHeight/bounds.height.coerceAtLeast(1f),focal*DragonGait.OPEN_WING_WIDTH/(min(bounds.width,w*.90f).coerceAtLeast(1f)))+1.18f
            }else focal*modelHeight/desired
            val origin=V3(if(kind==EnemyKind.DRAGON)0f else (feet.x-w*.5f)*distance/focal,(h*.5f-feet.y)*distance/focal,-distance)
            val pose=when(kind){EnemyKind.WITCH->WitchFlight.sample(time,attack,guard,hit,dead);EnemyKind.DRAGON->DragonGait.sample(time,attack,guard,hit,dead);EnemyKind.GUARDIAN->GuardianGait.sample(time,attack,guard,hit,dead,windup)}
            return GuardianFrame3(pose,origin,focal,w,h,modelHeight,if(dead)0f else magicCharge.coerceIn(0f,1f),!dead,attack,guard,hit)
        }
    }
}
internal val LocalGuardian3D=compositionLocalOf{false}

@Composable
internal fun Guardian3DLayer(modifier:Modifier,kind:EnemyKind,frame:(Float,Float)->GuardianFrame3,onDragonFrame:(DragonRenderSample?)->Unit={},onReady:(Boolean)->Unit){
    val currentFrame by rememberUpdatedState(frame)
    val currentReady by rememberUpdatedState(onReady)
    val currentDragonFrame by rememberUpdatedState(onDragonFrame)
    key(kind){AndroidView(modifier=modifier,factory={context->
        GuardianTexture(context,kind,{w,h->currentFrame(w,h)},{currentReady(it)},{currentDragonFrame(it)})
    },onReset=null,onRelease={it.release()})}
}

/** Filament runs only while attached to a window. TextureView allows the
 * ordinary Compose arena below and 2D magical effects above to stay intact. */
private class GuardianTexture(context:Context,private val kind:EnemyKind,private val frame:(Float,Float)->GuardianFrame3,private val ready:(Boolean)->Unit,private val onDragonFrame:(DragonRenderSample?)->Unit):
    TextureView(context),Choreographer.FrameCallback,UiHelper.RendererCallback {
    private var engine:Engine?=null
    private var renderer:Renderer?=null
    private var scene:Scene?=null
    private var renderView:com.google.android.filament.View?=null
    private var camera:Camera?=null
    private var cameraEntity=0
    private var light=0
    private var fill=0
    private var rim=0
    private var magicLight=0
    private var lightOrigin:V3?=null
    private var lightHeight=0f
    private var material:UbershaderProvider?=null
    private var loader:AssetLoader?=null
    private var resources:ResourceLoader?=null
    private var asset:FilamentAsset?=null
    private var chain:SwapChain?=null
    private var helper:UiHelper?=null
    private val joints=linkedMapOf<String,Int>()
    private var riggedAnimation:RiggedEnemyAnimation?=null
    private var dragonContacts:DragonContactSampler?=null
    private var running=false
    private var announced=false
    private var failed=false

    init {isOpaque=false;isClickable=false;isFocusable=false}
    override fun onAttachedToWindow(){
        super.onAttachedToWindow()
        if(failed)return
        try{
            if(engine==null)initialize()
            running=true
            Choreographer.getInstance().postFrameCallback(this)
        }catch(t:Throwable){fail(t)}
    }
    private fun initialize(){
        Filament.init();Gltfio.init()
        val e=Engine.create()
        engine=e
        renderer=e.createRenderer().apply{
            clearOptions=Renderer.ClearOptions().apply{clear=true;discard=true;clearColor=floatArrayOf(0f,0f,0f,0f)}
        }
        val s=e.createScene();scene=s
        cameraEntity=EntityManager.get().create()
        val c=e.createCamera(cameraEntity).apply{
            lookAt(0.0,0.0,0.0,0.0,0.0,-1.0,0.0,1.0,0.0)
            setExposure(16f,1f/125f,100f)
        };camera=c
        renderView=e.createView().apply{
            this.scene=s;this.camera=c
            blendMode=com.google.android.filament.View.BlendMode.TRANSLUCENT
            antiAliasing=com.google.android.filament.View.AntiAliasing.FXAA
            // Only the key light casts a shadow map; the fill and rim stay cheap.
            setShadowingEnabled(true)
        }
        fun directional(x:Float,y:Float,z:Float,intensity:Float,r:Float,g:Float,b:Float):Int{
            val entity=EntityManager.get().create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL).direction(x,y,z).intensity(intensity).color(r,g,b).castShadows(true).build(e,entity)
            s.addEntity(entity);return entity
        }
        // One directional key; local fill and rim remain effective even on
        // Filament configurations that evaluate only the dominant directional light.
        light=directional(-.65f,-.85f,-.40f,62000f,1f,.89f,.75f)
        fun point(r:Float,g:Float,b:Float):Int{
            val entity=EntityManager.get().create()
            LightManager.Builder(LightManager.Type.POINT)
                .position(0f,0f,0f).intensity(0f).falloff(1f)
                .color(r,g,b).castShadows(false).build(e,entity)
            s.addEntity(entity);return entity
        }
        fill=point(.78f,.85f,1f)
        rim=point(.53f,.77f,1f)
        // A single local emitter follows the existing animated cast socket.
        magicLight=when(kind){
            EnemyKind.DRAGON->point(1f,.30f,.075f)
            EnemyKind.GUARDIAN->point(.20f,.55f,1f)
            EnemyKind.WITCH->point(.32f,.67f,1f)
        }
        val provider=UbershaderProvider(e);material=provider
        val al=AssetLoader(e,provider,EntityManager.get());loader=al
        val rl=ResourceLoader(e,true);resources=rl
        val modelPath="models/"+kind.name.lowercase()+"_prototype.glb.b64"
        val riggedPath="models/"+kind.name.lowercase()+"_rigged.glb"
        // The original procedural prototype remains the fallback until both
        // the imported GLB and its embedded clips are installed.
        val imported=if(kind==EnemyKind.GUARDIAN)null else runCatching{
            context.assets.open(riggedPath).use{it.readBytes()}
        }.getOrNull()
        val data=imported?:context.assets.open(modelPath).bufferedReader().use{Base64.decode(it.readText(),Base64.DEFAULT)}
        val buffer=ByteBuffer.allocateDirect(data.size).apply{put(data);flip()}
        val model=al.createAsset(buffer)?:error("Invalid guardian GLB")
        asset=model
        rl.loadResources(model)
        if(imported!=null){
            riggedAnimation=RiggedEnemyAnimation(model.instance.animator,kind)
            if(kind==EnemyKind.DRAGON)dragonContacts=DragonContactSampler(model,e.transformManager)
        }
        model.releaseSourceData()
        s.addEntities(model.entities)
        val rm=e.renderableManager
        for(entity in model.entities){
            val instance=rm.getInstance(entity)
            if(instance!=0){
                rm.setCastShadows(instance,true)
                rm.setReceiveShadows(instance,true)
            }
        }
        val tm=e.transformManager
        if(riggedAnimation==null){
        val names=when(kind){
            EnemyKind.DRAGON->DragonGait.jointNames
            EnemyKind.WITCH->WitchFlight.jointNames
            EnemyKind.GUARDIAN->GuardianGait.jointNames
        }
        for(name in names){
            val nodeName=SpatialHierarchy.nodeName(name)
            val entity=model.getFirstEntityByName(nodeName)
            require(entity!=0){"Missing bone: $nodeName"}
            joints[name]=tm.getInstance(entity).also{require(it!=0){"Missing transform: $nodeName"}}
        }
        for((child,parent) in SpatialHierarchy.parents(kind)){
            val expected=model.getFirstEntityByName(SpatialHierarchy.nodeName(parent))
            require(tm.getParent(joints.getValue(child))==expected){"Invalid parent: $child -> $parent"}
        }
        }
        val ui=UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper=ui
        ui.setOpaque(false);ui.renderCallback=this;ui.attachTo(this)
    }
    // Anchor lights in arena coordinates, not to animated bones. Rescale only
    // when the projection changes so the dragon and smaller enemies share a rig.
    private fun updateArenaLights(e:Engine,state:GuardianFrame3){
        val h=state.modelHeight.coerceAtLeast(.1f)
        val o=state.origin
        if(lightOrigin==o&&lightHeight==h)return
        val lm=e.lightManager
        fun place(entity:Int,x:Float,y:Float,z:Float,lumens:Float){
            val instance=lm.getInstance(entity)
            if(instance==0)return
            lm.setPosition(instance,o.x+x*h,o.y+y*h,o.z+z*h)
            lm.setFalloff(instance,3f*h)
            lm.setIntensity(instance,lumens*h*h)
        }
        // Camera faces -Z: fill is in front, rim behind the character.
        if(kind==EnemyKind.GUARDIAN)place(fill,-.24f,.46f,.90f,310000f)
        else if(kind==EnemyKind.WITCH)place(fill,-.22f,.58f,.92f,280000f)
        else place(fill,-.30f,.58f,.95f,265000f)
        place(rim,.65f,.98f,-.65f,150000f)
        lightOrigin=o;lightHeight=h
    }
    private fun updateMagicLight(e:Engine,state:GuardianFrame3,dragon:V3?=null){
        val lm=e.lightManager
        val instance=lm.getInstance(magicLight)
        if(instance==0)return
        val h=state.modelHeight.coerceAtLeast(.1f)
        val at=dragon?:state.origin+state.pose.world(state.pose.cast)
        // Small offset toward the mage avoids a light completely inside the mesh.
        lm.setPosition(instance,at.x,at.y,at.z+.09f*h)
        lm.setFalloff(instance,.9f*h)
        val idle=if(state.alive&&kind!=EnemyKind.DRAGON)150f else 0f
        lm.setIntensity(instance,(idle+state.magicCharge*4200f)*h*h)
    }
    override fun doFrame(frameTimeNanos:Long){
        if(!running)return
        try{
            val e=engine
            val swap=chain
            val r=renderer
            val v=renderView
            val model=asset
            if(e!=null&&swap!=null&&r!=null&&v!=null&&model!=null&&helper?.isReadyToRender==true&&width>0&&height>0){
                val sourceState=frame(width.toFloat(),height.toFloat())
                val state=if(dragonContacts!=null){
                    // Conservative envelope measured on animated mesh: .56 x .56.
                    // Preserve a 5% margin on each side even during approach.
                    val modelScale=min(sourceState.modelHeight/.41815084f,DragonGait.WIDTH/1.0298096f)
                    val distance=max(-sourceState.origin.z,modelScale*(.56f+sourceState.focal*.56f/(sourceState.width*.45f)))
                    val ratio=distance/(-sourceState.origin.z).coerceAtLeast(.1f)
                    sourceState.copy(origin=V3(0f,sourceState.origin.y*ratio,-distance))
                }else sourceState
                updateArenaLights(e,state)
                if(dragonContacts==null)updateMagicLight(e,state)
                val tm=e.transformManager
                val imported=riggedAnimation
                if(imported!=null){
                    // Root motion remains under the arena controller; the
                    // imported GLB drives local skin deformation.
                    val matrix=if(kind==EnemyKind.DRAGON)Bone3(state.origin,heading=0f).matrix() else state.rootMatrix()
                    val scale=if(kind==EnemyKind.DRAGON)
                        min(state.modelHeight/.41815084f,DragonGait.WIDTH/1.0298096f)
                    else state.modelHeight/.5896726f
                    for(i in 0..11)matrix[i]*=scale
                    imported.update(state,frameTimeNanos)
                    if(kind==EnemyKind.DRAGON)matrix[14]+=imported.dragonAdvance*scale
                    tm.setTransform(tm.getInstance(model.root),matrix)
                    dragonContacts?.let{contacts->
                        val sample=contacts.sample(state,imported.clip,imported.normalizedTime,frameTimeNanos)
                        updateMagicLight(e,state,sample.mouthWorld)
                        onDragonFrame(sample)
                    }
                }else{
                    val transforms=SpatialHierarchy.transforms(kind,state.pose)
                    tm.openLocalTransformTransaction()
                    try{
                        tm.setTransform(tm.getInstance(model.root),state.rootMatrix())
                        transforms.forEach{(name,transform)->tm.setTransform(joints.getValue(name),transform)}
                    }finally{tm.commitLocalTransformTransaction()}
                }
                if(r.beginFrame(swap,frameTimeNanos)){
                    r.render(v);r.endFrame()
                    if(!announced){announced=true;ready(true)}
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }catch(t:Throwable){fail(t)}
    }
    override fun onNativeWindowChanged(surface:Surface){
        val e=engine?:return
        chain?.let{e.destroySwapChain(it)}
        chain=e.createSwapChain(surface,helper?.swapChainFlags?:SwapChainFlags.CONFIG_TRANSPARENT)
    }
    override fun onDetachedFromSurface(){
        val e=engine?:return
        chain?.let{e.destroySwapChain(it)}
        chain=null;e.flushAndWait()
    }
    override fun onResized(width:Int,height:Int){
        if(width<1||height<1)return
        renderView?.viewport=Viewport(0,0,width,height)
        camera?.setProjection(GuardianFrame3.FOV,width.toDouble()/height,.05,100.0,Camera.Fov.VERTICAL)
    }
    override fun onDetachedFromWindow(){
        release();super.onDetachedFromWindow()
    }
    private fun fail(t:Throwable){
        Log.e("RuneDuel3D","Enemy rendering failed; retaining 2D fallback",t)
        failed=true;release()
    }
    fun release(){
        running=false
        Choreographer.getInstance().removeFrameCallback(this)
        if(announced){announced=false;ready(false)}
        val e=engine?:return
        runCatching{helper?.detach()};helper=null
        runCatching{chain?.let{e.destroySwapChain(it)}};chain=null
        riggedAnimation=null
        if(dragonContacts!=null)onDragonFrame(null)
        dragonContacts=null
        runCatching{asset?.let{scene?.removeEntities(it.entities);loader?.destroyAsset(it)}};asset=null
        runCatching{resources?.destroy()};resources=null
        runCatching{loader?.destroy()};loader=null
        runCatching{material?.destroyMaterials();material?.destroy()};material=null
        runCatching{renderView?.let{e.destroyView(it)}};renderView=null
        runCatching{renderer?.let{e.destroyRenderer(it)}};renderer=null
        runCatching{scene?.let{e.destroyScene(it)}};scene=null
        for(entity in listOf(light,fill,rim,magicLight)){if(entity!=0)runCatching{e.destroyEntity(entity);EntityManager.get().destroy(entity)}}
        light=0;fill=0;rim=0;magicLight=0;lightOrigin=null;lightHeight=0f
        if(cameraEntity!=0)runCatching{e.destroyCameraComponent(cameraEntity);EntityManager.get().destroy(cameraEntity)}
        cameraEntity=0;camera=null;joints.clear()
        runCatching{e.destroy()};engine=null
    }
}

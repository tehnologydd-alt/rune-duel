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

internal data class GuardianFrame3(val pose:GuardianPose3,val origin:V3,val focal:Float,val width:Float,val height:Float,val modelHeight:Float=GuardianGait.HEIGHT){
    fun project(v:V3):Offset{
        val point=origin+pose.world(v)
        val z=(-point.z).coerceAtLeast(.05f)
        return Offset(width*.5f+focal*point.x/z,height*.5f-focal*point.y/z)
    }
    val feet get()=project(V3(0f,0f,0f))
    val rigHeight get()=(feet.y-project(V3(0f,modelHeight,0f)).y).coerceAtLeast(1f)
    val anchors get()=RigAnchors(project(pose.cast),project(pose.impact),project(pose.ward))
    fun rootMatrix():FloatArray=Bone3(origin+pose.travel,heading=pose.yaw).matrix()
    companion object {
        const val FOV=40.0
        fun create(w:Float,h:Float,time:Float,attack:Float,guard:Float,hit:Float,dead:Boolean,kind:EnemyKind=EnemyKind.GUARDIAN,windup:Float=0f):GuardianFrame3{
            val focal=h*.5f/tan((FOV*.5*PI/180).toFloat())
            val feet=ArenaPerspective.enemyFeet(w,h,kind)
            val desired=ArenaPerspective.enemyHeight(w,h,kind).coerceAtLeast(1f)
            val modelHeight=when(kind){EnemyKind.WITCH->WitchFlight.HEIGHT;EnemyKind.DRAGON->DragonGait.HEIGHT;EnemyKind.GUARDIAN->GuardianGait.HEIGHT}
            val distance=if(kind==EnemyKind.DRAGON){
                val bounds=ArenaPerspective.dragonBounds(w,h)
                max(focal*modelHeight/bounds.height.coerceAtLeast(1f),focal*DragonGait.WIDTH/bounds.width.coerceAtLeast(1f))+.45f
            }else focal*modelHeight/desired
            val origin=V3((feet.x-w*.5f)*distance/focal,(h*.5f-feet.y)*distance/focal,-distance)
            val pose=when(kind){EnemyKind.WITCH->WitchFlight.sample(time,attack,guard,hit,dead);EnemyKind.DRAGON->DragonGait.sample(time,attack,guard,hit,dead);EnemyKind.GUARDIAN->GuardianGait.sample(time,attack,guard,hit,dead,windup)}
            return GuardianFrame3(pose,origin,focal,w,h,modelHeight)
        }
    }
}
internal val LocalGuardian3D=compositionLocalOf{false}

@Composable
internal fun Guardian3DLayer(modifier:Modifier,kind:EnemyKind,frame:(Float,Float)->GuardianFrame3,onReady:(Boolean)->Unit){
    val currentFrame by rememberUpdatedState(frame)
    val currentReady by rememberUpdatedState(onReady)
    key(kind){AndroidView(modifier=modifier,factory={context->
        GuardianTexture(context,kind,{w,h->currentFrame(w,h)},{currentReady(it)})
    },onReset=null,onRelease={it.release()})}
}

/** Filament runs only while attached to a window. TextureView allows the
 * ordinary Compose arena below and 2D magical effects above to stay intact. */
private class GuardianTexture(context:Context,private val kind:EnemyKind,private val frame:(Float,Float)->GuardianFrame3,private val ready:(Boolean)->Unit):
    TextureView(context),Choreographer.FrameCallback,UiHelper.RendererCallback {
    private var engine:Engine?=null
    private var renderer:Renderer?=null
    private var scene:Scene?=null
    private var renderView:com.google.android.filament.View?=null
    private var camera:Camera?=null
    private var cameraEntity=0
    private var light=0
    private var fill=0
    private var material:UbershaderProvider?=null
    private var loader:AssetLoader?=null
    private var resources:ResourceLoader?=null
    private var asset:FilamentAsset?=null
    private var chain:SwapChain?=null
    private var helper:UiHelper?=null
    private val joints=linkedMapOf<String,Int>()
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
            setShadowingEnabled(false)
        }
        fun directional(x:Float,y:Float,z:Float,intensity:Float,r:Float,g:Float,b:Float):Int{
            val entity=EntityManager.get().create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL).direction(x,y,z).intensity(intensity).color(r,g,b).castShadows(false).build(e,entity)
            s.addEntity(entity);return entity
        }
        light=directional(-.4f,-.7f,-.6f,85000f,1f,.87f,.69f)
        fill=directional(.5f,-.3f,-.5f,42000f,.56f,.76f,1f)
        val provider=UbershaderProvider(e);material=provider
        val al=AssetLoader(e,provider,EntityManager.get());loader=al
        val rl=ResourceLoader(e,true);resources=rl
        val modelPath="models/"+kind.name.lowercase()+"_prototype.glb.b64"
        val data=context.assets.open(modelPath).bufferedReader().use{Base64.decode(it.readText(),Base64.DEFAULT)}
        val buffer=ByteBuffer.allocateDirect(data.size).apply{put(data);flip()}
        val model=al.createAsset(buffer)?:error("Invalid guardian GLB")
        asset=model
        rl.loadResources(model);model.releaseSourceData()
        s.addEntities(model.entities)
        val tm=e.transformManager
        val names=when(kind){
            EnemyKind.DRAGON->DragonGait.jointNames
            EnemyKind.WITCH->WitchFlight.jointNames
            EnemyKind.GUARDIAN->listOf("Torso","Head","LThigh","LShin","LFoot","RThigh","RShin","RFoot","LUpperArm","LForearm","RUpperArm","RForearm")
        }
        for(name in names){
            val nodeName=if(name=="Head"&&kind!=EnemyKind.DRAGON)"NeckHeadJoint" else name
            val entity=model.getFirstEntityByName(nodeName)
            require(entity!=0){"Missing bone: $nodeName"}
            joints[name]=tm.getInstance(entity)
        }
        val ui=UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper=ui
        ui.setOpaque(false);ui.renderCallback=this;ui.attachTo(this)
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
                val state=frame(width.toFloat(),height.toFloat())
                val tm=e.transformManager
                tm.setTransform(tm.getInstance(model.root),state.rootMatrix())
                state.pose.bones.forEach{(name,bone)->
                    joints[name]?.let{joint->
                        val transform=if(name=="Head"&&kind!=EnemyKind.DRAGON){
                            val parent=state.pose.bones.getValue("Torso")
                            val socket=if(kind==EnemyKind.GUARDIAN)GuardianGait.HEAD_SOCKET else WitchFlight.HEAD_SOCKET
                            bone.attachedMatrix(parent,socket)
                        }else bone.matrix()
                        tm.setTransform(joint,transform)
                    }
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
        runCatching{asset?.let{scene?.removeEntities(it.entities);loader?.destroyAsset(it)}};asset=null
        runCatching{resources?.destroy()};resources=null
        runCatching{loader?.destroy()};loader=null
        runCatching{material?.destroyMaterials();material?.destroy()};material=null
        runCatching{renderView?.let{e.destroyView(it)}};renderView=null
        runCatching{renderer?.let{e.destroyRenderer(it)}};renderer=null
        runCatching{scene?.let{e.destroyScene(it)}};scene=null
        for(entity in listOf(light,fill)){if(entity!=0)runCatching{e.destroyEntity(entity);EntityManager.get().destroy(entity)}}
        light=0;fill=0
        if(cameraEntity!=0)runCatching{e.destroyCameraComponent(cameraEntity);EntityManager.get().destroy(cameraEntity)}
        cameraEntity=0;camera=null;joints.clear()
        runCatching{e.destroy()};engine=null
    }
}

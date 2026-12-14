package com.tehnologydd.runeduel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import com.google.android.filament.TransformManager
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.*

internal data class DragonDust(val center:Offset,val unit:Float,val age:Float,val heavy:Boolean,val seed:Int)
internal data class DragonFoot(val point:Offset,val unit:Float,val lift:Float)
internal data class DragonRenderSample(val anchors:RigAnchors,val mouthWorld:V3,val groundCenter:Offset,val feet:List<DragonFoot>,val dust:List<DragonDust>)

/** Sample real animated joints in world space, not the former procedural mesh. */
internal class DragonContactSampler(asset:FilamentAsset,private val tm:TransformManager){
    private val paws=listOf("LFPaw","RHPaw","RFPaw","LHPaw")
    private val instances=(paws+listOf("Tail5","Head","Chest","Body","AnimationRoot")).associateWith{
        val entity=asset.getFirstEntityByName(it)
        require(entity!=0){"Missing animated dragon joint "+it}
        tm.getInstance(entity).also{instance->require(instance!=0)}
    }
    private data class Burst(val point:V3,val time:Long,val heavy:Boolean,val seed:Int)
    private val bursts=ArrayList<Burst>()
    private var previousClip=""
    private var previousPhase=0f
    private var seed=0
    private val matrix=FloatArray(16)
    private fun world(name:String,x:Float=0f,y:Float=0f,z:Float=0f):V3{
        tm.getWorldTransform(instances.getValue(name),matrix)
        return V3(matrix[0]*x+matrix[4]*y+matrix[8]*z+matrix[12],
            matrix[1]*x+matrix[5]*y+matrix[9]*z+matrix[13],
            matrix[2]*x+matrix[6]*y+matrix[10]*z+matrix[14])
    }
    fun sample(state:GuardianFrame3,clip:String,phase:Float,now:Long):DragonRenderSample{
        fun project(p:V3):Offset{
            val z=(-p.z).coerceAtLeast(.05f)
            return Offset(state.width*.5f+state.focal*p.x/z,state.height*.5f-state.focal*p.y/z)
        }
        fun ground(p:V3)=V3(p.x,state.origin.y,p.z)
        fun unit(p:V3)=state.focal/(-p.z).coerceAtLeast(.05f)
        fun emit(name:String,heavy:Boolean=false){
            val pos=if(heavy)world("Tail5",.11270561f,-.01820429f,-.0655257f) else world(name)
            bursts.add(Burst(ground(pos),now,heavy,seed++))
        }
        fun crossed(mark:Float):Boolean{
            if(previousClip!=clip)return false
            return if(phase>=previousPhase)mark>previousPhase&&mark<=phase
            else clip=="idle"&&(mark>previousPhase||mark<=phase)
        }
        if(clip=="walk"){
            for(i in paws.indices)for(cycle in 0..3){
                val mark=i/16f+cycle*.25f+.054f
                if(crossed(mark))emit(paws[i])
            }
        }else if(clip=="idle"){
            if(crossed(.68f))emit("Tail5",true)
        }else if(clip=="attack"||clip=="cast"){
            for((name,mark) in listOf("LFPaw" to .22f,"RFPaw" to .29f,"LHPaw" to .31f,"RHPaw" to .36f))
                if(crossed(mark))emit(name)
        }else if(clip=="hit"){
            for((name,mark) in listOf("RHPaw" to .38f,"LHPaw" to .45f,"RFPaw" to .54f,"LFPaw" to .60f))
                if(crossed(mark))emit(name)
        }
        previousClip=clip;previousPhase=phase
        bursts.removeAll{now-it.time>1_250_000_000L}
        while(bursts.size>12)bursts.removeAt(0)
        val mouth=world("Head",0f,-.024f,.052f)
        val chest=world("Chest",0f,.025f,.045f)
        val feet=paws.map{name->val p=world(name);val floor=ground(p)
            DragonFoot(project(floor),unit(floor),(p.y-state.origin.y).coerceAtLeast(0f))}
        val center=ground(world("Body"))
        return DragonRenderSample(RigAnchors(project(mouth),project(chest),project(chest)),mouth,project(center),feet,
            bursts.map{DragonDust(project(it.point),unit(it.point),((now-it.time)/1_250_000_000.0).toFloat().coerceIn(0f,1f),it.heavy,it.seed)})
    }
}
internal fun DrawScope.drawDragonGroundContacts(s:DragonRenderSample){
    fun patch(p:Offset,r:Float,opacity:Float){
        val radius=r.coerceAtLeast(1f)
        scale(1f,.32f,pivot=p){
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha=opacity),Color.Transparent),center=p,radius=radius),radius,p)
        }
    }
    val avg=s.feet.map{it.unit}.average().toFloat().coerceAtLeast(1f)
    patch(s.groundCenter,avg*1.1f,.28f)
    for(f in s.feet){
        val fade=(1f-f.lift/.24f).coerceIn(0f,1f)
        patch(f.point,f.unit*.18f,.35f*fade)
    }
}
internal fun DrawScope.drawDragonDust(s:DragonRenderSample)=drawDragonDust(s.dust)

/** Dust for the original articulated model uses its exact planted-foot
 * anchors, not the imported GLB's differently named skeleton. */
internal fun DrawScope.drawLegacyDragonDust(frame:GuardianFrame3,time:Float){
    if(!frame.alive)return
    val bursts=mutableListOf<DragonDust>()
    fun emit(world:V3,age:Float,heavy:Boolean,seed:Int){
        if(age !in 0f..1.25f)return
        val local=(world-frame.pose.travel).yaw(-frame.pose.yaw)
        bursts.add(DragonDust(frame.ground(local),frame.groundScale(local),age/1.25f,heavy,seed))
    }
    for((i,id) in listOf("FL","FR","HL","HR").withIndex()){
        val age=DragonGait.footPhase(time,id)*DragonGait.CYCLE
        val landed=time-age
        if(landed>=0f&&age<=1.25f){
            val at=DragonGait.paw(landed+.001f,id)
            val previous=DragonGait.paw(landed-DragonGait.CYCLE+.001f,id)
            if((at-previous).length()>.01f)emit(at,age,false,(landed*10).toInt()+i)
        }
    }
    val contact=floor(time/DragonGait.TAIL_PERIOD)*DragonGait.TAIL_PERIOD+DragonGait.TAIL_CONTACT*DragonGait.TAIL_PERIOD
    if(time>=contact&&time-contact<=1.25f){
        val pose=DragonGait.sample(contact,0f,0f,0f,false)
        val tip=pose.world(pose.bones.getValue("Tail4").local(V3(0f,-.52f,0f)))
        emit(tip,time-contact,true,contact.toInt())
    }
    drawDragonDust(bursts)
}

private fun DrawScope.drawDragonDust(bursts:List<DragonDust>){
    for(b in bursts){
        val u=b.age;val strength=if(b.heavy)1.65f else 1f
        val r=b.unit*.17f*strength
        val opacity=(1f-u).pow(1.35f)*min(1f,u*18f)
        for(i in 0 until (if(b.heavy)16 else 12)){
            val angle=(i*2.39996f+b.seed*.71f)
            val drift=(.25f+u*1.75f)*r
            val point=b.center+Offset(cos(angle)*drift*(.65f+(i%3)*.18f),
                sin(angle)*drift*.23f-u*r*(.75f+(i%4)*.20f))
            val radius=(r*(.36f+u*.66f)*(1f+(i%3)*.15f)).coerceAtLeast(1f)
            val color=if(i%3==0)Color(0xFFB0A28E) else Color(0xFF887E75)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha=opacity*.41f),color.copy(alpha=opacity*.19f),Color.Transparent),center=point,radius=radius),radius,point)
        }
    }
}

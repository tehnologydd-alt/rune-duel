package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.EnemyKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

/** Exports unskinned glTF node rigs, preserving the actual local animation
 * transforms. Artists can bind new geometry to these nodes or retarget them. */
class RigTemplateExportTest {
    private fun sample(kind:EnemyKind,t:Float,action:SpatialMotion.Action)=when(kind){
        EnemyKind.GUARDIAN->GuardianGait.sample(t,action.attack,action.guard,action.hit,false,action.windup)
        EnemyKind.WITCH->WitchFlight.sample(t,action.attack,action.guard,action.hit,false)
        EnemyKind.DRAGON->DragonGait.sample(t,action.attack,action.guard,action.hit,false)
    }
    private fun nums(a:FloatArray)=a.joinToString(",", "[", "]"){require(it.isFinite());it.toString()}
    private fun quat(m:FloatArray):FloatArray{
        val tr=m[0]+m[5]+m[10]
        val q=if(tr>0f){
            val s=sqrt(tr+1f)*2f
            floatArrayOf((m[6]-m[9])/s,(m[8]-m[2])/s,(m[1]-m[4])/s,s/4f)
        }else if(m[0]>m[5]&&m[0]>m[10]){
            val s=sqrt(1f+m[0]-m[5]-m[10])*2f
            floatArrayOf(s/4f,(m[4]+m[1])/s,(m[8]+m[2])/s,(m[6]-m[9])/s)
        }else if(m[5]>m[10]){
            val s=sqrt(1f+m[5]-m[0]-m[10])*2f
            floatArrayOf((m[4]+m[1])/s,s/4f,(m[9]+m[6])/s,(m[8]-m[2])/s)
        }else{
            val s=sqrt(1f+m[10]-m[0]-m[5])*2f
            floatArrayOf((m[8]+m[2])/s,(m[9]+m[6])/s,s/4f,(m[1]-m[4])/s)
        }
        val norm=sqrt(q.sumOf{(it*it).toDouble()}).toFloat()
        return q.map{it/norm}.toFloatArray()
    }
    private fun translate(m:FloatArray)=floatArrayOf(m[12],m[13],m[14])
    private fun root(p:GuardianPose3)=Bone3(p.travel,heading=p.yaw).matrix()
    private fun export(kind:EnemyKind,file:File){
        val neutral=SpatialMotion.Action(0f,0f,0f,0f)
        val rest=sample(kind,0f,neutral)
        val joints=listOf("Root")+rest.bones.keys
        val parents=SpatialHierarchy.parents(kind)
        fun matrices(p:GuardianPose3)=mapOf("Root" to root(p))+SpatialHierarchy.transforms(kind,p)
        val restMatrices=matrices(rest)
        val nodes=joints.map{name->
            val child=joints.indices.filter{i->joints[i]!="Root"&&(parents[joints[i]]?:"Root")==name}
            val m=restMatrices.getValue(name)
            val label=if(name=="Root")"Root" else SpatialHierarchy.nodeName(name)
            "{\"name\":\"$label\",\"translation\":${nums(translate(m))},\"rotation\":${nums(quat(m))}"+
                (if(child.isEmpty())"" else ",\"children\":${child.joinToString(",", "[", "]")}")+"}"
        }
        val binary=ByteArrayOutputStream()
        val views=mutableListOf<String>()
        val accessors=mutableListOf<String>()
        fun accessor(values:FloatArray,width:Int,time:Boolean=false):Int{
            val bytes=ByteBuffer.allocate(values.size*4).order(ByteOrder.LITTLE_ENDIAN)
            values.forEach{bytes.putFloat(it)}
            val offset=binary.size()
            binary.write(bytes.array())
            val view=views.size
            views.add("{\"buffer\":0,\"byteOffset\":$offset,\"byteLength\":${bytes.capacity()}}")
            val type=when(width){1->"SCALAR";3->"VEC3";else->"VEC4"}
            val bounds=if(time)",\"min\":[${values.first()}],\"max\":[${values.last()}]" else ""
            accessors.add("{\"bufferView\":$view,\"componentType\":5126,\"count\":${values.size/width},\"type\":\"$type\"$bounds}")
            return accessors.lastIndex
        }
        val animations=listOf("Idle","Locomotion","Attack","Guard","Hit").map{clip->
            val duration=when(clip){"Idle"->4f;"Locomotion"->8f;else->1.65f}
            val count=(duration*30).roundToInt()+1
            val times=FloatArray(count){duration*it/(count-1)}
            val input=accessor(times,1,true)
            val frames=times.map{t->
                val action=SpatialMotion.action(t/duration,clip=="Attack",clip=="Guard",clip=="Hit",.59f)
                val p=sample(kind,t,action)
                // Idle uses in-place motion; the locomotion and combat previews retain root travel.
                matrices(if(clip=="Idle")p.copy(travel=rest.travel,yaw=rest.yaw) else p)
            }
            val samplers=mutableListOf<String>()
            val channels=mutableListOf<String>()
            for((i,name) in joints.withIndex()){
                val translations=FloatArray(count*3)
                val rotations=FloatArray(count*4)
                var previous:FloatArray?=null
                for((k,frame) in frames.withIndex()){
                    val m=frame.getValue(name)
                    translate(m).copyInto(translations,k*3)
                    var q=quat(m)
                    previous?.let{old->if(old.indices.sumOf{(old[it]*q[it]).toDouble()}<0.0)q=q.map{-it}.toFloatArray()}
                    q.copyInto(rotations,k*4);previous=q
                }
                for((path,out) in listOf("translation" to accessor(translations,3),"rotation" to accessor(rotations,4))){
                    val n=samplers.size
                    samplers.add("{\"input\":$input,\"output\":$out,\"interpolation\":\"LINEAR\"}")
                    channels.add("{\"sampler\":$n,\"target\":{\"node\":$i,\"path\":\"$path\"}}")
                }
            }
            "{\"name\":\"$clip\",\"samplers\":[${samplers.joinToString(",")}],\"channels\":[${channels.joinToString(",")}]}"
        }
        val data=Base64.getEncoder().encodeToString(binary.toByteArray())
        file.writeText("{\"asset\":{\"version\":\"2.0\",\"generator\":\"Rune Duel rig library\"},\"scene\":0,\"scenes\":[{\"nodes\":[0]}],"+
            "\"nodes\":[${nodes.joinToString(",")}],\"animations\":[${animations.joinToString(",")}],"+
            "\"buffers\":[{\"byteLength\":${binary.size()},\"uri\":\"data:application/octet-stream;base64,$data\"}],"+
            "\"bufferViews\":[${views.joinToString(",")}],\"accessors\":[${accessors.joinToString(",")}]}")
        assertTrue(file.length()>1000)
    }
    @Test fun exportAllThreeReusableRigs(){
        val dir=File("build/rig-library")
        dir.mkdirs()
        export(EnemyKind.GUARDIAN,File(dir,"Humanoid_Base_Rig.gltf"))
        export(EnemyKind.WITCH,File(dir,"Hovering_Mage_Rig.gltf"))
        export(EnemyKind.DRAGON,File(dir,"Quadruped_Dragon_Rig.gltf"))
    }
}

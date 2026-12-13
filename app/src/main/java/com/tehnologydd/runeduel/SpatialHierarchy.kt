package com.tehnologydd.runeduel

import com.tehnologydd.runeduel.domain.EnemyKind

internal object SpatialHierarchy {
    fun parents(kind:EnemyKind):Map<String,String> = buildMap {
        when(kind){
            EnemyKind.GUARDIAN,EnemyKind.WITCH->{
                put("Head","Torso")
                for(side in listOf("L","R")){
                    put(side+"UpperArm","Torso")
                    put(side+"Forearm",side+"UpperArm")
                    put(side+"Hand",side+"Forearm")
                    if(kind==EnemyKind.GUARDIAN){
                        put(side+"Shin",side+"Thigh")
                        put(side+"Foot",side+"Shin")
                    }
                }
                if(kind==EnemyKind.WITCH){
                    put("SkirtUpper","Torso");put("SkirtLower","SkirtUpper");put("Cape","Torso")
                }
            }
            EnemyKind.DRAGON->{
                put("NeckBase","Body");put("NeckTop","NeckBase")
                put("Head","NeckTop");put("Jaw","Head")
                for(side in listOf("L","R")){
                    put(side+"Wing","Body");put(side+"WingTip",side+"Wing")
                }
                put("Tail1","Body");for(i in 2..4)put("Tail$i","Tail${i-1}")
                for(leg in listOf("FL","FR","HL","HR")){
                    put(leg+"Upper","Body");put(leg+"Lower",leg+"Upper");put(leg+"Paw",leg+"Lower")
                }
            }
        }
    }
    fun nodeName(name:String)="RDJ_"+name
    fun relative(bone:Bone3,parent:Bone3):FloatArray {
        val p=parent.matrix()
        val delta=bone.at-parent.at
        val socket=V3(
            V3(p[0],p[1],p[2]).dot(delta),
            V3(p[4],p[5],p[6]).dot(delta),
            V3(p[8],p[9],p[10]).dot(delta))
        return bone.attachedMatrix(parent,socket)
    }
    fun transforms(kind:EnemyKind,pose:GuardianPose3):Map<String,FloatArray>{
        val parents=parents(kind)
        return pose.bones.mapValues{(name,bone)->
            val parent=parents[name]?.let{pose.bones.getValue(it)}
            if(parent==null)bone.matrix() else relative(bone,parent)
        }
    }
}

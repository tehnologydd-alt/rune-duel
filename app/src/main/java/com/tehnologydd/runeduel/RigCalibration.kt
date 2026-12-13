package com.tehnologydd.runeduel

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import org.json.JSONObject

internal data class RigAdjustment(
    val dx:Float=0f,val dy:Float=0f,val scale:Float=1f,val angle:Float=0f,
    val pivotX:Float=0f,val pivotY:Float=0f,val flip:Boolean=false,
    val socketX:Float=0f,val socketY:Float=0f,val front:Boolean=false,val layer:Int=0,val locked:Boolean=false
) {
    fun bounded()=copy(dx=dx.coerceIn(-150f,150f),dy=dy.coerceIn(-150f,150f),
        scale=scale.coerceIn(.35f,2.5f),angle=angle.coerceIn(-180f,180f),
        pivotX=pivotX.coerceIn(-1f,1f),pivotY=pivotY.coerceIn(-1f,1f),
        socketX=socketX.coerceIn(-1f,1f),socketY=socketY.coerceIn(-1f,1f),layer=layer.coerceIn(-1,1))
}
internal typealias RigProfile = Map<String,RigAdjustment>
internal val LocalRigProfile=compositionLocalOf<RigProfile>{emptyMap()}
internal data class RigHandle(val key:String,val center:Offset,val unit:Float,val axes:Float)
internal class RigCalibration(val profile:RigProfile=emptyMap(),val observePart:((String,RigPart,(Offset)->Offset)->Unit)?=null,val observe:(RigHandle)->Unit={}) {
    fun adjust(key:String,part:RigPart,unit:Float=1f,parentAngle:Float=0f,world:(Offset)->Offset={it},worldAngle:Float=0f):RigPart {
        val a=profile[key]?:RigAdjustment()
        val delta=rotatePoint(Offset(a.dx*unit,a.dy*unit),Offset.Zero,parentAngle)
        val adjusted=part.copy(x=part.x+delta.x,y=part.y+delta.y,
            width=part.width*a.scale,height=part.height*a.scale,
            angle=part.angle+a.angle,px=(part.px+a.pivotX).coerceIn(0f,1f),
            py=(part.py+a.pivotY).coerceIn(0f,1f),mirror=part.mirror xor a.flip)
        observe(RigHandle(key,world(adjusted.pivot),unit,parentAngle+worldAngle))
        return adjusted
    }
    fun socket(key:String,part:RigPart,images:Map<String,androidx.compose.ui.graphics.ImageBitmap>,u:Float,v:Float):Offset {
        val a=profile[key]?:RigAdjustment()
        return part.socket(images,(u+a.socketX).coerceIn(0f,1f),(v+a.socketY).coerceIn(0f,1f))
    }
    fun layer(key:String):Int=profile[key]?.let{if(it.layer==0&&it.front)1 else it.layer}?:0
    fun front(key:String)=layer(key)>0
}
internal object RigProfiles {
    const val FORMAT=1
    const val MAX_JSON=2_000_000
    private val keyPattern=Regex("(mage|guardian|witch)/[a-z0-9_]{1,48}")
    private val posePattern=Regex("(mage|guardian|witch)/pose/(idle_0|(?:attack|guard|hit)_(?:100|[1-9]?[0-9]))/[a-z0-9_]{1,48}")
    private fun limit(key:String,value:RigAdjustment)=if(RigPoseBook.isPoseKey(key))RigAdjustment(dx=value.dx.coerceIn(-300f,300f),dy=value.dy.coerceIn(-300f,300f),angle=value.angle.coerceIn(-180f,180f)) else value.bounded()
    fun encode(profile:RigProfile):String {
        val parts=JSONObject()
        for((key,a) in profile.toSortedMap()){
            val v=limit(key,a)
            parts.put(key,JSONObject().put("dx",v.dx.toDouble()).put("dy",v.dy.toDouble())
                .put("scale",v.scale.toDouble()).put("angle",v.angle.toDouble())
                .put("pivotX",v.pivotX.toDouble()).put("pivotY",v.pivotY.toDouble())
                .put("flip",v.flip).put("socketX",v.socketX.toDouble()).put("socketY",v.socketY.toDouble()).put("front",v.front).put("layer",v.layer).put("locked",v.locked))
        }
        return JSONObject().put("format",FORMAT).put("parts",parts).toString(2)
    }
    fun decode(json:String):RigProfile {
        require(json.length<=MAX_JSON){"Файл слишком большой"}
        val root=JSONObject(json)
        require(root.getInt("format")==FORMAT){"Неподдерживаемый формат"}
        val parts=root.getJSONObject("parts")
        require(parts.length()<=10000){"Слишком много деталей"}
        return parts.keys().asSequence().associateWith{key->
            require(keyPattern.matches(key)||posePattern.matches(key)){"Недопустимая деталь: $key"}
            val o=parts.getJSONObject(key)
            fun number(name:String,default:Float):Float {
                val n=o.optDouble(name,default.toDouble()).toFloat()
                require(n.isFinite()){"Некорректное число"}
                return n
            }
            limit(key,RigAdjustment(number("dx",0f),number("dy",0f),number("scale",1f),number("angle",0f),
                number("pivotX",0f),number("pivotY",0f),o.optBoolean("flip"),
                number("socketX",0f),number("socketY",0f),o.optBoolean("front"),o.optInt("layer",if(o.optBoolean("front"))1 else 0),o.optBoolean("locked")))
        }
    }
    fun load(context:Context):RigProfile {
        val prefs=context.getSharedPreferences("rig_profiles",Context.MODE_PRIVATE)
        val local=prefs.getString("profile",null)
        return runCatching{if(local!=null)decode(local) else context.assets.open("rig/default.json").bufferedReader().use{decode(it.readText())}}.getOrDefault(emptyMap())
    }
    fun save(context:Context,profile:RigProfile):Boolean =
        context.getSharedPreferences("rig_profiles",Context.MODE_PRIVATE).edit().putString("profile",encode(profile)).commit()
}

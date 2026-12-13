package com.tehnologydd.runeduel

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** Experimental frontal projection using the user's installed, original artwork.
 * Never writes to the source GLB or the artwork pack. Rear and side triangles
 * retain their procedural material and original UVs. */
internal object GuardianArtworkProjection {
    data class Result(val bytes:ByteArray,val regions:Int)
    private data class Part(val sprite:String,val parent:String,val accepts:(String)->Boolean)
    private val parts=listOf(
        Part("head_idle","RDJ_Head"){n->n!="Eye-1"&&n!="Eye1"},
        Part("torso_front","RDJ_Torso"){n->n!="Core"&&n!="Continuous stone neck"&&n!="Armored neck collar"},
        Part("shield","RDJ_RForearm"){n->n.startsWith("Shield")&&!n.startsWith("Shield rune")&&n!="ShieldRune"}
    )
    private fun le(bytes:ByteArray)=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    private fun json(vararg p:Pair<String,Any>)=JSONObject().apply{for((k,v) in p)put(k,v)}
    private fun floats(a:FloatArray)=JSONArray().apply{a.forEach{put(it.toDouble())}}
    private fun vec(o:JSONObject,key:String,default:FloatArray):FloatArray{
        val a=o.optJSONArray(key)?:return default
        return FloatArray(default.size){a.getDouble(it).toFloat()}
    }
    internal fun luminance(pixel:Int):Int =
        (54*((pixel ushr 16) and 255)+183*((pixel ushr 8) and 255)+19*(pixel and 255))/256

    internal fun usablePixel(pixel:Int):Boolean=(pixel ushr 24)>=220&&luminance(pixel)>=12

    // Mild shadow recovery without bleaching the original blue runes or gold.
    // Keep a common RGB multiplier, avoiding a hue shift.
    internal fun recoverColor(pixel:Int):Int{
        val l=luminance(pixel)
        val gain=1f+.44f*(1f-l/255f).pow(2)
        fun channel(shift:Int):Int=((((pixel ushr shift) and 255)*gain)+8f*(1f-l/255f)).roundToInt().coerceIn(0,255)
        return (0xff shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private data class Raster(val w:Int,val h:Int,val rgb:IntArray,val distance:IntArray){
        // Do not stretch distant background into the silhouette. Slight edge
        // dilation only removes transparent gutters from the original sprite.
        fun supports(u:Float,v:Float):Boolean{
            if(u !in 0f..1f||v !in 0f..1f)return false
            val x=(u*(w-1)).roundToInt();val y=(v*(h-1)).roundToInt()
            return distance[y*w+x]<=max(1,min(w,h)/32)
        }
        fun png():ByteArray{
            // Encode true RGB PNG explicitly: no alpha, premultiplication, ICC
            // conversion or Android-specific PNG chunks in the embedded GLB.
            val compressed=ByteArrayOutputStream()
            DeflaterOutputStream(compressed).use{z->
                val row=ByteArray(1+w*3)
                for(y in 0 until h){
                    for(x in 0 until w){
                        val p=rgb[y*w+x]
                        row[1+x*3]=(p ushr 16).toByte()
                        row[2+x*3]=(p ushr 8).toByte()
                        row[3+x*3]=p.toByte()
                    }
                    z.write(row)
                }
            }
            val bytes=ByteArrayOutputStream()
            DataOutputStream(bytes).use{out->
                out.write(byteArrayOf(137.toByte(),80,78,71,13,10,26,10))
                fun chunk(type:String,data:ByteArray){
                    val tag=type.toByteArray(Charsets.US_ASCII)
                    val crc=CRC32().apply{update(tag);update(data)}
                    out.writeInt(data.size);out.write(tag);out.write(data);out.writeInt(crc.value.toInt())
                }
                val header=ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN)
                header.putInt(w).putInt(h).put(8.toByte()).put(2.toByte()).put(0.toByte()).put(0.toByte()).put(0.toByte())
                chunk("IHDR",header.array());chunk("IDAT",compressed.toByteArray());chunk("IEND",ByteArray(0))
            }
            return bytes.toByteArray()
        }
    }
    private fun raster(context:Context,name:String):Raster?{
        val path="art/sprites/guardian/$name.png"
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        ArtPack.open(context,path).use{BitmapFactory.decodeStream(it,null,bounds)}
        if(bounds.outWidth !in 1..4096||bounds.outHeight !in 1..4096)return null
        var sample=1
        while(max(bounds.outWidth,bounds.outHeight)/sample>1024)sample*=2
        val bitmap=ArtPack.open(context,path).use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:return null
        try{
            val w=bitmap.width;val h=bitmap.height
            val src=IntArray(w*h);bitmap.getPixels(src,0,w,0,0,w,h)
            var x0=w;var y0=h;var x1=-1;var y1=-1
            for(y in 0 until h)for(x in 0 until w)if(usablePixel(src[y*w+x])){
                x0=min(x0,x);x1=max(x1,x);y0=min(y0,y);y1=max(y1,y)
            }
            if(x1-x0<8||y1-y0<8)return null
            val cw=x1-x0+1;val ch=y1-y0+1
            val scale=min(1f,512f/max(cw,ch))
            val tw=max(1,(cw*scale).roundToInt());val th=max(1,(ch*scale).roundToInt())
            val pixels=IntArray(tw*th);val distance=IntArray(tw*th){Int.MAX_VALUE}
            val queue=IntArray(tw*th);var tail=0;var head=0
            for(y in 0 until th)for(x in 0 until tw){
                val p=src[(y0+((y+.5f)*ch/th).toInt().coerceIn(0,ch-1))*w+x0+((x+.5f)*cw/tw).toInt().coerceIn(0,cw-1)]
                val i=y*tw+x
                if(usablePixel(p)){pixels[i]=recoverColor(p);distance[i]=0;queue[tail++]=i}
            }
            if(tail<tw*th/12||tail==0)return null
            val mean=queue.take(tail).sumOf{luminance(pixels[it]).toLong()}.toDouble()/tail
            if(mean<32)return null
            while(head<tail){
                val i=queue[head++];val x=i%tw;val y=i/tw
                fun visit(j:Int){if(distance[j]==Int.MAX_VALUE){distance[j]=distance[i]+1;pixels[j]=pixels[i];queue[tail++]=j}}
                if(x>0)visit(i-1)
                if(x+1<tw)visit(i+1)
                if(y>0)visit(i-tw)
                if(y+1<th)visit(i+tw)
            }
            return Raster(tw,th,pixels,distance)
        }finally{bitmap.recycle()}
    }

    internal fun frontTriangle(ax:Float,ay:Float,az:Float,bx:Float,by:Float,bz:Float,cx:Float,cy:Float,cz:Float):Boolean{
        val ux=bx-ax;val uy=by-ay;val uz=bz-az
        val vx=cx-ax;val vy=cy-ay;val vz=cz-az
        val x=uy*vz-uz*vy;val y=uz*vx-ux*vz;val z=ux*vy-uy*vx
        val len=sqrt(x*x+y*y+z*z)
        return len>1e-9f&&z/len>.32f
    }
    private data class Bounds(var l:Float=Float.POSITIVE_INFINITY,var r:Float=Float.NEGATIVE_INFINITY,var b:Float=Float.POSITIVE_INFINITY,var t:Float=Float.NEGATIVE_INFINITY){
        fun include(x:Float,y:Float){l=min(l,x);r=max(r,x);b=min(b,y);t=max(t,y)}
        fun valid()=r-l>1e-5f&&t-b>1e-5f
        fun u(x:Float)=((x-l)/(r-l)).coerceIn(0f,1f)
        fun v(y:Float)=((t-y)/(t-b)).coerceIn(0f,1f)
    }
    private data class Geometry(val node:JSONObject,val primitive:JSONObject,val p:FloatArray,val n:FloatArray,val oldUv:FloatArray,val world:FloatArray)
    private fun geometry(node:JSONObject,primitive:JSONObject,read:(Int,Int)->FloatArray):Geometry?{
        if(primitive.has("indices")||primitive.optInt("mode",4)!=4)return null
        val a=primitive.getJSONObject("attributes")
        if(!a.has("TEXCOORD_0")||a.length()!=3)return null
        val p=read(a.getInt("POSITION"),3);val n=read(a.getInt("NORMAL"),3);val uv=read(a.getInt("TEXCOORD_0"),2)
        require(p.size==n.size&&p.size%9==0&&uv.size==p.size/3*2)
        val t=vec(node,"translation",floatArrayOf(0f,0f,0f))
        val s=vec(node,"scale",floatArrayOf(1f,1f,1f))
        val q=vec(node,"rotation",floatArrayOf(0f,0f,0f,1f))
        if(node.has("matrix")||s.any{it<=0f})return null
        val world=FloatArray(p.size)
        for(i in p.indices step 3){
            val x=p[i]*s[0];val y=p[i+1]*s[1];val z=p[i+2]*s[2]
            val tx=2*(q[1]*z-q[2]*y);val ty=2*(q[2]*x-q[0]*z);val tz=2*(q[0]*y-q[1]*x)
            world[i]=x+q[3]*tx+q[1]*tz-q[2]*ty+t[0]
            world[i+1]=y+q[3]*ty+q[2]*tx-q[0]*tz+t[1]
            world[i+2]=z+q[3]*tz+q[0]*ty-q[1]*tx+t[2]
        }
        return Geometry(node,primitive,p,n,uv,world)
    }

    fun apply(context:Context,original:ByteArray):Result{
        return try{project(context,original)}catch(e:Exception){
            Log.w("RuneDuel3D","Original artwork projection failed; using procedural 3D",e)
            Result(original,0)
        }
    }
    private fun project(context:Context,original:ByteArray):Result{
        val file=le(original)
        require(file.getInt(0)==0x46546c67&&file.getInt(4)==2&&file.getInt(8)==original.size)
        val jsonSize=file.getInt(12)
        require(file.getInt(16)==0x4e4f534a)
        val model=JSONObject(String(original,20,jsonSize,Charsets.UTF_8))
        val binSize=file.getInt(20+jsonSize)
        require(file.getInt(24+jsonSize)==0x004e4942&&28+jsonSize+binSize==original.size)
        val bin=original.copyOfRange(28+jsonSize,original.size)
        val input=le(bin)
        val output=ByteArrayOutputStream(binSize+1024*1024).apply{write(bin)}
        val nodes=model.getJSONArray("nodes");val meshes=model.getJSONArray("meshes")
        val accessors=model.getJSONArray("accessors");val views=model.getJSONArray("bufferViews")
        val images=model.getJSONArray("images");val textures=model.getJSONArray("textures")
        val materials=model.getJSONArray("materials");val samplers=model.getJSONArray("samplers")
        fun align(){while(output.size()%4!=0)output.write(0)}
        fun addView(bytes:ByteArray,target:Int=0):Int{
            align()
            val i=views.length()
            val v=json("buffer" to 0,"byteOffset" to output.size(),"byteLength" to bytes.size)
            if(target!=0)v.put("target",target)
            views.put(v);output.write(bytes);return i
        }
        fun read(index:Int,dim:Int):FloatArray{
            val a=accessors.getJSONObject(index);val view=views.getJSONObject(a.getInt("bufferView"))
            require(a.getInt("componentType")==5126&&!a.has("sparse")&&a.getString("type")=="VEC$dim")
            val count=a.getInt("count");val stride=view.optInt("byteStride",dim*4)
            val offset=view.optInt("byteOffset",0)+a.optInt("byteOffset",0)
            require(count in 1..100000&&stride>=dim*4&&offset>=0&&offset.toLong()+(count-1L)*stride+dim*4<=bin.size)
            return FloatArray(count*dim){i->input.getFloat(offset+i/dim*stride+i%dim*4)}
        }
        fun attribute(a:FloatArray,dim:Int,position:Boolean=false):Int{
            val b=ByteBuffer.allocate(a.size*4).order(ByteOrder.LITTLE_ENDIAN)
            a.forEach{b.putFloat(it)}
            val j=json("bufferView" to addView(b.array(),34962),"componentType" to 5126,"count" to a.size/dim,"type" to "VEC$dim")
            if(position){
                val lo=FloatArray(dim){Float.POSITIVE_INFINITY};val hi=FloatArray(dim){Float.NEGATIVE_INFINITY}
                for(i in a.indices){lo[i%dim]=min(lo[i%dim],a[i]);hi[i%dim]=max(hi[i%dim],a[i])}
                j.put("min",floats(lo));j.put("max",floats(hi))
            }
            val i=accessors.length();accessors.put(j);return i
        }
        val sampler=samplers.length()
        samplers.put(json("magFilter" to 9729,"minFilter" to 9987,"wrapS" to 33071,"wrapT" to 33071))
        var regions=0
        for(part in parts){
            val raster=runCatching{raster(context,part.sprite)}.getOrNull()?:continue
            val parent=(0 until nodes.length()).map{nodes.getJSONObject(it)}.firstOrNull{it.optString("name")==part.parent}?:continue
            val children=parent.getJSONArray("children")
            val geometry=mutableListOf<Geometry>()
            val bounds=Bounds()
            for(i in 0 until children.length()){
                val node=nodes.getJSONObject(children.getInt(i))
                if(!node.has("mesh")||!part.accepts(node.getString("name")))continue
                val primitives=meshes.getJSONObject(node.getInt("mesh")).getJSONArray("primitives")
                if(primitives.length()!=1)continue
                val prim=primitives.getJSONObject(0)
                if(materials.getJSONObject(prim.getInt("material")).optString("name")=="Rune Light")continue
                val geo=geometry(node,prim,::read)?:continue
                geometry.add(geo)
                for(j in geo.world.indices step 3)bounds.include(geo.world[j],geo.world[j+1])
            }
            if(!bounds.valid())continue
            val groups=geometry.map{geo->
                val front=mutableListOf<Int>();val other=mutableListOf<Int>()
                for(i in geo.p.indices step 9){
                    val p=geo.world
                    val a=frontTriangle(p[i],p[i+1],p[i+2],p[i+3],p[i+4],p[i+5],p[i+6],p[i+7],p[i+8])
                    val u=bounds.u((p[i]+p[i+3]+p[i+6])/3);val v=bounds.v((p[i+1]+p[i+4]+p[i+7])/3)
                    // Require the centroid and most vertices to sample real artwork
                    // or its very narrow padded border.
                    val supported=(0..2).count{j->raster.supports(bounds.u(p[i+j*3]),bounds.v(p[i+j*3+1]))}
                    val target=if(a&&raster.supports(u,v)&&supported>=2)front else other
                    target.add(i/3);target.add(i/3+1);target.add(i/3+2)
                }
                Triple(geo,front,other)
            }
            if(groups.none{it.second.isNotEmpty()})continue
            val image=images.length()
            images.put(json("name" to "Original guardian "+part.sprite,"mimeType" to "image/png","bufferView" to addView(raster.png())))
            val tex=textures.length();textures.put(json("source" to image,"sampler" to sampler))
            val mat=materials.length()
            // Painted source already includes highlights and shadows. Do not
            // stack the procedural normal/cavity maps on top of that artwork.
            // The original sprite already has artistic lighting baked in.
            // Use glTF unlit on these faces only; PBR remains on the other faces.
            materials.put(json("name" to "Projected "+part.sprite,"extensions" to json("KHR_materials_unlit" to JSONObject()),
                "pbrMetallicRoughness" to json("baseColorTexture" to json("index" to tex),"metallicFactor" to 0,"roughnessFactor" to 1)))
            for((geo,front,other) in groups){
                if(front.isEmpty())continue
                fun split(ids:List<Int>,projected:Boolean):JSONObject{
                    fun select(source:FloatArray,dim:Int)=FloatArray(ids.size*dim){i->source[ids[i/dim]*dim+i%dim]}
                    val uv=if(projected)FloatArray(ids.size*2){i->
                        val j=ids[i/2]*3
                        if(i%2==0)bounds.u(geo.world[j]) else bounds.v(geo.world[j+1])
                    }else select(geo.oldUv,2)
                    val a=json("POSITION" to attribute(select(geo.p,3),3,true),
                        "NORMAL" to attribute(select(geo.n,3),3),"TEXCOORD_0" to attribute(uv,2))
                    return json("attributes" to a,"material" to if(projected)mat else geo.primitive.getInt("material"))
                }
                val primitives=JSONArray().put(split(front,true))
                if(other.isNotEmpty())primitives.put(split(other,false))
                val mesh=meshes.length()
                meshes.put(json("name" to "Artwork "+geo.node.getString("name"),"primitives" to primitives))
                geo.node.put("mesh",mesh)
            }
            regions++
        }
        if(regions==0)return Result(original,0)
        val extensions=model.optJSONArray("extensionsUsed")?:JSONArray().also{model.put("extensionsUsed",it)}
        if((0 until extensions.length()).none{extensions.optString(it)=="KHR_materials_unlit"})extensions.put("KHR_materials_unlit")
        align()
        val binary=output.toByteArray()
        model.getJSONArray("buffers").getJSONObject(0).put("byteLength",binary.size)
        val js=model.toString().toByteArray(Charsets.UTF_8);val pad=(4-js.size%4)%4
        val result=ByteBuffer.allocate(28+js.size+pad+binary.size).order(ByteOrder.LITTLE_ENDIAN)
        result.putInt(0x46546c67).putInt(2).putInt(result.capacity()).putInt(js.size+pad).putInt(0x4e4f534a).put(js)
        repeat(pad){result.put(32.toByte())}
        result.putInt(binary.size).putInt(0x004e4942).put(binary)
        Log.i("RuneDuel3D","Original guardian artwork projected: $regions/3 regions")
        return Result(result.array(),regions)
    }
}

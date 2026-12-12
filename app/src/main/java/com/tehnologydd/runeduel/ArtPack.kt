package com.tehnologydd.runeduel

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Local artwork packs contain only whitelisted images. No executable content is accepted. */
internal object ArtPack {
    private val allowed=setOf("arena.webp","mage_hand.png","mage_staff.png","mage_foreground.png","dragon.png","guardian.png","witch.png")
    private val required=setOf("arena.webp","mage_hand.png","mage_staff.png","dragon.png")
    private val spritePattern=Regex("sprites/(mage|dragon|guardian|witch)/[a-z0-9_]{1,48}\\.png")
    private fun allowedPath(name:String)=name in allowed || spritePattern.matches(name)
    private val rigRequired=RigCatalog.mage.map{"sprites/mage/$it.png"}.toSet()+com.tehnologydd.runeduel.domain.EnemyKind.entries.flatMap{kind->RigCatalog.parts(kind).map{"sprites/${kind.name.lowercase()}/$it.png"}}
    private fun prefs(context:Context)=context.getSharedPreferences("art_pack",Context.MODE_PRIVATE)
    fun installed(context:Context)=prefs(context).getString("current",null)!=null
    fun open(context:Context,path:String):InputStream {
        val name=path.removePrefix("art/")
        val directory=prefs(context).getString("current",null)
        if(allowedPath(name) && directory!=null) {
            val file=File(File(context.filesDir,"art-packs"),directory+"/"+name)
            if(file.isFile)return file.inputStream()
        }
        return context.assets.open(path)
    }
    @Synchronized
    fun install(context:Context,uri:Uri):Int {
        val root=File(context.filesDir,"art-packs").apply{mkdirs()}
        val staged=kotlin.io.path.createTempDirectory(root.toPath(),"pack-").toFile()
        val seen=mutableSetOf<String>()
        var total=0L
        try {
            val source=context.contentResolver.openInputStream(uri)?:error("Не удалось открыть архив")
            ZipInputStream(source.buffered()).use{zip->
                while(true){
                    val entry=zip.nextEntry?:break
                    require(!entry.isDirectory && allowedPath(entry.name) && seen.size<256 && seen.add(entry.name)){"Неизвестный или повторный файл: "+entry.name}
                    val file=File(staged,entry.name)
                    file.parentFile?.mkdirs()
                    var count=0L
                    file.outputStream().use{out->
                        val buffer=ByteArray(8192)
                        while(true){
                            val read=zip.read(buffer)
                            if(read<0)break
                            count+=read;total+=read
                            require(count<=6_000_000 && total<=32_000_000){"Слишком большой архив"}
                            out.write(buffer,0,read)
                        }
                    }
                    val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    BitmapFactory.decodeFile(file.path,options)
                    require(options.outWidth in 1..4096 && options.outHeight in 1..4096 && options.outWidth.toLong()*options.outHeight<=8_000_000L){"Некорректное изображение: "+entry.name}
                    require(options.outMimeType==(if(entry.name.endsWith(".webp"))"image/webp" else "image/png")){"Неверный формат изображения"}
                    val bitmap=BitmapFactory.decodeFile(file.path)?:error("Повреждённое изображение")
                    bitmap.recycle()
                    zip.closeEntry()
                }
            }
            require(seen.containsAll(required)){"В архиве отсутствуют обязательные изображения"}
            if(seen.any{it.startsWith("sprites/")})require(seen.containsAll(rigRequired)){"Неполный комплект деталей персонажей"}
            val old=prefs(context).getString("current",null)
            check(prefs(context).edit().putString("current",staged.name).commit()){"Не удалось сохранить набор"}
            if(old!=null && old!=staged.name)File(root,old).deleteRecursively()
            return seen.size
        }catch(e:Exception){staged.deleteRecursively();throw e}
    }
}

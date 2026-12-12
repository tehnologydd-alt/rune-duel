package com.tehnologydd.runeduel

import android.content.Context
import com.tehnologydd.runeduel.domain.*
import org.json.JSONObject
import org.json.JSONArray

internal object ProgressStore {
    private fun prefs(context:Context)=context.getSharedPreferences("mage_progress",Context.MODE_PRIVATE)
    fun load(context:Context):MageProgress {
        val raw=prefs(context).getString("profile",null)?:return MageProgress()
        return runCatching{
            val o=JSONObject(raw)
            val arr=o.optJSONArray("owned")?:JSONArray()
            val owned=(0 until arr.length()).map{arr.getString(it)}.filter{GearCatalog.find(it)!=null}.toSet()+GearCatalog.starter
            val p=MageProgress(xp=o.optInt("xp").coerceIn(0,1_000_000),gold=o.optInt("gold").coerceIn(0,1_000_000),
                wins=o.optInt("wins").coerceAtLeast(0),losses=o.optInt("losses").coerceAtLeast(0),owned=owned)
            val staff=o.optString("staff","staff_ice")
            val gloves=o.optString("gloves","cast_hand_basic")
            val a=if(GearCatalog.find(staff)?.slot==GearSlot.STAFF)p.equip(staff)?:p else p
            if(GearCatalog.find(gloves)?.slot==GearSlot.GLOVES)a.equip(gloves)?:a else a
        }.getOrDefault(MageProgress())
    }
    fun save(context:Context,p:MageProgress):Boolean {
        val o=JSONObject().put("format",1).put("xp",p.xp).put("gold",p.gold)
            .put("wins",p.wins).put("losses",p.losses).put("staff",p.staff).put("gloves",p.gloves)
            .put("owned",JSONArray(p.owned.sorted()))
        return prefs(context).edit().putString("profile",o.toString()).commit()
    }
}

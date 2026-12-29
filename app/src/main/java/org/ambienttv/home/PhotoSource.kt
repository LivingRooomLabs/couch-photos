// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.json.JSONArray
import org.json.JSONObject
import java.util.Random

/** The two libraries in Synology Photos. [digit] keeps their photo numbers apart in cached file names. */
enum class PhotoSpace(val digit:Int,val api:String,val label:String) {
 PERSONAL(1,"SYNO.Foto","Personal Space"),
 SHARED(2,"SYNO.FotoTeam","Shared Space")
}

/** A named person as the NAS lists them. The same name in both spaces is two entries. */
data class PersonRef(val space:PhotoSpace,val id:Int,val name:String,val count:Int=0) {
 val key get()="${space.name}:$id"
 companion object {
  fun encode(people:List<PersonRef>)=JSONArray().apply{people.forEach{put(JSONObject().put("space",it.space.name).put("id",it.id).put("name",it.name).put("count",it.count))}}.toString()
  fun decode(text:String):List<PersonRef> = try{
   val array=JSONArray(text)
   (0 until array.length()).mapNotNull{i->
    val o=array.getJSONObject(i);val space=PhotoSpace.values().firstOrNull{it.name==o.optString("space")}
    if(space==null)null else PersonRef(space,o.getInt("id"),o.getString("name"),o.optInt("count"))
   }
  }catch(_:org.json.JSONException){emptyList()}
  /** Finds each chosen person in the NAS's current list: by number, or by name if a re-index renumbered them. */
  fun resolve(chosen:List<PersonRef>,listed:List<PersonRef>):List<PersonRef> = chosen.mapNotNull{want->
   val inSpace=listed.filter{it.space==want.space}
   inSpace.firstOrNull{it.id==want.id && it.name==want.name} ?: inSpace.singleOrNull{it.name==want.name} ?: inSpace.firstOrNull{it.id==want.id}
  }.distinctBy{it.key}
 }
}

/** One list on the NAS to draw from: a whole space, or one person's photos in it. */
data class PhotoSource(val space:PhotoSpace,val person:Int?,val count:Int)

/**
 * Draws random positions from several lists as if they were one long list, never the same position twice.
 * Every position is equally likely, so a list with ten times the photos is drawn ten times as often.
 */
class RandomSlots(private val counts:List<Int>,private val random:Random) {
 private val total=counts.sumOf{it.coerceAtLeast(0).toLong()}
 private val used=HashSet<Long>()
 /** Small libraries are shuffled whole, so the last few photos do not take many tries to hit. */
 private val shuffled=if(total<=SMALL)(0 until total).shuffled(random).iterator() else null
 fun next():Pair<Int,Int>? {
  if(shuffled!=null)return if(shuffled.hasNext())locate(shuffled.next()) else null
  if(used.size>=total)return null
  while(true){val at=(random.nextDouble()*total).toLong().coerceIn(0,total-1);if(used.add(at))return locate(at)}
 }
 private fun locate(position:Long):Pair<Int,Int> {
  var rest=position
  counts.forEachIndexed{index,count->val size=count.coerceAtLeast(0);if(rest<size)return index to rest.toInt();rest-=size}
  error("position outside every list")
 }
 private companion object{const val SMALL=20000L}
}

object PhotoPick {
 /**
  * Whether a drawn item may be shown. A photo of two chosen people sits in both people's lists; it counts only
  * in the list of the lowest-numbered one, so it is as likely as any other photo and never shown twice.
  */
 fun accept(item:JSONObject,drawnFor:Int?,chosenInSpace:Set<Int>,earliest:Long?,video:Boolean=false):Boolean {
  if(item.optString("type") !in (if(video)listOf("video") else listOf("photo","live")))return false
  if(PhotoPoolPolicy.isScreenshot(item.optString("filename")))return false
  if(!PhotoDatePolicy.keep(item.optLong("time"),earliest))return false
  if(drawnFor==null)return true
  val people=item.optJSONObject("additional")?.optJSONArray("person") ?: return true
  val present=(0 until people.length()).mapNotNull{people.optJSONObject(it)?.optInt("id",-1)}.filter{it in chosenInSpace}
  return present.minOrNull()==drawnFor
 }
}

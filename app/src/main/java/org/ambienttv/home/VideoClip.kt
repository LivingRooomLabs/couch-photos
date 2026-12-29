// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** A video on the NAS. Only this description is kept on the TV; the video itself is streamed when it is shown. */
data class VideoClip(val space:PhotoSpace,val unit:Int,val cacheKey:String,val taken:Long,val converted:List<String>,val path:String="") {
 /** [path] is set for a video in the shared folder; the NAS fields then mean nothing. */
 val inFolder get()=path.isNotEmpty()
 /**
  * What to ask the NAS for, best first: the original file, then the copies the NAS says it converted.
  * A TV that cannot play the original can usually play a copy.
  */
 fun queries():List<String> {
  fun query(vararg fields:Pair<String,String>)=fields.filter{it.second.isNotEmpty()}.joinToString("&"){it.first+"="+URLEncoder.encode(it.second,"UTF-8")}
  return listOf(query("api" to "${space.api}.Download","method" to "download","version" to "1","unit_id" to "[$unit]","cache_key" to cacheKey))+
   ORDER.filter{it in converted}.map{query("api" to "${space.api}.Streaming","method" to "streaming","version" to "1","id" to "$unit","type" to "unit","quality" to it,"cache_key" to cacheKey)}
 }
 companion object {
  private val ORDER=listOf("orig_h264","high","medium","low","mobile")
  fun from(item:JSONObject,space:PhotoSpace):VideoClip {
   val more=item.optJSONObject("additional");val thumb=more?.optJSONObject("thumbnail");val copies=more?.optJSONArray("video_convert")
   return VideoClip(space,thumb?.optInt("unit_id",item.getInt("id")) ?: item.getInt("id"),thumb?.optString("cache_key").orEmpty(),item.optLong("time"),
    (0 until (copies?.length() ?: 0)).mapNotNull{copies?.optJSONObject(it)?.optString("quality")})
  }
  fun from(file:FolderFile)=VideoClip(PhotoSpace.PERSONAL,0,"",file.modified,emptyList(),file.path)
  fun encode(clips:List<VideoClip>)=JSONArray().apply{clips.forEach{put(JSONObject().put("space",it.space.name).put("unit",it.unit).put("key",it.cacheKey).put("taken",it.taken).put("converted",JSONArray(it.converted)).put("path",it.path))}}.toString()
  fun decode(text:String):List<VideoClip> = try{
   val array=JSONArray(text)
   (0 until array.length()).mapNotNull{i->
    val o=array.getJSONObject(i);val space=PhotoSpace.values().firstOrNull{it.name==o.optString("space")};val copies=o.getJSONArray("converted")
    if(space==null)null else VideoClip(space,o.getInt("unit"),o.getString("key"),o.getLong("taken"),(0 until copies.length()).map{copies.getString(it)},o.optString("path"))
   }
  }catch(_:org.json.JSONException){emptyList()}
 }
}

object VideoPolicy {
 /** Videos described per random set, and the most positions looked at to find them. */
 const val LIMIT=20
 const val MAX_DRAWS=80
 const val LOAD_LIMIT_MS=30000L
 /** A video that has not begun after this long is given up, so the photos are never held up for long. */
 const val START_LIMIT_MS=12000L
 const val STALL_LIMIT_MS=10000L
 /** The system may report our own sound for a moment after it has ended. */
 const val SOUND_TAIL_MS=5000L
 fun due(every:Int,photosSince:Int,clips:Int)=every>0 && clips>0 && photosSince>=every
 fun next(cursor:Int,size:Int)=if(size<=0)0 else Math.floorMod(cursor,size)
 /** The largest size with the video's own shape that fits the screen; nothing is cut off. */
 fun fit(ratio:Float,width:Int,height:Int):Pair<Int,Int> {
  if(!(ratio>0f) || !ratio.isFinite() || width<=0 || height<=0)return width to height
  return if(ratio*height>=width)width to (width/ratio).toInt().coerceAtLeast(1) else (height*ratio).toInt().coerceAtLeast(1) to height
 }
}

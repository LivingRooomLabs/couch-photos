// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

class ApiFailure(val code: Int) : Exception()
class SafeFailure(val reason: String) : Exception()
class HttpFailure(val status: Int, val detail: String = "") : Exception()
class Synology(val base: String, private val sid: String = "") {
 companion object {
  private const val MAX_ITEMS=1 shl 24
  fun validateBase(raw: String): String {
   val uri = URI(raw.trim().trimEnd('/'))
   require(uri.scheme in listOf("https", "http") && !uri.host.isNullOrEmpty() && uri.userInfo == null && uri.query == null && uri.fragment == null && uri.path.orEmpty().isEmpty())
   // HTTP is limited to private IPv4 addresses and home network names; the UI also requires explicit consent.
   require(uri.scheme == "https" || ConnectionPolicy.isPrivateIpv4(uri.host) || ConnectionPolicy.isLocalName(uri.host))
   return uri.toString()
  }
 }
 private val reached by lazy { ConnectionPolicy.direct(base) { name -> java.net.InetAddress.getAllByName(name).mapNotNull { it.hostAddress } } }
 private fun connection(params: Map<String, String>, get: Boolean=false,path:String="entry.cgi"): HttpURLConnection {
  val all = if(sid.isEmpty() || get) params else params + ("_sid" to sid)
  val body = all.entries.joinToString("&") { URLEncoder.encode(it.key,"UTF-8") + "=" + URLEncoder.encode(it.value,"UTF-8") }
  val conn = URL("$reached/webapi/${SynologyApiPolicy.path(path)}" + if(get) "?$body" else "").openConnection() as HttpURLConnection
  conn.requestMethod = if(get) "GET" else "POST"; conn.doOutput = !get; conn.instanceFollowRedirects = false
  conn.connectTimeout = 5000; conn.readTimeout = 8000
  if(sid.isNotEmpty()) conn.setRequestProperty("Cookie", "id=$sid")
  if(!get) {
   conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
   conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
  }
  return conn
 }

 /** What the NAS turned out to support, so only the first call of a kind is asked twice. */
 private val negotiated=java.util.concurrent.ConcurrentHashMap<String,Pair<String,Int>>()
 fun call(api:String,method:String,params:Map<String,String> = emptyMap(),version:Int=1):JSONObject {
  negotiated["$api@$version"]?.let{(path,supported)->return request(api,method,params,supported,path)}
  try{return request(api,method,params,version,"entry.cgi")}
  catch(e:ApiFailure){
   if(api=="SYNO.API.Info" || e.code !in listOf(102,104))throw e
   val info=request("SYNO.API.Info","query",mapOf("query" to api),1,"entry.cgi").optJSONObject(api) ?: throw e
   val path=SynologyApiPolicy.path(info.getString("path"))
   val supported=SynologyApiPolicy.version(version,info.getInt("minVersion"),info.getInt("maxVersion"))
   if(path=="entry.cgi" && supported==version)throw e
   return request(api,method,params,supported,path).also{negotiated["$api@$version"]=path to supported}
  }
 }
 private fun request(api:String,method:String,params:Map<String,String>,version:Int,path:String):JSONObject {
  val conn=connection(params+mapOf("api" to api,"method" to method,"version" to "$version"),path=path)
  try {
   if(conn.responseCode != 200) throw HttpFailure(conn.responseCode)
   val bytes = conn.inputStream.use { it.readBytesBounded(2 * 1024 * 1024) }
   val json = JSONObject(String(bytes, Charsets.UTF_8))
   if(!json.optBoolean("success")) throw ApiFailure(json.optJSONObject("error")?.optInt("code") ?: -1)
   return json.getJSONObject("data")
  } finally { conn.disconnect() }
 }
 class SignedIn(val sid:String,val device:String)
 /** [remember] asks the NAS to trust this device, so a later sign-in with [device] needs no verification code. */
 fun signIn(user:String,password:String,otp:String,device:String="",remember:Boolean=false):SignedIn {
  val data=call("SYNO.API.Auth","login",SynologyApiPolicy.loginParams(user,password,otp,device,remember),6)
  return SignedIn(data.getString("sid"),data.optString("did").ifBlank{data.optString("device_id")})
 }
 /** Everyone with a name in one space. Unnamed faces are left out. */
 fun people(space:PhotoSpace):List<PersonRef> {
  val found=mutableListOf<PersonRef>()
  for(offset in 0 until 10000 step 100) {
   val list=call("${space.api}.Browse.Person","list",mapOf("offset" to "$offset","limit" to "100")).getJSONArray("list")
   for(i in 0 until list.length()) {
    val person=list.getJSONObject(i);val name=person.optString("name").trim()
    if(name.isNotEmpty())found.add(PersonRef(space,person.getInt("id"),name,person.optInt("item_count")))
   }
   if(list.length()<100)break
  }
  return found.distinctBy{it.id}
 }
 /** How many items a whole space, or one person in it, holds. Asks the NAS; if it will not say, finds the end of the list. */
 fun count(space:PhotoSpace,person:Int?):Int {
  try{return call("${space.api}.Browse.Item","count",scope(person)).getInt("count")}
  catch(e:ApiFailure){if(SignInMemoryPolicy.ended(e.code))throw e}
  catch(_:org.json.JSONException){}
  if(itemAt(space,person,0)==null)return 0
  var low=1;var high=2
  while(high<MAX_ITEMS && itemAt(space,person,high-1)!=null){low=high;high*=2}
  while(high-low>1){val middle=low+(high-low)/2;if(itemAt(space,person,middle-1)!=null)low=middle else high=middle}
  return low
 }
 private fun scope(person:Int?):Map<String,String> = if(person==null)emptyMap() else mapOf("person_id" to "$person")
 /** The single item at a position in the list, or null past its end. */
 fun itemAt(space:PhotoSpace,person:Int?,offset:Int):JSONObject? =
  call("${space.api}.Browse.Item","list",scope(person)+mapOf("offset" to "$offset","limit" to "1","additional" to "[\"thumbnail\",\"person\"]"),7).getJSONArray("list").optJSONObject(0)
 /** The same two questions for videos only. A NAS too old for this filter refuses with an [ApiFailure]. */
 private fun videos(person:Int?)=mapOf("item_type" to "[-2]")+(if(person==null)emptyMap() else mapOf("person" to "[$person]"))
 fun videoCount(space:PhotoSpace,person:Int?):Int = call("${space.api}.Browse.Item","count_with_filter",videos(person),2).getInt("count")
 fun videoAt(space:PhotoSpace,person:Int?,offset:Int):JSONObject? =
  call("${space.api}.Browse.Item","list_with_filter",videos(person)+mapOf("offset" to "$offset","limit" to "1","additional" to "[\"thumbnail\",\"person\",\"video_convert\"]"),2).getJSONArray("list").optJSONObject(0)
 /** Where a video can be read, best first, and the cookie that must go with it. */
 fun addresses(clip:VideoClip):Pair<List<String>,String> = clip.queries().map{"$reached/webapi/entry.cgi?$it"} to "id=$sid"
 fun thumbnail(item: JSONObject,space:PhotoSpace=PhotoSpace.PERSONAL): ByteArray {
  val thumb=item.optJSONObject("additional")?.optJSONObject("thumbnail")
  val unit=thumb?.optInt("unit_id",item.getInt("id")) ?: item.getInt("id")
  val size=if(thumb?.optString("xl")=="ready") "xl" else if(thumb?.optString("m")=="ready") "m" else "xl"
  val params = mutableMapOf("api" to "${space.api}.Thumbnail", "method" to "get", "version" to "1", "mode" to "download", "id" to unit.toString(), "type" to "unit", "size" to size)
  thumb?.optString("cache_key")?.takeIf { it.isNotEmpty() }?.let { params["cache_key"] = it }
  val conn = connection(params, get=true)
  try {
   if(conn.responseCode != 200) throw HttpFailure(conn.responseCode,"thumbnailPresent=${thumb!=null}, cacheKeyPresent=${params.containsKey("cache_key")}, unitMatches=${unit==item.getInt("id")}, xlReady=${thumb?.optString("xl")=="ready"}, mReady=${thumb?.optString("m")=="ready"}")
   val bytes=conn.inputStream.use { it.readBytesBounded(6 * 1024 * 1024) }
   if(bytes.firstOrNull()?.toInt()==123) {
    val json=JSONObject(String(bytes,Charsets.UTF_8))
    if(!json.optBoolean("success")) throw ApiFailure(json.optJSONObject("error")?.optInt("code") ?: -1)
   }
   return bytes
  }
  finally { conn.disconnect() }
 }
}
private fun java.io.InputStream.readBytesBounded(max: Int): ByteArray {
 val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(16384)
 while(true) { val n = read(buffer); if(n < 0) break; require(out.size() + n <= max); out.write(buffer,0,n) }
 return out.toByteArray()
}

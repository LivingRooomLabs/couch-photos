// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.concurrent.Executors
import tv.projectivy.plugin.wallpaperprovider.api.*

object Photos {
 private val worker = Executors.newSingleThreadExecutor()
 @Volatile private var running = false
 @Volatile private var lastAttempt = 0L
 const val UUID = "e7ec2e71-2434-4b69-9db2-794484599896"
 fun dir(c: Context) = File(c.filesDir,"photos").apply { mkdirs() }
 fun files(c: Context) = dir(c).listFiles()?.filter { ImagePolicy.valid(it.name) }?.sortedBy { it.name } ?: emptyList()
 fun status(c: Context): String {
  if(AppPreferences.demo(c))return "Showing demo pictures. Sign in to use your own photos."
  val saved=c.getSharedPreferences("state",0).getString("status","Sign in to your NAS to begin.")!!
  return if(saved.startsWith("Connected") && !hasCompleteCache(c)) "Stored photos need to reload. Choose Shuffle new photos now." else saved
 }
 @Volatile private var restart=false
 private var restartDone:((String)->Unit)?=null
 private var restartProgress:((String)->Unit)?=null
 /** The lists to draw from, for the current choice of all photos or chosen people. */
 private fun sources(c:Context,api:Synology):List<PhotoSource> {
  val spaces=AppPreferences.spaces(c)
  if(spaces.isEmpty())throw SafeFailure("Tick Personal Space, Shared Space or both.")
  var refused:ApiFailure?=null
  // A NAS without Shared Space, or an account without access to it, refuses that space only.
  fun <T> each(read:(PhotoSpace)->List<T>):List<T> = spaces.flatMap{space->try{read(space)}catch(e:ApiFailure){if(SignInMemoryPolicy.ended(e.code))throw e;refused=e;emptyList()}}
  val found=if(AppPreferences.showAll(c))each{listOf(PhotoSource(it,null,api.count(it,null)))} else {
   val chosen=AppPreferences.people(c).filter{it.space in spaces}
   if(chosen.isEmpty())throw SafeFailure("Choose at least one person, or All photos.")
   val current=PersonRef.resolve(chosen,each{api.people(it)})
   if(current.isEmpty() && refused==null)throw SafeFailure("The chosen people are no longer in Synology Photos. Choose again.")
   current.map{PhotoSource(it.space,it.id,if(it.count>0)it.count else api.count(it.space,it.id))}
  }
  if(found.isEmpty())refused?.let{throw it}
  if(found.sumOf{it.count.toLong()}==0L)throw SafeFailure("No photos found for this choice.")
  return found
 }
 @Synchronized fun refresh(c: Context, force: Boolean = false, progress: ((String)->Unit)? = null, done: ((String)->Unit)? = null) {
  if(AppPreferences.demo(c)) { done?.invoke(status(c)); return }
  if(running) {
   // A changed choice must not wait behind, or be lost to, a load that began with the old one.
   if(force){restart=true;restartDone=done;restartProgress=progress} else done?.invoke("Photos are already loading.")
   return
  }
  val state = c.getSharedPreferences("state",0)
  val now = System.currentTimeMillis()
  if(!force && !RefreshPolicy.shouldFetch(now,maxOf(lastAttempt,state.getLong("attemptAt",0)),if(state.getInt("storedAs",1)<STORED_AS)0 else state.getLong("success",0),hasCompleteCache(c),state.getBoolean("poolShown",false))){done?.invoke(status(c));return}
  running = true; lastAttempt = now
  state.edit().putLong("attemptAt",now).apply()
  worker.execute {
   var message = "NAS unavailable. Keeping the previous photos."
   val created = mutableListOf<File>()
   var committed = false
   var stage = "session"
   try {
    val session = Vault(c).read() ?: throw ApiFailure(119)
    val firstApi = Synology(session.first,session.second)
    stage = "photo lists"
    // A NAS restart ends the session; a saved sign-in, if the user chose one, renews it here.
    val (api,sources)=try{firstApi to sources(c,firstApi)}catch(e:ApiFailure){
     if(!SignInMemoryPolicy.ended(e.code))throw e
     stage="sign-in renewal"
     val renewed=SavedSignIn.renew(c,session.first) ?: throw e
     stage="photo lists"
     renewed to sources(c,renewed)
    }
    val chosen=sources.filter{it.person!=null}.groupBy({it.space},{it.person!!}).mapValues{it.value.toSet()}
    val earliest=try{PhotoDatePolicy.parse(AppPreferences.earliestPhotoDay(c))}catch(_:IllegalArgumentException){null}
    val slots=RandomSlots(sources.map{it.count},java.util.Random(java.security.SecureRandom().nextLong()))
    val times=org.json.JSONObject()
    val seen=HashSet<String>()
    val deadline=android.os.SystemClock.elapsedRealtime()+PhotoPoolPolicy.LOAD_LIMIT_MS
    var bytesStored=0L;var draws=0;var troubles=0
    while(created.size<PhotoPoolPolicy.LIMIT && bytesStored<PhotoPoolPolicy.NEW_SET_BYTES && draws<PhotoPoolPolicy.MAX_DRAWS && android.os.SystemClock.elapsedRealtime()<deadline) {
     if(restart)throw SafeFailure("Starting again with the new choice.")
     val (index,offset)=slots.next() ?: break
     draws++
     val source=sources[index]
     try {
      stage="random pick"
      val item=api.itemAt(source.space,source.person,offset) ?: continue
      if(!PhotoPick.accept(item,source.person,chosen[source.space].orEmpty(),earliest))continue
      val key="${source.space.digit}${item.getInt("id")}"
      if(!seen.add(key))continue
      stage="photo download"
      val file=store(c,"$now-$key.jpg",api.thumbnail(item,source.space))
      created.add(file);bytesStored+=file.length();times.put(key,item.optLong("time"));troubles=0
      if(created.size%5==0)progress?.invoke("Loading random photos: ${created.size} of up to ${PhotoPoolPolicy.LIMIT}")
     } catch(e:Exception) {
      // One unreadable photo is skipped. An ended session or a NAS that stops answering ends the draw.
      troubles++
      val over=(e is ApiFailure && SignInMemoryPolicy.ended(e.code)) || troubles>=PhotoPoolPolicy.MAX_TROUBLES
      if(over){if(created.size>=PhotoPoolPolicy.SMALLEST_SET)break else throw e}
     }
    }
    if(restart)throw SafeFailure("Starting again with the new choice.")
    if(created.isEmpty())throw SafeFailure(if(earliest!=null)"No photos on or after the earliest date." else "No photos could be loaded for this choice.")
    // Publish a complete generation before pruning any previous files.
    val total=sources.sumOf{it.count.toLong()}
    require(state.edit().remove("diagnostic").putBoolean("poolShown",false).putInt("storedAs",STORED_AS).putLong("success",now).putString("generation", "$now-").putInt("generationCount",created.size).putString("generationOrder",org.json.JSONArray(created.map {it.name}).toString()).putString("photoTimes",times.toString()).putLong("libraryCount",total).commit())
    committed = true
    // Old launcher URI reads can safely alias into the committed set after pruning.
    val old = files(c).filter { it !in created }
    old.filter { now - it.lastModified() > 7200000 }.forEach { it.delete() }
    old.sortedByDescending { it.lastModified() }.drop(12).forEach { it.delete() }
    val what=if(AppPreferences.showAll(c))"all photos" else sources.size.let{if(it==1)"1 person" else "$it people"}
    message = "Connected. ${created.size} random photos ready, from $what (${if(sources.count{it.person!=null}>1)"up to " else ""}${java.text.NumberFormat.getIntegerInstance().format(total)} items)."
    c.sendBroadcast(Intent(WallpaperProviderContract.ACTION_WALLPAPER_PROVIDER_UPDATED).setPackage("com.spocky.projengmenu")
     .putExtra(WallpaperProviderContract.EXTRA_PROVIDER_ID,UUID).putExtra(WallpaperProviderContract.EXTRA_UPDATE_REASON,2))
   } catch(e: ApiFailure) {
    message = when(e.code) { 106,107,119 -> PhotoSignInPolicy.EXPIRED
     403,404,406 -> PhotoSignInPolicy.INCOMPLETE
     else -> "Synology refused the request (code ${e.code}). Previous photos remain." }
   } catch(e: Exception) {
    val at=e.stackTrace.firstOrNull { it.className.startsWith("org.ambienttv.home.") }
    state.edit().putString("diagnostic", "$stage: ${e.javaClass.simpleName} at ${at?.fileName}:${at?.lineNumber}").commit()
    message=when(e) {
     is SafeFailure -> e.reason
     is HttpFailure -> "NAS returned HTTP ${e.status} during $stage. Your sign-in is saved."
     is javax.net.ssl.SSLException -> "The NAS certificate is not trusted. Use a trusted HTTPS address, or local HTTP."
     is java.net.SocketTimeoutException -> "NAS timed out during $stage. Try again."
     is java.net.ConnectException, is java.net.UnknownHostException -> "Cannot reach the NAS. Check its address and network."
     is org.json.JSONException -> "NAS returned an unexpected response during $stage."
     else -> "Could not complete $stage. Your sign-in is saved."
    }
   }
   finally {
    if(!committed) created.forEach { it.delete() }
    state.edit().putString("status",message).commit()
    finish(c,message,done)
   }
  }
 }
 @Synchronized private fun finish(c:Context,message:String,done:((String)->Unit)?) {
  running=false
  if(restart){val next=restartDone;val report=restartProgress;restart=false;restartDone=null;restartProgress=null;refresh(c,true,report,next)}
  else done?.invoke(message)
 }
 /** Raised when photos are stored better than before, so a set kept by an older version is replaced early. */
 private const val STORED_AS=2
 /** Decodes a downloaded picture at screen size and stores it as a JPEG, whole or not at all. */
 private fun store(c:Context,name:String,bytes:ByteArray):File {
  val bitmap=PhotoDecoding.fit(BitmapPolicy.MAX_WIDTH,BitmapPolicy.MAX_HEIGHT){BitmapFactory.decodeByteArray(bytes,0,bytes.size,it)} ?: error("Invalid image")
  val file=File(dir(c),name);val temporary=File(dir(c),"$name.tmp")
  try {
   temporary.outputStream().use { require(bitmap.compress(Bitmap.CompressFormat.JPEG,88,it)) }
   require(temporary.length()>0 && temporary.renameTo(file))
   return file
  } finally { temporary.delete(); bitmap.recycle() }
 }
 fun hasCompleteCache(c: Context): Boolean {
  val expected=c.getSharedPreferences("state",0).getInt("generationCount",0)
  return ImagePolicy.completeGeneration(expected,currentFiles(c).size)
 }
 fun currentFiles(c: Context): List<File> {
  if(AppPreferences.demo(c))return DemoPhotos.files(c)
  val generation=c.getSharedPreferences("state",0).getString("generation","missing")!!
  val saved=try {val array=org.json.JSONArray(c.getSharedPreferences("state",0).getString("generationOrder","[]"));(0 until array.length()).map {array.getString(it)}}catch(_:Exception){emptyList()}
  return PhotoPoolPolicy.ordered(files(c).map {it.name},generation,saved).map {File(dir(c),it)}
 }
 fun current(c: Context): List<Wallpaper> {
  val weatherBucket=System.currentTimeMillis()/60000
  return TriptychPolicy.anchors(currentFiles(c)).map {
   Wallpaper("content://com.couchqueue.photos.images/${it.name}?render=6&w=$weatherBucket", WallpaperType.IMAGE, WallpaperDisplayMode.FIT_CENTER)
  }
 }
 @Synchronized fun clear(c: Context) { require(!running); Vault(c).clear(); SavedSignIn.clear(c); files(c).forEach { it.delete() }; c.getSharedPreferences("state",0).edit().clear().commit(); lastAttempt=0; WeatherRenderer.clear(c); WeatherStore.clear(c) }
}

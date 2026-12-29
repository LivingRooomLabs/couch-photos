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
  if(AppPreferences.demo(c))return "Showing demo pictures. Sign in, or add a shared folder, to use your own photos."
  val saved=c.getSharedPreferences("state",0).getString("status","Sign in to your NAS to begin.")!!
  return if(saved.startsWith("Connected") && !hasCompleteCache(c)) "Stored photos need to reload. Choose Shuffle new photos now." else saved
 }
 @Volatile private var restart=false
 @Volatile private var stopping=false
 private val interrupted get()=restart || stopping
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
 /**
  * Describes random videos from the same choice, of the NAS and of the shared folder. Videos are an extra: if the NAS will not list them, the
  * photos are used without them. Null means they could not be read, so the ones already known are kept.
  */
 private fun videos(api:Synology?,folder:List<FolderFile>,half:Boolean,sources:List<PhotoSource>,chosen:Map<PhotoSpace,Set<Int>>,earliest:Long?):List<VideoClip>? {
  val found=LinkedHashMap<String,VideoClip>()
  try {
   val counts=try{sources.map{api!!.videoCount(it.space,it.person)}}catch(e:Exception){if(folder.isEmpty())throw e;sources.map{0}}
   val slots=MixedSlots(counts,folder.size,half,java.util.Random(java.security.SecureRandom().nextLong()))
   val deadline=android.os.SystemClock.elapsedRealtime()+VideoPolicy.LOAD_LIMIT_MS;var draws=0
   while(found.size<VideoPolicy.LIMIT && draws++<VideoPolicy.MAX_DRAWS && !interrupted && android.os.SystemClock.elapsedRealtime()<deadline) {
    val (index,offset)=slots.next() ?: break
    if(index==sources.size){folder[offset].let{if(PhotoDatePolicy.keep(it.modified,earliest))found[it.key]=VideoClip.from(it)};continue}
    val source=sources[index];val item=api!!.videoAt(source.space,source.person,offset) ?: continue
    if(PhotoPick.accept(item,source.person,chosen[source.space].orEmpty(),earliest,true))found["${source.space.digit}${item.getInt("id")}"]=VideoClip.from(item,source.space)
   }
  } catch(_:Exception) { if(found.isEmpty())return null }
  return found.values.toList()
 }
 fun clips(c:Context)=if(AppPreferences.demo(c))emptyList() else VideoClip.decode(c.getSharedPreferences("state",0).getString("videos","").orEmpty())
 /** A session that works now, signed in again if the old one ended. Null when the NAS cannot be used. */
 fun session(c:Context):Synology? = try {
  Vault(c).read()?.let{saved->
   val api=Synology(saved.first,saved.second)
   try{api.itemAt(AppPreferences.spaces(c).firstOrNull() ?: PhotoSpace.PERSONAL,null,0);api}
   catch(e:ApiFailure){if(!SignInMemoryPolicy.ended(e.code))api else SavedSignIn.renew(c,saved.first)}
  }
 } catch(_:Exception) { null }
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
   var folder:SharedFolder?=null
   try {
    val origin=AppPreferences.origin(c)
    // With two places to draw from, trouble with one still leaves the other.
    var nasTrouble:Exception?=null;var folderTrouble:Exception?=null;var nas:Synology?=null;var sources=emptyList<PhotoSource>()
    if(origin.nas)try {
    val session = Vault(c).read() ?: throw ApiFailure(119)
    val firstApi = Synology(session.first,session.second)
    stage = "photo lists"
    // A NAS restart ends the session; a saved sign-in, if the user chose one, renews it here.
    val (api,lists)=try{firstApi to sources(c,firstApi)}catch(e:ApiFailure){
     if(!SignInMemoryPolicy.ended(e.code))throw e
     stage="sign-in renewal"
     val renewed=SavedSignIn.renew(c,session.first) ?: throw e
     stage="photo lists"
     renewed to sources(c,renewed)
    }
    nas=api;sources=lists
    } catch(e:Exception) { if(!origin.folder)throw e;nasTrouble=e }
    var files=SharedFolder.Index(emptyList(),emptyList(),true)
    if(origin.folder)try {
     stage="shared folder"
     progress?.invoke("Looking through the shared folder…")
     files=(SharedFolder.saved(c) ?: throw SafeFailure("Add the shared folder again.")).also{folder=it}.index{interrupted}
     if(files.photos.isEmpty() && sources.isEmpty())throw nasTrouble ?: SafeFailure("No photos found in the shared folder.")
    } catch(e:Exception) { if(sources.isEmpty())throw e;folderTrouble=e }
    val chosen=sources.filter{it.person!=null}.groupBy({it.space},{it.person!!}).mapValues{it.value.toSet()}
    val earliest=try{PhotoDatePolicy.parse(AppPreferences.earliestPhotoDay(c))}catch(_:IllegalArgumentException){null}
    val slots=MixedSlots(sources.map{it.count},files.photos.size,origin==PhotoOrigin.HALF,java.util.Random(java.security.SecureRandom().nextLong()))
    val times=org.json.JSONObject()
    val seen=HashSet<String>()
    val deadline=android.os.SystemClock.elapsedRealtime()+PhotoPoolPolicy.LOAD_LIMIT_MS
    var bytesStored=0L;var draws=0;var troubles=0;var folderTroubles=0
    while(created.size<PhotoPoolPolicy.LIMIT && bytesStored<PhotoPoolPolicy.NEW_SET_BYTES && draws<PhotoPoolPolicy.MAX_DRAWS && android.os.SystemClock.elapsedRealtime()<deadline) {
     if(interrupted)throw SafeFailure("Starting again with the new choice.")
     val (index,offset)=slots.next() ?: break
     draws++
     if(index==sources.size) {
      try {
       stage="shared folder photo"
       val found=files.photos[offset]
       if(!seen.add(found.key))continue
       val bytes=folder!!.read(found);val taken=PhotoDecoding.taken(bytes) ?: found.modified
       if(!PhotoDatePolicy.keep(taken,earliest))continue
       val file=store(c,"$now-${found.key}.jpg",PhotoDecoding.original(bytes,File(c.cacheDir,"original")) ?: error("Invalid image"))
       created.add(file);bytesStored+=file.length();times.put(found.key,taken);folderTroubles=0
       if(created.size%5==0)progress?.invoke("Loading random photos: ${created.size} of up to ${PhotoPoolPolicy.LIMIT}")
      } catch(e:Exception) {
       if(++folderTroubles>=PhotoPoolPolicy.MAX_TROUBLES){slots.loseFolder();folderTrouble=e;if(sources.isEmpty() && created.size<PhotoPoolPolicy.SMALLEST_SET)throw SafeFailure("The photos in the shared folder could not be read.")}
       // A connection lost for a moment, such as when the TV changes state, gets time to come back.
       else if(e is java.io.IOException && folder?.connected!=true)Thread.sleep(2000)
      }
      continue
     }
     val source=sources[index];val api=nas!!
     try {
      stage="random pick"
      val item=api.itemAt(source.space,source.person,offset) ?: continue
      if(!PhotoPick.accept(item,source.person,chosen[source.space].orEmpty(),earliest))continue
      val key="${source.space.digit}${item.getInt("id")}"
      if(!seen.add(key))continue
      stage="photo download"
      val file=store(c,"$now-$key.jpg",screenSize(api.thumbnail(item,source.space)))
      created.add(file);bytesStored+=file.length();times.put(key,item.optLong("time"));troubles=0
      if(created.size%5==0)progress?.invoke("Loading random photos: ${created.size} of up to ${PhotoPoolPolicy.LIMIT}")
     } catch(e:Exception) {
      // One unreadable photo is skipped. An ended session or a NAS that stops answering ends the draw.
      troubles++
      val over=(e is ApiFailure && SignInMemoryPolicy.ended(e.code)) || troubles>=PhotoPoolPolicy.MAX_TROUBLES
      if(over){if(created.size>=PhotoPoolPolicy.SMALLEST_SET)break else throw e}
     }
    }
    if(interrupted)throw SafeFailure("Starting again with the new choice.")
    val wanted=AppPreferences.videoEvery(c)>0
    if(wanted && created.isNotEmpty())progress?.invoke("Looking for videos…")
    stage="video list"
    val clips=if(wanted && created.isNotEmpty())videos(nas,files.videos,origin==PhotoOrigin.HALF,sources,chosen,earliest) else emptyList()
    if(interrupted)throw SafeFailure("Starting again with the new choice.")
    if(created.isEmpty())throw SafeFailure(if(earliest!=null)"No photos on or after the earliest date." else "No photos could be loaded for this choice.")
    // Publish a complete generation before pruning any previous files.
    val total=sources.sumOf{it.count.toLong()}+files.photos.size+files.videos.size
    require(state.edit().remove("diagnostic").putBoolean("poolShown",false).putInt("storedAs",STORED_AS).putLong("success",now).putString("generation", "$now-").putInt("generationCount",created.size).putString("generationOrder",org.json.JSONArray(created.map {it.name}).toString()).putString("photoTimes",times.toString()).putLong("libraryCount",total).apply{if(clips!=null)putString("videos",VideoClip.encode(clips))}.commit())
    committed = true
    // Old launcher URI reads can safely alias into the committed set after pruning.
    val old = files(c).filter { it !in created }
    old.filter { now - it.lastModified() > 7200000 }.forEach { it.delete() }
    old.sortedByDescending { it.lastModified() }.drop(12).forEach { it.delete() }
    val what=listOfNotNull(if(sources.isEmpty())null else if(AppPreferences.showAll(c))"all photos" else sources.size.let{if(it==1)"1 person" else "$it people"},
     if(files.photos.isEmpty())null else if(files.complete)"the shared folder" else "part of the shared folder").joinToString(" and ")
    val missing=(if(nasTrouble==null)"" else " Synology Photos could not be used.")+
     (if(folderTrouble==null)"" else if(files.photos.isEmpty())" The shared folder could not be used"+((folderTrouble as? SafeFailure)?.reason?.let{": $it"} ?: ".") else " The connection to the shared folder was lost partway.")
    message = "Connected. ${created.size} random photos${if(!wanted)"" else if(clips==null)" (videos could not be listed)" else if(clips.isEmpty())" (no videos found)" else if(clips.size==1)" and 1 video" else " and ${clips.size} videos"} ready, from $what (${if(sources.count{it.person!=null}>1)"up to " else ""}${java.text.NumberFormat.getIntegerInstance().format(total)} items).$missing"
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
    folder?.close()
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
 private fun screenSize(bytes:ByteArray)=PhotoDecoding.fit(BitmapPolicy.MAX_WIDTH,BitmapPolicy.MAX_HEIGHT){BitmapFactory.decodeByteArray(bytes,0,bytes.size,it)} ?: error("Invalid image")
 /** Stores a picture as a JPEG, whole or not at all. */
 private fun store(c:Context,name:String,bitmap:Bitmap):File {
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
 /** Ends a load that is under way and waits for it, so that a new sign-in is not refused. Not for the screen's thread. */
 fun stop() {
  stopping=true
  try { val end=android.os.SystemClock.elapsedRealtime()+25_000; while(running && android.os.SystemClock.elapsedRealtime()<end)Thread.sleep(50) } finally { stopping=false }
 }
 @Synchronized fun clear(c: Context) { require(!running); Vault(c).clear(); SavedSignIn.clear(c); files(c).forEach { it.delete() }; c.getSharedPreferences("state",0).edit().clear().commit(); lastAttempt=0; WeatherRenderer.clear(c); WeatherStore.clear(c) }
}

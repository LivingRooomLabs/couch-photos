// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import java.util.Random

/** Where a Windows-style shared folder is: \\host\share\path. Like http://, it must be on the home network. */
data class FolderPlace(val host:String,val port:Int,val share:String,val path:String) {
 override fun toString()="\\\\$host"+(if(port==PORT)"" else ":$port")+"\\$share"+(if(path.isEmpty())"" else "\\$path")
 companion object {
  const val PORT=445
  /** Accepts \\host\share\path, //host/share/path and smb://host/share/path. Throws IllegalArgumentException for anything else. */
  fun parse(text:String):FolderPlace {
   val parts=text.trim().replace(Regex("^smb:",RegexOption.IGNORE_CASE),"").replace('/','\\').trim('\\').split('\\').map{it.trim()}.filter{it.isNotEmpty()}
   require(parts.size>=2 && parts.none{it=="." || it==".."})
   val host=parts[0].substringBefore(':');val port=if(':' in parts[0])parts[0].substringAfter(':').toIntOrNull() else PORT
   require(port!=null && port in 1..65535 && (ConnectionPolicy.isPrivateIpv4(host) || ConnectionPolicy.isLocalName(host)))
   require(parts.drop(1).none{part->part.any{it in "<>:\"|?*" || it<' '}})
   return FolderPlace(host,port,parts[1],parts.drop(2).joinToString("\\"))
  }
 }
}

/** A photo or video in the shared folder. [modified] is in seconds. */
data class FolderFile(val path:String,val modified:Long,val size:Long) {
 /** A number that stays the same for the same file, used in the name of the copy kept on the TV. */
 val key get()="3"+java.util.zip.CRC32().apply{update(path.lowercase().toByteArray(Charsets.UTF_8))}.value
}

object FolderPolicy {
 const val MAX_FILES=100_000
 const val LIST_LIMIT_MS=90_000L
 const val MAX_PHOTO_BYTES=40L*1024*1024
 private val photos=setOf("jpg","jpeg","heic","heif","webp")
 private val videos=setOf("mp4","m4v","mov","mkv","webm","3gp")
 private fun ending(name:String)=name.substringAfterLast('.',"").lowercase()
 private fun hidden(name:String)=name.startsWith(".") || name.startsWith("@") || name.startsWith("#") || name.startsWith("$") || name.equals("System Volume Information",true)
 /** Folders that hold thumbnails, deleted files or system data rather than pictures. */
 fun enter(folder:String)=!hidden(folder)
 fun photo(name:String)=!hidden(name) && ending(name) in photos
 fun video(name:String)=!hidden(name) && ending(name) in videos
 /** A camera's own date, such as 2021:03:14 09:26:53, as wall-clock seconds; null if missing or impossible. */
 fun taken(exif:String?):Long? {
  val parts=Regex("""(\d{4}):(\d{2}):(\d{2}) (\d{2}):(\d{2}):(\d{2})""").matchEntire(exif?.trim().orEmpty())?.groupValues?.drop(1)?.map{it.toInt()} ?: return null
  return try{java.time.LocalDateTime.of(parts[0],parts[1],parts[2],parts[3],parts[4],parts[5]).toEpochSecond(java.time.ZoneOffset.UTC).takeIf{it>0}}catch(_:java.time.DateTimeException){null}
 }
}

/** Where the photos come from when both Synology Photos and a shared folder are set up. */
enum class PhotoOrigin(val label:String,val nas:Boolean,val folder:Boolean) {
 HALF("Both, half from each",true,true),
 BOTH("Both, every photo equally likely",true,true),
 NAS("Synology Photos only",true,false),
 FOLDER("Shared folder only",false,true);
 companion object {
  /** What can really be used: a choice between two makes sense only when both are there. */
  fun usable(chosen:PhotoOrigin?,hasNas:Boolean,hasFolder:Boolean)=if(hasNas && hasFolder)chosen ?: HALF else if(hasFolder)FOLDER else NAS
 }
}

/**
 * Draws random positions from the NAS's lists and from the shared folder, never the same twice. The folder has the
 * number after the last list. With [half], each side is drawn about equally often until one runs out.
 */
class MixedSlots(nas:List<Int>,folder:Int,private val half:Boolean,private val random:Random) {
 private val folderIndex=nas.size
 private val together=RandomSlots(nas+folder,random)
 private val nasOnly=RandomSlots(nas,random)
 private val folderOnly=RandomSlots(listOf(folder),random)
 private var folderLost=false
 /** Stops drawing from a folder that no longer answers. */
 fun loseFolder(){folderLost=true}
 fun next():Pair<Int,Int>? {
  fun fromFolder()=if(folderLost)null else folderOnly.next()?.let{folderIndex to it.second}
  if(half)return if(random.nextBoolean())fromFolder() ?: nasOnly.next() else nasOnly.next() ?: fromFolder()
  while(true){val slot=together.next() ?: return null;if(slot.first!=folderIndex || !folderLost)return slot}
 }
}

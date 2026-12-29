// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/** Reads a Windows-style shared folder. It never writes. Every call uses the network, so none belongs on the screen's thread. */
class SharedFolder(val place:FolderPlace,private val user:String,private val password:String):Closeable {
 class Index(val photos:List<FolderFile>,val videos:List<FolderFile>,val complete:Boolean)
 private val client=SMBClient(SmbConfig.builder().withTimeout(10,TimeUnit.SECONDS).withSoTimeout(30,TimeUnit.SECONDS).build())
 private var share:DiskShare?=null
 val connected @Synchronized get()=share?.isConnected==true
 @Synchronized private fun disk():DiskShare {
  share?.takeIf{it.isConnected}?.let{return it}
  val address=if(ConnectionPolicy.isPrivateIpv4(place.host))place.host else java.net.InetAddress.getAllByName(place.host).mapNotNull{it.hostAddress}.firstOrNull{ConnectionPolicy.isPrivateIpv4(it)} ?: throw java.net.UnknownHostException()
  val login=if(user.isBlank())AuthenticationContext.guest() else AuthenticationContext(user.substringAfterLast('\\'),password.toCharArray(),if('\\' in user)user.substringBeforeLast('\\') else "")
  return (client.connect(address,place.port).authenticate(login).connectShare(place.share) as? DiskShare ?: throw IOException("Not a folder")).also{share=it}
 }
 private fun full(path:String)=listOf(place.path,path).filter{it.isNotEmpty()}.joinToString("\\")
 /** Proves the folder can be opened. */
 fun check(){explained{disk().list(place.path,"*").size}}
 /** Every photo and video in the folder and the folders inside it, up to a limit of number and time. */
 fun index(stop:()->Boolean={false}):Index = explained {
  val photos=mutableListOf<FolderFile>();val videos=mutableListOf<FolderFile>();val waiting=mutableListOf("")
  val end=System.currentTimeMillis()+FolderPolicy.LIST_LIMIT_MS;val random=java.util.Random()
  var first=true
  while(waiting.isNotEmpty() && photos.size+videos.size<FolderPolicy.MAX_FILES && System.currentTimeMillis()<end && !stop()) {
   // In random order, so that a folder too large to list whole is not always represented by the same part.
   val folder=waiting.removeAt(random.nextInt(waiting.size))
   val found=try{disk().list(full(folder),"*")}catch(e:SMBApiException){if(first)throw e;continue}
   first=false
   for(entry in found) {
    val name=entry.fileName;if(name=="." || name=="..")continue
    val path=if(folder.isEmpty())name else "$folder\\$name"
    if(entry.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value!=0L) {
     // Links to other folders are not followed, so the search always ends.
     if(entry.fileAttributes and FileAttributes.FILE_ATTRIBUTE_REPARSE_POINT.value==0L && FolderPolicy.enter(name))waiting.add(path)
    } else if(entry.endOfFile>0) {
     val file=FolderFile(path,entry.lastWriteTime.toEpochMillis()/1000,entry.endOfFile)
     if(FolderPolicy.photo(name))photos.add(file) else if(FolderPolicy.video(name))videos.add(file)
    }
   }
  }
  Index(photos,videos,waiting.isEmpty())
 }
 fun open(path:String):File = disk().openFile(full(path),EnumSet.of(AccessMask.GENERIC_READ),null,EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),SMB2CreateDisposition.FILE_OPEN,null)
 fun read(file:FolderFile):ByteArray {
  require(file.size<=FolderPolicy.MAX_PHOTO_BYTES)
  try{return whole(file)}catch(e:SMBApiException){throw e}catch(e:Exception) {
   // The connection may be dead without saying so; the next read opens a new one.
   synchronized(this){share?.let{try{it.treeConnect.session.connection.close(true)}catch(_:Exception){}};share=null}
   throw e as? IOException ?: IOException(e)
  }
 }
 private fun whole(file:FolderFile):ByteArray {
  open(file.path).use{source->
   val bytes=ByteArray(file.size.toInt());var at=0
   while(at<bytes.size){val n=source.read(bytes,at.toLong(),at,minOf(bytes.size-at,1 shl 20));if(n<=0)throw IOException("File ended early");at+=n}
   return bytes
  }
 }
 override fun close(){try{client.close()}catch(_:Exception){}}
 companion object {
  private fun vault(c:Context)=Vault(c,"folder","couch-photos-folder")
  fun has(c:Context)=vault(c).read()!=null
  /** The saved address and user name, for the settings. The password stays in the vault. */
  fun details(c:Context):Pair<String,String>? = vault(c).read()?.let{it.first to (try{JSONObject(it.second).optString("u")}catch(_:Exception){""})}
  fun saved(c:Context):SharedFolder? = vault(c).read()?.let{(address,rest)->
   try{val json=JSONObject(rest);SharedFolder(FolderPlace.parse(address),json.getString("u"),json.getString("p"))}catch(_:Exception){null}
  }
  fun forget(c:Context)=vault(c).clear()
  /** Tries the folder and saves it only if it opens. Returns what to tell the user, and whether it was saved. */
  fun save(c:Context,address:String,user:String,password:String):Pair<String,Boolean> {
   val place=try{FolderPlace.parse(address)}catch(_:IllegalArgumentException){return "That folder address will not work. Use one like \\\\192.168.1.20\\photos or \\\\synology\\photos\\Family." to false}
   // An empty password for the same folder and user means: keep the one already saved.
   val old=vault(c).read()
   val kept=if(password.isEmpty() && old?.first==place.toString())try{JSONObject(old.second).let{if(it.getString("u")==user.trim())it.getString("p") else ""}}catch(_:Exception){""} else password
   try{SharedFolder(place,user.trim(),kept).use{it.check()}}catch(e:SafeFailure){return e.reason to false}
   vault(c).save(place.toString(),JSONObject().put("u",user.trim()).put("p",kept).toString())
   return "Shared folder saved." to true
  }
  /** Turns the library's errors into sentences for the TV. */
  private fun <T> explained(work:()->T):T = try{work()}catch(e:SafeFailure){throw e}catch(e:Exception) {
   val status=generateSequence<Throwable>(e){it.cause}.filterIsInstance<SMBApiException>().firstOrNull()?.status?.name.orEmpty()
   throw SafeFailure(when {
    status.contains("LOGON") || status.contains("PASSWORD") || status.contains("ACCOUNT") -> "The shared folder refused the username or password."
    status=="STATUS_ACCESS_DENIED" -> "This user may not open the shared folder."
    status=="STATUS_BAD_NETWORK_NAME" -> "There is no shared folder with that name on that device."
    status.contains("NOT_FOUND") || status.contains("NOT_A_DIRECTORY") -> "That folder was not found inside the share."
    else -> "Cannot reach the shared folder. Check its address, and that the device is on."
   })
  }
 }
}

/** Lets the video player read one file of a shared folder as it plays. */
internal class FolderVideo(private val folder:SharedFolder,private val path:String):BaseDataSource(true) {
 class Factory(private val folder:SharedFolder,private val path:String):DataSource.Factory{override fun createDataSource()=FolderVideo(folder,path)}
 private var file:File?=null
 private var uri:Uri?=null
 private var at=0L
 private var left=0L
 /** Read ahead in large pieces: every request to the other device costs a round trip. */
 private val piece=ByteArray(1 shl 20)
 private var pieceAt=0
 private var pieceEnd=0
 override fun open(spec:DataSpec):Long {
  transferInitializing(spec)
  val opened=folder.open(path);file=opened;uri=spec.uri
  val size=opened.fileInformation.standardInformation.endOfFile
  if(spec.position>size)throw androidx.media3.datasource.DataSourceException(androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
  at=spec.position;pieceAt=0;pieceEnd=0
  left=if(spec.length==C.LENGTH_UNSET.toLong())size-at else minOf(spec.length,size-at)
  transferStarted(spec)
  return left
 }
 override fun read(target:ByteArray,offset:Int,length:Int):Int {
  if(length==0)return 0
  if(left==0L)return C.RESULT_END_OF_INPUT
  if(pieceAt==pieceEnd) {
   val n=try{file!!.read(piece,at,0,minOf(piece.size.toLong(),left).toInt())}catch(e:RuntimeException){throw IOException(e)}
   if(n<=0)throw java.io.EOFException()
   pieceAt=0;pieceEnd=n;at+=n
  }
  val n=minOf(length,pieceEnd-pieceAt)
  piece.copyInto(target,offset,pieceAt,pieceAt+n);pieceAt+=n;left-=n
  bytesTransferred(n)
  return n
 }
 override fun getUri()=uri
 override fun close(){val was=file;file=null;uri=null;if(was!=null){try{was.close()}catch(_:Exception){};transferEnded()}}
}

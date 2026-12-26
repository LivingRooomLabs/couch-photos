// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder

class SynologyTest {
 private fun withServer(response: String, test: (Synology, ()->Map<String,String>)->Unit) {
  var request = emptyMap<String,String>()
  val server=ServerSocket(0)
  val serving=thread(isDaemon=true) {
   server.accept().use { socket ->
    val reader=socket.getInputStream().bufferedReader()
    val startLine=reader.readLine()
    var hasCookie=false
    var length=0
    while(true) {
     val line=reader.readLine() ?: break
     if(line.isEmpty()) break
     if(line.equals("Cookie: id=test-session",true)) hasCookie=true
     if(line.startsWith("Content-Length:",true)) length=line.substringAfter(':').trim().toInt()
    }
    val body=CharArray(length); var n=0
    while(n<length) { val count=reader.read(body,n,length-n); if(count<0) break; n+=count }
    val encoded=if(startLine.startsWith("GET ")) startLine.substringAfter('?').substringBefore(' ') else String(body)
    request=encoded.split('&').associate {
     val p=it.split('=',limit=2); URLDecoder.decode(p[0],"UTF-8") to URLDecoder.decode(p[1],"UTF-8")
    } + mapOf("__method" to startLine.substringBefore(' '), "__cookie" to hasCookie.toString())
    val bytes=response.toByteArray()
    socket.getOutputStream().apply {
     write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
     write(bytes); flush()
    }
   }
  }
  try { test(Synology("http://127.0.0.1:${server.localPort}","test-session")) { request } } finally { server.close(); serving.join(1000) }
 }
 /** A small stand-in NAS that answers every request through [answer], with the fields it was sent. */
 private fun withNas(answer:(Map<String,String>)->String,test:(Synology,List<Map<String,String>>)->Unit) {
  val seen=java.util.Collections.synchronizedList(mutableListOf<Map<String,String>>());val server=ServerSocket(0)
  thread(isDaemon=true){while(true){val socket=try{server.accept()}catch(_:Exception){break};socket.use{
   val reader=it.getInputStream().bufferedReader();reader.readLine();var length=0
   while(true){val line=reader.readLine() ?: break;if(line.isEmpty())break;if(line.startsWith("Content-Length:",true))length=line.substringAfter(':').trim().toInt()}
   val body=CharArray(length);var n=0;while(n<length){val c=reader.read(body,n,length-n);if(c<0)break;n+=c}
   val fields=String(body).split('&').associate{p->URLDecoder.decode(p.substringBefore('='),"UTF-8") to URLDecoder.decode(p.substringAfter('='),"UTF-8")}
   seen.add(fields);val bytes=answer(fields).toByteArray()
   it.getOutputStream().apply{write("HTTP/1.1 200 OK\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray());write(bytes);flush()}
  }}}
  try{test(Synology("http://127.0.0.1:${server.localPort}","s"),seen)}finally{server.close()}
 }
 @Test fun namedPeopleAreReadPageByPageInEitherSpace() = withNas({f->
  val from=f.getValue("offset").toInt();val rows=(from until minOf(from+100,130)).joinToString(","){"""{"id":$it,"name":"${if(it%2==0)"P$it" else ""}","item_count":$it}"""}
  """{"success":true,"data":{"list":[$rows]}}"""}) {api,seen->
  val people=api.people(PhotoSpace.SHARED)
  assertEquals(65,people.size);assertEquals(PersonRef(PhotoSpace.SHARED,128,"P128",128),people.last())
  assertTrue(seen.all{it["api"]=="SYNO.FotoTeam.Browse.Person"})
 }
 @Test fun oneItemIsAskedForByPositionAndPerson() = withNas({"""{"success":true,"data":{"list":[{"id":5}]}}"""}) {api,seen->
  assertEquals(5,api.itemAt(PhotoSpace.PERSONAL,7,1234)!!.getInt("id"))
  assertEquals(listOf("SYNO.Foto.Browse.Item","7","1234","1"),listOf("api","person_id","offset","limit").map{seen.single()[it]})
  api.itemAt(PhotoSpace.PERSONAL,null,3);assertFalse(seen.last().containsKey("person_id"))
 }
 @Test fun sizeIsFoundEvenIfTheNasWillNotCount() {
  for(size in listOf(0,1,2,3,777,4096))withNas({f->if(f["method"]=="count")"""{"success":false,"error":{"code":103}}""" else """{"success":true,"data":{"list":[${if(f.getValue("offset").toInt()<size)"{\"id\":1}" else ""}]}}"""}) {api,_->
   assertEquals(size,api.count(PhotoSpace.PERSONAL,null))}
  withNas({"""{"success":true,"data":{"count":42}}"""}) {api,seen->assertEquals(42,api.count(PhotoSpace.SHARED,null));assertEquals(1,seen.size)}
 }
 @Test fun olderNasVersionIsNegotiatedOnlyOnce() = withNas({f->when{
   f["api"]=="SYNO.API.Info"->"""{"success":true,"data":{"SYNO.Foto.Browse.Item":{"path":"entry.cgi","minVersion":1,"maxVersion":1}}}"""
   f["version"]=="7"->"""{"success":false,"error":{"code":104}}"""
   else->"""{"success":true,"data":{"list":[{"id":5}]}}"""}}) {api,seen->
  repeat(5){assertNotNull(api.itemAt(PhotoSpace.PERSONAL,null,it))};assertEquals(7,seen.size)
 }
 @Test fun endedSessionIsReported() = withNas({"""{"success":false,"error":{"code":119}}"""}) {api,_->
  assertEquals(119,assertThrows(ApiFailure::class.java){api.people(PhotoSpace.PERSONAL)}.code);assertEquals(119,assertThrows(ApiFailure::class.java){api.count(PhotoSpace.PERSONAL,null)}.code)
 }
 @Test fun thumbnailUsesGetCookieAndUnitId() = withServer("JPEGTEST") { api,request ->
  val item=org.json.JSONObject("""{"id":1,"additional":{"thumbnail":{"unit_id":2,"cache_key":"test-cache","xl":"ready"}}}""")
  assertEquals("JPEGTEST",String(api.thumbnail(item)))
  assertEquals("GET",request()["__method"]); assertEquals("true",request()["__cookie"])
  assertEquals("2",request()["id"]); assertEquals("xl",request()["size"])
  assertEquals("1",request()["version"]); assertEquals("download",request()["mode"])
  assertFalse(request().containsKey("_sid"))
 }
 @Test fun thumbnailAuthFailureIsRecognized() = withServer("""{"success":false,"error":{"code":119}}""") { api,_ ->
  assertEquals(119,assertThrows(ApiFailure::class.java) { api.thumbnail(org.json.JSONObject("""{"id":1}""")) }.code)
 }
 @Test fun baseRejectsEmbeddedCredentialsAndUntrustedHttp() {
  assertThrows(IllegalArgumentException::class.java) { Synology.validateBase("https://user:pass@example.com") }
  assertThrows(IllegalArgumentException::class.java) { Synology.validateBase("http://example.com") }
  assertEquals("http://10.0.0.2:5000",Synology.validateBase("http://10.0.0.2:5000/"))
 }
}

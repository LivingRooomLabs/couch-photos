// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
/**
 * Runs only while the settings screen is open. Answers only under a one-time code shown on the TV. [page] gets
 * the part of the path after the code and the submitted form, or null when the page was only opened, and returns
 * the page to show. Plain HTTP on the local network: the same trust as typing on a shared screen, and stated on
 * the TV. Nothing received is stored or logged here.
 */
class PhoneSignInServer(private val page:(String,List<Pair<String,String>>?)->String) {
 private val code=PhoneSignInPolicy.code(java.security.SecureRandom())
 val root="/$code"
 @Volatile private var socket:ServerSocket?=null
 private val wrong=java.util.concurrent.atomic.AtomicInteger()
 /** The address to open on the phone, or null when the TV has no local network address or no free port. */
 fun start():String? {
  val host=localAddress() ?: return null
  socket?.takeIf{!it.isClosed}?.let{return "http://$host:${it.localPort}$root"}
  val server=(8765..8769).firstNotNullOfOrNull{try{ServerSocket(it)}catch(_:Exception){null}} ?: return null
  socket=server
  // Browsers open spare connections, so one silent connection must not hold up the others.
  val workers=java.util.concurrent.ThreadPoolExecutor(4,4,10,java.util.concurrent.TimeUnit.SECONDS,java.util.concurrent.LinkedBlockingQueue(16),java.util.concurrent.ThreadPoolExecutor.DiscardPolicy()).apply{allowCoreThreadTimeOut(true)}
  Thread({
   while(!server.isClosed){
    val client=try{server.accept()}catch(_:Exception){break}
    workers.execute{
     try{client.soTimeout=5000;serve(client)}catch(_:Exception){}finally{try{client.close()}catch(_:Exception){}}
     if(wrong.get()>=PhoneSignInPolicy.MAX_WRONG)stop()
    }
   }
   workers.shutdown()
  },"phone-sign-in").apply{isDaemon=true}.start()
  return "http://$host:${server.localPort}$root"
 }
 fun stop(){try{socket?.close()}catch(_:Exception){};socket=null}
 private fun localAddress():String? = try{
  NetworkInterface.getNetworkInterfaces().toList().filter{it.isUp && !it.isLoopback}.flatMap{it.inetAddresses.toList()}
   .firstOrNull{it is Inet4Address && it.isSiteLocalAddress}?.hostAddress
 }catch(_:Exception){null}
 private fun serve(client:Socket){
  val input=client.getInputStream();val head=java.io.ByteArrayOutputStream()
  // Read up to the blank line that ends the headers.
  while(head.size()<PhoneSignInPolicy.MAX_HEAD){
   val b=input.read();if(b<0)break
   head.write(b)
   val a=head.toByteArray();val n=a.size
   if(n>=4 && a[n-4]=='\r'.code.toByte() && a[n-3]=='\n'.code.toByte() && a[n-2]=='\r'.code.toByte() && a[n-1]=='\n'.code.toByte())break
  }
  val lines=String(head.toByteArray(),Charsets.ISO_8859_1).split("\r\n")
  val target=PhoneSignInPolicy.target(lines.firstOrNull().orEmpty())
  val out=client.getOutputStream()
  val place=target?.second?.let{PhoneSignInPolicy.place(root,it)}
  if(target==null || place==null){if(target==null || !PhoneSignInPolicy.iconRequest(target.second))wrong.incrementAndGet();out.write(PhoneSignInPolicy.response("404 Not Found","Not found"));out.flush();return}
  if(target.first=="GET"){out.write(PhoneSignInPolicy.response("200 OK",page(place,null)));out.flush();return}
  val length=PhoneSignInPolicy.contentLength(lines.drop(1))
  if(length<=0 || length>PhoneSignInPolicy.MAX_BODY){out.write(PhoneSignInPolicy.response("400 Bad Request","Please go back and fill in the form."));out.flush();return}
  val body=ByteArray(length);var read=0
  while(read<length){val n=input.read(body,read,length-read);if(n<0)break;read+=n}
  val fields=PhoneSignInPolicy.fields(String(body,0,read,Charsets.UTF_8))
  body.fill(0)
  out.write(PhoneSignInPolicy.response("200 OK",page(place,fields)));out.flush()
 }
}

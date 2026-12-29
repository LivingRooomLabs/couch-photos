// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home
import java.net.URLDecoder
/**
 * Typing a password with a TV remote is slow, so the sign-in screen can also take it from a phone on the same
 * network: the TV shows a one-time address, the phone opens a small form there, and the form goes straight to
 * the TV. These are the parts of that exchange that need no network.
 */
object PhoneSignInPolicy {
 const val MAX_HEAD=8192
 const val MAX_BODY=65536
 const val MAX_WRONG=20
 private const val LETTERS="abcdefghjkmnpqrstuvwxyz23456789"
 /** A short one-time path, without characters that are easy to confuse when read off a TV. */
 fun code(random:java.util.Random)=(1..6).map{LETTERS[random.nextInt(LETTERS.length)]}.joinToString("")
 /** Method and path of a request line; null for anything but a plain GET or POST. */
 fun target(line:String):Pair<String,String>? {
  val parts=line.trim().split(" ")
  if(parts.size!=3 || parts[0] !in listOf("GET","POST") || !parts[2].startsWith("HTTP/1."))return null
  return parts[0] to parts[1].substringBefore('?')
 }
 fun contentLength(headers:List<String>):Int=headers.firstOrNull{it.startsWith("content-length:",true)}?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
 /** Every submitted field in order; ticked boxes share a name. */
 fun fields(body:String):List<Pair<String,String>> = body.split('&').mapNotNull{
  val key=it.substringBefore('=',"");if(key.isEmpty())null else try{URLDecoder.decode(key,"UTF-8") to URLDecoder.decode(it.substringAfter('='),"UTF-8")}catch(_:Exception){null}
 }
 fun form(body:String):Map<String,String> = fields(body).toMap()
 /** What follows the one-time code in a path: "", "signin" or "folder". Null for anything else. */
 fun place(root:String,path:String):String?=when(path){root->"";"$root/signin"->"signin";"$root/folder"->"folder";else->null}
 /** Browsers ask for these by themselves; they are no sign of someone guessing the code. */
 fun iconRequest(path:String)=path=="/favicon.ico" || path.startsWith("/apple-touch-icon")
 /** The three fields, or null when the username or password is missing. */
 fun signIn(form:Map<String,String>):Triple<String,String,String>? {
  val user=form["u"].orEmpty().trim();val pass=form["p"].orEmpty()
  return if(user.isEmpty() || pass.isEmpty())null else Triple(user,pass,form["o"].orEmpty().trim())
 }
 private fun shell(body:String)="<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Couch Photos</title><link rel=\"icon\" href=\"data:,\">"+
  "<style>body{font:18px system-ui,sans-serif;background:#0f2f4f;color:#e3eef8;margin:0;padding:24px;max-width:480px}input,button{font:inherit;width:100%;box-sizing:border-box;padding:12px;margin:6px 0 16px;border-radius:8px;border:1px solid #314e6a;background:#22405d;color:#e3eef8}button{background:#e3eef8;color:#0f2f4f;border:0;font-weight:600}p{color:#9fb1c2}a{color:#e8703a}h3{margin:28px 0 8px}input[type=checkbox],input[type=radio]{width:22px;height:22px;margin:0 12px 0 0;accent-color:#e8703a;flex:none}label.c{display:flex;align-items:center;padding:12px;margin:6px 0;border-radius:8px;border:1px solid #314e6a;background:#22405d}.s{position:sticky;bottom:0;background:#0f2f4f;padding-top:8px}</style></head><body>"+body+"</body></html>"
 private fun escape(text:String)=text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;")
 private fun said(note:String)=if(note.isEmpty())"" else "<p><b>"+escape(note)+"</b></p>"
 private fun choice(kind:String,name:String,value:String,text:String,on:Boolean)="<label class=\"c\"><input type=\"$kind\" name=\"$name\" value=\""+escape(value)+"\""+(if(on)" checked" else "")+">"+escape(text)+"</label>"
 /** The sign-in form, with the NAS address already on the TV filled in. */
 fun page(note:String="",address:String="",http:Boolean=false,root:String="")=shell("<h2>Sign in to your NAS</h2>"+said(note)+
  "<p>This goes straight to your TV over your home network, not encrypted. It is not sent anywhere else.</p>"+
  "<form method=\"post\" autocomplete=\"off\"><label>NAS address, such as http://192.168.1.20:5000<input name=\"a\" inputmode=\"url\" autocapitalize=\"none\" autocorrect=\"off\" required value=\""+escape(address)+"\"></label>"+
  choice("checkbox","h","1","Allow a local http:// address (not encrypted)",http)+
  "<label>Synology username<input name=\"u\" autocapitalize=\"none\" autocorrect=\"off\" required></label>"+
  "<label>Password<input name=\"p\" type=\"password\" required></label><label>Verification code, only if you use one<input name=\"o\" inputmode=\"numeric\"></label><button>Sign in on the TV</button></form>"+(if(root.isEmpty())"" else "<p><a href=\"$root/folder\">Use a shared folder instead</a></p>"))
 /** The shared folder form. The password is never sent back to the phone. */
 fun folder(root:String,note:String,address:String,user:String,saved:Boolean)=shell("<h2>Shared folder</h2>"+said(note)+
  "<p>Photos and videos from a folder shared by a PC or NAS on your home network. What you type goes straight to your TV, not encrypted.</p>"+
  "<form method=\"post\" action=\"$root/folder\" autocomplete=\"off\"><label>Folder address, such as \\\\192.168.1.20\\photos<input name=\"a\" autocapitalize=\"none\" autocorrect=\"off\" required value=\""+escape(address)+"\"></label>"+
  "<label>Username, blank if none is needed<input name=\"u\" autocapitalize=\"none\" autocorrect=\"off\" value=\""+escape(user)+"\"></label><label>Password"+(if(saved)", blank to keep the saved one" else "")+"<input name=\"p\" type=\"password\"></label><button>Save to the TV</button></form>"+
  (if(saved)"<form method=\"post\" action=\"$root/folder\"><button name=\"remove\" value=\"1\">Remove the shared folder</button></form>" else "")+"<p><a href=\"$root\">Photo settings</a></p>")
 /** What the TV said about the sign-in, with ways onward. */
 fun result(answer:String,root:String="")=shell("<h2>Your TV says</h2>"+said(answer)+"<p>If your account uses a verification code, enter the current code together with the password.</p><p><a href=\"$root\">Photo settings</a></p><p><a href=\"$root/signin\">Back to sign-in</a></p>")

 class Option(val value:String,val text:String,val on:Boolean)
 /** The TV's photo settings as a phone page. */
 fun settings(root:String,note:String,status:String,all:Boolean,people:List<Option>,spaces:List<Option>,times:List<Option>,layouts:List<Option>,videos:List<Option>,lengths:List<Option>,sound:Boolean,origins:List<Option> = emptyList(),nas:Boolean=true)=shell(
  "<h2>Couch Photos</h2>"+said(note)+"<p>On the TV: "+escape(status)+" <a href=\"$root\">Refresh</a></p><form method=\"post\" action=\"$root\">"+
  (if(origins.isEmpty())"" else "<h3>Where photos come from</h3>"+origins.joinToString(""){choice("radio","origin",it.value,it.text,it.on)})+
  // People and spaces belong to Synology Photos; a folder alone has neither.
  (if(!nas)"" else "<h3>What to show</h3>"+choice("radio","show","all","All photos",all)+choice("radio","show","people","Only people I choose",!all)+
  "<h3>People</h3>"+(if(people.isEmpty())"<p>No named people yet. Name faces under People in Synology Photos.</p>" else people.joinToString(""){choice("checkbox","person",it.value,it.text,it.on)})+
  "<h3>Look in</h3>"+spaces.joinToString(""){choice("checkbox","space",it.value,it.text,it.on)})+
  "<h3>How long each photo stays</h3>"+times.joinToString(""){choice("radio","seconds",it.value,it.text,it.on)}+
  "<h3>How many photos at a time</h3>"+layouts.joinToString(""){choice("radio","layout",it.value,it.text,it.on)}+
  "<h3>Videos</h3>"+videos.joinToString(""){choice("radio","videos",it.value,it.text,it.on)}+
  "<h3>Longest a video plays</h3>"+lengths.joinToString(""){choice("radio","length",it.value,it.text,it.on)}+choice("checkbox","sound","1","Play videos with sound",sound)+
  "<div class=\"s\"><button>Save to the TV</button></div><button name=\"shuffle\" value=\"1\">Save and shuffle new photos now</button></form><p><a href=\"$root/folder\">Shared folder</a></p><p><a href=\"$root/signin\">Sign in to Synology Photos or change NAS</a></p>")
 fun response(status:String,html:String):ByteArray {
  val body=html.toByteArray(Charsets.UTF_8)
  return ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)+body
 }
}

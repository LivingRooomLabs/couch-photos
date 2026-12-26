// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import android.content.Context
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** A layout of the screensaver: what it saves as, and the number of photos it holds. */
internal class PhotoLayout(val text:String,val style:String,val amount:Int) {
 val key get()="$style-$amount"
 companion object {
  val all=listOf(
   PhotoLayout("1 photo, full screen (upright photos sit side by side)","hero",0),
   PhotoLayout("3 photos, two stacked beside one large, changes one at a time","collage",3),
   PhotoLayout("4 photos, collage that changes one at a time","collage",4),
   PhotoLayout("5 photos, collage that changes one at a time","collage",5),
   PhotoLayout("6 photos, collage that changes one at a time","collage",6),
   PhotoLayout("3 to 6 photos, collage that varies the number at random","collage",CollagePolicy.MIXED),
   PhotoLayout("1 to 3 photos, framed, chosen to fit","classic",0),
   PhotoLayout("1 photo, framed","classic",1),PhotoLayout("2 photos, framed","classic",2),PhotoLayout("3 photos, framed","classic",3))
  fun current(c:Context):PhotoLayout {
   val prefs=c.getSharedPreferences("dream",0);val style=prefs.getString("style","hero")
   val amount=prefs.getInt(if(style=="collage")"tiles" else "columns",if(style=="collage")4 else 0)
   return all.firstOrNull{it.style==style && (style=="hero" || it.amount==amount)} ?: all[0]
  }
  fun save(c:Context,layout:PhotoLayout){c.getSharedPreferences("dream",0).edit().putString("style",layout.style).putInt(if(layout.style=="collage")"tiles" else "columns",layout.amount).apply()}
 }
}

internal object PhoneAccess {
 fun timeText(seconds:Int)=if(seconds<60)"$seconds sec" else "${seconds/60} min"
 /** A QR code with its quiet border, drawn in whole pixels so that it stays sharp. */
 fun qr(text:String,dot:Int=8):Bitmap {
  val grid=QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,0,0,mapOf(EncodeHintType.MARGIN to 4))
  val small=Bitmap.createBitmap(grid.width,grid.height,Bitmap.Config.ARGB_8888)
  for(y in 0 until grid.height)for(x in 0 until grid.width)small.setPixel(x,y,if(grid.get(x,y))CouchTheme.BG else 0xffffffff.toInt())
  return Bitmap.createScaledBitmap(small,grid.width*dot,grid.height*dot,false)
 }
 /** The settings page for the phone, from what is saved on the TV. */
 fun page(c:Context,root:String,note:String,status:String):String {
  val known=AppPreferences.knownPeople(c).sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER){it.name})
  val chosen=PersonRef.resolve(AppPreferences.people(c),known).map{it.key}.toSet()
  return PhoneSignInPolicy.settings(root,note,status,AppPreferences.showAll(c),
   known.map{PhoneSignInPolicy.Option(it.key,it.name+(if(it.count>0)" · ${it.count} photos" else "")+", "+it.space.label,it.key in chosen)},
   PhotoSpace.values().map{PhoneSignInPolicy.Option(it.name,it.label,AppPreferences.useSpace(c,it))},
   AppPreferences.PHOTO_SECONDS.map{PhoneSignInPolicy.Option("$it",timeText(it),it==AppPreferences.photoSeconds(c))},
   PhotoLayout.all.map{PhoneSignInPolicy.Option(it.key,it.text,it.key==PhotoLayout.current(c).key)})
 }
 class Saved(val note:String,val reload:Boolean)
 /** Saves what the phone sent, accepting only values the page offers. [Saved.reload] says whether other photos are needed. */
 fun save(c:Context,form:List<Pair<String,String>>):Saved {
  fun values(name:String)=form.filter{it.first==name}.map{it.second}
  val all=values("show").firstOrNull()!="people"
  val known=AppPreferences.knownPeople(c);val people=known.filter{it.key in values("person")}
  val spaces=PhotoSpace.values().filter{it.name in values("space")}
  if(spaces.isEmpty())return Saved("Not saved: tick at least one space to look in.",false)
  if(!all && people.none{it.space in spaces})return Saved("Not saved: tick at least one person, or choose All photos.",false)
  val before=Triple(AppPreferences.showAll(c),PersonRef.resolve(AppPreferences.people(c),known).map{it.key}.toSet(),AppPreferences.spaces(c))
  AppPreferences.setShowAll(c,all)
  AppPreferences.savePeople(c,people)
  PhotoSpace.values().forEach{AppPreferences.setUseSpace(c,it,it in spaces)}
  values("seconds").firstOrNull()?.toIntOrNull()?.takeIf{it in AppPreferences.PHOTO_SECONDS}?.let{AppPreferences.setPhotoSeconds(c,it)}
  PhotoLayout.all.firstOrNull{it.key==values("layout").firstOrNull()}?.let{PhotoLayout.save(c,it)}
  val changed=before.first!=all || before.third!=spaces || (!all && before.second!=people.map{it.key}.toSet())
  return Saved("Saved on the TV.",changed || values("shuffle").isNotEmpty())
 }
}

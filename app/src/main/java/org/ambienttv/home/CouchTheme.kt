// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Window
import android.view.WindowManager

/** Couch Queue's dark theme, "Rust on Navy": the same colours, fonts and corner sizes as its web page. */
internal object CouchTheme {
 const val BG=0xff0f2f4f.toInt()
 const val SURFACE=0xff22405d.toInt()
 const val INK=0xffe3eef8.toInt()
 const val MUTED=0xff9fb1c2.toInt()
 const val LINE=0xff314e6a.toInt()
 const val COUCH=0xffe8703a.toInt()
 private val fonts=HashMap<String,Typeface>()
 private fun font(c:Context,file:String,weight:Int)=synchronized(fonts){fonts.getOrPut("$file$weight"){
  try{Typeface.Builder(c.assets,"fonts/$file").setFontVariationSettings("'wght' $weight").setWeight(weight).build()}catch(_:Exception){null} ?: Typeface.DEFAULT
 }}
 /** Space Grotesk, for the name, headings and the clock. */
 fun brand(c:Context,weight:Int=500)=font(c,"space_grotesk.ttf",weight)
 /** IBM Plex Sans, for everything else. */
 fun sans(c:Context,weight:Int=400)=font(c,"ibm_plex_sans.ttf",weight)
 /** A button, field or choice: a surface with a thin line, and a rust outline while the remote is on it. */
 fun control(density:Float,primary:Boolean=false)=StateListDrawable().apply{
  fun shape(fill:Int,line:Int,width:Float)=GradientDrawable().apply{setColor(fill);setStroke((width*density).toInt(),line);cornerRadius=8*density}
  val fill=if(primary)INK else SURFACE
  addState(intArrayOf(android.R.attr.state_focused),shape(fill,COUCH,4f))
  addState(intArrayOf(),shape(fill,if(primary)INK else LINE,1f))
 }
 val tint:ColorStateList get()=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(COUCH,MUTED))
 val protects get()=android.os.Build.HARDWARE !in listOf("ranchu","goldfish")
 /** Keeps passwords and family photos out of screenshots and recordings, except on a developer's emulator. */
 fun protect(window:Window?){
  if(protects)window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
 }
}

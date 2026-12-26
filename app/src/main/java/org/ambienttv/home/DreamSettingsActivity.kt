// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import android.app.Activity
import android.os.Bundle
import android.widget.*

class DreamSettingsActivity:Activity() {
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  val density=resources.displayMetrics.density;fun dp(n:Int)=(n*density+.5f).toInt()
  val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(dp(48),dp(28),dp(48),dp(28));setBackgroundColor(CouchTheme.BG) }
  root.addView(TextView(this).apply { text="Photos and timing";textSize=28f;setTextColor(CouchTheme.INK);typeface=CouchTheme.brand(this@DreamSettingsActivity,700) })
  fun heading(words:String)=root.addView(TextView(this).apply { text=words;textSize=20f;setTextColor(CouchTheme.INK);typeface=CouchTheme.brand(this@DreamSettingsActivity,700);setPadding(0,dp(12),0,dp(4)) })
  fun option(words:String,number:Int)=RadioButton(this).apply { id=number;text=words;textSize=17f;minHeight=dp(48);setTextColor(CouchTheme.INK);typeface=CouchTheme.sans(this@DreamSettingsActivity,500);buttonTintList=CouchTheme.tint;setPadding(dp(10),0,dp(12),0);background=CouchTheme.control(density) }
  heading("How long each photo stays")
  val times=RadioGroup(this).apply { orientation=RadioGroup.HORIZONTAL }
  AppPreferences.PHOTO_SECONDS.forEach { seconds ->
   times.addView(option(PhoneAccess.timeText(seconds),1000+seconds),RadioGroup.LayoutParams(0,-2,1f).apply{marginEnd=dp(8)})
  }
  times.check(1000+AppPreferences.photoSeconds(this))
  times.setOnCheckedChangeListener { _,id -> if(id>1000)AppPreferences.setPhotoSeconds(this,id-1000) }
  root.addView(times)
  heading("How many photos at a time")
  val group=RadioGroup(this)
  PhotoLayout.all.forEachIndexed { index,layout ->
   group.addView(option(layout.text,index+100),RadioGroup.LayoutParams(-1,-2).apply{topMargin=dp(4);bottomMargin=dp(4)})
  }
  group.check(100+PhotoLayout.all.indexOf(PhotoLayout.current(this)))
  group.setOnCheckedChangeListener { _,id -> PhotoLayout.all.getOrNull(id-100)?.let{PhotoLayout.save(this,it)} }
  root.addView(group)
  root.addView(Button(this).apply{text="How full-screen photos are cropped";isAllCaps=false;textSize=17f;minHeight=dp(52);stateListAnimator=null;setTextColor(CouchTheme.INK);typeface=CouchTheme.sans(this@DreamSettingsActivity,600);background=CouchTheme.control(density);setOnClickListener{PhotoFraming.choose(this@DreamSettingsActivity)}},LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})
  setContentView(ScrollView(this).apply{setBackgroundColor(CouchTheme.BG);addView(root)});group.findViewById<RadioButton>(group.checkedRadioButtonId).requestFocus()
 }
}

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
  root.addView(TextView(this).apply { text="Photo layout";textSize=28f;setTextColor(CouchTheme.INK);typeface=CouchTheme.brand(this@DreamSettingsActivity,700) })
  root.addView(TextView(this).apply { text="Each photo stays for about a minute.";textSize=16f;setTextColor(CouchTheme.MUTED);typeface=CouchTheme.sans(this@DreamSettingsActivity);setPadding(0,dp(4),0,dp(12)) })
  val group=RadioGroup(this)
  // What each choice saves: the style, photos across when framed, and places in the collage.
  val choices=listOf(
   Triple("Full screen, with the next photos in the corner","hero",0),
   Triple("Collage of 4, changing one photo at a time","collage",4),
   Triple("Collage of 6, changing one photo at a time","collage",6),
   Triple("Framed, automatic","classic",0),Triple("Framed, 1 photo","classic",1),Triple("Framed, 2 photos","classic",2),Triple("Framed, 3 photos","classic",3))
  choices.forEachIndexed { index,(label,_,_) ->
   group.addView(RadioButton(this).apply { id=index+100;text=label;textSize=17f;minHeight=dp(48);setTextColor(CouchTheme.INK);typeface=CouchTheme.sans(this@DreamSettingsActivity,500);buttonTintList=CouchTheme.tint;setPadding(dp(10),0,dp(12),0);background=CouchTheme.control(density) },RadioGroup.LayoutParams(-1,-2).apply{topMargin=dp(4);bottomMargin=dp(4)})
  }
  val prefs=getSharedPreferences("dream",0)
  val style=prefs.getString("style","hero");val number=prefs.getInt(if(style=="collage")"tiles" else "columns",0)
  group.check(100+choices.indexOfFirst{it.second==style && (style=="hero" || it.third==number)}.coerceAtLeast(0))
  group.setOnCheckedChangeListener { _,id -> val (_,chosen,amount)=choices[id-100]
   prefs.edit().putString("style",chosen).putInt(if(chosen=="collage")"tiles" else "columns",amount).apply() }
  root.addView(group)
  root.addView(Button(this).apply{text="How full-screen photos are cropped";isAllCaps=false;textSize=17f;minHeight=dp(52);stateListAnimator=null;setTextColor(CouchTheme.INK);typeface=CouchTheme.sans(this@DreamSettingsActivity,600);background=CouchTheme.control(density);setOnClickListener{PhotoFraming.choose(this@DreamSettingsActivity)}},LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(12)})
  setContentView(ScrollView(this).apply{setBackgroundColor(CouchTheme.BG);addView(root)});group.findViewById<RadioButton>(group.checkedRadioButtonId).requestFocus()
 }
}

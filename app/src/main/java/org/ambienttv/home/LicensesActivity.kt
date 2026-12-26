// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.*

/** Lists the licences of everything in the app; choosing one shows its full text, scrolled with the remote's arrows. */
class LicensesActivity:Activity() {
 private data class Entry(val title:String,val file:String)
 private val entries=listOf(
  Entry("Credits and changes","licenses/NOTICE"),
  Entry("Couch Photos: GNU AGPL 3.0","licenses/LICENSE"),
  Entry("Ambient TV, Projectivy plugin interface, Kotlin, AndroidX, ZXing: Apache 2.0","licenses/LICENSE-APACHE"),
  Entry("Space Grotesk font: SIL Open Font License 1.1","fonts/OFL-SpaceGrotesk.txt"),
  Entry("IBM Plex Sans font: SIL Open Font License 1.1","fonts/OFL-IBMPlexSans.txt"))
 private fun dp(n:Int)=(n*resources.displayMetrics.density+.5f).toInt()
 private fun text(value:String,size:Float,color:Int,heading:Boolean=false)=TextView(this).apply{text=value;textSize=size;setTextColor(color);typeface=if(heading)CouchTheme.brand(context,700) else CouchTheme.sans(context);setPadding(0,dp(4),0,dp(10))}
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  window.statusBarColor=CouchTheme.BG;window.navigationBarColor=CouchTheme.BG
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(48),dp(28),dp(48),dp(28))}
  val scroll=ScrollView(this).apply{setBackgroundColor(CouchTheme.BG);defaultFocusHighlightEnabled=false;isFocusable=false;addView(root)}
  // Only a title from the list above is opened, never a path handed in by another app.
  val chosen=entries.getOrNull(intent.getIntExtra("entry",-1))
  if(chosen!=null) {
   root.addView(text(chosen.title,26f,CouchTheme.INK,true))
   root.addView(text(assets.open(chosen.file).bufferedReader().use{it.readText()},15f,CouchTheme.INK))
   setContentView(scroll);scroll.isFocusable=true;scroll.requestFocus()
   return
  }
  root.addView(text("Licenses",28f,CouchTheme.INK,true))
  root.addView(text("Couch Photos ${packageManager.getPackageInfo(packageName,0).versionName}. Copyright 2026 LivingRooomLabs. Free software under the GNU AGPL 3.0, with no warranty: you may share and change it under that license. Parts from other projects keep their own licenses.\nSource code: github.com/LivingRooomLabs/couch-photos",15f,CouchTheme.MUTED))
  entries.forEachIndexed{index,entry->
   root.addView(Button(this).apply{text=entry.title;isAllCaps=false;textSize=17f;minHeight=dp(52);stateListAnimator=null;setTextColor(CouchTheme.INK);typeface=CouchTheme.sans(context,600);background=CouchTheme.control(resources.displayMetrics.density)
    setOnClickListener{startActivity(Intent(this@LicensesActivity,LicensesActivity::class.java).putExtra("entry",index))}},LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(5);bottomMargin=dp(5)})
  }
  setContentView(scroll);root.getChildAt(2).requestFocus()
 }
}

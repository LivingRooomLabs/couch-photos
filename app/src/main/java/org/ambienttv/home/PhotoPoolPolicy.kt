// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

object PhotoPoolPolicy {
 /** Random photos kept on the TV at a time; a new random set is drawn once they have all been shown. */
 const val LIMIT=150
 const val NEW_SET_BYTES=160L*1024*1024
 const val LOAD_LIMIT_MS=15*60*1000L
 const val MAX_DRAWS=LIMIT*20
 const val MAX_TROUBLES=8
 /** If the NAS stops answering part-way, this many photos are worth showing. */
 const val SMALLEST_SET=12
 /** Phone screenshots are saved as PNG while camera photos are not, so PNG files are left out of the photo feed. */
 fun isScreenshot(filename:String)=filename.trim().endsWith(".png",ignoreCase=true)
 fun ordered(names:List<String>,prefix:String,saved:List<String>):List<String> {
  val available=names.filter {ImagePolicy.valid(it) && it.startsWith(prefix)}.distinct()
  return (saved.filter {it in available}+available).distinct().take(LIMIT)
 }
 fun startCursor(savedGeneration:String,currentGeneration:String,saved:Int,size:Int):Int = if(size<=0 || savedGeneration!=currentGeneration)0 else Math.floorMod(saved,size)
 fun nextCursor(current:Int,shown:Int,size:Int):Int = if(size<=0)0 else Math.floorMod(current.toLong()+shown,size.toLong()).toInt()
}

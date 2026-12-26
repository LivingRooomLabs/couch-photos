// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

object BitmapPolicy {
 const val MAX_WIDTH=1920
 const val MAX_HEIGHT=1080
 /** Applied before every decode, including previously persisted source photos. */
 fun sampleSize(width: Int,height: Int,maxWidth:Int=MAX_WIDTH,maxHeight:Int=MAX_HEIGHT): Int {
  require(maxWidth in 1..MAX_WIDTH && maxHeight in 1..MAX_HEIGHT)
  require(width in 1..20000 && height in 1..20000)
  var sample=1
  while((width+sample-1)/sample>maxWidth || (height+sample-1)/sample>maxHeight) sample*=2
  return sample
 }
 /** The size a picture is kept at: as large as fits, never enlarged. */
 fun fitted(width:Int,height:Int,maxWidth:Int=MAX_WIDTH,maxHeight:Int=MAX_HEIGHT):Pair<Int,Int> {
  require(maxWidth in 1..MAX_WIDTH && maxHeight in 1..MAX_HEIGHT)
  require(width in 1..20000 && height in 1..20000)
  val scale=minOf(1.0,maxWidth.toDouble()/width,maxHeight.toDouble()/height)
  return Math.round(width*scale).toInt().coerceIn(1,maxWidth) to Math.round(height*scale).toInt().coerceIn(1,maxHeight)
 }
 /** Halving while decoding saves memory, but stops before any detail the fitted size needs is lost. */
 fun coarseSample(width:Int,height:Int,fitted:Pair<Int,Int>):Int {
  var sample=1
  while(width/(sample*2)>=fitted.first && height/(sample*2)>=fitted.second) sample*=2
  return sample
 }
}

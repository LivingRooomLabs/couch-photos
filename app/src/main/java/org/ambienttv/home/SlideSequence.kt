// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

/**
 * Walks the random order without showing a photo twice. An upright photo is paired with the next upright ones, which
 * can sit behind a landscape photo; those shown early are remembered here and passed over when their turn comes.
 */
class SlideSequence {
 /** [main] and [partners] are positions to show together; [advance] is how far the order moves on. */
 data class Slide(val main:Int,val partners:List<Int>,val advance:Int)
 private val early=HashSet<String>()
 fun shownEarly(name:String)=name in early
 /** [want] is asked how many photos fit beside and including the main one; [fits] whether a later one may join it. */
 fun next(names:List<String>,start:Int,want:(Int)->Int,fits:(Int)->Boolean):Slide {
  require(names.isNotEmpty())
  early.retainAll(names.toSet())
  var skipped=0
  while(skipped<names.size-1 && early.remove(names[Math.floorMod(start+skipped,names.size)]))skipped++
  val main=Math.floorMod(start+skipped,names.size)
  val wanted=want(main);val partners=mutableListOf<Int>();var contiguous=true;var offset=1
  while(partners.size<wanted-1 && offset<minOf(names.size,LOOK_AHEAD)) {
   val index=(main+offset)%names.size
   if(names[index] !in early && fits(index))partners.add(index) else contiguous=false
   offset++
  }
  // Passing a landscape photo to find a partner must not drop it from the order.
  if(!contiguous)partners.forEach{early.add(names[it])}
  return Slide(main,partners,skipped+if(contiguous)1+partners.size else 1)
 }
 /**
  * One photo for a collage place: the next in the order if it [fits], or else the first soon after it that does.
  * A photo passed over stays next in line for another place. Photos in [showing] are left alone if there is a choice.
  */
 fun pick(names:List<String>,start:Int,showing:Set<String>,fits:(Int)->Boolean):Slide {
  require(names.isNotEmpty())
  early.retainAll(names.toSet())
  var skipped=0
  while(skipped<names.size-1 && early.remove(names[Math.floorMod(start+skipped,names.size)]))skipped++
  val first=Math.floorMod(start+skipped,names.size)
  val ahead=(0 until minOf(names.size,LOOK_AHEAD)).map{(first+it)%names.size}.filter{names[it] !in early && names[it] !in showing}
  val chosen=ahead.firstOrNull(fits) ?: ahead.firstOrNull() ?: first
  if(chosen==first)return Slide(first,emptyList(),skipped+1)
  early.add(names[chosen])
  return Slide(chosen,emptyList(),skipped)
 }
 private companion object{const val LOOK_AHEAD=8}
}

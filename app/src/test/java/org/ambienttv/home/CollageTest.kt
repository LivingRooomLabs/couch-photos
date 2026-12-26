// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class CollageTest {
 @Test fun placesFillTheScreenWithoutTouching() {
  for(count in CollagePolicy.counts)for(share in listOf(0f,.25f,.5f,1f))for(x in listOf(false,true))for(y in listOf(false,true)) {
   val cells=CollagePolicy.cells(count,share,x,y);assertEquals(count,cells.size)
   for(c in cells)assertTrue("$c",c.left>=14 && c.top>=14 && c.left+c.width<=1906 && c.top+c.height<=1066)
   for(a in cells)for(b in cells)if(a!=b)assertTrue("$a $b",a.left+a.width+14<=b.left || b.left+b.width+14<=a.left || a.top+a.height+14<=b.top || b.top+b.height+14<=a.top)
  }
 }
 @Test fun arrangementFollowsTheMixOfPhotos() {
  fun uprights(count:Int,share:Float)=CollagePolicy.cells(count,share).count{it.upright}
  assertEquals(listOf(0,1,2,4),listOf(0f,.25f,.5f,1f).map{uprights(4,it)});assertEquals(listOf(0,2,4),listOf(0f,.35f,.8f).map{uprights(6,it)})
 }
 @Test fun threePhotosAreTwoStackedBesideOneWholeHalf() {
  for(share in listOf(0f,1f))for(mirror in listOf(false,true)) {
   val cells=CollagePolicy.cells(3,share,mirror);val large=cells.single{it.height>1000};val small=cells-large
   assertTrue(large.upright);assertTrue(small.none{it.upright})
   assertEquals("Stacked",1,small.map{it.left}.toSet().size);assertEquals("Equal halves",setOf(939),cells.map{it.width}.toSet())
   assertEquals("Either side",mirror,large.left<960);assertEquals(large.height,small.sumOf{it.height}+14)
  }
 }
 @Test fun fivePhotosFollowTheMixToo() {
  assertEquals(listOf(0,1,2,5),listOf(0f,.2f,.4f,1f).map{share->CollagePolicy.cells(5,share).count{it.upright}})
 }
 @Test fun aVaryingNumberReachesAllAndNeverRepeats() {
  val random=Random(3);var count=0;val seen=mutableSetOf<Int>()
  repeat(300){val next=CollagePolicy.nextCount(count,random);assertNotEquals(count,next);seen.add(next);count=next}
  assertEquals(setOf(3,4,5,6),seen)
 }
 @Test fun placesChangeOneAtATimeAndNeverTwiceRunning() {
  val random=Random(2);var last=-1
  repeat(500){val round=CollagePolicy.round(6,last,random);assertEquals((0..5).toList(),round.sorted());assertNotEquals(last,round.first());last=round.last()}
  assertEquals(15000L,CollagePolicy.interval(4));assertEquals(10000L,CollagePolicy.interval(6))
 }
 @Test fun wholePhotoIsShownUnstretched() {
  val random=Random(4)
  repeat(500){val w=300+random.nextInt(1600);val h=300+random.nextInt(1600)
   for(cell in CollagePolicy.cells(6,.35f)){val at=CollagePolicy.fit(w,h,cell)
    assertEquals(at.height*w.toFloat()/h,at.width.toFloat(),w.toFloat()/h/2+.6f)
    assertTrue(at.left>=cell.left && at.top>=cell.top && at.left+at.width<=cell.left+cell.width && at.top+at.height<=cell.top+cell.height)
    assertTrue(at.width==cell.width || at.height==cell.height)}}
 }
 /** Plays a whole set through a six-photo collage. */
 private fun play(upright:List<Boolean>):List<Int> {
  val names=upright.indices.map{"1-$it.jpg"};val sequence=SlideSequence();val on=arrayOfNulls<String>(6);val cells=CollagePolicy.cells(6,.35f);val shown=mutableListOf<Int>()
  var at=0;var turn=0
  while(at<names.size){val place=turn++%6
   val slide=sequence.pick(names,at,on.filterNotNull().toSet()){upright[it]==cells[place].upright}
   assertFalse("already on screen",names[slide.main] in on);on[place]=names[slide.main];shown.add(slide.main);at+=slide.advance}
  return shown
 }
 @Test fun everyPhotoIsShownBeforeAnyComesBack() {
  val random=Random(9)
  repeat(300){val share=random.nextInt(11);val upright=List(150){random.nextInt(10)<share};val shown=play(upright)
   // Only the last few turns may reach round into the next pass.
   assertEquals((0 until 150).toSet(),shown.toSet());assertEquals(shown.take(140).size,shown.take(140).toSet().size);assertTrue("${shown.size}",shown.size<=158)}
 }
 @Test fun fittingPhotosArePreferred() {
  val sequence=SlideSequence();val names=listOf("1-1.jpg","1-2.jpg","1-3.jpg")
  assertEquals(SlideSequence.Slide(1,emptyList(),0),sequence.pick(names,0,emptySet()){it==1})
  assertEquals(SlideSequence.Slide(0,emptyList(),1),sequence.pick(names,0,setOf("1-2.jpg")){true})
  assertEquals(SlideSequence.Slide(2,emptyList(),2),sequence.pick(names,1,setOf("1-1.jpg")){true})
 }
 @Test fun aSetSmallerThanTheCollageStillFillsIt()=assertEquals(0,SlideSequence().pick(listOf("1-1.jpg"),0,setOf("1-1.jpg")){true}.main)
}

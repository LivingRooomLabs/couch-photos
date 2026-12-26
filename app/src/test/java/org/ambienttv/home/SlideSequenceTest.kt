// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class SlideSequenceTest {
 private fun run(upright:List<Boolean>):List<Int> {
  val names=upright.indices.map{"1-$it.jpg"};val sequence=SlideSequence();val shown=mutableListOf<Int>();var at=0
  while(at<names.size){val slide=sequence.next(names,at,{if(upright[it])2 else 1}){upright[it] && it>=at};shown.add(slide.main);shown.addAll(slide.partners);at+=slide.advance}
  return shown
 }
 @Test fun everyPhotoIsShownOncePerSet() {
  val random=Random(5)
  // Ends landscape, so a pair never reaches round into the start of the next pass.
  repeat(300){val upright=List(60){random.nextInt(10)<4}+List(8){false};assertEquals(upright.indices.toList(),run(upright).sorted())}
 }
 @Test fun aPartnerBehindALandscapePhotoDoesNotComeBack()=assertEquals(listOf(0,2,1,3),run(listOf(true,false,true,false)))
 @Test fun oneOrTwoPhotosNeverStall() {
  assertEquals(SlideSequence.Slide(0,emptyList(),1),SlideSequence().next(listOf("1-1.jpg"),0,{3}){true})
  assertEquals(SlideSequence.Slide(1,listOf(0),2),SlideSequence().next(listOf("1-1.jpg","1-2.jpg"),1,{3}){true})
 }
}

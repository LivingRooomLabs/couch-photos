// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class PhotoSourceTest {
 private fun item(type:String="photo",people:List<Int>?=null,time:Long=1000,name:String="a.jpg")=JSONObject().put("id",1).put("type",type).put("time",time).put("filename",name).apply{
  if(people!=null)put("additional",JSONObject().put("person",org.json.JSONArray(people.map{JSONObject().put("id",it)})))}

 @Test fun everyPositionIsDrawnExactlyOnce() {
  val slots=RandomSlots(listOf(30,0,20),Random(1));val drawn=generateSequence{slots.next()}.toList()
  assertEquals(50,drawn.size);assertEquals(50,drawn.toSet().size)
  assertEquals((0 until 30).toSet(),drawn.filter{it.first==0}.map{it.second}.toSet())
  assertEquals((0 until 20).toSet(),drawn.filter{it.first==2}.map{it.second}.toSet())
  assertNull(RandomSlots(emptyList(),Random(1)).next())
 }
 @Test fun aHugeLibraryIsDrawnEvenlyFromEndToEnd() {
  val size=1_000_000;val tenths=IntArray(10);val random=Random(7)
  repeat(200){val slots=RandomSlots(listOf(size),random);val seen=HashSet<Int>();repeat(100){val at=slots.next()!!.second;assertTrue(at in 0 until size && seen.add(at));tenths[at/(size/10)]++}}
  for(count in tenths)assertTrue("${tenths.toList()}",count in 1800..2200)
 }
 @Test fun listsAreDrawnInProportionToTheirSize() {
  var large=0;val random=Random(3)
  repeat(200){val slots=RandomSlots(listOf(90_000,10_000),random);repeat(50){if(slots.next()!!.first==0)large++}}
  assertTrue("$large",large in 8800..9200)
 }
 @Test fun aPhotoOfTwoChosenPeopleCountsOnce() {
  val both=item(people=listOf(9,4,77))
  assertTrue(PhotoPick.accept(both,4,setOf(4,9),null));assertFalse(PhotoPick.accept(both,9,setOf(4,9),null))
  assertTrue(PhotoPick.accept(both,9,setOf(9),null))
 }
 @Test fun someoneElsesPhotoIsRefusedIfTheNasIgnoresTheFilter() = assertFalse(PhotoPick.accept(item(people=listOf(8)),4,setOf(4),null))
 @Test fun videosScreenshotsAndEarlyPhotosAreLeftOut() {
  assertFalse(PhotoPick.accept(item("video"),null,emptySet(),null));assertTrue(PhotoPick.accept(item("live"),null,emptySet(),null))
  assertFalse(PhotoPick.accept(item(name="Screen.PNG"),null,emptySet(),null))
  assertFalse(PhotoPick.accept(item(time=10),null,emptySet(),20));assertTrue(PhotoPick.accept(item(time=20),null,emptySet(),20))
 }
 @Test fun chosenPeopleSurviveSavingAndRenumbering() {
  val sam=PersonRef(PhotoSpace.PERSONAL,4,"Sam \"S\"",12);val lee=PersonRef(PhotoSpace.SHARED,4,"Lee",3)
  assertEquals(listOf(sam,lee),PersonRef.decode(PersonRef.encode(listOf(sam,lee))));assertTrue(PersonRef.decode("junk").isEmpty())
  val listed=listOf(sam.copy(id=40),lee.copy(name="Lee R"),PersonRef(PhotoSpace.PERSONAL,4,"Someone else"))
  assertEquals(listOf(40 to PhotoSpace.PERSONAL,4 to PhotoSpace.SHARED),PersonRef.resolve(listOf(sam,lee),listed).map{it.id to it.space})
 }
}

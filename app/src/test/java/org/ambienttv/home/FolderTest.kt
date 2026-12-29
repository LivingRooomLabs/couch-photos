// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class FolderTest {
 @Test fun addressesAreReadInEveryUsualForm() {
  val family=FolderPlace("192.168.1.20",445,"photos","Family\\2024")
  for(text in listOf("\\\\192.168.1.20\\photos\\Family\\2024","//192.168.1.20/photos/Family/2024/","smb://192.168.1.20/photos/Family/2024"," SMB://192.168.1.20/photos/Family/2024 "))assertEquals(family,FolderPlace.parse(text))
  assertEquals(family,FolderPlace.parse(family.toString()))
  val other=FolderPlace.parse("\\\\synology:4455\\My photos");assertEquals(FolderPlace("synology",4455,"My photos",""),other);assertEquals(other,FolderPlace.parse(other.toString()))
 }
 @Test fun addressesOutsideTheHomeOrWithoutAShareAreRefused() {
  for(text in listOf("","photos","\\\\192.168.1.20","//8.8.8.8/photos","//example.com/photos","//192.168.1.20/photos/../secret","//192.168.1.20:0/photos","//192.168.1.20:x/photos","//192.168.1.20/pho*tos"))
   assertThrows(text,IllegalArgumentException::class.java){FolderPlace.parse(text)}
 }
 @Test fun picturesAndVideosAreToldFromEverythingElse() {
  assertTrue(FolderPolicy.photo("IMG_1.JPG") && FolderPolicy.photo("a.heic"));assertTrue(FolderPolicy.video("clip.MOV"))
  for(name in listOf("notes.txt","shot.png","._IMG_1.jpg","jpg"))assertFalse(name,FolderPolicy.photo(name) || FolderPolicy.video(name))
  assertTrue(FolderPolicy.enter("Holiday 2024"));for(name in listOf("@eaDir","#recycle",".thumbnails","\$RECYCLE.BIN","System Volume Information"))assertFalse(name,FolderPolicy.enter(name))
 }
 @Test fun cameraDatesAreReadAndImpossibleOnesIgnored() {
  assertEquals(1615714013L,FolderPolicy.taken("2021:03:14 09:26:53"))
  for(text in listOf(null,"","0000:00:00 00:00:00","2021:13:01 00:00:00","yesterday"))assertNull(FolderPolicy.taken(text))
 }
 @Test fun aFileKeepsItsNumberAndTheNumberFitsAStoredName() {
  val file=FolderFile("Trip\\A.jpg",1,2);assertEquals(file.key,file.copy(path="trip\\a.JPG",modified=9).key);assertNotEquals(file.key,file.copy(path="Trip\\B.jpg").key)
  assertTrue(ImagePolicy.valid("1700000000000-${file.key}.jpg"))
 }
 @Test fun halfFromEachEvenWhenTheFolderIsSmall() {
  val slots=MixedSlots(listOf(60000),500,true,Random(5));val drawn=List(400){slots.next()!!}
  assertEquals(400,drawn.toSet().size);assertTrue(drawn.count{it.first==1} in 160..240)
 }
 @Test fun everyPhotoEquallyLikelyWhenMixedBySize() {
  val slots=MixedSlots(listOf(30000,20000),50000,false,Random(5));val drawn=List(4000){slots.next()!!}
  assertTrue(drawn.count{it.first==2} in 1850..2150);assertTrue(drawn.count{it.first==0} in 1050..1350)
 }
 @Test fun whenOneSideRunsOutOrIsLostTheOtherGoesOn() {
  for(half in listOf(true,false)) {
   assertEquals(33,generateSequence(MixedSlots(listOf(30),3,half,Random(1))::next).toSet().size)
   val slots=MixedSlots(listOf(30),30,half,Random(2));slots.loseFolder();assertEquals(List(30){0},generateSequence(slots::next).map{it.first}.toList())
   assertEquals(7,generateSequence(MixedSlots(emptyList(),7,half,Random(3))::next).count{it.first==0})
  }
 }
 @Test fun theChoiceOfOriginNeedsBoth() {
  assertEquals(PhotoOrigin.HALF,PhotoOrigin.usable(null,true,true));assertEquals(PhotoOrigin.NAS,PhotoOrigin.usable(PhotoOrigin.NAS,true,true))
  assertEquals(PhotoOrigin.FOLDER,PhotoOrigin.usable(PhotoOrigin.NAS,false,true));assertEquals(PhotoOrigin.NAS,PhotoOrigin.usable(PhotoOrigin.FOLDER,true,false))
 }
 @Test fun folderVideosSurviveSaving() {
  val clip=VideoClip.from(FolderFile("Trip\\a b.mov",77,5));assertTrue(clip.inFolder);assertEquals(listOf(clip),VideoClip.decode(VideoClip.encode(listOf(clip))))
 }
 @Test fun aFolderAloneOffersNoPeopleOrSpaces() {
  val one=listOf(PhoneSignInPolicy.Option("a","A",true))
  fun page(nas:Boolean)=PhoneSignInPolicy.settings("/r","","Ready",true,one,one,one,one,one,one,false,if(nas)one else emptyList(),nas)
  for(name in listOf("show","person","space","origin")){assertTrue(page(true).contains("name=\"$name\""));assertFalse(page(false).contains("name=\"$name\""))}
  for(name in listOf("seconds","layout","videos","length","sound"))assertTrue(page(false).contains("name=\"$name\""))
 }
 @Test fun theFolderFormShowsWhatIsSavedButNoPassword() {
  val page=PhoneSignInPolicy.folder("/abc234","Said","\\\\nas\\a\"b","sam",true)
  assertTrue(page.contains("a&quot;b") && page.contains("value=\"sam\"") && page.contains("name=\"remove\""));assertTrue(page.contains("type=\"password\"></label>"))
  assertEquals("folder",PhoneSignInPolicy.place("/abc234","/abc234/folder"));assertFalse(PhoneSignInPolicy.folder("/a","","","",false).contains("remove"))
 }
}

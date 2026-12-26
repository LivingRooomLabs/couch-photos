// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home
import org.junit.Test
import org.junit.Assert.*
class PhotoPoolPolicyTest {
 @Test fun expandedGenerationMustBeCompleteAndLegacyCacheSurvives() {
  assertTrue(ImagePolicy.completeGeneration(12,12));assertTrue(ImagePolicy.completeGeneration(48,48));assertFalse(ImagePolicy.completeGeneration(48,12));assertFalse(ImagePolicy.completeGeneration(PhotoPoolPolicy.LIMIT+1,PhotoPoolPolicy.LIMIT+1))
 }
 @Test fun newestOrderPersistsAndAll48AreReachable() {
  val names=(1..48).map{"100-$it.jpg"};val order=names.reversed()
  assertEquals(order,PhotoPoolPolicy.ordered(names+listOf("99-1.jpg"),"100-",order))
  assertEquals(order,TriptychPolicy.anchors(order).flatMap {TriptychPolicy.group(order,it)})
 }
 @Test fun shortScreensaverSessionsDoNotRepeatOnlyFirstPictures() {
  var saved=0;val seen=mutableListOf<Int>()
  repeat(16){repeat(3){seen.add(saved);saved=PhotoPoolPolicy.nextCursor(saved,1,48)}}
  assertEquals((0..47).toList(),seen);assertEquals(0,saved)
 }
 @Test fun newCatalogStartsAtNewestAndBadSavedPathsAreIgnored() {
  assertEquals(0,PhotoPoolPolicy.startCursor("old","new",35,48));assertEquals(35,PhotoPoolPolicy.startCursor("same","same",35,48))
  assertEquals(listOf("100-1.jpg"),PhotoPoolPolicy.ordered(listOf("100-1.jpg","../bad.jpg"),"100-",listOf("../bad.jpg")))
 }
 @Test fun pngScreenshotsAreLeftOutButCameraPhotosStay(){
  assertTrue(PhotoPoolPolicy.isScreenshot("IMG_1234.PNG"));assertTrue(PhotoPoolPolicy.isScreenshot("Screenshot 1.png "))
  for(name in listOf("IMG_1234.HEIC","IMG_1234.jpg","photo.jpeg","png.jpg",""))assertFalse(PhotoPoolPolicy.isScreenshot(name))
 }
 @Test fun aNewSetIsDueOnceAllHaveBeenShown() {
  val now=100000000L
  assertFalse(RefreshPolicy.shouldFetch(now,0,now-3600000,true));assertTrue(RefreshPolicy.shouldFetch(now,0,now-3600000,true,true))
  assertFalse(RefreshPolicy.shouldFetch(now,now-60000,now-3600000,true,true))
 }
}

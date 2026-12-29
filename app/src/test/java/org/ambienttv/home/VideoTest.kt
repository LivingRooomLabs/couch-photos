// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class VideoTest {
 private val clip=VideoClip(PhotoSpace.SHARED,77,"77_16&x",1000,listOf("medium","unknown","orig_h264"))
 @Test fun theOriginalComesFirstThenTheAdvertisedCopiesBestFirst() {
  val asked=clip.queries()
  assertEquals("api=SYNO.FotoTeam.Download&method=download&version=1&unit_id=%5B77%5D&cache_key=77_16%26x",asked[0])
  assertEquals(listOf("orig_h264","medium"),asked.drop(1).map{it.substringAfter("quality=").substringBefore('&')})
  assertTrue(asked[1].startsWith("api=SYNO.FotoTeam.Streaming&method=streaming&version=1&id=77&type=unit"))
  assertEquals(1,clip.copy(converted=emptyList()).queries().size)
 }
 @Test fun descriptionsSurviveSavingAndJunkIsIgnored() {
  assertEquals(listOf(clip),VideoClip.decode(VideoClip.encode(listOf(clip))))
  assertTrue(VideoClip.decode("").isEmpty());assertTrue(VideoClip.decode("[{}]").isEmpty())
 }
 @Test fun theFileNumberIsReadFromTheThumbnailWhichMayDifferFromTheItem() {
  val item=JSONObject().put("id",5).put("time",9).put("additional",JSONObject().put("thumbnail",JSONObject().put("unit_id",8).put("cache_key","8_1")).put("video_convert",JSONArray().put(JSONObject().put("quality","high"))))
  assertEquals(VideoClip(PhotoSpace.PERSONAL,8,"8_1",9,listOf("high")),VideoClip.from(item,PhotoSpace.PERSONAL))
  assertEquals(VideoClip(PhotoSpace.PERSONAL,5,"",0,emptyList()),VideoClip.from(JSONObject().put("id",5),PhotoSpace.PERSONAL))
 }
 @Test fun onlyVideosAreAcceptedAsVideos() {
  val item=JSONObject().put("id",1).put("type","video").put("time",50).put("filename","a.mov")
  assertTrue(PhotoPick.accept(item,null,emptySet(),null,true));assertFalse(PhotoPick.accept(item,null,emptySet(),60,true));assertFalse(PhotoPick.accept(item,null,emptySet(),null))
  assertFalse(PhotoPick.accept(item.put("type","photo"),null,emptySet(),null,true))
 }
 @Test fun aVideoIsDueOnlyWhenWantedAndKnown() {
  assertTrue(VideoPolicy.due(5,5,1));assertFalse(VideoPolicy.due(5,4,1));assertFalse(VideoPolicy.due(0,99,3));assertFalse(VideoPolicy.due(5,9,0))
  assertEquals(listOf(0,1,0),listOf(0,1,2).map{VideoPolicy.next(it,2)});assertEquals(0,VideoPolicy.next(3,0))
 }
 @Test fun videosAreShownWhole() {
  assertEquals(1920 to 1080,VideoPolicy.fit(16f/9,1920,1080));assertEquals(607 to 1080,VideoPolicy.fit(9f/16,1920,1080))
  assertEquals(1920 to 960,VideoPolicy.fit(2f,1920,1080));assertEquals(1440 to 1080,VideoPolicy.fit(4f/3,1920,1080))
  assertEquals(1920 to 1080,VideoPolicy.fit(Float.NaN,1920,1080))
 }
}

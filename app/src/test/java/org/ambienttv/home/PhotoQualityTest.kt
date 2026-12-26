// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home
import org.junit.Assert.*
import org.junit.Test

class PhotoQualityTest {
 @Test fun photosAreKeptAsLargeAsTheScreenAllows() {
  assertEquals(1440 to 1080,BitmapPolicy.fitted(1707,1280))
  assertEquals(1620 to 1080,BitmapPolicy.fitted(1920,1280))
  assertEquals(810 to 1080,BitmapPolicy.fitted(1280,1707))
  assertEquals("Never enlarged",800 to 600,BitmapPolicy.fitted(800,600))
 }
 @Test fun coarseDecodingKeepsEnoughDetailAndBoundsMemory() {
  val random=java.util.Random(7)
  repeat(2000) {
   val w=1+random.nextInt(20000);val h=1+random.nextInt(20000)
   val fitted=BitmapPolicy.fitted(w,h);val sample=BitmapPolicy.coarseSample(w,h,fitted)
   assertTrue(fitted.first in 1..1920 && fitted.second in 1..1080)
   assertTrue("$w x $h",w/sample>=fitted.first && h/sample>=fitted.second)
   if(minOf(w,h)>=200)assertTrue("$w x $h",(w/sample).toLong()*(h/sample)<=5L*1920*1080)
  }
 }
 @Test fun corruptSizesFail() { for((w,h) in listOf(-1 to -1,0 to 5,20001 to 5))assertThrows(IllegalArgumentException::class.java){BitmapPolicy.fitted(w,h)} }
 @Test fun namesMustLeadToTheHomeNetwork() {
  for(name in listOf("synology","NAS-2","synology.local","nas.home.arpa"))assertTrue(name,ConnectionPolicy.isLocalName(name))
  for(name in listOf("example.com","synology.evil.example","10.0.0.1","2130706433","-nas","nas.",""))assertFalse(name,ConnectionPolicy.isLocalName(name))
  assertEquals("http://synology:5000",Synology.validateBase(" http://synology:5000/ "))
  assertEquals("http://192.168.1.20:5000",ConnectionPolicy.direct("http://synology:5000"){listOf("2001:db8::1","192.168.1.20")})
  assertThrows(java.net.UnknownHostException::class.java){ConnectionPolicy.direct("http://synology:5000"){listOf("203.0.113.5")}}
  for(kept in listOf("https://synology:5001","http://192.168.1.20:5000"))assertEquals(kept,ConnectionPolicy.direct(kept){fail("No lookup expected");emptyList()})
 }
 @Test fun collageChangesFollowTheChosenTime() {
  assertEquals(75000L,CollagePolicy.interval(4,300000L));assertEquals(5000L,CollagePolicy.interval(6,30000L))
  assertEquals("Never a flicker",3000L,CollagePolicy.interval(6,10000L))
 }
}

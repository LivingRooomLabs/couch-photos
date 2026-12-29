// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home
import org.junit.Assert.*
import org.junit.Test
class PhoneSignInPolicyTest {
 @Test fun codeIsSixUnambiguousCharacters(){
  val code=PhoneSignInPolicy.code(java.util.Random(1))
  assertEquals(6,code.length);assertTrue(code.all{it in "abcdefghjkmnpqrstuvwxyz23456789"})
  assertNotEquals(code,PhoneSignInPolicy.code(java.util.Random(2)))
 }
 @Test fun onlyPlainGetAndPostAreUnderstood(){
  assertEquals("GET" to "/abc234",PhoneSignInPolicy.target("GET /abc234 HTTP/1.1"))
  assertEquals("POST" to "/abc234",PhoneSignInPolicy.target("POST /abc234?x=1 HTTP/1.1"))
  for(bad in listOf("","PUT /a HTTP/1.1","GET /a","GET /a b HTTP/1.1","GET /a HTTP/2"))assertNull(bad,PhoneSignInPolicy.target(bad))
 }
 @Test fun formIsDecodedAndNeedsUsernameAndPassword(){
  val form=PhoneSignInPolicy.form("u=some+one&p=a%26b%3Dc+%C3%A9&o=+123456+&=x&bad=%ZZ")
  assertEquals(Triple("some one","a&b=c é","123456"),PhoneSignInPolicy.signIn(form))
  assertNull(PhoneSignInPolicy.signIn(PhoneSignInPolicy.form("u=me&p=")));assertNull(PhoneSignInPolicy.signIn(PhoneSignInPolicy.form("p=x")))
  assertEquals("",PhoneSignInPolicy.signIn(PhoneSignInPolicy.form("u=me&p=x"))!!.third)
 }
 @Test fun contentLengthIsReadWhateverItsCase(){
  assertEquals(42,PhoneSignInPolicy.contentLength(listOf("Host: tv","content-LENGTH: 42")));assertEquals(0,PhoneSignInPolicy.contentLength(listOf("Host: tv")))
 }
 @Test fun onlyTheCodeAndItsSignInPageAnswer(){
  assertEquals("",PhoneSignInPolicy.place("/abc234","/abc234"));assertEquals("signin",PhoneSignInPolicy.place("/abc234","/abc234/signin"))
  for(bad in listOf("/","/abc23","/abc2345","/abc234/","/abc234/x","/abc234/../abc234"))assertNull(bad,PhoneSignInPolicy.place("/abc234",bad))
  assertTrue(PhoneSignInPolicy.iconRequest("/favicon.ico"));assertFalse(PhoneSignInPolicy.iconRequest("/abc234"))
 }
 @Test fun settingsPageOffersEveryChoiceAndEscapesNames(){
  fun o(v:String,t:String,on:Boolean)=PhoneSignInPolicy.Option(v,t,on)
  val page=PhoneSignInPolicy.settings("/abc234","Saved","Ready",false,listOf(o("P:4","A\"<b>",true),o("P:5","Bo",false)),listOf(o("PERSONAL","Personal",true)),listOf(o("30","30 sec",true)),listOf(o("collage-4","4 photos",true)),listOf(o("10","After 10 photos",true)),listOf(o("0","To the end",true)),false)
  assertTrue(page.contains("value=\"P:4\" checked>A&quot;&lt;b&gt;"));assertTrue(page.contains("value=\"P:5\">Bo"));assertTrue(page.contains("value=\"people\" checked"));assertTrue(page.contains("value=\"collage-4\" checked"))
  assertEquals(listOf("person" to "P:4","person" to "P:5"),PhoneSignInPolicy.fields("person=P%3A4&person=P%3A5"))
  assertTrue(PhoneSignInPolicy.page("","http://x\"y",true).contains("value=\"http://x&quot;y\""))
 }
 @Test fun pagesAreCompleteAndNeverCached(){
  assertTrue(PhoneSignInPolicy.page().contains("type=\"password\""));assertTrue(PhoneSignInPolicy.page("Try again").contains("Try again"))
  val response=String(PhoneSignInPolicy.response("200 OK",PhoneSignInPolicy.result("Connected <b>")),Charsets.UTF_8)
  assertTrue(response.startsWith("HTTP/1.1 200 OK\r\n"));assertTrue(response.contains("Cache-Control: no-store"));assertTrue(response.contains("Connected &lt;b&gt;"))
 }
}

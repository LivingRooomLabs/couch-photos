// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import android.content.Context
import java.util.Locale

/** User choices stay on the TV. No household configuration is built into the APK. */
internal object AppPreferences {
 private fun prefs(c:Context)=c.getSharedPreferences("setup",Context.MODE_PRIVATE)
 fun saved(c:Context,key:String)=prefs(c).getString(key,"").orEmpty()
 /** True for random photos from everything; false for the chosen people only. */
 fun showAll(c:Context)=prefs(c).getBoolean("showAll",true)
 fun setShowAll(c:Context,all:Boolean){prefs(c).edit().putBoolean("showAll",all).commit()}
 fun people(c:Context)=PersonRef.decode(saved(c,"people"))
 fun savePeople(c:Context,people:List<PersonRef>){prefs(c).edit().putString("people",PersonRef.encode(people)).commit()}
 /** The last list of named people read from the NAS, so the choices appear at once. */
 fun knownPeople(c:Context)=PersonRef.decode(saved(c,"knownPeople"))
 fun saveKnownPeople(c:Context,people:List<PersonRef>){prefs(c).edit().putString("knownPeople",PersonRef.encode(people)).commit()}
 fun useSpace(c:Context,space:PhotoSpace)=prefs(c).getBoolean("space-${space.name}",true)
 fun setUseSpace(c:Context,space:PhotoSpace,use:Boolean){prefs(c).edit().putBoolean("space-${space.name}",use).commit()}
 fun spaces(c:Context)=PhotoSpace.values().filter{useSpace(c,it)}
 fun dimEvening(c:Context)=prefs(c).getBoolean("dimEvening",false)
 fun setDimEvening(c:Context,enabled:Boolean){prefs(c).edit().putBoolean("dimEvening",enabled).commit()}
 /** Blank, or the YYYY-MM-DD day before which this person's photos are ignored. */
 fun earliestPhotoDay(c:Context)=saved(c,"earliestPhotoDay")
 fun saveEarliestPhotoDay(c:Context,text:String){PhotoDatePolicy.parse(text);prefs(c).edit().putString("earliestPhotoDay",text.trim()).commit()}
 fun demo(c:Context)=prefs(c).getBoolean("demo",true)
 fun setDemo(c:Context,enabled:Boolean){prefs(c).edit().putBoolean("demo",enabled).commit()}
 fun weatherEnabled(c:Context)=prefs(c).getBoolean("weatherEnabled",false)
 fun weatherLabel(c:Context)=if(weatherEnabled(c))saved(c,"weatherLabel").take(24) else "Weather is off"
 fun saveWeather(c:Context,enabled:Boolean,label:String,latitude:String,longitude:String){
  if(enabled)WeatherLocation.endpoint(latitude,longitude).also{require(label.trim().length in 1..24)}
  prefs(c).edit().putBoolean("weatherEnabled",enabled).putString("weatherLabel",label.trim().take(24))
   .putString("latitude",latitude.trim()).putString("longitude",longitude.trim()).commit()
 }
 fun weatherEndpoint(c:Context):String? = if(!weatherEnabled(c))null else try{WeatherLocation.endpoint(saved(c,"latitude"),saved(c,"longitude"))}catch(_:IllegalArgumentException){null}
}

internal object WeatherLocation {
 fun endpoint(latitude:String,longitude:String):String {
  val lat=latitude.trim().toDouble();val lon=longitude.trim().toDouble()
  require(lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0)
  return String.format(Locale.ROOT,"https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code,is_day,cloud_cover,wind_speed_10m,wind_direction_10m,precipitation&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&temperature_unit=celsius&timeformat=unixtime&timezone=auto&forecast_days=1",lat,lon)
 }
}

/** Literal private addresses only: no DNS lookup or TLS validation bypass. */
internal object ConnectionPolicy {
 fun isPrivateIpv4(host:String):Boolean {
  val parts=host.split('.')
  if(parts.size!=4 || parts.any{it.isEmpty() || it.any{c->c !in '0'..'9'} || (it.length>1 && it.startsWith('0'))})return false
  val octets=parts.map{it.toIntOrNull() ?: return false}
  if(octets.any{it !in 0..255})return false
  return octets[0]==10 || (octets[0]==172 && octets[1] in 16..31) || (octets[0]==192 && octets[1]==168)
 }
}

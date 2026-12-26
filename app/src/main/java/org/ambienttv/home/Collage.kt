// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.min
import kotlin.math.roundToInt

/** One place in the collage, on a 1920 by 1080 canvas. */
internal data class CollageCell(val left:Int,val top:Int,val width:Int,val height:Int) {
 val upright get()=HeroLayoutPolicy.upright(width.toFloat()/height)
}
internal object CollagePolicy {
 const val EDGE=14
 val counts=listOf(3,4,5,6)
 /** Saved in place of a number of photos when the number itself should vary. */
 const val MIXED=0
 /** With a varying number, how many times every place changes before the next arrangement. */
 const val ROUNDS=2
 /** Any of the numbers at random, but not the one just shown. */
 fun nextCount(current:Int,random:Random)=counts.filter{it!=current}.let{it[random.nextInt(it.size)]}
 /**
  * Arrangements for a number of photos, from all landscape to mostly upright. Photos are always shown whole, so
  * an arrangement that suits the photos leaves the least empty space around them.
  */
 fun arrangements(count:Int):List<List<CollageCell>> {
  fun row(top:Int,height:Int,vararg widths:Int):List<CollageCell>{var x=EDGE;return widths.map{w->CollageCell(x,top,w,height).also{x+=w+EDGE}}}
  val low=EDGE+519+EDGE
  // Two photos stacked on one half, and one with the other half to itself.
  if(count==3)return listOf(listOf(CollageCell(EDGE,EDGE,939,519),CollageCell(EDGE,low,939,519),CollageCell(967,EDGE,939,1052)))
  if(count==5)return listOf(
   row(EDGE,519,621,621,622)+row(low,519,939,939),
   listOf(CollageCell(14,14,594,519),CollageCell(622,14,594,519),CollageCell(14,547,594,519),CollageCell(622,547,594,519),CollageCell(1230,14,676,1052)),
   row(EDGE,519,738,563,563)+row(low,519,939,939),
   listOf(CollageCell(14,14,462,1052),CollageCell(490,14,462,1052),CollageCell(966,14,462,1052),CollageCell(1442,14,464,519),CollageCell(1442,547,464,519))
  )
  return if(count==4)listOf(
   row(EDGE,519,939,939)+row(low,519,939,939),
   listOf(CollageCell(14,14,1178,700),CollageCell(14,728,582,338),CollageCell(610,728,582,338),CollageCell(1206,14,700,1052)),
   listOf(CollageCell(14,14,738,519),CollageCell(14,547,738,519),CollageCell(766,14,563,1052),CollageCell(1343,14,563,1052)),
   row(EDGE,1052,462,462,463,463)
  ) else listOf(
   row(EDGE,519,621,621,622)+row(low,519,621,621,622),
   row(EDGE,519,738,738,388)+row(low,519,388,738,738),
   row(EDGE,519,738,563,563)+row(low,519,563,563,738)
  )
 }
 /** The arrangement whose share of upright places is nearest to the photos' own. */
 fun cells(count:Int,uprightShare:Float,mirrorX:Boolean=false,mirrorY:Boolean=false):List<CollageCell> {
  val best=arrangements(count).minByOrNull{cells->kotlin.math.abs(cells.count{it.upright}/cells.size.toFloat()-uprightShare)}!!
  return best.map{CollageCell(if(mirrorX)1920-it.left-it.width else it.left,if(mirrorY)1080-it.top-it.height else it.top,it.width,it.height)}
 }
 /** Time between changes: one place changes each time, so every photo stays for about the chosen time. */
 fun interval(count:Int,stay:Long=DreamPolicy.INTERVAL)=(stay/count).coerceAtLeast(3000L)
 /** The order in which places change: each once per round, never the same place twice running. */
 fun round(count:Int,last:Int,random:Random):List<Int> {
  val order=(0 until count).shuffled(random).toMutableList()
  if(count>1 && order.first()==last)Collections.swap(order,0,1+random.nextInt(count-1))
  return order
 }
 /** The largest size at which the whole photo fits its place, centred there: nothing is cut off or stretched. */
 fun fit(w:Int,h:Int,cell:CollageCell):CollageCell {
  val scale=min(cell.width.toFloat()/w,cell.height.toFloat()/h)
  val width=(w*scale).roundToInt().coerceIn(1,cell.width);val height=(h*scale).roundToInt().coerceIn(1,cell.height)
  return CollageCell(cell.left+(cell.width-width)/2,cell.top+(cell.height-height)/2,width,height)
 }
}

/** A finished tile: the whole photo at its size on screen, where it goes, and when it was taken. */
internal class CollageTile(val place:Int,val bitmap:Bitmap,val at:CollageCell,val caption:String?)
internal object CollageTiles {
 fun make(file:File,place:Int,cell:CollageCell,caption:String?):CollageTile? {
  val photo=PhotoDecoding.load(file) ?: return null
  val at=CollagePolicy.fit(photo.width,photo.height,cell)
  val tile=Bitmap.createBitmap(at.width,at.height,Bitmap.Config.ARGB_8888)
  Canvas(tile).drawBitmap(photo,null,Rect(0,0,at.width,at.height),Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
  photo.recycle()
  return CollageTile(place,tile,at,caption)
 }
 /** How much of a set is upright, judged from its first photos. */
 fun uprightShare(files:List<File>):Float = files.take(40).let{first->if(first.isEmpty())0f else first.count{upright(it)}/first.size.toFloat()}
 /** Shape from the file's header alone, so looking ahead for a fitting photo costs almost nothing. */
 fun upright(file:File):Boolean {
  val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.path,bounds)
  return bounds.outHeight>0 && HeroLayoutPolicy.upright(bounds.outWidth.toFloat()/bounds.outHeight)
 }
}

/** Several photos on Couch Queue's navy. Each place fades to its next photo by itself while the others stay still. */
internal class CollageView(c:Context,cells:List<CollageCell>):View(c),SaverDisplay {
 var cells=cells;private set
 private companion object {const val FADE_MS=900f;const val CORNER=12f}
 private class Look(val clip:Path,val foot:Shader)
 private val looks=WeakHashMap<CollageTile,Look>()
 private class Place(var now:CollageTile?=null,var before:CollageTile?=null,var changedAt:Long=0)
 private var places=cells.map{Place()}
 private var leaving=emptyList<CollageTile>();private var leftAt=0L
 private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
 private val shade=Paint()
 private val sans=CouchTheme.sans(c,500);private val brand=CouchTheme.brand(c)
 private val corner=RadialGradient(1920f,0f,620f,Color.argb(205,15,47,79),Color.argb(0,15,47,79),Shader.TileMode.CLAMP)
 private val timeFormat=SimpleDateFormat(clockPattern(c),Locale.getDefault());private val dateFormat=SimpleDateFormat(datePattern(),Locale.getDefault())
 private var minute=-1L;private var timeText="";private var dateText="";private var dimmed=false
 private var panel=WeatherStore.panel(c)
 override var motionEnabled=false;private set
 override var backgroundDraws=0;private set
 override fun startBackground() {
  motionEnabled=try{MutedPalette.motionAllowed(android.provider.Settings.Global.getFloat(context.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f),(context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode)}catch(_:Exception){false}
 }
 override fun updateHeader() {
  val now=System.currentTimeMillis();if(now/60000==minute)return
  minute=now/60000;timeText=timeFormat.format(Date(now));dateText=dateFormat.format(Date(now));panel=WeatherStore.panel(context)
  dimmed=DimPolicy.active(now,AppPreferences.dimEvening(context));invalidate()
 }
 override fun show(bitmap:Bitmap){bitmap.recycle()} // Photos arrive as tiles.
 fun put(tile:CollageTile) {
  val place=places[tile.place]
  place.before?.bitmap?.recycle();place.before=null
  if(motionEnabled)place.before=place.now else place.now?.bitmap?.recycle()
  place.now=tile;place.changedAt=SystemClock.elapsedRealtime();invalidate()
 }
 /** Fades the whole screen to another arrangement, which may hold another number of photos. */
 fun rearrange(next:List<CollageCell>,tiles:List<CollageTile>) {
  dropLeaving();places.forEach{it.before?.bitmap?.recycle()}
  val old=places.mapNotNull{it.now}
  if(motionEnabled)leaving=old else old.forEach{it.bitmap.recycle()}
  leftAt=SystemClock.elapsedRealtime();cells=next;places=next.map{Place()};tiles.forEach{put(it)};invalidate()
 }
 private fun dropLeaving(){leaving.forEach{it.bitmap.recycle()};leaving=emptyList()}
 override fun clear(){motionEnabled=false;dropLeaving();places.forEach{it.now?.bitmap?.recycle();it.before?.bitmap?.recycle();it.now=null;it.before=null}}
 private fun look(tile:CollageTile)=looks.getOrPut(tile){
  val r=RectF(tile.at.left.toFloat(),tile.at.top.toFloat(),(tile.at.left+tile.at.width).toFloat(),(tile.at.top+tile.at.height).toFloat())
  Look(Path().apply{addRoundRect(r,CORNER,CORNER,Path.Direction.CW)},LinearGradient(0f,r.bottom-90f,0f,r.bottom,Color.TRANSPARENT,Color.argb(150,8,25,42),Shader.TileMode.CLAMP))
 }
 private fun drawTile(canvas:Canvas,tile:CollageTile,alpha:Int) {
  val x=tile.at.left.toFloat();val bottom=(tile.at.top+tile.at.height).toFloat();val look=look(tile)
  canvas.save();canvas.clipPath(look.clip)
  paint.shader=null;paint.alpha=alpha;canvas.drawBitmap(tile.bitmap,x,tile.at.top.toFloat(),paint)
  if(tile.caption!=null) {
   shade.shader=look.foot;shade.alpha=alpha;canvas.drawRect(x,bottom-90f,x+tile.at.width,bottom,shade)
   paint.typeface=sans;paint.textSize=24f;paint.textAlign=Paint.Align.LEFT
   paint.color=CouchTheme.INK;paint.alpha=alpha;canvas.drawText(tile.caption,x+20f,bottom-30f,paint)
   paint.color=CouchTheme.COUCH;paint.alpha=alpha;canvas.drawRect(x+20f,bottom-19f,x+52f,bottom-15f,paint)
  }
  canvas.restore()
 }
 override fun onDraw(canvas:Canvas) {
  canvas.drawColor(CouchTheme.BG);val scale=min(width/1920f,height/1080f)
  canvas.save();canvas.translate((width-1920*scale)/2,(height-1080*scale)/2);canvas.scale(scale,scale)
  val now=SystemClock.elapsedRealtime();var fading=false
  if(leaving.isNotEmpty()) {
   val gone=((now-leftAt)/FADE_MS).coerceIn(0f,1f)
   if(gone<1f){fading=true;leaving.forEach{drawTile(canvas,it,((1-gone)*255).toInt())}} else dropLeaving()
  }
  for(place in places) {
   val tile=place.now ?: continue
   val done=if(motionEnabled)((now-place.changedAt)/FADE_MS).coerceIn(0f,1f) else 1f
   // The next photo may have another shape, so the old one fades out as well.
   if(done<1f){fading=true;place.before?.let{drawTile(canvas,it,((1-done)*255).toInt())}} else {place.before?.bitmap?.recycle();place.before=null}
   drawTile(canvas,tile,(done*255).toInt())
  }
  paint.alpha=255
  if(places.all{it.now==null}){paint.typeface=sans;paint.textSize=32f;paint.textAlign=Paint.Align.CENTER;paint.color=CouchTheme.INK;canvas.drawText("No photos stored yet. Open Couch Photos to choose some.",960f,540f,paint)}
  shade.shader=corner;shade.alpha=255;canvas.drawRect(1300f,0f,1920f,620f,shade)
  paint.color=CouchTheme.INK;paint.textAlign=Paint.Align.RIGHT;paint.setShadowLayer(8f,0f,2f,Color.argb(170,0,0,0))
  paint.typeface=brand;paint.textSize=88f;canvas.drawText(timeText,1876f,112f,paint)
  paint.typeface=sans;paint.textSize=32f;canvas.drawText(dateText,1876f,158f,paint)
  if(AppPreferences.weatherEnabled(context)) {
   canvas.drawText("${panel.temperature}  ${panel.condition}",1876f,204f,paint)
   paint.textSize=12f;canvas.drawText("open-meteo.com · CC BY 4.0",1876f,226f,paint)
  }
  paint.clearShadowLayer()
  if(dimmed)canvas.drawColor(Color.argb(DimPolicy.ALPHA,0,0,0))
  canvas.restore()
  if(fading)postInvalidateOnAnimation()
 }
}

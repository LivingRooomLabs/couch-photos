// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import android.service.dreams.DreamService
import android.content.Context
import android.graphics.*
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.KeyEvent
import android.view.WindowManager
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
import kotlin.math.min

/** Android owns activation and dismissal; this service never starts itself or acquires wake/audio locks. */
class PhotoDreamService:DreamService() {
 private val handler=Handler(Looper.getMainLooper())
 private val worker=Executors.newSingleThreadExecutor()
 private var active=false
 private var generation=0
 private var rendering=false
 private var nextFrame=0L
 private var startIndex=0
 private var sequenceGeneration=""
 private lateinit var picture:SaverDisplay
 private var heroStyle=true
 private var backDismissed=false
 override fun dispatchKeyEvent(event:KeyEvent):Boolean {
  // Keep both halves (and repeats) of Back inside the dream. Finishing on key-up
  // leaves no trailing Back event to pop the activity underneath.
  if(event.keyCode==KeyEvent.KEYCODE_BACK) {
   if(event.action==KeyEvent.ACTION_UP && !backDismissed) {
    backDismissed=true
    finish()
   }
   return true
  }
  return super.dispatchKeyEvent(event)
 }
 private val tick=object:Runnable {
  override fun run() {
   if(!active) return
   val audio=getSystemService(Context.AUDIO_SERVICE) as AudioManager
   if(!DreamPolicy.mayRun(audio.isMusicActive && !video.audible())) { finish();return }
   val now=SystemClock.elapsedRealtime()
   if(video.busy || lookingForVideo) { /* The photos wait underneath. */ }
   else if(now>=nextFrame && !rendering && VideoPolicy.due(videoEvery,sinceVideo,clips.size))startVideo()
   else if(now>=nextFrame && !rendering) { 
    val collage=picture as? CollageView
    if(collage!=null){nextFrame=now+CollagePolicy.interval(collage.cells.size,stay);renderTile(collage)} else {nextFrame=now+stay;render()}
   }
   picture.updateHeader()
   handler.postDelayed(this,1000L.coerceAtLeast(minOf(5000L,60000-System.currentTimeMillis()%60000,if(nextFrame>now)nextFrame-now else 5000L)))
  }
 }
 override fun onAttachedToWindow() {
  super.onAttachedToWindow()
  isInteractive=false // Android dismisses on the first remote input; no key can launch an app through us.
  isFullscreen=true
  isScreenBright=false // Keep the existing OS dim/sleep policy; no extra keep-awake flag.
  window?.decorView?.systemUiVisibility=View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
  CouchTheme.protect(window)
  val style=getSharedPreferences("dream",0).getString("style","hero")
  heroStyle=style=="hero"
  // The arrangement is mirrored at random each time, which also spares the screen from fixed lines.
  val random=Random()
  val tiles=getSharedPreferences("dream",0).getInt("tiles",4).takeIf{it in CollagePolicy.counts || it==CollagePolicy.MIXED} ?: 4
  mixed=tiles==CollagePolicy.MIXED
  picture=when(style){
   "collage"->CollageView(this,CollagePolicy.cells(if(mixed)CollagePolicy.nextCount(0,random) else tiles,CollageTiles.uprightShare(Photos.currentFiles(this)),random.nextBoolean(),random.nextBoolean()))
   "classic"->DreamView(this)
   else->HeroDreamView(this)
  }
  heroStyle=picture is HeroDreamView
  video=VideoStage(this,CouchTheme.protects)
  setContentView(android.widget.FrameLayout(this).apply{addView(picture as View);addView(video)})
 }
 private lateinit var video:VideoStage
 private var videoEvery=0
 private var clips=emptyList<VideoClip>()
 /** Photos shown since the last video. */
 private var sinceVideo=0
 private var lookingForVideo=false
 /** Plays the next video if the NAS answers. Otherwise the photos go on, and it is tried again after the usual number. */
 private fun startVideo() {
  sinceVideo=0;lookingForVideo=true
  val token=generation;val prefs=getSharedPreferences("dream",0)
  val at=VideoPolicy.next(prefs.getInt("videoCursor",0),clips.size);val clip=clips[at]
  prefs.edit().putInt("videoCursor",at+1).apply()
  worker.execute {
   fun request(places:List<String>,source:androidx.media3.datasource.DataSource.Factory,close:()->Unit)=
    VideoStage.Request(places,source,close,PhotoCaption.lines(clip.taken,System.currentTimeMillis(),null)?.first,AppPreferences.videoSound(this),AppPreferences.videoSeconds(this))
   val request=try{
    if(clip.inFolder)SharedFolder.saved(applicationContext)?.let{folder->
     // Closing a connection talks to the network, so it is done on a thread of its own.
     request(listOf(android.net.Uri.Builder().scheme("smb").authority("folder").appendPath(clip.path.substringAfterLast('\\')).toString()),FolderVideo.Factory(folder,clip.path)){Thread{folder.close()}.start()}
    } else Photos.session(applicationContext)?.addresses(clip)?.let{(places,cookie)->request(places,VideoStage.web(cookie)){}}
   }catch(_:Exception){null}
   handler.post {
    if(!active || token!=generation){request?.close?.invoke();return@post}
    lookingForVideo=false
    if(request==null){soon();return@post}
    video.play(request){shown->
     if(active && token==generation) {
      val state=getSharedPreferences("dream-state",0);val name=if(shown)"videosShown" else "videosSkipped"
      state.edit().putInt(name,state.getInt(name,0)+1).apply()
      clips=Photos.clips(this)
      soon()
     }
    }
   }
  }
 }
 /** Moves on to the next photo a moment from now. */
 private fun soon(){nextFrame=SystemClock.elapsedRealtime()+2000;handler.removeCallbacks(tick);handler.post(tick)}
 private var stay=DreamPolicy.INTERVAL
 private val sequence=SlideSequence()
 override fun onDreamingStarted() {
  super.onDreamingStarted()
  backDismissed=false
  stay=AppPreferences.photoSeconds(this)*1000L
  val audio=getSystemService(Context.AUDIO_SERVICE) as AudioManager
  if(audio.isMusicActive) { finish();return }
  active=true;generation++;nextFrame=0;onTiles=arrayOfNulls(0);turns.clear();rounds=0
  videoEvery=AppPreferences.videoEvery(this);clips=if(videoEvery>0)Photos.clips(this) else emptyList();sinceVideo=0;lookingForVideo=false
  val files=Photos.currentFiles(this);sequenceGeneration=files.firstOrNull()?.name?.substringBefore('-').orEmpty()
  val sequencePrefs=getSharedPreferences("dream",0)
  startIndex=PhotoPoolPolicy.startCursor(sequencePrefs.getString("cursorGeneration","").orEmpty(),sequenceGeneration,sequencePrefs.getInt("cursor",0),files.size)
  picture.startBackground()
  getSharedPreferences("dream-state",0).edit().putBoolean("active",true).putBoolean("backgroundMotion",picture.motionEnabled).putLong("startedAt",System.currentTimeMillis()).apply()
  handler.post(tick)
 }
 private var onTiles=arrayOfNulls<String>(0)
 private var turns=mutableListOf<Int>()
 private var lastTurn=-1
 /** True when the number of photos in the collage varies; [rounds] counts how often every place has changed. */
 private var mixed=false
 private var rounds=0
 /** Changes one place of the collage, or fills every place the first time. */
 private fun renderTile(collage:CollageView) {
  rendering=true
  Photos.refresh(applicationContext);WeatherStore.refresh(applicationContext)
  val token=generation;val files=Photos.currentFiles(this)
  if(files.isEmpty()){rendering=false;return}
  val currentGeneration=files.first().name.substringBefore('-')
  if(currentGeneration!=sequenceGeneration){sequenceGeneration=currentGeneration;startIndex=0}
  if(onTiles.size!=collage.cells.size)onTiles=arrayOfNulls(collage.cells.size)
  val full=onTiles.none{it==null}
  val another=mixed && full && turns.isEmpty() && rounds>=CollagePolicy.ROUNDS
  val number=if(another)CollagePolicy.nextCount(onTiles.size,Random()) else onTiles.size
  val places=if(another)(0 until number).toList() else if(!full)onTiles.indices.filter{onTiles[it]==null} else {
   if(turns.isEmpty()){turns=CollagePolicy.round(number,lastTurn,Random()).toMutableList();rounds++}
   lastTurn=turns.removeAt(0);listOf(lastTurn)
  }
  // The photos that came last get some more time before the whole arrangement changes.
  if(mixed && full && turns.isEmpty() && rounds>=CollagePolicy.ROUNDS && !another)nextFrame=SystemClock.elapsedRealtime()+maxOf(stay/2,CollagePolicy.interval(number,stay))
  val start=startIndex;val showing=onTiles.filterNotNull().toMutableSet()
  worker.execute {
   val tiles=mutableListOf<Pair<String,CollageTile>>();var at=start;var cells=collage.cells
   try {
    val names=files.map{it.name}
    val times=try{org.json.JSONObject(getSharedPreferences("state",0).getString("photoTimes","{}").orEmpty())}catch(_:Exception){org.json.JSONObject()}
    if(another){val random=Random();cells=CollagePolicy.cells(number,CollageTiles.uprightShare(files),random.nextBoolean(),random.nextBoolean())}
    for(place in places) {
     val cell=cells[place]
     val slide=sequence.pick(names,at,showing){CollageTiles.upright(files[it])==cell.upright}
     at+=slide.advance
     val name=names[slide.main];val now=System.currentTimeMillis()
     val tile=try{CollageTiles.make(files[slide.main],place,cell,PhotoCaption.lines(PhotoCaption.seconds(name,times),now,null)?.first)}catch(_:Exception){null}
     if(tile!=null){tiles.add(name to tile);showing.add(name)}
    }
   } catch(_:Exception) { /* The photos already on screen stay. */ }
   handler.post {
    rendering=false
    if(!active || token!=generation){tiles.forEach{it.second.bitmap.recycle()};return@post}
    if(another) {
     rounds=0;lastTurn=-1
     if(tiles.isNotEmpty()){onTiles=arrayOfNulls(number);tiles.forEach{(name,tile)->onTiles[tile.place]=name};collage.rearrange(cells,tiles.map{it.second})}
    } else tiles.forEach{(name,tile)->onTiles[tile.place]=name;collage.put(tile)}
    moveOn(at-start,files.size,currentGeneration,if(places.size>1)1 else places.size)
   }
  }
 }
 /** Remembers the place in the random order, and asks for a new set once this one has been seen. */
 private fun moveOn(advance:Int,size:Int,key:String,changes:Int=advance) {
  // A collage filled all at once counts as one change, so a video never follows right behind it.
  sinceVideo+=changes;if(videoEvery>0)clips=Photos.clips(this)
  val store=getSharedPreferences("state",0)
  if(startIndex+advance>=size && store.getLong("libraryCount",0)>size)store.edit().putBoolean("poolShown",true).apply()
  startIndex=PhotoPoolPolicy.nextCursor(startIndex,advance,size)
  getSharedPreferences("dream",0).edit().putInt("cursor",startIndex).putString("cursorGeneration",key).apply()
 }
 private fun render() {
  rendering=true
  Photos.refresh(applicationContext);WeatherStore.refresh(applicationContext)
  val token=generation
  val files=Photos.currentFiles(this)
  val currentGeneration=files.firstOrNull()?.name?.substringBefore('-').orEmpty()
  if(currentGeneration!=sequenceGeneration){sequenceGeneration=currentGeneration;startIndex=0}
  val sequenceKey=sequenceGeneration
  val mode=getSharedPreferences("dream",0).getInt("columns",0).takeIf { it in 0..3 } ?: 0
  worker.execute {
   var bitmap:Bitmap?=null
   var count=0
   var fitPercent=0
   var previews=emptyList<Bitmap>()
   var selection=0
   var face:FaceRegion?=null
   var heroBackground:Bitmap?=null
   var framing="auto"
   var captions=emptyList<HeroCaption>()
   try {
    if(files.isNotEmpty()) {
     if(heroStyle){
      // Decides what to show next; photos it had to open to decide are kept in [opened].
      var main:Bitmap?=null;val opened=HashMap<Int,Bitmap>()
      val slide=sequence.next(files.map{it.name},startIndex,{index->
       framing=PhotoFraming.mode(applicationContext,files[index].name.substringAfter('-'))
       main=PhotoDecoding.load(files[index])
       // An upright photo shares the screen with the upright photos that follow it. A framing the
       // owner chose for this photo is respected by showing it alone.
       main?.let{if(framing!="auto")1 else HeroLayoutPolicy.count(it.width.toFloat()/it.height)} ?: 1
      }){index->
       val candidate=try{PhotoDecoding.load(files[index])}catch(_:Exception){null}
       if(candidate!=null && HeroLayoutPolicy.upright(candidate.width.toFloat()/candidate.height)){opened[index]=candidate;true} else {candidate?.recycle();false}
      }
      val currentIndex=slide.main;val partners=slide.partners.map{it to opened.getValue(it)}
      count=slide.advance
      val times=try{org.json.JSONObject(getSharedPreferences("state",0).getString("photoTimes","{}").orEmpty())}catch(_:Exception){org.json.JSONObject()}
      val now=System.currentTimeMillis();val birth:Long?=null
      fun lines(index:Int)=PhotoCaption.lines(PhotoCaption.seconds(files[index].name,times),now,birth)
      val photo=main
      if(photo!=null && partners.isNotEmpty()){
       val shown=listOf(currentIndex to photo)+partners
       bitmap=HeroComposite.compose(shown.map{it.second})
       captions=HeroLayoutPolicy.panels(shown.size).mapIndexed{i,panel->HeroCaption(panel.first.toFloat(),lines(shown[i].first))}
      } else {
       bitmap=photo;face=photo?.let{HeroComposition.detect(it)}
       captions=listOf(HeroCaption(0f,lines(currentIndex)))
      }
      heroBackground=bitmap?.let{HeroBackdrop.create(it,face)}
      // A compact strip of what comes next. Three photos across leave no clear corner for it.
      val onScreen=(listOf(currentIndex)+slide.partners).toSet()
      val seen=onScreen+files.indices.filter{sequence.shownEarly(files[it].name)}
      if(onScreen.size<3)previews=HeroLayoutPolicy.upNext(files.size,startIndex+count,seen).mapNotNull{index->try{PhotoDecoding.load(files[index],256,256)}catch(_:Exception){null}}
      selection=-1
     } else {
     val candidates=DreamPolicy.indices(files.size,startIndex,3).map { files[it] }
     val sizes=candidates.map {
      val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
      BitmapFactory.decodeFile(it.path,bounds);PhotoSize(bounds.outWidth,bounds.outHeight)
     }
     count=DreamPolicy.chooseCount(sizes,mode)
     fitPercent=(DreamPolicy.coverage(sizes,count)*100).toInt()
     val chosen=candidates.take(count)
     val frame=WeatherRenderer.composeSources(applicationContext,chosen,WeatherStore.panel(applicationContext),fullHeight=true)
     bitmap=BitmapFactory.decodeFile(frame.path)
     }
    }
   } catch(_:Exception) { /* Retain a previous frame on cache/decoder failure; weather/time remain live. */ }
   val result=bitmap;val columns=count;val coveragePercent=fitPercent;val previewImages=previews;val selectedPreview=selection;val heroFace=face;val cachedBackdrop=heroBackground;val heroCaptions=captions
   handler.post {
    rendering=false
    if(!active || token!=generation) { result?.recycle();cachedBackdrop?.recycle();previewImages.forEach{it.recycle()};return@post }
    if(result!=null) {
     if(picture is HeroDreamView)(picture as HeroDreamView).showHero(result,previewImages,selectedPreview,heroFace,cachedBackdrop,framing,heroCaptions) else picture.show(result)
     moveOn(columns,files.size,sequenceKey)
     val state=getSharedPreferences("dream-state",0)
     state.edit().putInt("frames",state.getInt("frames",0)+1).putInt("columns",columns).putInt("fittedAreaPercent",coveragePercent).putString("layoutPolicy",if(heroStyle)"hero-v1" else "area-fit-v1").putLong("frameAt",System.currentTimeMillis()).apply()
    } else {cachedBackdrop?.recycle();previewImages.forEach{it.recycle()}}
   }
  }
 }
 private fun stop() {
  active=false;generation++;rendering=false;handler.removeCallbacks(tick)
  if(::video.isInitialized)video.stop()
  val draws=if(::picture.isInitialized) picture.backgroundDraws else 0
  if(::picture.isInitialized) picture.clear()
  getSharedPreferences("dream-state",0).edit().putBoolean("active",false).putBoolean("backgroundMotion",false).putInt("backgroundDraws",draws).putLong("stoppedAt",System.currentTimeMillis()).apply()
 }
 override fun onDreamingStopped() { stop();super.onDreamingStopped() }
 override fun onDetachedFromWindow() { stop();super.onDetachedFromWindow() }
 override fun onDestroy() { stop();worker.shutdownNow();super.onDestroy() }
}

internal class DreamView(c:Context,private val previewPanel:WeatherPanel?=null):View(c),SaverDisplay {
 private var dimMinute=-1L;private var dimmed=false
 /** Evening dimming is drawn over the finished frame, so every layout gets it the same way. */
 override fun draw(canvas:Canvas){
  super.draw(canvas)
  val now=System.currentTimeMillis();if(now/60000!=dimMinute){dimMinute=now/60000;dimmed=DimPolicy.active(now,AppPreferences.dimEvening(context))}
  if(dimmed)canvas.drawColor(Color.argb(DimPolicy.ALPHA,0,0,0))
 }
 private var current:Bitmap?=null
 private var previous:Bitmap?=null
 private var fadeAt=0L
 private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
 private val weatherPaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
 private val clockTypeface=CouchTheme.sans(c)
 private val sourceRect=Rect(48,DreamPolicy.TOP,1872,DreamPolicy.BOTTOM)
 private val destinationRect=RectF(48f,DreamPolicy.TOP.toFloat(),1872f,DreamPolicy.BOTTOM.toFloat())
 private val backgroundPaint=Paint()
 private val drift=Matrix()
 private var gradient:LinearGradient=makeGradient(0xff263743.toInt())
 override var motionEnabled=false;private set
 override var backgroundDraws=0;private set
 private val animationTick=object:Runnable {
  override fun run() { if(motionEnabled) { invalidate();postDelayed(this,200) } }
 }
 private fun makeGradient(color:Int):LinearGradient {
  val base=MutedPalette.muted(color)
  val dark=MutedPalette.muted(base)
  return LinearGradient(-200f,-100f,1920f,1080f,intArrayOf(dark,base,dark),null,Shader.TileMode.MIRROR)
 }
 override fun startBackground() {
  backgroundDraws=0
  motionEnabled=try {
   MutedPalette.motionAllowed(android.provider.Settings.Global.getFloat(context.contentResolver,android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f),(context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode)
  } catch(_:Exception) { false }
  if(motionEnabled) post(animationTick)
 }
 private fun stopBackground() { motionEnabled=false;removeCallbacks(animationTick) }
 override fun onDetachedFromWindow() { stopBackground();super.onDetachedFromWindow() }
 private var headerMinute=-1L
 private var panel=previewPanel ?: WeatherStore.panel(c)
 private val clock=SimpleDateFormat(clockPattern(c)+" · "+datePattern(),Locale.getDefault()).apply { timeZone=TimeZone.getDefault() }
 private var clockText=clock.format(Date())
 override fun updateHeader() {
  val minute=System.currentTimeMillis()/60000
  if(minute!=headerMinute) { headerMinute=minute;clockText=clock.format(Date());panel=previewPanel ?: WeatherStore.panel(context);invalidate() }
 }
 override fun show(bitmap:Bitmap) {
  previous?.recycle();previous=if(motionEnabled)current else null
  if(!motionEnabled) current?.recycle()
  current=bitmap;gradient=makeGradient(WeatherRenderer.sampleColor(bitmap));fadeAt=SystemClock.elapsedRealtime();invalidate()
 }
 override fun clear() { stopBackground();previous?.recycle();previous=null;current?.recycle();current=null }
 override fun onDraw(canvas:Canvas) {
  super.onDraw(canvas);canvas.drawColor(CouchTheme.BG)
  val scale=min(width/1920f,height/1080f)
  canvas.save();canvas.translate((width-1920*scale)/2,(height-1080*scale)/2);canvas.scale(scale,scale)
  if(motionEnabled) {
   val phase=SystemClock.elapsedRealtime()/120000.0*2*Math.PI
   drift.setTranslate((kotlin.math.sin(phase)*160).toFloat(),(kotlin.math.cos(phase)*60).toFloat())
   backgroundDraws++
  } else drift.reset()
  gradient.setLocalMatrix(drift);backgroundPaint.shader=gradient
  canvas.drawRect(0f,0f,1920f,1080f,backgroundPaint)
  val fraction=((SystemClock.elapsedRealtime()-fadeAt)/450f).coerceIn(0f,1f)
  if(previous!=null && fraction>=1) { previous?.recycle();previous=null }
  paint.alpha=255;previous?.let { canvas.drawBitmap(it,sourceRect,destinationRect,paint) }
  paint.alpha=if(previous==null)255 else (255*fraction).toInt();current?.let { canvas.drawBitmap(it,sourceRect,destinationRect,paint) };paint.alpha=255
  if(current==null) {
   paint.color=Color.WHITE;paint.textSize=30f;paint.textAlign=Paint.Align.CENTER
   canvas.drawText("No photos stored yet. Open Couch Photos to choose some.",960f,570f,paint)
  }
  if(AppPreferences.weatherEnabled(context))WeatherRenderer.drawPanel(canvas,panel,weatherPaint,AppPreferences.weatherLabel(context))
  paint.typeface=clockTypeface;paint.color=Color.WHITE;paint.textAlign=Paint.Align.RIGHT;paint.textSize=32f
  canvas.drawText(clockText,1810f,82f,paint);paint.textAlign=Paint.Align.LEFT
  canvas.restore()
  if(previous!=null) {
   if(fraction<1) postInvalidateDelayed(100) else { previous?.recycle();previous=null }
  }
 }
}

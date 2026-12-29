// Copyright 2026 LivingRooomLabs
// SPDX-License-Identifier: AGPL-3.0-only
package org.ambienttv.home

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.*
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * Shows one video over the photos, whole and on black, and then uncovers the photos again. The photos stay
 * visible until the video is ready to begin. Whatever goes wrong, [play] always ends by calling back.
 */
@SuppressLint("ViewConstructor","UnsafeOptInUsageError")
internal class VideoStage(c:Context,secure:Boolean):FrameLayout(c) {
 /** Addresses to try in order, how to read them, and what to let go of afterwards. */
 class Request(val addresses:List<String>,val source:DataSource.Factory,val close:()->Unit,val caption:String?,val sound:Boolean,val seconds:Int)
 private val handler=Handler(Looper.getMainLooper())
 /** Hides the photos beside a video that does not fill the screen. */
 private val backdrop=View(c).apply{setBackgroundColor(Color.BLACK);visibility=View.GONE}
 private val surface=SurfaceView(c).apply{visibility=View.GONE;setSecure(secure)}
 private val dim=View(c).apply{setBackgroundColor(Color.argb(DimPolicy.ALPHA,0,0,0));visibility=View.GONE}
 private val caption=TextView(c).apply{setTextColor(Color.WHITE);typeface=CouchTheme.sans(c,500);textSize=15f;setShadowLayer(8f,0f,2f,Color.BLACK)}
 private val cover=View(c).apply{setBackgroundColor(Color.BLACK);alpha=0f}
 private var player:ExoPlayer?=null
 private var done:((Boolean)->Unit)?=null
 private var ratio=16f/9
 private var close:(()->Unit)?=null
 private var ending=false
 private var soundUntil=0L
 private var sound=false
 val busy get()=done!=null
 /** True while sound on this TV may be ours, so the screensaver does not take it for another app's music. */
 fun audible()=(busy && sound) || SystemClock.elapsedRealtime()<soundUntil
 init {
  val edge=(24*resources.displayMetrics.density).toInt()
  addView(backdrop,LayoutParams(-1,-1));addView(surface,LayoutParams(-1,-1,Gravity.CENTER));addView(dim,LayoutParams(-1,-1))
  addView(caption,LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.START).apply{setMargins(edge,edge,edge,edge)});addView(cover,LayoutParams(-1,-1))
  visibility=View.GONE
 }
 /** [finished] gets true when the video was shown, false when it could not be. */
 fun play(request:Request,finished:(Boolean)->Unit) {
  if(busy){request.close();finished(false);return}
  done=finished;close=request.close;ending=false;sound=request.sound
  attempt(request,0)
 }
 private fun attempt(request:Request,number:Int) {
  val address=request.addresses.getOrNull(number)
  if(address==null){finish(false);return}
  var begun=false;var over=false
  // Each attempt reacts once: it begins, or the next address is tried.
  fun fail(){if(over || ending)return;over=true;handler.removeCallbacksAndMessages(null);if(begun)leave() else {release();attempt(request,number+1)}}
  val stalled=Runnable{fail()}
  // A TV has little memory for apps: keep up to 20 seconds or 32 MB ahead.
  val ahead=DefaultLoadControl.Builder().setBufferDurationsMs(10000,20000,1500,3000).setTargetBufferBytes(32*1024*1024).setPrioritizeTimeOverSizeThresholds(false).build()
  val exo=ExoPlayer.Builder(context,DefaultRenderersFactory(context).setEnableDecoderFallback(true)).setMediaSourceFactory(DefaultMediaSourceFactory(request.source)).setLoadControl(ahead).build()
  player=exo
  exo.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),request.sound)
  // With sound off the sound track is not even opened, so nothing else on the TV is interrupted.
  exo.trackSelectionParameters=exo.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,!request.sound).build()
  exo.addListener(object:Player.Listener {
   override fun onPlayerError(error:PlaybackException)=fail()
   override fun onTracksChanged(tracks:Tracks){if(!tracks.isEmpty && !tracks.isTypeSupported(C.TRACK_TYPE_VIDEO))fail()}
   override fun onVideoSizeChanged(size:VideoSize){if(size.width>0 && size.height>0){ratio=size.width*size.pixelWidthHeightRatio/size.height;shape()}}
   override fun onPlayWhenReadyChanged(play:Boolean,reason:Int){if(!play && reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)leave()}
   override fun onPlaybackStateChanged(state:Int) {
    if(over || ending)return
    when(state) {
     Player.STATE_READY -> {
      handler.removeCallbacks(stalled)
      if(!begun){begun=true;enter(request)}
     }
     Player.STATE_BUFFERING -> if(begun){handler.removeCallbacks(stalled);handler.postDelayed(stalled,VideoPolicy.STALL_LIMIT_MS)}
     Player.STATE_ENDED -> if(begun)leave() else fail()
    }
   }
   override fun onRenderedFirstFrame() {
    if(ending)return
    handler.removeCallbacks(stalled)
    cover.animate().alpha(0f).setDuration(FADE).start()
    if(request.seconds>0)handler.postDelayed({leave()},request.seconds*1000L)
   }
  })
  handler.postDelayed(stalled,VideoPolicy.START_LIMIT_MS)
  exo.setMediaItem(MediaItem.fromUri(address));exo.prepare()
 }
 private fun enter(request:Request) {
  dim.visibility=if(DimPolicy.active(System.currentTimeMillis(),AppPreferences.dimEvening(context)))View.VISIBLE else View.GONE
  caption.text=request.caption.orEmpty();caption.visibility=View.INVISIBLE;surface.visibility=View.GONE;backdrop.visibility=View.GONE
  visibility=View.VISIBLE;cover.alpha=0f
  cover.animate().alpha(1f).setDuration(FADE).withEndAction {
   if(ending || player==null)return@withEndAction
   backdrop.visibility=View.VISIBLE;caption.visibility=View.VISIBLE;surface.visibility=View.VISIBLE;shape()
   player?.setVideoSurfaceView(surface);player?.playWhenReady=true
   // A decoder that never delivers a picture must not leave a black screen.
   handler.postDelayed({if(!ending && cover.alpha==1f)leave()},VideoPolicy.STALL_LIMIT_MS)
  }.start()
 }
 private fun leave() {
  if(ending || !busy)return
  ending=true;handler.removeCallbacksAndMessages(null)
  cover.animate().alpha(1f).setDuration(FADE).setUpdateListener{player?.volume=1f-it.animatedFraction}.withEndAction {
   cover.animate().setUpdateListener(null)
   release();backdrop.visibility=View.GONE;surface.visibility=View.GONE;caption.visibility=View.INVISIBLE;dim.visibility=View.GONE
   cover.animate().alpha(0f).setDuration(FADE).withEndAction{finish(true)}.start()
  }.start()
 }
 private fun finish(shown:Boolean){handler.removeCallbacksAndMessages(null);release();letGo();visibility=View.GONE;val tell=done;done=null;tell?.invoke(shown)}
 private fun release(){player?.let{if(sound)soundUntil=SystemClock.elapsedRealtime()+VideoPolicy.SOUND_TAIL_MS;player=null;it.release()}}
 /** Ends at once, without calling back. */
 fun stop(){done=null;ending=true;handler.removeCallbacksAndMessages(null);cover.animate().cancel();cover.alpha=0f;release();letGo();visibility=View.GONE}
 private fun letGo(){close?.invoke();close=null}
 private fun shape() {
  val size=VideoPolicy.fit(ratio,width,height)
  if(width>0 && (surface.layoutParams.width!=size.first || surface.layoutParams.height!=size.second))surface.layoutParams=LayoutParams(size.first,size.second,Gravity.CENTER)
 }
 override fun onSizeChanged(w:Int,h:Int,oldW:Int,oldH:Int){super.onSizeChanged(w,h,oldW,oldH);post{shape()}}
 companion object {
  private const val FADE=500L
  /** Reads from the NAS with the session it wants to see. */
  fun web(cookie:String):DataSource.Factory=DefaultHttpDataSource.Factory().setConnectTimeoutMs(5000).setReadTimeoutMs(8000).setDefaultRequestProperties(mapOf("Cookie" to cookie))
 }
}

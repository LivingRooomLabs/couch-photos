// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
object PhotoDecoding {
 /** Decodes to the largest size that fits. Halving alone would leave a slightly too large photo at half its detail. */
 fun fit(maxWidth:Int,maxHeight:Int,decode:(BitmapFactory.Options)->Bitmap?):Bitmap? {
  val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};decode(bounds)
  val size=BitmapPolicy.fitted(bounds.outWidth,bounds.outHeight,maxWidth,maxHeight)
  val decoded=decode(BitmapFactory.Options().apply{inSampleSize=BitmapPolicy.coarseSample(bounds.outWidth,bounds.outHeight,size)}) ?: return null
  return Bitmap.createScaledBitmap(decoded,size.first,size.second,true).also{if(it!==decoded)decoded.recycle()}
 }
 /** Decodes a camera's original file, turned the right way up, no larger than the screen. */
 fun original(bytes:ByteArray,scratch:File):Bitmap? {
  if(android.os.Build.VERSION.SDK_INT>=28)return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))){decoder,info,_->
   val size=BitmapPolicy.fitted(info.size.width,info.size.height)
   decoder.setTargetSize(size.first,size.second);decoder.allocator=android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
  }
  try{scratch.writeBytes(bytes);return load(scratch)}finally{scratch.delete()}
 }
 /** When the camera says the photo was taken, in wall-clock seconds, or null. */
 fun taken(bytes:ByteArray):Long? = try{android.media.ExifInterface(bytes.inputStream()).let{exif->
  FolderPolicy.taken(exif.getAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL)) ?: FolderPolicy.taken(exif.getAttribute(android.media.ExifInterface.TAG_DATETIME))
 }}catch(_:Exception){null}
 fun load(file:File,maxWidth:Int=1920,maxHeight:Int=1080):Bitmap? {
  val decoded=fit(maxWidth,maxHeight){BitmapFactory.decodeFile(file.path,it)} ?: return null
  val orientation=try{android.media.ExifInterface(file.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1)}catch(_:Exception){1}
  val matrix=android.graphics.Matrix()
  when(orientation){2->matrix.setScale(-1f,1f);3->matrix.setRotate(180f);4->matrix.setScale(1f,-1f)
   5->{matrix.setRotate(90f);matrix.postScale(-1f,1f)};6->matrix.setRotate(90f)
   7->{matrix.setRotate(270f);matrix.postScale(-1f,1f)};8->matrix.setRotate(270f);else->return decoded}
  return Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,matrix,true).also{if(it!==decoded)decoded.recycle()}
 }
}

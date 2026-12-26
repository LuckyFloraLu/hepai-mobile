package com.hepai.mobile.media

import android.graphics.Bitmap
import android.graphics.Matrix

/** MediaMetadataRetriever 返回的是编码方向，视频旋转元数据需要自己应用。 */
internal fun Bitmap.rotatedBy(degrees: Int): Bitmap {
  val normalized = ((degrees % 360) + 360) % 360
  if (normalized == 0) return this

  val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
  val rotated = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
  if (rotated !== this) recycle()
  return rotated
}

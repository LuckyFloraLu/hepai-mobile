package com.hepai.mobile.media

import android.graphics.Bitmap
import android.net.Uri

/** 一段被选中的本机视频素材。缩略图只用于界面展示，不参与后续处理。 */
data class VideoAsset(
  val uri: Uri,
  val displayName: String,
  val durationMs: Long,
  val width: Int,
  val height: Int,
  val rotationDegrees: Int = 0,
  val thumbnail: Bitmap? = null,
)

/** 素材在一次对齐项目里的两种角色。 */
enum class MediaRole { Reference, Practice }

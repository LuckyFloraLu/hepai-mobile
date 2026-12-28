package com.hepai.mobile

/** Which source is used for the result preview (and, later, the exported soundtrack). */
enum class ResultAudioSource { Reference, Practice, Mute }

data class ResultAudioSettings(
  val source: ResultAudioSource = ResultAudioSource.Reference,
  val volume: Float = 0.65f,
)

enum class ExportQuality(val label: String) {
  HD720("720p"),
  FHD1080("1080p"),
  UHD4K("4K"),
}

enum class ExportStage { Composite, Audio, Save }

/** What the done page needs to describe the last (prototype-simulated) export. */
data class ExportSummary(
  val quality: ExportQuality,
  val durationMs: Long,
  val audioSource: ResultAudioSource,
)

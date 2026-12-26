package com.hepai.mobile.engine

/** One sampled frame per timestamp, 33 MediaPipe landmarks with x/y/confidence/world x/y/z. */
internal class PoseSequenceData(
  val timesSeconds: DoubleArray,
  val points: FloatArray,
  val width: Int,
  val height: Int,
) {
  val frameCount: Int
    get() = timesSeconds.size

  init {
    require(points.size == timesSeconds.size * LANDMARKS * FIELDS) {
      "Pose point buffer does not match the number of frames"
    }
  }

  companion object {
    const val LANDMARKS = 33
    const val FIELDS = 6
  }
}

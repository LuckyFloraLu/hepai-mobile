package com.hepai.mobile.engine

/** JNI bridge to the Android slice of hepai's C++ alignment core. */
internal object NativeAligner {
  init {
    System.loadLibrary("hepai_core")
  }

  /**
   * Timestamps are in seconds, points hold [x, y, confidence, worldX, worldY, worldZ] for 33
   * landmarks per frame. Returns a JSON payload with mapping, cost, mirrored, quality and warnings.
   */
  external fun align(
    referenceTimes: DoubleArray,
    referencePoints: FloatArray,
    referenceWidth: Int,
    referenceHeight: Int,
    practiceTimes: DoubleArray,
    practicePoints: FloatArray,
    practiceWidth: Int,
    practiceHeight: Int,
    referenceStartSeconds: Double,
    referenceEndSeconds: Double,
    fps: Double,
    mirror: String,
  ): String
}

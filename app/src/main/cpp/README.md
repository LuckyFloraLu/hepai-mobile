# 合拍 Android 原生对齐核心

这里是桌面版 `hepai` 的 C++ 数学核心在 Android 上的切片，不包含桌面端的媒体基础设施。

- `include/hepai/` 与 `core/` 下的 `types.cpp`、`pose.cpp`、`alignment.cpp`、`mapping.cpp`、`timing.cpp` 来自 `hepai` 的 `include/hepai/` 和 `src/core/`，未做逻辑修改；同一作者的 MIT 许可保留在 `LICENSE`。
- **已接入 HiGHS 1.12.0**：`timing.cpp` 用 HiGHS 求解「流畅优先」LP。预编译静态库、头文件和生成头文件在 `third_party/highs/`，来源、构建参数和许可见其中的 `README.md`；可复用 `scripts/build-highs-android.sh` 重建。
- 仍未接入 `audio.cpp`、替换段 / 音频生成、MediaPipe 解帧 / 媒体基础设施；移动端通过 Media3 FrameExtractor + MediaPipe PoseLandmarker 提供姿态序列。
- `hepai_jni.cpp` 是 JNI 入口，对应 Kotlin 的 `com.hepai.mobile.engine.NativeAligner`：
  - `align(...)`：姿态 → 特征 → two-stage DTW → 原始 `mapping`；
  - `smoothTiming(requestJson)`：对原始映射应用桌面同款 `smooth-v1` + HiGHS，返回平滑映射、平均速度、速度上下限、最大偏移、fallback 和 issue 列表。
- 构建：NDK 30.0.16248370 / CMake 3.31.6 / C++20，静态链接 `libc++`；`libhepai_core.so` 另链系统 `libz.so`（HiGHS 的 ZLIB 支持）。
- 三个 ABI（`arm64-v8a`、`armeabi-v7a`、`x86_64`）的 HiGHS 静态库均已编出；模拟器运行验证的是 `arm64-v8a`。

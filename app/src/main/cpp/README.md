# 合拍 Android 原生对齐核心

当前只接入桌面版 `hepai` 的核心算法切片，不包含桌面端的媒体基础设施。

- `include/hepai/` 与 `core/` 下的 `types.cpp`、`pose.cpp`、`alignment.cpp` 来自 `hepai` 的
  `include/hepai/` 和 `src/core/`，未做逻辑修改；同一作者的 MIT 许可保留在 `LICENSE`。
- `mapping.cpp`、`timing.cpp`、`audio.cpp` 和 HiGHS 尚未接入；因此这里只输出原始时间映射，
  还没有做「流畅优先」的 HiGHS 速度平滑。
- `alignment_jni.cpp` 是统一的 JNI 入口，对应 Kotlin 侧
  `com.hepai.mobile.engine.NativeAligner.align`。
- 构建：NDK 30.0.16248370 / CMake 3.31.6 / C++20，静态链接 `libc++`。

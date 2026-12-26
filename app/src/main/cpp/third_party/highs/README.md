# HiGHS 1.12.0（Android 预编译静态库）

[smooth 对齐](/Users/lishengxie/video-align/hepai-mobile/docs/highs.md)的 LP 求解器是 HiGHS 1.12.0。

- 上游：https://github.com/ERGO-Code/HiGHS/tree/v1.12.0
- 源码包：https://codeload.github.com/ERGO-Code/HiGHS/tar.gz/refs/tags/v1.12.0
- 源码包 SHA-256：`cd0daddaca57e66b55524588d715dc62dcee06b5ab9ad186412dc23bc71ae342`
- 许可：MIT（见 `LICENSE.txt` 和 `docs/licenses/highs-MIT.txt`）

这里提交的是 2026-12-26 用 Android NDK r30 / CMake 3.31.6 构建的产物，不包含 HiGHS 的 `.cpp` 源码：

- `lib/<abi>/libhighs.a`：Release、`FAST_BUILD=ON`、`BUILD_SHARED_LIBS=OFF`、`ANDROID_STL=c++_static`、`ANDROID_PLATFORM=android-28`、ZLIB 开启，已 strip debug；分别针对 `arm64-v8a`、`armeabi-v7a`、`x86_64` 构建。
- `include/`：从 HiGHS 1.12.0 `highs/` 复制的头文件（保持相对目录），用于编译 `core/timing.cpp`。
- `generated/<abi>/HConfig.h`、`highs_export.h`：对应 ABI 的构建期生成头文件。`HConfig.h` 在 x86_64 上会启用 `HIGHS_HAVE_MM_PAUSE`，所以不要合并成一份。
- `LICENSE.txt`：MIT 许可。

重新构建：

```sh
HIGHS_SRC=/path/to/HiGHS-1.12.0 ./scripts/build-highs-android.sh
```

该库依赖 Android 系统的 `libz.so`，`app/src/main/cpp/CMakeLists.txt` 已把 `z` 链进 `libhepai_core.so`。App 以 `HIGHS_STATIC_DEFINE` 编译 `timing.cpp`，并只把这些静态库链进自己的共享库，不额外分发 `libhighs.so`。

> 仅移动端的 `smooth-v1` 时间映射使用 HiGHS；运行期间不读模型文件、不解码媒体，也不使用 HiGHS 的 GZ 读取路径。

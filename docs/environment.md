# 合拍 Android 开发环境

更新时间：2026-12-26。

## 当前状态

这台 Mac 上环境已经配置完成，工程已构建通过，并已在模拟器上验证「系统选片 → Lumo 化对齐工作台（可缩放 / 可滑动时间线、音频辅助轴、可拖动小窗）→ 模型对齐任务」流程，以及「MediaPipe 姿态推理 + JNI C++ 核心 + HiGHS 流畅映射」的引擎 instrumented 测试。如果要手动在另一台机器复现，按本文步骤操作即可。

当前已安装：

- macOS 26.7.3，Apple Silicon；Homebrew、Git、Xcode Command Line Tools 已有。
- Android Studio Rabbit 3 / 2026.2.3 Patch 1（Homebrew cask `2026.2.3.7`）
- OpenJDK 21.0.13.1（Homebrew `openjdk@21`，keg-only；已软链到用户目录）
- Android SDK Platform 37.1、Build-Tools 36.0.0、Platform-Tools 37.0.3、Command-line Tools 24.0
- NDK r30 / `30.0.16248370`
- CMake `3.31.6`
- Gradle Wrapper 9.6.0
- Android Emulator 37.3.10；AVD `Medium_Phone_API_37.0`（API 37.0 / arm64 / Google Play，当前在用）

未安装 / 未连接：

- Android 真机（当前没有 `adb devices`，需要连接并允许 USB 调试；模拟器组件和 AVD 已在）

首次构建验证：

```sh
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug
```

结果：`BUILD SUCCESSFUL`，APK 在 `app/build/outputs/apk/debug/app-debug.apk`。

## 目标环境

| 项 | 版本 | 用途 |
| --- | --- | --- |
| Android Studio | Rabbit 3 / 2026.2.3 Patch 1（Apple Silicon） | IDE、SDK Manager、Emulator、Gradle 同步 |
| JDK | 21（OpenJDK 21 或 Temurin 21） | 终端 / Gradle 构建；AGP 9.5 最低要求 JDK 17 |
| Android Gradle Plugin | 9.5.3 | 工程构建插件 |
| Gradle | 9.6.0 | Gradle Wrapper |
| Android SDK Platform | 37.1 | `compileSdk = 37.1` |
| Android Build-Tools | 36.0.0 | AGP 9.5 默认版本 |
| Target SDK | 36 | 真机 / 模拟器验收目标 |
| Min SDK | 28 | 最低 Android 9 |
| NDK | r30 LTS / 30.0.16248370 | 构建 Android 原生对齐核心 / JNI |
| CMake | 3.31.6 | 原生库构建 |
| Compose BOM | 2026.12.00 | Compose UI 1.13.1 / Material3 1.5.0 |
| Kotlin / Compose compiler | 2.3.20 | AGP 9 内置 Kotlin；只额外应用 Compose compiler 插件 |
| Media3 | 1.11.2 | 已接入预览 / 对齐页（ExoPlayer + PlayerView）和 inspector-frame（引擎抽帧）；transformer 待接入 |
| MediaPipe Tasks Vision | 1.4.0 | CPU PoseLandmarker，9MB 姿态模型随 APK |
| HiGHS | 1.12.0 | MIT；Android 三 ABI 静态库，供 smooth-v1 LP 使用 |
| Lumo UI（Gradle 插件） | 1.2.5 | 代码生成组件；不打包进运行时 |
| com.nomanr:composables | 1.1.0 | Lumo Slider 运行时；Apache-2.0 |
| JUnit | 4.13.2 | 区间、音频共同时间线和时间格式化单元测试 |
| AndroidX Test | runner 1.7.0 / ext-junit 1.3.0 | 引擎 instrumented 测试 |
| Lifecycle | 2.10.0 | viewmodel / runtime-compose |

备注：
- Android Studio Rabbit 3 自带 JBR 25；IDE 使用它没有问题。终端和 CI 建议用 JDK 21。
- AGP 9.5 默认启用内置 Kotlin，不需要再应用 `org.jetbrains.kotlin.android`。
- Compose 1.13.1 要求 compileSdk 37.1，因此 SDK Platform 必须装 37.1，不是仅 37.0。
- Compose BOM 2026.12.00 当前包含 Compose UI 1.13.1、Material3 1.5.0。

参考：

- [Android Studio Rabbit 3](https://developer.android.com/studio/releases)
- [AGP 9.5 release notes](https://developer.android.com/build/releases/agp-9-5-0-release-notes)
- [Built-in Kotlin migration](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Compose BOM](https://developer.android.com/develop/ui/compose/bom)
- [Compose 1.13 release notes](https://developer.android.com/jetpack/androidx/releases/compose-ui)
- [Android NDK downloads](https://developer.android.com/ndk/downloads)
- [Media3 releases](https://developer.android.com/jetpack/androidx/releases/media3)

## 1. 安装 IDE 和 JDK

```sh
brew install --cask android-studio
```

JDK 21 有两种装法：

```sh
# 不需要管理员密码；本机采用这一种
brew install openjdk@21
ln -sfn /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk \
  "$HOME/Library/Java/JavaVirtualMachines/openjdk-21.jdk"
```

或者：

```sh
# 安装 pkg，会要求 macOS 管理员密码
brew install --cask temurin@21
```

安装 Android Studio 后第一次启动它，完成初始化引导。教程里安装 Android Studio 后自带 JBR 25；它用于 IDE 自身，终端仍建议按上面的步骤安装 JDK 21。

## 2. 安装 Android 命令行工具和 SDK

Homebrew 安装的命令行工具：

```sh
brew install --cask android-commandlinetools
```

然后设置临时环境变量：

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:/opt/homebrew/bin:$PATH"
```

安装 SDK 组件：

```sh
android sdk --sdk="$ANDROID_HOME" install "platforms/android-37.1"
android sdk --sdk="$ANDROID_HOME" install "build-tools/36.0.0"
android sdk --sdk="$ANDROID_HOME" install "cmdline-tools/latest"
android sdk --sdk="$ANDROID_HOME" install "cmake/3.31.6"
android sdk --sdk="$ANDROID_HOME" install "ndk/30.0.16248370"
```

也可以直接打开 Android Studio：

**Settings → Languages & Frameworks → Android SDK**，在 SDK Platforms 里勾选 **Android 37.1**，在 SDK Tools 里勾选 Build-Tools 36.0.0、Platform-Tools、Command-line Tools (latest)、NDK (Side by side) 30.0.16248370、CMake 3.31.6。

> Android SDK 管理现在推荐 `android sdk`；旧的 `sdkmanager` 会给出 deprecated 提示并转用新命令。本机仍保留了旧工具，但安装以后者为准。

不用单独安装 `emulator`/系统镜像，除非要用模拟器。真机通常更适合验证视频解码、MediaPipe 和导出性能。

## 3. 写入 Shell 环境

在 `~/.zshrc` 中加入：

```sh
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:/opt/homebrew/bin:$PATH"
```

重新打开终端后确认：

```sh
java -version
adb version
sdkmanager --version
```

Android Studio 内再检查：

- **Android Studio → Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**：选 JDK 21（或 IDE 自带的 JBR）。
- SDK 路径指向 `~/Library/Android/sdk`。

## 4. 检查脚本

工程自带：

```sh
cd /Users/lishengxie/video-align/hepai-mobile
./scripts/check-android-env.sh
```

它会检查 Android Studio、JDK、SDK 平台 / Build-Tools / Platform-Tools / NDK / CMake、adb 和已连接设备。当前这台机器的结果是 15 passed、1 warning（未连接真机）。

## 5. 首次构建

```sh
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug
```

第一次会下载 Gradle Wrapper、AGP 和 AndroidX 依赖；本机的依赖缓存已建立。构建成功后会生成：

```text
app/build/outputs/apk/debug/app-debug.apk
```

如果依赖下载出现 TLS/超时，先重试一次；本机在下载失败一次后重试成功。需要更低并发时可加 `--max-workers=2`。

纯逻辑单元测试：

```sh
./gradlew :app:testDebugUnitTest
```

当前 15 个测试（区间约束 5 个 + 时间格式化 4 个 + 音频共同时间线 4 个 + timing 策略 2 个）全部通过。

Android lint：

```sh
./gradlew :app:lintDebug
```

当前通过；会有版本更新、InflateParams、Overdraw 等非阻断 warning。

Lumo UI 是代码生成组件（Gradle 插件 1.2.5）；组件源码已生成在仓库内，正常构建无需先生成，生成命令和许可见 [lumo-ui.md](lumo-ui.md)。

HiGHS 1.12.0 已按三个 ABI 预编译到 `app/src/main/cpp/third_party/highs/`（含头文件、每 ABI 的 `HConfig.h` 和 MIT 许可）；重新生成见 `scripts/build-highs-android.sh` 与 [docs/highs.md](highs.md)。

引擎 instrumented 测试（需要模拟器 / 真机）：

```sh
./gradlew :app:connectedDebugAndroidTest
```

当前 4 个测试（端到端链路、桌面姿态数据核心一致性、HiGHS 平滑映射与桌面 golden 一致性、真实音频波形解码）在 `Medium_Phone_API_37.0` 上通过。Gradle 会在 connected 测试后卸载 debug 和 test APK。第一次引擎构建会下载 MediaPipe 依赖并编译 3 个 ABI 的原生库，耗时约 10 分钟；之后增量很快。

## 6. 真机或模拟器

真机：

1. 设备打开「开发者选项 → USB 调试」。
2. 连接 Mac，允许 USB 调试授权。
3. `adb devices` 能看到设备。
4. 设备建议 Android 9（API 28）以上、64 位 arm64；用 Android 14/15/16 真机做视频与性能验收。

模拟器（可选）：

- 在 Android Studio 的 Device Manager 中安装 API 36 或 37 的 arm64-v8a 系统镜像，然后创建 AVD。
- 模拟器可以验证 UI 和基本播放，但不能替代真机的视频编解码、姿态推理和导出性能验收。

## 7. 工程当前范围

- 单模块 `:app`，Jetpack Compose + Material 3 + Lumo UI 生成组件。
- 已完成：首页、系统选片抽屉（Photo Picker，无存储权限）；对齐工作台（可滑动 / 可缩放时间线、独立视频选区、真实音频辅助轴、可拖动小窗预览、共享播放 / 光标）；「MediaPipe PoseLandmarker + JNI C++ 数学核心」已经接到界面的模型对齐入口、参数、进度 / 取消和结果展示；默认流畅优先 + HiGHS 速度策略计算与结果展示；Lumo UI 组件接入；AVD 上 UI 实测与 instrumented 测试通过。
- 尚未开始：模型映射回写预览 / 时间线（含变速率播放 / 音轨处理）、项目持久化、成片编辑、导出、真机兼容性与性能验证；Lumo 弹层 / 顶栏等其余组件也未全面替换。
- `compileSdk` 使用 `release(37) { minorApiLevel = 1 }`；`targetSdk = 36`，`minSdk = 28`。
- AGP 9 默认开启 built-in Kotlin，因此工程不应用 `org.jetbrains.kotlin.android`；只应用 Android 应用插件和 Compose compiler 插件。
- 版本目录里 Media3 1.11.2 已接入 `media3-common`、`media3-exoplayer`、`media3-ui`、`media3-inspector-frame`；`media3-ui-compose` 和 `media3-transformer` 还没有用。
- 引擎：MediaPipe Tasks Vision 1.4.0 + 模型 9MB；`app/src/main/cpp` 用 NDK / CMake 构建，smooth timing 额外链 HiGHS 1.12.0（静态）和系统 `libz.so`。当前 debug APK 约 120MB，包含 arm64-v8a、armeabi-v7a、x86_64 三套 MediaPipe native 与自己的 `libhepai_core.so`。
- 具体实现现状与下一步见 [handoff.md](handoff.md)。

## 8. 已知事项

- 当前没有连接真机；模拟器已在运行，装机验证过选片 → 对齐工作台 → 模型对齐（含流畅 / 精确与速度参数重应用），以及 4 个 instrumented 测试（3 秒夹具 / 10fps；UI 中完整对齐首次约 18 秒、复跑约 9.9 秒；20 秒夹具约 107 秒）。
- Android Studio 已安装；命令行构建不需要 GUI。
- 本机第一次加载依赖时出现过一次 TLS handshake / dependency download 失败，使用可复用的 Gradle 缓存重试后成功。若后续仍遇到，优先检查网络代理与重试，不要误改工程版本。
- `:app:lintDebug` 之前曾在 configuration cache 锁处长时间卡住；本轮在 configuration cache 关闭的状态下已跑通，并修复了 blocker（Media3 C 常量、`UnstableApi` opt-in 等）。由于加入 externalNativeBuild / AndroidTest 后 Gradle 9.6 / AGP 9.5 会在保存任务图时卡住，`gradle.properties` 仍关闭 configuration cache；重新打开前先确认该问题消失。构建和模拟器验证不受影响。
- 本机采用 `openjdk@21`（keg-only）而非 Temurin：因为 `brew install --cask temurin@21` 的 pkg 安装需要管理员密码，而当前执行环境没有 sudo 密码。JDK 21 的版本与用途不受影响。
- 模拟器相册里有测试视频；原型演示素材没有打进 APK。

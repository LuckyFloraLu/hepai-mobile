# hepai-mobile

合拍 Android 移动端。目前完成了**开发环境、Compose 工程骨架、首页 → 系统选片 → 对齐面板（动作区间选择）**，并接入了「MediaPipe 姿态推理 + JNI C++ 数学核心」的最小对齐引擎探测链路。对齐引擎还没有接到界面上；音频对齐、成片编辑、导出和项目持久化也还没有开始。

- 产品原型：`../hepai/artifacts/prototypes/mobile-interaction/index.html`
- 包名：`com.hepai.mobile`
- 应用名：合拍
- 新会话交接：见 [docs/handoff.md](docs/handoff.md)

## 当前已实现

### 首页与选片

- 首页按原型重做：品牌头、Hero 卡片、新建入口和最近项目空状态。
- 「新建对齐项目」从底部滑出与原型一致的选片抽屉。
- 两个槽位：**参考视频**和**跟跳原片**，分别调用系统 Photo Picker（`ActivityResultContracts.PickVisualMedia`，只允许视频）。设备没有系统 Photo Picker 时会自动走系统的文档选择器。
- 选中后在后台读取视频元数据：显示名、时长、分辨率和首帧缩略图；读不到时给出错误提示并保留原来的选择。读不到时长或画面尺寸的视频不会被接受。
- 两段都读取完成后「下一步 · 选择动作区间」才可用；选片抽屉关闭后再次打开会保留本次选择。

### 对齐面板与动作区间

- 使用 Media3 1.11.2 的 `ExoPlayer`（两路）和 `PlayerView`。
- 跟跳原片全屏，参考视频在右上角以画中画显示；原片有声音，参考静音。
- **逐路播放**：点原片画面、画中画或区间编辑器里的播放键，分别播放 / 暂停对应视频；进入后台自动暂停，离开对齐页时释放播放器。
- **区间编辑**使用真实视频数据：
  - 后台用 `MediaMetadataRetriever` 按旋转元数据纠正方向后抽取 10 帧，生成两段视频的缩略图条。
  - 拖动两端把手调整参考 / 原片区间，选区最短 0.5 秒。
  - 点缩略图条任意位置可定位对应视频；点「取起点 / 取终点」把当前播放头位置写入选区。
  - 实时显示区间起止、选区时长和底部摘要；点「重置」恢复整段素材。
  - 底部对齐设置抽屉可以收起 / 展开，收起后露出完整预览画面。
- 区间、缩略图条和草稿都保存在 `HepaiViewModel` 里，旋转屏幕不会丢；从「更换素材」重新确认同一组素材时会保留区间。
- 进程被杀后没有持久化，会回到首页。

### 对齐引擎（已接入探测链路，未接 UI）

- **C++ 数学核心**：把桌面 `hepai` 的 `types / pose / alignment` 三个核心文件通过 NDK + CMake 编成 Android 库，JNI 入口是 `NativeAligner.align`；只输出原始映射（`mapping / cost / mirrored / quality / warnings`），还没有「流畅优先」的 HiGHS 平滑。
- **姿态推理**：Media3 `FrameExtractor`（`media3-inspector-frame`）抽 10fps 视频帧，交给 MediaPipe Tasks Vision 1.4.0 的 PoseLandmarker（CPU / VIDEO，33 个 landmarks）；按桌面端同样的 `5/10/15 fps` 网格和 1080 短边分析尺寸采样。
- **编排**：`AlignmentEngine` 负责区间校验、逐路姿态提取、JNI 调用和耗时统计；`PoseExtractor` 负责抽帧与推理，并把缺帧写成 33 组空点。
- **验证入口**：instrumented 测试 `EnginePipelineTest` 不触碰 UI，使用 `androidTest/assets/engine/` 的两段 3 秒测试夹具跑完整链路；另一个测试把桌面端导出的同一份姿态序列喂给 Android JNI 核心，校验核心输出与桌面端一致。
- **实测（模拟器）**：3 秒 × 2 段、10fps 时参考 / 原片各 30 帧；首次姿态提取约 5.6 秒 / 段（总约 11.2 秒），复跑约 3.3 秒 / 段（总约 6.5 秒），JNI 对齐约 7ms。真机性能还需要单独实测。
- **已知差异**：Android 端姿态检测率和尾部映射与桌面端不完全一致（同一测试素材上检测率 0.77 / 0.93 对桌面 0.57 / 0.90，桌面姿态数据直接进 Android 核心时 mapping 在 5ms 内、cost 在 0.002 内一致）。目前判断是 Android MediaPipe / 帧颜色路径与桌面端的差异，不是 C++ 核心或 JNI 差异。

### 还没有做

- 对齐引擎接到对齐页：开始对齐入口、模型参数、任务进度与取消；然后把结果/曲线回写到时间轴。
- 流畅优先（HiGHS 平滑）和后续的 Media3 Transformer 预览 / 导出。
- 音频对齐 tab、配乐、对比、成片编辑和导出。
- 项目列表持久化、自动保存、撤销 / 重做；Photo Picker 返回的素材复制进应用存储。
- 真机性能与兼容性验证：MediaPipe 样本较少，1080p / 4K 长视频需要真机测试；3 个 ABI 让 debug APK 到约 102MB，发行时应使用 App Bundle 或拆 ABI。
- 横屏 / 平板布局（当前只按手机竖屏设计）。

## 截图

| 首页 | 选片抽屉 | 对齐与区间选择 |
| --- | --- | --- |
| ![首页](artifacts/app-on-emulator.png) | ![选片](artifacts/app-import-sheet.png) | ![对齐](artifacts/app-align.png) |

## 快速开始

```sh
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

APK 在 `app/build/outputs/apk/debug/app-debug.apk`；单元测试当前 9 个，全部通过。

引擎链路测试需要模拟器 / 真机：

```sh
./gradlew :app:connectedDebugAndroidTest
```

当前有 2 个 instrumented 测试（端到端引擎链路、桌面姿态数据核心一致性），在 `Medium_Phone_API_37.0` 上通过。`gradle.properties` 已暂时关闭 configuration cache：Gradle 9.6 / AGP 9.5 在加入 externalNativeBuild / AndroidTest 后曾在保存任务图时卡住。

在本机模拟器上验证：

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.hepai.mobile/.MainActivity
```

用 Android Studio 打开：

```sh
open -a "Android Studio" /Users/lishengxie/video-align/hepai-mobile
```

当前机器没有连接 Android 真机；模拟器 `Medium_Phone_API_37.0` 已在用。模拟器的系统照片选择器里有可用的视频，可以完整走通选片 → 区间选择。

## 环境状态（2026-12-26）

已在这台 Mac 上安装通过 Homebrew 安装：

- Android Studio Rabbit 3 / 2026.2.3 Patch 1（cask `2026.2.3.7`）
- OpenJDK 21.0.13.1（`brew install openjdk@21`，keg-only，已软链到 `~/Library/Java/JavaVirtualMachines/openjdk-21.jdk`）
- Android SDK：Platform 37.1、Build-Tools 36.0.0、Platform-Tools 37.0.3、Command-line Tools 24.0
- NDK r30：`30.0.16248370`
- CMake：`3.31.6`
- Android Emulator 37.3.10 + AVD `Medium_Phone_API_37.0`（API 37.0，arm64）

`$ANDROID_HOME`、`JAVA_HOME` 和 PATH 已写入 `~/.zshrc`。检查脚本：

```sh
./scripts/check-android-env.sh
```

需要手动在另一台机器复现时，完整步骤和命令见 [docs/environment.md](docs/environment.md)。

## 版本

| 项 | 版本 |
| --- | --- |
| Android Studio | Rabbit 3 / 2026.2.3 Patch 1 |
| Android Gradle Plugin | 9.5.3 |
| Gradle | 9.6.0 |
| Kotlin / Compose compiler | 2.3.20（AGP 9 内置 Kotlin；仅额外应用 Compose compiler 插件） |
| JDK | 21 |
| compileSdk / targetSdk / minSdk | 37.1 / 36 / 28 |
| Build-Tools | 36.0.0 |
| NDK | r30 LTS / 30.0.16248370 |
| CMake | 3.31.6 |
| Compose BOM | 2026.12.00（Compose UI 1.13.1 / Material3 1.5.0） |
| Lifecycle | 2.10.0（runtime-compose、viewmodel-compose、viewmodel-ktx） |
| Media3 | 1.11.2（common / exoplayer / ui / inspector-frame；transformer 待接入） |
| MediaPipe Tasks Vision | 1.4.0（CPU PoseLandmarker，模型 9MB） |
| AndroidX Test | runner 1.7.0 / ext-junit 1.3.0 |
| JUnit | 4.13.2（纯逻辑单元测试） |

> Compose BOM 2026.12.00 中的 Compose 1.13.1 要求 compileSdk 至少为 **37.1**，所以工程使用 `compileSdk { version = release(37) { minorApiLevel = 1 } }`。AGP 9 默认启用内置 Kotlin，不再应用 `org.jetbrains.kotlin.android`。

## 当前目录

```text
.
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── assets/models/pose_landmarker_full.task
│   ├── cpp/                            # hepai 核心切片 + JNI（NDK CMake）
│   ├── kotlin/com/hepai/mobile/
│   │   ├── engine/                     # AlignmentEngine / PoseExtractor / NativeAligner
│   │   ├── media/                      # 素材元数据、缩略图条、时间格式化
│   │   └── ui/                         # home / import / align / theme
│   └── res/
├── app/src/test/kotlin/                # 区间约束、时间格式化单元测试
├── app/src/androidTest/                # 引擎 instrumented 测试 + 测试夹具
├── artifacts/                          # 模拟器截图与探测产物（本地、不提交）
├── docs/environment.md
├── docs/handoff.md
├── gradle/libs.versions.toml
└── scripts/check-android-env.sh
```

## 下一步

1. 对齐页改造：按已确认的方案改用共同播放头 + 独立起止点 + 音频轴 + 参考全屏叠加，接上引擎后补「开始对齐」、参数和进度。
2. 核对 Android / 桌面端姿态一致性；必要时统一解码颜色路径或固定采样/版本，并做真机性能测试。
3. 接入 HiGHS 的流畅优先平滑，以及多段替换等桌面高级能力。
4. 音频对齐、项目持久化、成片编辑、配乐、对比和导出。
5. 补更多单元测试、UI 测试，处理横屏 / 平板布局。

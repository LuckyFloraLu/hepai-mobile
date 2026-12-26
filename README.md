# hepai-mobile

合拍 Android 移动端。当前已经打通**首页 → 系统选片 → 对齐工作台（可缩放的共同时间线 + 音频辅助轴 + 共同播放头）→ 模型对齐任务（参数 / 进度 / 取消 / 结果）**的完整链路，并使用**MediaPipe 姿态推理 + JNI C++ 数学核心**在设备上执行模型对齐。页面正在用 [Lumo UI](docs/lumo-ui.md) 的组件体系改造。

- 产品原型：`../hepai/artifacts/prototypes/mobile-interaction/index.html`
- 包名：`com.hepai.mobile`
- 应用名：合拍
- 新会话交接：见 [docs/handoff.md](docs/handoff.md)

## 当前已实现

### 首页与选片

- 首页按原型实现：品牌头、Hero 卡片、新建入口和最近项目空状态。
- 「新建对齐项目」从底部滑出选片抽屉。
- 两个槽位：**参考视频**和**跟跳原片**，分别调用系统 Photo Picker（`ActivityResultContracts.PickVisualMedia`，只允许视频）；设备没有系统 Photo Picker 时自动回退到系统文档选择器。
- 选中后在后台读取视频元数据：显示名、时长、分辨率、旋转和首帧缩略图；读不到时长或画面尺寸的视频不会被接受。
- 两段都读取完成后「下一步 · 选择动作区间」才可用；关闭再打开选片抽屉会保留本次选择。

### UI 基础：Lumo UI

- 已接入 [nomanr/lumo-ui](https://github.com/nomanr/lumo-ui) **1.2.5** 的 Gradle 插件。Lumo UI 是代码生成式组件库，不是运行时依赖：主题、按钮、卡片、Chip、Slider、进度指示等源码生成在 `ui/lumo/` 下，工程可以按需要直接修改。
- 主题 `HepaiLumoTheme` 使用 Hepai 的品牌色（深色背景、荧光绿 primary），外层同时保留 Material 3 主题；配色集中在 `ui/lumo/Color.kt` 和 `ui/theme/Theme.kt`。
- 已使用 Lumo 的位置：主按钮、返回 / 更换素材按钮、底部参数与开始对齐、参数选项 Chip、时间线缩放 Slider、进度条与加载转圈、首页最近项目卡片、选片素材卡片、对齐结果映射曲线卡片、弹层关闭 / 取消按钮。
- 运行时依赖 `com.nomanr:composables` 1.1.0 提供 Slider 的滑块实现；Lumo 的主题移除全局 `LocalTextStyle` 覆盖，避免影响尚未迁移的 Material 3 文案。
- 完整说明、重新生成命令和许可信息见 [docs/lumo-ui.md](docs/lumo-ui.md)；当前弹层仍使用 Material 3 `ModalBottomSheet`，尚未全面替换成 Lumo 弹层。

### 对齐工作台

- **预览**：两路 ExoPlayer，跟跳原片作为主画面，参考视频以可拖动小窗浮在主画面上方。
  - 点击小窗交换两个视频的显示顺序；拖动小窗调整位置；小窗右上角的双向箭头仅作为交互提示。
  - 预览画面上不再显示「原片 / 参考」文字标签；原片有声、参考静音。
  - 两路播放器都使用 `TextureView`，以便小窗、主画面和点击层按 Z 轴正确叠放。
  - 点击主画面任意非小窗区域播放 / 暂停；顶部栏和小窗都有无障碍描述。
- **共同时间线**：
  - 参考片段固定在共同时间 0；原片片段整体放在 `audioOffsetMs` 上。
  - 时间线内容宽度 = 视口宽度 × 缩放，默认 `2.0×`、可调 `1.0×–4.0×`。`1.0×` 时整段适应屏幕，放大后左右滑动浏览；参考 / 原片视频轨和参考音频轨共用一个水平滚动位置，滑动任意一条会同步平移其他轨道。
  - 顶部固定时间刻度条：点击 / 拖动刻度定位共同播放头并实时更新预览；拖动视频轨只滑动时间线，不改变播放头。视频轨背景这次也和播放头脱钩，避免“滑动 / 定位”手势冲突。
  - 参考 / 原片各自保留独立起止点把手；音频偏移只移动原片片段，不改写选区。原片音频轴仍按之前约定可整条拖动，参考音频轨负责横向浏览。
  - 播放时以参考时间为时钟，预览期间会自动横向跟随播放头；缩放变化时会把当前播放头保持到可视区。时间轴不再出现“整段都在屏幕上缩放、无法滚动”的限制。
- **音频辅助轴**：
  - `AudioWaveformLoader` 用 `MediaExtractor` + `MediaCodec` 解码真实波形（240 个归一化采样）。
  - 参考音频固定，原片音频（连同原片视频）整条拖动；偏移按 50ms 步进，接近 0 时吸附到 0。
  - 偏移只用于预览和选区辅助，不做拉伸 / 变速；原片拖动时共同播放头尽量保持，若落到新的重叠窗口外则自动夹取。
  - 音频轴顶部用有色圆点图例（参考音频 · 固定 / 原片音频 · 拖动），轨道和视频轨使用同一时间刻度。
  - 偏移、视频轨和小窗状态都保存在内存 / `rememberSaveable` 中，旋转不丢；进程被杀回到首页。
- **对齐设置抽屉**：
  - 头部共享播放键、预览进度、重置、收起 / 展开。
  - 底部固定显示对齐参数入口和「开始对齐」主按钮（Lumo 按钮）；抽屉收起后主按钮仍然可见。
  - 缩放 Slider、固定刻度条、两条视频轨、音频轴和提示保持在同一可视区域；内容超出时仍可上下滚动。

### 模型对齐

- `AlignmentEngine` 已经从测试链路接到界面上：
  - 参数：采样率 `5 / 10 / 15 fps`，镜像 `自动 / 同侧 / 镜像`；默认 `10 fps`、`自动`。
  - 参数抽屉显示当前分析区间和「只执行模型对齐，尚未接入 HiGHS 平滑」的说明。
  - 点击「开始对齐」后暂停预览，在 `HepaiViewModel` 中启动可取消的任务；进度抽屉显示当前阶段和百分比，可取消。
  - 完成后弹出结果：自动 / 指定镜像判定、匹配代价、两段检测率、耗时、分析区间、提示以及「参考 → 原片时间映射」曲线（Lumo Card 容器）。
  - 模型结果保存在 ViewModel，旋转不丢；更换素材时重置。当前结果**只展示映射，尚未回写到预览 / 时间线**。
- **引擎能力**：
  - C++ 数学核心：桌面 `hepai` 的 `types / pose / alignment` 切片通过 NDK + CMake 编译，JNI 入口是 `NativeAligner.align`；输出原始 `mapping / cost / mirrored / quality / warnings`，尚未接入 HiGHS 平滑。
  - 姿态推理：Media3 `FrameExtractor` 在 `5/10/15 fps` 网格抽帧，交给 MediaPipe Tasks Vision 1.4.0 的 PoseLandmarker（CPU / VIDEO，33 landmarks）。
  - `PoseExtractor` 把缺帧写成 33 组空点；姿态推理放在独立单线程，`FrameExtractor` 的构造 / 取帧 / 关闭始终在主线程。
  - 模拟器实测：3 秒 × 2 段、10fps、自动镜像时 UI 约 18 秒（冷） / 9.9 秒（热），匹配代价 1.590、自动判断为同侧、检测率参考 77% / 原片 93%；20 秒 × 2 段、10fps、自动镜像时约 107 秒，匹配代价 1.630、检测率参考 98% / 原片 99%。
  - 已知差异：Android 端姿态检测率与桌面端不一致（测试夹具 0.77 / 0.93 对桌面 0.57 / 0.90），但把桌面姿态序列直接喂给 Android JNI 核心时，mapping 与 cost 在误差内一致；问题定位在 MediaPipe / 帧颜色路径，而不是 C++ 核心或 JNI。

### 还没有做

- 把模型对齐结果（原始映射）回写到预览和时间线；HiGHS「流畅优先」平滑；映射曲线 / 速度带的交互。
- 多段替换、局部对齐和桌面端的高级对齐能力。
- 成片编辑、配乐、对比、Media3 Transformer 预览与导出。
- 项目列表持久化、自动保存、撤销 / 重做；把 Photo Picker 返回的素材复制进应用存储。
- 真机性能与兼容性验证：MediaPipe 样本仍然较少，1080p / 4K 长视频需要真机测试；debug APK 约 106MB（3 个 ABI + 模型），发行时应使用 App Bundle 或拆 ABI。
- 横屏 / 平板布局（当前只按手机竖屏设计）。
- Lumo 的 ModalBottomSheet / TopBar 等其余组件还没有全面替换，当前仍使用 Material 3 弹层与自定义顶栏。

## 测试与验证

- `./gradlew :app:testDebugUnitTest`：13 个纯逻辑测试全部通过。
  - `AlignRangesTest`（5）：整段初始化、边界夹取、最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4）：时间格式化、负数夹取、秒数格式、粗粒度时长。
  - `AudioAlignmentTest`（4）：偏移吸附 / 区间边界 / 音频重叠，以及共同时间线的视口和预览重叠窗口。
- `./gradlew :app:connectedDebugAndroidTest`：3 个 instrumented 测试通过。
  - `EnginePipelineTest`（2）：3 秒夹具端到端姿态 + 核心链路、桌面姿态序列核心一致性。
  - `AudioWaveformLoaderTest`（1）：真实波形解码和归一化。
- `./gradlew :app:lintDebug`：通过（仍会有版本更新、InflateParams、Overdraw 等非阻断 warning）。
- `./gradlew :app:assembleDebug`：debug APK 约 106MB，Kotlin 编译无 warning。
- 模拟器上手工验证过：选片 → 对齐；小窗点击交换、拖动小窗；轨道横向滑动与刻度尺同步；点击 / 拖动刻度更新预览；缩放 Slider 1–4× 且保持播放头可见；播放时自动跟随；拖动原片音频使原片视频 / 音频一起移动且不改写选区；拖动选区把手；Lumo 参数 Chip；进度 / 取消；3 秒与 20 秒夹具完整跑完模型对齐并显示结果。

当前机器没有连接 Android 真机；模拟器 `Medium_Phone_API_37.0` 在用。模拟器相册里有 20 秒测试视频，另有临时推入的 3 秒引擎夹具（只在模拟器里，没有打进 APK）。

## 截图

| Lumo 对齐工作台（默认 2×） | 4× 缩放与刻度定位 | 音频偏移后共同时间线 |
| --- | --- | --- |
| ![对齐](artifacts/app-lumo-final-05-loaded.png) | ![缩放](artifacts/app-lumo-final-10-zoom4.png) | ![音频拖动](artifacts/app-lumo-final-11-audiodrag.png) |

| Lumo 参数 Chip | 对齐进度 | 对齐结果（Lumo 映射卡片） |
| --- | --- | --- |
| ![参数](artifacts/app-lumo-final-14-params.png) | ![进度](artifacts/app-lumo-final-15-progress.png) | ![结果](artifacts/app-lumo-final-17-result.png) |

## 快速开始

```sh
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Lumo UI 生成组件使用根工程的 `lumo` 任务；仅首次接入或需要增加组件时运行：

```sh
./gradlew lumo --plugin-help --no-configuration-cache
./gradlew lumo --add Button --no-configuration-cache
```

APK 在 `app/build/outputs/apk/debug/app-debug.apk`。

引擎 / 波形测试需要模拟器或真机：

```sh
./gradlew :app:connectedDebugAndroidTest
```

当前有 3 个 instrumented 测试，在 `Medium_Phone_API_37.0` 上通过。`gradle.properties` 已暂时关闭 configuration cache：Gradle 9.6 / AGP 9.5 在加入 externalNativeBuild / AndroidTest 后曾在保存任务图时卡住。

在本机模拟器上验证：

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.hepai.mobile/.MainActivity
```

用 Android Studio 打开：

```sh
open -a "Android Studio" /Users/lishengxie/video-align/hepai-mobile
```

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
| Lumo UI（Gradle 插件） | 1.2.5（代码生成，不打包进运行时） |
| com.nomanr:composables | 1.1.0（Lumo Slider 运行时；Apache-2.0） |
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
│   │   ├── engine/                     # AlignmentEngine / PoseExtractor / NativeAligner / ModelAlignmentResult
│   │   ├── media/                      # 素材元数据、缩略图条、音频波形、时间格式化
│   │   └── ui/                         # home / import / align / theme / lumo（生成组件）
│   └── res/
├── lumo.properties                     # Lumo UI 生成配置
├── app/src/test/kotlin/                # 区间、音频共同时间线、时间格式化单元测试
├── app/src/androidTest/                # 引擎与波形 instrumented 测试 + 测试夹具
├── artifacts/                          # 模拟器截图与探测产物（本地、不提交）
├── docs/environment.md
├── docs/handoff.md
├── docs/lumo-ui.md
├── docs/licenses/
├── gradle/libs.versions.toml
└── scripts/check-android-env.sh
```

## 下一步

1. 模型结果回写：把原始映射接到预览 / 时间线；随后接入 HiGHS「流畅优先」平滑和映射曲线 / 速度带的交互。
2. 引擎一致性 / 真机性能：继续评估 Android / 桌面姿态差异，做 1080p / 4K 长视频和真机性能测试。
3. 项目状态与持久化：项目列表、自动保存、撤销 / 重做、素材复制到应用存储。
4. 成片编辑 / 配乐 / 对比 / 导出：Media3 Transformer 接入。
5. Lumo 弹层 / 顶栏迁移，以及参数 / 结果 / 取消流程的 UI / instrumented 测试；处理横屏 / 平板布局。

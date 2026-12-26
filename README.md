# hepai-mobile

合拍 Android 移动端。目前完成了**开发环境、Compose 工程骨架**，以及可用的前两步流程：**首页 → 系统选片 → 对齐面板（动作区间选择）**。对齐任务与参数、音频对齐、成片编辑、导出和项目持久化还没有开始。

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

### 还没有做

- 对齐任务本身：开始对齐入口、对齐方式 / 流畅优先 / 高级参数、任务进度与取消。
- 音频对齐 tab、配乐、对比、成片编辑和导出。
- 项目列表持久化、自动保存、撤销 / 重做；Photo Picker 返回的素材复制进应用存储。
- `hepai` C++ 核心、姿态推理、真实音视频处理。
- UI 自动化测试；目前有 9 个纯逻辑单元测试，验证方式是构建 + 单元测试 + 模拟器手工走查。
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
| Media3 | 1.11.2（media3-common / exoplayer / ui；transformer 待接入） |
| JUnit | 4.13.2（纯逻辑单元测试） |

> Compose BOM 2026.12.00 中的 Compose 1.13.1 要求 compileSdk 至少为 **37.1**，所以工程使用 `compileSdk { version = release(37) { minorApiLevel = 1 } }`。AGP 9 默认启用内置 Kotlin，不再应用 `org.jetbrains.kotlin.android`。

## 当前目录

```text
.
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── kotlin/com/hepai/mobile/
│   │   ├── HepaiApp.kt                 # 页面切换、系统选片 launcher
│   │   ├── HepaiViewModel.kt           # 草稿、区间、缩略图条
│   │   ├── MainActivity.kt
│   │   ├── media/
│   │   │   ├── VideoAsset.kt
│   │   │   ├── VideoMetadataLoader.kt
│   │   │   ├── VideoFrameStripLoader.kt
│   │   │   ├── BitmapRotation.kt
│   │   │   └── MediaFormatting.kt
│   │   └── ui/
│   │       ├── home/HomeScreen.kt
│   │       ├── import/{ImportDraft,ImportSheet}.kt
│   │       ├── align/{AlignRanges,AlignScreen}.kt
│   │       ├── components/
│   │       └── theme/Theme.kt
│   └── res/
├── app/src/test/kotlin/                # 区间约束、时间格式化单元测试
├── artifacts/                          # 模拟器截图
├── docs/environment.md
├── docs/handoff.md
├── gradle/libs.versions.toml
└── scripts/check-android-env.sh
```

## 下一步

1. 对齐任务：加入「开始对齐」入口、对齐方式和高级参数，接真实对齐 / 转码，或先接明确标注的占位流程。
2. 音频对齐 tab：参考音频固定、原片波形可拖动、结果只读、代入视频区间。
3. 项目状态与持久化：项目列表、自动保存、撤销 / 重做；把素材复制进应用存储，避免只依赖临时 URI 权限。
4. 成片编辑、配乐、对比和导出。
5. 通过 NDK / JNI 接入 `hepai` C++ 核心和姿态模型。
6. 补 UI 自动化测试和更多单元测试，并处理横屏 / 平板布局。

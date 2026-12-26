# hepai-mobile 交接（新会话入口）

更新时间：2026-12-26。新会话先读本文件，再读 [README.md](../README.md) 和 [docs/environment.md](environment.md)。

## 一句话现状

合拍 Android 项目已完成**开发环境、Compose 工程骨架、系统选片入口、Media3 双路预览**，并在本轮把预览页升级为**对齐面板的「动作区间选择」**：真实视频的缩略图条、逐路播放、拖动区间把手、轨道定位、取起点 / 取终点、选区摘要、重置和底部抽屉收起都能用了。**对齐任务本身（开始对齐、模型对齐 / 区间等比、任务进度）、音频对齐 tab、项目持久化、成片编辑 / 导出、C++ 核心**还没开始。

## 项目信息

- 根目录：`/Users/lishengxie/video-align/hepai-mobile`
- 包名 / namespace：`com.hepai.mobile`
- 应用名：合拍
- 现有旧工程：`/Users/lishengxie/video-align/hepai`（C++ core、桌面端、原型素材；不要修改旧 MotionCoach 源码）
- 产品原型：`/Users/lishengxie/video-align/hepai/artifacts/prototypes/mobile-interaction/index.html`
  - 配套文件同目录：`preview.png`、`styles.css`、`app.js`、`README.md`
  - 原型素材仅供设计评审，**没有打进 APK**；模拟器系统相册里另有测试视频。
- 当前 Git 状态：`main` 已提交，包含初始工程与 Media3 预览（`45e10d9`）、动作区间面板（`84124db`）和帧旋转修复三个 commit；以 `git log` 为准。

## 已完成

### 1. 工程、首页与系统选片

- 单模块 `:app`，Kotlin + Jetpack Compose + Material 3。
- 首页按原型重做：品牌头、Hero 渐变卡片（Canvas 曲线）、主按钮、标签、最近项目空状态。
- 选片抽屉：Material3 `ModalBottomSheet`，两个槽位（参考 / 跟跳原片）各自调用 `ActivityResultContracts.PickVisualMedia()` 的 `VideoOnly`；不申请相册存储权限，Picker 不可用时由契约回退系统文档选择器。
- `media/VideoMetadataLoader.kt`：读显示名、时长、宽高、旋转和首帧缩略图（API 29+ 优先 `ContentResolver.loadThumbnail`）；读不到时长或宽高就直接判为失败。
- 抽屉使用 `rememberBottomSheetState(initialValue = Hidden, enabledValues = {Hidden, Expanded})`（Material3 1.5 中旧的 `rememberModalBottomSheetState` 已弃用）。
- 选片抽屉的「下一步」文案已改为「下一步 · 选择动作区间」，直接进入对齐页。

### 2. 对齐面板与动作区间（本轮重点）

- 删除旧的 `ui/preview/MediaPreviewScreen.kt`，改为 `ui/align/AlignScreen.kt`。结构：顶部栏「对齐 / 选择动作对应的区间」+ 全屏预览 + 底部对齐设置抽屉。
- 两路 `ExoPlayer` + `PlayerView`：
  - 跟跳原片全屏，参考视频右上角 84×149dp 圆角画中画；原片有声，参考静音。
  - **逐路播放**：点主画面切换原片，点画中画切换参考，区间编辑器头部也各有一个播放键；进入后台时两路都暂停，离开页面时移除 listener 并 `release()`。
  - 各自 `repeatMode = REPEAT_MODE_ONE`，播放头按 40ms 轮询更新；位置用 `State<Long>` 传给轨道，避免整页重组。
  - 播放错误显示「视频无法播放，请更换素材」。
- 区间编辑：
  - `ui/align/AlignRanges.kt`：`ClipRange(startMs, endMs)`、`AlignRanges`、`clampRange`；最短选区 0.5 秒。
  - `media/VideoFrameStripLoader.kt`：后台抽取 10 帧、每帧最大 160px，生成缩略图条；`getFrameAtTime / getScaledFrameAtTime` 不应用旋转元数据，所以抽帧后手动旋转（`BitmapRotation.kt`）。加载失败返回空列表，轨道会显示占位渐变。
  - 轨道上用两端把手调整起点 / 终点；拖拽时用 `rememberUpdatedState` 保存手势开始时的区间基准，防止状态更新打断手势。
  - 点缩略图条任意位置定位对应视频（约 40ms 后同步到时间状态）；「取起点 / 取终点」读取当前播放头位置写入选区，仍受 0.5 秒最短选区约束。
  - 显示 `00:05.7 – 00:20.0`、选区和底部摘要；「重置」恢复整段；抽屉可收起 / 展开，收起后只剩标题栏。
  - 当前播放头、正确性修复：把手被限制在轨道内，轨道内容左右各留 24dp，避免从屏幕边缘拖动时触发系统手势返回。
- 状态：
  - `HepaiViewModel` 持有 `alignRanges`、`frameStrips`、草稿和来源 URI。
  - 同一组素材重新确认时保留区间和缩略图条；更换素材（URI 变化）时重置区间并重载缩略图条。
  - 旋转屏幕不丢区间和缩略图条；进程重建没有持久化，会回到首页。
- 抽屉底部的「对齐设置」目前只有区间编辑和摘要；**没有加「开始对齐」按钮和对齐参数**，这是下一步工作。

### 3. 测试

- 新增 JUnit 4.13.2 与 `app/src/test/kotlin/` 下 9 个纯逻辑测试：
  - `AlignRangesTest`（5 个）：整段初始化、边界夹取、0.5 秒最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4 个）：十分之一秒时间文本、负数夹取、秒数格式、粗粒度时长。

## 已验证

- 最终 `./gradlew :app:assembleDebug`：`BUILD SUCCESSFUL`，无 Kotlin 编译警告。
- `./gradlew :app:testDebugUnitTest`：9 个测试全部通过（5 + 4）。
- 模拟器 `Medium_Phone_API_37.0` 上实测：
  - 选片 → 对齐页，两段缩略图条正常显示；
  - 点主画面只播放原片，点画中画只播放参考；两个编辑器的播放图标和播放头随之更新；
  - 拖动参考起点把手、终点把手，区间时间、选区时长和摘要同步更新；
  - 点原片缩略图条定位后「取起点」，得到 10.0–20.0；「取终点」也可用；
  - 「重置」恢复两段整段；「收起 / 展开」正常；
  - 点「更换素材」回到选片抽屉，直接「下一步」返回对齐页时区间保留；换成不同素材时会重置（代码路径已实现）；
  - 旋转横屏再回竖屏，参考区间仍在；
  - `logcat` 未见 `PlaybackException` / FATAL。
- 没有跑通 lint：`:app:lintDebug` 之前在 configuration cache 锁处卡住，被停掉。需要 lint 时先 `./gradlew --stop`，再用 `--no-configuration-cache` 并设超时。
- 没有 UI 自动化测试，也没有真机验证；横屏布局很挤，未做专门优化。

当前本地截图（`artifacts/` 在 `.gitignore` 里，不会被提交）：

- `artifacts/app-on-emulator.png`：首页
- `artifacts/app-import-sheet.png`：选片抽屉（两段已选）
- `artifacts/app-align.png`：对齐页，参考区间 4.9–20.0、原片区间 10.0–20.0

## 关键实现说明与踩过的坑

- **`PlayerView` + `SurfaceView` 的 ZOOM 会溢出到顶部栏**：最初用 `RESIZE_MODE_ZOOM`，SurfaceView 放大后超出预览区域，视频盖住顶部栏；现在统一用 `RESIZE_MODE_FIT`。如果以后要恢复 cover，考虑 `media3-ui-compose` 的 `PlayerSurface` + TextureView，或在 Compose 层真正裁剪。
- **两路播放器仍是独立播放 / 独立循环**，没有统一播放头；时长不同时会逐渐错位。做对齐任务和成片同步时必须重做时钟。
- **区间把手不要贴屏幕边缘**：之前把手中心在轨道两端时，从屏幕左缘附近起手拖动会被系统「返回」手势吃掉。现在轨道左右保留 24dp，并把把手限制在轨道宽度内；调窄 padding 时注意保留这个安全距离。
- 拖拽把手时不要用会变化的 `range` 作为 `pointerInput` key，否则每次状态更新都会重启手势；当前做法是在手势开始时保存 `baseRange`，并累加 `dragAmount`。
- 选片抽屉的「下一步」是 `hide()` 动画结束后再切屏；如果提前移除 composable，协程会取消、回调不会触发。
- Photo Picker 返回的 URI 目前只在本次 Activity / 进程内可用，没有 `takePersistableUriPermission`，也没有复制进应用存储；做项目持久化时优先复制素材。
- `HepaiViewModel` 的草稿、区间、缩略图条都只在内存里；没有项目列表、自动保存或撤销 / 重做。
- 首页「最近项目」仍是静态空状态，数量固定 0。
- 缩略图条用平台 `MediaMetadataRetriever` 串行抽帧，视频很长时会花一些时间；当前在进入对齐页时异步加载，不阻塞界面。

## 用户当前偏好与约束

- 面向 Android 移动端，优先简洁、快速的动作对齐工作台；视觉方向以现有原型为准。
- 用户此前明确表示**环境安装希望手动控制**，后续涉及系统级安装/卸载前先询问，不要默认自行装软件。
- 技术方向：Kotlin + Jetpack Compose + Material 3 + Media3 + MediaPipe Tasks；复用 `hepai` 的 C++ 核心时走 NDK/JNI，**不依赖桌面端 HTTP 服务**。
- 音频对齐的产品边界已经确认：它只辅助选择视频对齐区间，不是单独的最终对齐结果；当前只做整体偏移，不做拉伸/变速。
- 旧 MotionCoach / MotionCoachDesktop 只作迁移对照，不修改其源码。
- 素材本机处理、不上传是产品基调。

## 下一步建议

1. **对齐任务与参数**：先补对齐页底部的「开始对齐」和原型里的「模型对齐 / 区间等比」「流畅优先」「高级参数」。真实对齐引擎尚未接入；需要决定先用明确标注的占位任务，还是直接等 C++ / MediaPipe。任务状态最好独立于界面，预留取消和重试。
2. **音频对齐 tab**：参考音频固定、原片波形整体偏移、结果只读、代入视频区间；波形可以用 MediaExtractor / 平台解码生成。需要先定是否需要全局播放头。
3. **项目状态与持久化**：项目列表、自动保存、撤销 / 重做、把素材复制到应用存储；`HepaiViewModel` 目前是本次新建流程的临时状态，适合换成仓库层 + `SavedStateHandle` / DataStore / 项目 JSON。
4. **成片编辑 / 配乐 / 对比 / 导出**：Media3 Transformer 已预留；导出前要定混音和编码规格。
5. **C++ 核心 / MediaPipe**：NDK r30、CMake 已装。姿态检测 / 对齐算法的移植工作量大，应单独拆任务并补原生层接口与测试。
6. **测试**：继续补选片草稿、缩略图条加载失败、播放错误等纯逻辑测试；有真机后补 instrumented / UI 测试（Photo Picker 回调、播放器生命周期、手势拖动）。
7. **体验细节**：两路视频独立播放时，是否需要统一播放头；横屏 / 平板布局；对齐页是否要保留「返回首页」之外的回看路径。

## 常用命令

```sh
# Shell 里若没加载 .zshrc，先执行
export ANDROID_HOME="$HOME/Library/Android/sdk"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

# 构建
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug

# 单元测试
./gradlew :app:testDebugUnitTest

# 模拟器（当前已有 AVD）
emulator -avd Medium_Phone_API_37.0 -no-boot-anim -no-snapshot-save -gpu auto

# 安装并启动
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.hepai.mobile/.MainActivity

# 停止模拟器
adb -s emulator-5554 emu kill
```

## 关键文件

- `README.md`：当前工程概览、已实现功能、截图和下一步
- `docs/environment.md`：环境安装步骤与手工复现说明
- `app/build.gradle.kts`、`gradle/libs.versions.toml`：依赖与版本
- `app/src/main/kotlin/com/hepai/mobile/HepaiApp.kt`：页面切换、Photo Picker launcher
- `app/src/main/kotlin/com/hepai/mobile/HepaiViewModel.kt`：草稿、区间、缩略图条
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignScreen.kt`：对齐页、逐路播放、区间编辑器、抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignRanges.kt`：区间模型与最短选区约束
- `app/src/main/kotlin/com/hepai/mobile/media/VideoFrameStripLoader.kt`：缩略图条抽帧
- `app/src/main/kotlin/com/hepai/mobile/media/BitmapRotation.kt`：按视频旋转元数据纠正帧方向
- `app/src/main/kotlin/com/hepai/mobile/ui/import/ImportSheet.kt`：选片抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/home/HomeScreen.kt`：首页
- `app/src/main/kotlin/com/hepai/mobile/ui/theme/Theme.kt`：配色
- `app/src/test/kotlin/`：单元测试

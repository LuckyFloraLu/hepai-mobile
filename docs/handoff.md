# hepai-mobile 交接（新会话入口）

更新时间：2026-12-26。新会话先读本文件，再读 [README.md](../README.md) 和 [docs/environment.md](environment.md)。

## 一句话现状

合拍 Android 已打通**首页 → 系统选片 → 对齐工作台 → 模型对齐任务**的完整链路：对齐页有共同时间线、独立视频区间、真实音频辅助轴、可拖动小窗预览和共享播放头；`AlignmentEngine` 已接到「开始对齐」，带参数、进度、取消和结果抽屉。**模型映射回写预览 / 时间线、HiGHS 流畅平滑、项目持久化、成片编辑 / 导出**还没做。

## 项目信息

- 根目录：`/Users/lishengxie/video-align/hepai-mobile`
- 包名 / namespace：`com.hepai.mobile`
- 应用名：合拍
- 桌面参考 / 旧工程：`/Users/lishengxie/video-align/hepai`（C++ core、桌面端、原型素材；不要修改旧 MotionCoach 源码）
- 产品原型：`/Users/lishengxie/video-align/hepai/artifacts/prototypes/mobile-interaction/index.html`
- 当前 Git 状态：`main` 上已有初始工程、Media3 预览、动作区间面板和「MediaPipe + C++ 核心」最小引擎（`56b063d`）；本轮的对齐页改造、音频辅助轴、可拖动小窗和模型对齐 UI 已在最新提交中，最新 commit 以 `git log` 为准。
- 测试素材：模拟器相册里有 20 秒测试视频（ID 23/24 等），本轮又临时推入 `engine-reference.mp4` / `engine-practice.mp4`（3 秒，androidTest 夹具）用于 UI 跑通模型对齐；这些都**没有打进 APK**。

## 已完成

### 1. 工程、首页与系统选片

- 单模块 `:app`，Kotlin + Jetpack Compose + Material 3。
- 首页按原型：品牌头、Hero 渐变卡片、主按钮、标签、最近项目空状态。
- 选片抽屉：Material3 `ModalBottomSheet`，两个槽位（参考 / 跟跳原片）调用 `ActivityResultContracts.PickVisualMedia()` 的 `VideoOnly`，不申请相册存储权限，系统 Photo Picker 不可用时回退文档选择器。
- `media/VideoMetadataLoader.kt`：读显示名、时长、宽高、旋转和首帧缩略图（API 29+ 优先 `ContentResolver.loadThumbnail`）；读不到时长或宽高直接失败。
- 图片 / 视频缩略图条、帧旋转修复等沿用之前实现；Photo Picker 返回的 URI 仍只在当前进程内可用，没有持久化权限或复制。

### 2. 对齐工作台（本轮重做）

文件拆分为：

- `ui/align/AlignScreen.kt`：页面状态、共享播放、时间线几何、播放器、设置抽屉、模型对齐 CTA。
- `ui/align/AlignPreview.kt`：主画面 + 可拖动小窗、点击交换显示顺序、预览播放 / 换位手势。
- `ui/align/AlignTimeline.kt`：两段视频轨、独立区间把手、共同播放头。
- `ui/align/AlignAudioAxis.kt`：音频轴、波形、拖动偏移。
- `ui/align/AlignModelSheets.kt`：对齐参数抽屉、进度 / 结果抽屉、映射曲线。
- `ui/align/AudioAlignment.kt`：音频偏移吸附 / 边界 / 重叠窗口 / 共同时间线几何。
- `ui/align/AlignRanges.kt`：独立选区模型与最短选区约束（0.5 秒）。

当前行为：

- **预览**：
  - 跟跳原片是主画面；参考视频以 92×164dp 上限、按素材比例缩放的圆角小窗浮在主画面上方，默认右上角。
  - 拖动小窗可在预览区域内移动；点击小窗（或其右上角的双向箭头提示）交换两个视频的显示顺序；显示顺序只影响画面，不改变参考 / 原片的音频和引擎角色。
  - 预览不显示「原片 / 参考」文字标签；原片有声、参考静音。
  - 两路都使用 `TextureView`，用 Z 轴保证主画面、小窗、手势层、播放 / 错误提示叠放正确；点击主画面非小窗区域播放 / 暂停。
  - 不再有全屏半透明叠加、透明度滑杆和「叠加 / 画中画」切换。用户最新确认：**只保留小窗浮在主画面之上这一种**。
- **共同时间线**：
  - 参考片段固定在共同时间 0，原片片段整体放在 `audioOffsetMs` 上；两段素材的并集作为时间线视口，片段都完整渲染。
  - 参考和原片各自保留独立起止点；音频偏移只移动原片片段，**不会改写选区把手**。
  - 拖动任意视频轨会定位共同播放头并实时更新预览；播放时以参考时间为 master clock，原片按偏移同步，参考 / 原片位置偏差超过 120ms 会纠正原片。
  - 音频拖动时优先保持当前共同播放头；如果它落到新的重叠窗口外，就夹取到重叠窗口边界。预览只显示两段素材都有画面的重叠窗口。
  - 原片选区 / 参考选区仍各自使用源时间，最短 0.5 秒；拖动把手不触发预览 seek。
- **音频轴**：
  - `AudioWaveformLoader` 后台用 `MediaExtractor` + `MediaCodec` 解码为 240 个归一化峰值；参考音频固定，原片音频可拖动。
  - 原片音频拖动时，原片视频轨、原片波形和预览一起按偏移移动；偏移由 `snapAudioOffset` 以 50ms 步进、接近 0 时吸附。
  - 音频偏移不再调用旧的 `withAudioStarts`；参考音频 / 原片音频的视觉位置、播放头线和视频轨统一使用共同时间线。
  - 音频拖动会暂停播放，结束后不自动恢复。
- **对齐设置抽屉**：
  - 头部：共享播放键、预览进度、重置、收起 / 展开。
  - 中部：参考区间、原片区间、音频轴；可滚动，最大高度 320dp。
  - 底部始终显示「参数」和「开始对齐」，收起时仍可见；页面默认展开。
  - 重置按钮会重置两段选区和音频偏移；音频轴里的「复位」只重置音频偏移。
- **播放**：共享播放 / 暂停；生命周期 `ON_STOP` 时暂停；离开页面释放两路播放器。

### 3. 模型对齐（本轮接入 UI）

- `engine/ModelAlignmentResult.kt` 新增结果数据模型和 JSON 解析；`HepaiViewModel` 持有：
  - `modelAlignmentState: ModelAlignmentState`（`Idle / Running / Completed / Failed`）；
  - 可取消的任务 Job、运行 token、主线程 Handler。
- 交互链路：
  - 参数抽屉：采样率 5/10/15 fps、镜像 自动 / 同侧 / 镜像，显示分析区间和「尚未接入 HiGHS 平滑」说明；默认 10fps / 自动。
  - 底部「开始对齐」或参数抽屉内「开始对齐」启动任务；开始前暂停预览；更换素材 / 更换对齐 owner 时取消并清空结果。
  - 进度抽屉：当前阶段、百分比、取消；取消会取消协程并清理状态。
  - 结果抽屉：镜像判定、匹配代价、检测率、耗时、分析区间、映射曲线、警告；关闭后回到空闲。旋转时结果保留。
  - 结果**只展示原始映射，还没有回写到预览 / 时间线**；没有 HiGHS 平滑。
- 引擎链路沿用 `56b063d` 的 `FrameExtractor → MediaPipe PoseLandmarker → JNI NativeAligner`：
  - C++ 核心：`types / pose / alignment` 切片、JNI 入口 `Java_com_hepai_mobile_engine_NativeAligner_align`、NDK r30 / CMake / C++20；输出 `mapping / cost / mirrored / mirror_ratio / coarse_cost / quality / samples / fps / warnings`。
  - 姿态：MediaPipe Tasks Vision 1.4.0、CPU/VIDEO、33 landmarks、分析短边最多 1080、`5/10/15 fps` 网格。
  - 线程：`FrameExtractor` 构造 / 取帧 / 关闭都在 `Dispatchers.Main.immediate`；MediaPipe 推理在独立单线程；主线程只做轻量进度状态更新。
  - 失败时保留设置并显示错误，未做自动重试。
- 模拟器实测：3 秒 × 2 段、10fps、自动镜像时，UI 首次约 18 秒、复跑约 9.9 秒；输出 cost 1.590、自动判断同侧、检测率参考 77% / 原片 93%。在冷缓存 / 更长素材上会明显更慢。
- 已知姿态差异：Android 端检测率（夹具 0.77 / 0.93）与桌面端（0.57 / 0.90）不一致；桌面姿态数据直接进 Android JNI 核心时 mapping 与 cost 在误差内一致，问题定位在 MediaPipe / 帧颜色路径，不是 C++ 核心或 JNI。真机性能和更多素材仍需验证。

### 4. 测试、构建与 lint

- JUnit 4.13.2，`app/src/test/kotlin/` 共 **13** 个纯逻辑测试：
  - `AlignRangesTest`（5）：整段初始化、边界夹取、0.5 秒最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4）：时间格式化、负数夹取、秒数格式、粗粒度时长。
  - `AudioAlignmentTest`（4）：偏移吸附 / 区间边界 / 音频重叠，以及共同时间线视口 / 预览重叠窗口。
- instrumented 测试共 **3** 个，在 `Medium_Phone_API_37.0` 上通过：
  - `EnginePipelineTest`（2）：3 秒夹具端到端姿态 + 核心、桌面姿态序列核心一致性。
  - `AudioWaveformLoaderTest`（1）：真实波形解码 / 归一化。
- `./gradlew :app:lintDebug`：通过（剩余为 OldTargetApi、依赖版本、InflateParams、Overdraw 等非阻断 warning；已用 media3 `C` 常量、`@androidx.annotation.OptIn(UnstableApi::class)` 修掉 blocking 错误）。
- `./gradlew :app:assembleDebug`：debug APK 约 103MB，Kotlin 编译无 warning。
- 在模拟器上手工验证过：
  - 选片 → 对齐；
  - 小窗点击交换大小画面、拖动小窗；
  - 拖动视频时间轴时预览跟着更新；
  - 拖动原片音频时原片视频和音频一起移动、视频轨完整显示、选区把手不被改写；
  - 打开参数抽屉、从参数 / 主按钮开始对齐、进度更新、取消；
  - 3 秒夹具完整跑完模型对齐，结果抽屉显示匹配代价、检测率和映射曲线；
  - `logcat` 未见 FATAL。
- `connectedDebugAndroidTest` 会卸载 debug / test APK；每次跑完需要重新安装 debug 包。模拟器 AVD 仍在，最近一次状态是本轮最终 APK 已安装，应用可能停在选片后的对齐页。

## 已验证

- `./gradlew :app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug`、`:app:connectedDebugAndroidTest` 全部通过（当前 13 个单元测试、3 个 instrumented 测试）。
- 引擎测试中的原始夹具结果、桌面姿态数据 parity、波形解码测试均通过；3 秒夹具在 UI 中完整对齐成功。
- 模拟器手工测试覆盖见上一节。没有跑 UI 自动化，也没有真机验证；横屏布局仍然很挤，未专门优化。

当前本地截图（`artifacts/` 在 `.gitignore` 里，不提交）：

- `artifacts/app-align-final-02-align.png`：对齐工作台（3 秒夹具，参考 / 原片区间、音频轴、参数 CTA）
- `artifacts/app-align-final-03-swapglyph.png`：点击小窗交换后（参考成为主画面、双向箭头提示）
- `artifacts/app-align-final-04-20s.png`：最终安装状态（20 秒有声素材、默认右上角小窗、音频波形已加载）
- `artifacts/app-align-new-10-audio-drag.png`：20 秒素材音频拖动 +1.10s，轨道和预览重排
- `artifacts/app-align-new-11-params.png`：模型对齐参数抽屉
- `artifacts/app-align-new-12-running.png`：模型对齐进度
- `artifacts/app-align-new-18-result.png`：模型对齐结果（代价 1.590、77% / 93%、映射曲线）
- `artifacts/app-align-new-09-seek.png`：拖动视频时间轴后的共同播放头
- 之前：`artifacts/app-on-emulator.png`、`app-import-sheet.png`、`app-align.png`（旧版对齐页）。

## 关键实现说明与踩过的坑

- **不要再把音频偏移写回选区起点**：旧实现 `withAudioStarts` 会把两边 start 都改成音频重叠起点，用户明确反馈这样视频轨看起来被截断、视频也不跟手。现在的模型是参考固定、原片整条移动；`AudioAlignment.kt` 里不再有 `withAudioStarts`。
- **共同时间线的视口是两段素材的并集**，不是固定参考时长；所以拖动音频时轨道会重新缩放。当前按 50ms 吸附，拖动后的偏移和片段位置不完全等于手指位移，这是视口重排的结果；如果以后想更“跟手”，可考虑拖动期间冻结视口、松手再适配，但会重新引入截断，先不要擅自改回。
- **预览只播放重叠窗口**：共同播放头是参考绝对时间；当音频偏移把当前播放头挤出重叠窗口时会自动夹取。拖动音频时如果要保持参考画面不动，先把播放头放到重叠窗口内部；当前实现会在边界处移动参考画面。
- **播放主时钟是参考播放器**：`referencePlayer.currentPosition` 是共同时间；原片目标时间是 `common - audioOffsetMs`，偏差超过 120ms 时纠正。不要改回用原片做 master，否则音频偏移变化时参考会跟着漂。
- **两路预览都用 `TextureView`**：小窗、主画面、手势层需要正确排序；SurfaceView 会跳到 Compose 视图之上并造成点击 / 叠放问题。`view_texture_player.xml` 现在背景为黑色，不再需要透明叠加。
- **小窗手势是整块预览上的一个顶层 `pointerInput`**：按小窗矩形做命中判断，区分 tap（交换大小画面）和 drag（移动小窗）；小窗里的箭头只是视觉提示。不要只在小窗内部处理拖动，窗口移动时局部坐标会变化，容易抖。
- **小窗和音频偏移状态用 `rememberSaveable` / ViewModel**：旋转可以保留；进程被杀回到首页。对齐结果也在 ViewModel 里，旋转不丢。
- **对齐进度回调来自后台线程**：`AlignmentEngine` 的姿态进度可能从推理线程回调；ViewModel 里通过主线程 Handler post 并检查运行 token，避免任务结束后收到旧进度。取消时递增 token 并 cancel Job。
- **`FrameExtractor` 只能在单一应用线程访问**（构造 / 取帧 / 关闭都走 `Dispatchers.Main.immediate`）；MediaPipe 推理放在独立单线程；不要把 FrameExtractor 挪到任意后台线程。
- **JNI 符号依赖类名**：`NativeAligner` 的包名 / 类名不能随意改，否则 `Java_com_hepai_mobile_engine_NativeAligner_align` 会找不到。
- **注意 `setUsage` / `setContentType` 的常量类型**：要用 `androidx.media3.common.C.USAGE_MEDIA` 和 `C.AUDIO_CONTENT_TYPE_MOVIE`，不要用 `android.media.AudioAttributes` 的同值常量，否则 Android lint 会报 WrongConstant。
- **Media3 UnstableApi**：`FrameExtractor` 和 `PlayerView.setKeepContentOnPlayerReset` 需要 `@androidx.annotation.OptIn(UnstableApi::class)`；lint 当前已通过。
- **Photo Picker URI 只在当前进程有效**：没有持久化权限，没有复制进应用存储；做项目持久化时先解决这个。
- **配置缓存仍关闭**：`gradle.properties` 中 `org.gradle.configuration-cache=false`；Gradle 9.6 / AGP 9.5 在 externalNativeBuild + AndroidTest 下保存任务图会卡住。重新打开前先验证。
- **引擎测试完成后 Gradle 会卸载 app**：如果想保持模拟器可手工验收，测试后要重装 APK，并重新选片；本轮临时 3 秒夹具仍在模拟器相册。
- **Android / 桌面端姿态推理存在差异**（见上）；不要把端到端不一致误判成核心或 JNI 问题。

## 用户当前偏好与约束

- 环境安装由用户手动控制；涉及系统级安装 / 卸载先问，不要默认自行装软件。
- 素材本机处理、不上传；测试 / 原型素材不要打进正式 APK。
- 技术栈：Kotlin + Compose + Material3 + Media3 + MediaPipe Tasks + NDK/JNI 复用 `hepai` C++ 核心；不依赖桌面 HTTP 服务。
- **最新预览要求（覆盖之前的全屏半透明确认）**：
  - 只保留一个悬浮在主画面上的小窗；
  - 小窗可以点击，交换两个视频的展示顺序；
  - 小窗位置可拖动；
  - 预览不再显示「原片 / 参考」文字标签；
  - 原先「全屏半透明 35–50%、可调、叠加 / 画中画切换」的要求已被这次确认覆盖，不要再加回。
- **选区要求**：参考 / 原片各自独立起止点；音频轴只改变原片的共同时间偏移，不自动改选区；不要再做旧的「取起点 / 取终点」。
- 音频产品边界：参考音频固定；原片音频整体偏移；0.05s 步进、接近 0 吸附；不拉伸 / 变速；只辅助选择视频区间。当前的自动对齐只用视频动作，不用音频做模型对齐。
- 模型对齐入口：默认 10 fps、自动镜像；可改 5/10/15、同侧/自动/镜像；结果只展示，回写 / 平滑是下一步。用户之前确认先跑通引擎再改对齐页，这两步现在都完成了。
- 交付习惯：涉及长期任务时先有最小可验证链路，再扩 UI；新增环境 / 系统级变动前先确认。

## 下一步建议

1. **模型结果回写预览 / 时间线**：把原始映射 `mapping.reference/practice` 接入预览同步和时间映射曲线；之后再升级成 HiGHS「流畅优先」平滑。
2. **真机与引擎一致性**：在真机上测 1080p / 4K、长时间素材；继续评估 MediaPipe 颜色 / 版本差异；确认是否需要统一解码路径。
3. **项目状态与持久化**：项目列表、自动保存、撤销 / 重做、把素材复制进应用存储；现在模型结果、区间、波形和视频都只在内存 / 单次流程里。
4. **成片编辑 / 配乐 / 对比 / 导出**：Media3 Transformer、音频混音、导出规格。
5. **测试**：补模型对齐 UI 的 instrumented / 手势测试；横屏 / 平板布局；补齐音频拖动与模型结果的状态测试。

## 常用命令

```sh
# Shell 里若没加载 .zshrc，先执行
export ANDROID_HOME="$HOME/Library/Android/sdk"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

# 构建
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug

# 单元测试 / lint
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug

# 引擎 / 波形 instrumented 测试（会卸载 app）
./gradlew :app:connectedDebugAndroidTest

# 模拟器（当前已有 AVD）
emulator -avd Medium_Phone_API_37.0 -no-boot-anim -no-snapshot-save -gpu auto

# 安装并启动
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.hepai.mobile/.MainActivity

# 停止模拟器
adb -s emulator-5554 emu kill
```

## 关键文件

- `README.md`：当前概览、已实现功能、测试和截图
- `docs/environment.md`：环境安装步骤与手工复现
- `app/src/main/kotlin/com/hepai/mobile/HepaiApp.kt`：页面切换、Photo Picker launcher、对齐状态回调
- `app/src/main/kotlin/com/hepai/mobile/HepaiViewModel.kt`：草稿、选区、缩略图、波形、音频偏移、模型对齐状态 / 任务
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignScreen.kt`：对齐工作台主页面、播放时钟、参数入口 / CTA
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignPreview.kt`：主画面 + 可拖动小窗
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignTimeline.kt`：视频轨 / 共同播放头
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignAudioAxis.kt`：音频轴与波形
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignModelSheets.kt`：参数 / 进度 / 结果抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AudioAlignment.kt`：偏移吸附、边界、重叠窗口、共同时间线
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignRanges.kt`：独立选区和最短选区约束
- `app/src/main/kotlin/com/hepai/mobile/media/AudioWaveformLoader.kt`：真实音频波形解码
- `app/src/main/kotlin/com/hepai/mobile/media/VideoFrameStripLoader.kt` / `VideoMetadataLoader.kt` / `BitmapRotation.kt`：缩略图、元数据、旋转
- `app/src/main/kotlin/com/hepai/mobile/engine/`：`AlignmentEngine`、`PoseExtractor`、`NativeAligner`、`PoseSequenceData`、`ModelAlignmentResult`
- `app/src/main/kotlin/com/hepai/mobile/ui/import/ImportSheet.kt`：选片抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/home/HomeScreen.kt`：首页
- `app/src/main/cpp/`：核心切片、JNI、CMake、来源与许可
- `app/src/main/assets/models/pose_landmarker_full.task`：9MB 模型
- `app/src/androidTest/`：引擎 / 波形测试和 3 秒夹具
- `app/src/test/`：单元测试
- `gradle.properties`：configuration cache 暂时关闭
- 桌面参考：`hepai/docs/合拍使用说明书.md` 第 3–5 节；`hepai/desktop/src/features/project/` 下 `Timeline.tsx`、`Workspace.tsx`、`alignment-target.ts`、`timeline-layout.ts`、`audio-selection.ts`

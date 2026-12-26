# hepai-mobile 交接（新会话入口）

更新时间：2026-12-26。新会话先读本文件，再读 [README.md](../README.md)、[docs/environment.md](environment.md) 和 [docs/lumo-ui.md](lumo-ui.md)。

## 一句话现状

合拍 Android 已打通**首页 → 系统选片 → 对齐工作台 → 模型对齐任务**的完整链路：对齐页有可缩放、可横向滑动的时间线、固定刻度定位、独立视频区间、真实音频辅助轴、可拖动小窗预览和共享播放头；`AlignmentEngine` 已接到「开始对齐」，带参数、进度、取消和结果抽屉；模型对齐默认使用桌面同款 HiGHS「流畅优先」平滑，也可切到精确对齐。页面已接入 Lumo UI 的组件与主题（保留 Hepai 品牌色）。**模型映射回写预览 / 时间线、项目持久化、成片编辑 / 导出**还没做。

## 项目信息

- 根目录：`/Users/lishengxie/video-align/hepai-mobile`
- 包名 / namespace：`com.hepai.mobile`
- 应用名：合拍
- 桌面参考 / 旧工程：`/Users/lishengxie/video-align/hepai`（C++ core、桌面端、原型素材；不要修改旧 MotionCoach 源码）
- 产品原型：`/Users/lishengxie/video-align/hepai/artifacts/prototypes/mobile-interaction/index.html`
- 当前 Git 状态：`main` 上已有初始工程、Media3 预览、动作区间面板、「MediaPipe + C++ 核心」最小引擎（`56b063d`）、上一轮对齐工作台 / 模型对齐（`d814f47`）；本轮 Lumo UI、可滑动时间线和 HiGHS 流畅对齐在最新提交中，最新 commit 以 `git log` 为准。
- 测试素材：模拟器相册里有 20 秒测试视频（ID 23/24 等），另有临时推入的 `engine-reference.mp4` / `engine-practice.mp4`（3 秒，androidTest 夹具）；这些都**没有打进 APK**。

## 已完成

### 1. 工程、首页与系统选片

- 单模块 `:app`，Kotlin + Jetpack Compose + Material 3。
- 首页按原型：品牌头、Hero 渐变卡片、主按钮、标签、最近项目空状态。主按钮、最近项目卡片已换成 Lumo 组件；Hero 渐变和标签保留原品牌实现。
- 选片抽屉：Material3 `ModalBottomSheet`，两个槽位（参考 / 跟跳原片）调用 `ActivityResultContracts.PickVisualMedia()` 的 `VideoOnly`，不申请相册存储权限，系统 Photo Picker 不可用时回退文档选择器。素材卡片、关闭按钮、下一步主按钮已换成 Lumo 组件。
- `media/VideoMetadataLoader.kt`：读显示名、时长、宽高、旋转和首帧缩略图（API 29+ 优先 `ContentResolver.loadThumbnail`）；读不到时长或宽高直接失败。
- Photo Picker 返回的 URI 只在当前进程内可用，没有持久化权限，也没有复制进应用存储。

### 2. UI 基础：Lumo UI

- 使用 [nomanr/lumo-ui](https://github.com/nomanr/lumo-ui) 的 Gradle 插件 `com.nomanr.plugin.lumo` **1.2.5** 生成组件源码；Lumo UI 不是运行时依赖。
- 配置在根目录 `lumo.properties`：`ThemeName=HepaiLumoTheme`、`ComponentsDir=app/src/main/kotlin/com/hepai/mobile/ui/lumo`、`PackageName=com.hepai.mobile.ui.lumo`、`KotlinMultiplatform=false`。
- 已生成：Theme / Color / Typography、Button、Surface、Text、Card、Chip、Slider、ProgressIndicators、IconButton 及 foundation 文件。运行时 `com.nomanr:composables` 1.1.0 提供 Slider 滑块实现；`material-ripple` 由 Compose BOM 管理。
- 主题 `HepaiLumoTheme` 使用 Hepai 暗色令牌（背景 `#07080A`、面板 `#0D0F13`、primary `#C9F36A`、onPrimary `#0B1008`）。`HepaiTheme` 把 Lumo 主题放外层、Material 3 主题放内层。
- 生成后手动调整：`Theme.kt` 移除全局 `LocalTextStyle` 覆盖（否则 Lumo 的 16sp/24sp body 样式会影响尚未迁移的 Material 3 文案），修正深色下文字选择手柄颜色；`Color.kt` 的 `DarkColors` 换成品牌色。
- 已用 Lumo 的位置：`HepaiPrimaryButton`、对齐页返回（IconButton）/ 换素材（PrimaryGhost Button）、底部参数（outlined Button）/ 开始对齐、参数选项 Chip、时间线缩放 Slider、对齐进度条和加载转圈、首页最近项目卡片、选片素材卡片、结果映射曲线卡片、选片关闭按钮。
- 弹层仍使用 Material 3 `ModalBottomSheet`，自定义顶栏、播放按钮、Hero 卡片和大段文案保留原实现，尚未全部迁移。完整说明、生成命令和许可文件见 [docs/lumo-ui.md](lumo-ui.md) 与 `docs/licenses/`。

### 3. 对齐工作台（Lumo + 可滑动时间线）

文件拆分：

- `ui/align/AlignScreen.kt`：页面状态、共享播放、时间线几何、播放器、设置抽屉、模型对齐 CTA、缩放 / 自动跟随。
- `ui/align/AlignPreview.kt`：主画面 + 可拖动小窗、点击交换显示顺序、预览播放 / 换位手势。
- `ui/align/AlignTimeline.kt`：两段视频轨、独立区间把手、固定刻度条、Lumo 缩放 Slider。
- `ui/align/AlignAudioAxis.kt`：音频轴、图例、波形、原片音频拖动。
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
  - 参考片段固定在共同时间 0，原片片段整体放在 `audioOffsetMs` 上。
  - 时间线内容宽度 = 视口宽度 × `timelineZoom`；默认 `2.0×`，Lumo Slider 可调 `1.0×–4.0×`。`1.0×` 整段 fit，放大后可横向滑动。视频轨和两条音频轴等宽、共用同一个 `scrollState`；滑动任意视频轨或参考音频轨会同步平移全部轨道。
  - 顶部固定 `TimelineRuler`：点击 / 拖动刻度定位共同播放头并实时更新预览；视频轨背景拖动改为横向滑动，不再改变播放头。顶部标题下直接提示「左右滑动轨道 · 拖动刻度定位」。
  - 参考和原片各自保留独立起止点；音频偏移只移动原片片段，**不会改写选区把手**。
  - 播放时以参考时间为 master clock，原片按偏移同步，位置偏差超过 120ms 会纠正原片；用 `snapshotFlow` 在播放时自动横向跟随播放头。缩放变化后会把当前播放头保持在可视区域。
  - 音频拖动时优先保持当前共同播放头；如果它落到新的重叠窗口外，就夹取到重叠窗口边界。预览只显示两段素材都有画面的重叠窗口。
  - 原片选区 / 参考选区仍各自使用源时间，最短 0.5 秒；拖动把手不触发预览 seek。把手和原片音频片段都在滚动内容内，由子级消费拖动。
- **音频轴**：
  - `AudioWaveformLoader` 后台用 `MediaExtractor` + `MediaCodec` 解码为 240 个归一化峰值；参考音频固定，原片音频可拖动。
  - 两条音频轨全宽绘制，顶部用彩色圆点图例标识「参考音频 · 固定 / 原片音频 · 拖动」；不再有左侧标签列，保证与视频轨共用同一时间 x。
  - 原片音频拖动只在其波形片段覆盖层上触发，避免把整条音频轴的滑轨手势误判为改偏移；滑轨浏览用视频轨或参考音频轨。偏移仍按 50ms 步进、接近 0 吸附。
  - 原片音频拖动时，原片视频轨、原片波形和预览一起按偏移移动；拖动会暂停播放，结束后不自动恢复。
  - 音频偏移不再调用旧的 `withAudioStarts`；参考音频 / 原片音频的视觉位置、播放头线和视频轨统一使用共同时间线。
- **对齐设置抽屉**：
  - 头部：共享播放键、预览进度、重置、收起 / 展开。
  - 中部：Lumo 缩放 Slider、固定刻度条、两条视频轨、音频轴、提示；最大高度 360dp，纵向可滚动。轨道 / 波形高度压到 34dp / 32dp，让常规 20 秒素材的音频区域也能完整看到。
  - 底部始终显示「参数」（Lumo outlined）和「开始对齐」，收起时仍可见；页面默认展开。
  - 重置按钮会重置两段选区和音频偏移；音频轴里的「复位」只重置音频偏移。
- **播放**：共享播放 / 暂停；生命周期 `ON_STOP` 时暂停；离开页面释放两路播放器。

### 4. 模型对齐

- `engine/ModelAlignmentResult.kt`：结果数据模型（含原始 / 有效 mapping、timing 模式 / 策略 / 统计）和 JSON 解析；`engine/ModelTiming.kt`：timing 模式 / 策略数据类、校验和 JNI 平滑包装；`HepaiViewModel` 持有 `ModelAlignmentState`（`Idle / Running / Completed / Failed`）、任务 Job、运行 token、主线程 Handler 和原始模型结果缓存。
- 交互链路：
  - 参数抽屉：采样率 5/10/15 fps、镜像 自动 / 同侧 / 镜像、对齐模式 `流畅优先 / 精确对齐`（默认流畅优先），均用 Lumo Chip；默认 10fps / 自动。
  - 流畅优先下显示速度范围（Lumo RangeSlider，10%–300%，必须包含 100%，默认 80%–120%）和速度变化上限（Lumo Slider，0.1–2.0/s，默认 0.5/s）；精确对齐时两组控件禁用。另有「恢复默认」按钮，默认值时禁用但保留占位，避免抽屉高度跳动。
  - 底部「开始对齐」或参数抽屉内「开始对齐」启动任务；开始前暂停预览；更换素材 / 更换对齐 owner / 改区间时取消并清空结果和原始结果缓存。
  - 进度抽屉：阶段、百分比（Lumo LinearProgressIndicator）、取消；取消会取消协程并清理状态。命中原始结果缓存时跳过姿态提取，stage 显示「应用时序参数」。
  - 结果抽屉：对齐模式、速度策略、平均 / 局部速度、最大偏移、受限段、fallback、镜像判定、匹配代价、检测率、耗时、分析区间、映射曲线（Lumo Card；流畅模式叠加原始映射灰线与平滑映射亮线）、警告；关闭后回到空闲。旋转时结果保留。
  - 只改对齐模式或速度参数时，如果素材 / 区间 / fps / 镜像未变，复用上次原始模型结果，只重算 timing；改区间、素材、fps 或镜像会重新识别姿态。
  - 结果**目前仍只用于展示，还没有回写到预览 / 时间线**；预览仍是原来的固定速率同步。
- 引擎链路沿用 `56b063d` 的 `FrameExtractor → MediaPipe PoseLandmarker → JNI NativeAligner`：
  - C++ 核心：`types / pose / alignment / mapping / timing` 切片、NDK r30 / CMake / C++20；`NativeAligner.align` 输出原始 `mapping / cost / mirrored / mirror_ratio / coarse_cost / quality / samples / fps / warnings`。
  - `NativeAligner.smoothTiming(requestJson)` 用 HiGHS 1.12.0 执行桌面同款 `smooth-v1`，输入原始 mapping、素材时长、原片选区、速度策略；返回平滑 mapping、average、min_speed、max_speed、max_offset、fallback、issues。Android 侧构造的文档与桌面 `/timing` 入口一致。
  - HiGHS 1.12.0 预编译静态库 / 头文件 / 每 ABI `HConfig.h` 位于 `app/src/main/cpp/third_party/highs/`，`libhepai_core.so` 静态链接它并额外依赖系统 `libz.so`。重建脚本 `scripts/build-highs-android.sh`；三个 ABI 都编译通过，模拟器运行验证 arm64-v8a。许可为 MIT。
  - 姿态：MediaPipe Tasks Vision 1.4.0、CPU/VIDEO、33 landmarks、分析短边最多 1080、`5/10/15 fps` 网格。
  - 线程：`FrameExtractor` 构造 / 取帧 / 关闭都在 `Dispatchers.Main.immediate`；MediaPipe 推理在独立单线程；主线程只做轻量进度状态更新。
  - 失败时保留设置并显示错误，未做自动重试。
- 模拟器实测：
  - 3 秒 × 2 段、10fps、自动镜像：UI 首次约 18 秒、复跑约 9.9 秒；cost 1.590、自动判断同侧、检测率参考 77% / 原片 93%。
  - 20 秒 × 2 段、10fps、自动镜像：约 107.2 秒；cost 1.630、自动判断同侧、检测率参考 98% / 原片 99%。
  - 在冷缓存 / 更长素材上会明显更慢。
- 已知姿态差异：Android 端检测率（夹具 0.77 / 0.93）与桌面端（0.57 / 0.90）不一致；桌面姿态数据直接进 Android JNI 核心时 mapping 与 cost 在误差内一致，问题定位在 MediaPipe / 帧颜色路径，不是 C++ 核心或 JNI。真机性能和更多素材仍需验证。

### 5. 测试、构建与 lint

- JUnit 4.13.2，`app/src/test/kotlin/` 共 **15** 个纯逻辑测试：
  - `AlignRangesTest`（5）：整段初始化、边界夹取、0.5 秒最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4）：时间格式化、负数夹取、秒数格式、粗粒度时长。
  - `AudioAlignmentTest`（4）：偏移吸附 / 区间边界 / 音频重叠，以及共同时间线视口 / 预览重叠窗口。
  - `ModelTimingTest`（2）：速度策略校验、精确模式从已有结果恢复原始映射。
- instrumented 测试共 **4** 个，在 `Medium_Phone_API_37.0` 上通过：
  - `EnginePipelineTest`（3）：3 秒夹具端到端姿态 + 核心、桌面姿态序列核心一致性、HiGHS 平滑映射与桌面 golden 一致性。
  - `AudioWaveformLoaderTest`（1）：真实波形解码 / 归一化。
- `./gradlew :app:lintDebug`：最终通过（只有非阻断 warning；Lumo 生成文件也一起过了 lint）。
- `./gradlew :app:assembleDebug`：debug APK 约 120MB，Kotlin 编译无 warning。
- 最终 HiGHS / smooth 构建后，`testDebugUnitTest`、`assembleDebug`、`connectedDebugAndroidTest`、`lintDebug` 全部通过。
- 在模拟器上手工验证过：
  - 选片 → 对齐；
  - 小窗点击交换、拖动小窗；
  - 视频轨 / 参考音频轨横向滑动，ruler 同步；视频轨滑动不改播放头；
  - 点击 / 拖动固定刻度定位，预览实时更新；
  - 缩放 Slider 1.0×–4.0×，缩放后播放头仍在可视区；
  - 播放时横向跟随播放头；
  - 拖动原片音频（含 4× 缩放）使原片视频 / 音频一起移动、选区把手不被改写；
  - 拖动选区把手；
  - 打开参数抽屉、Lumo Chip、进度 / 取消、结果抽屉；3 秒和 20 秒夹具都完整跑完；
  - 默认流畅优先，速度范围 / 变化上限可调，恢复默认；精确 / 流畅切换；
  - 结果中显示平均 / 局部速度、最大偏移、受限段、fallback，并叠加原始 / 平滑曲线；
  - 只改模式或速度参数后再次开始，复用原始模型结果，仅重算 timing（3 秒夹具约几秒内出结果，不重跑姿态提取）；
  - `logcat` 未见 FATAL。
- `connectedDebugAndroidTest` 会卸载 debug / test APK；每次跑完需要重装 debug 包。模拟器 AVD 仍在。

## 已验证

- `./gradlew :app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug`、`:app:connectedDebugAndroidTest` 全部通过（15 个单元测试、4 个 instrumented 测试）。
- 模拟器手工测试覆盖见上一节。没有做 UI 自动化，也没有真机验证；横屏布局仍然很挤，未专门优化。

当前本地截图（`artifacts/` 在 `.gitignore` 里，不提交）：

- `artifacts/app-lumo-home-final.png`：Lumo 改造后的首页（主按钮 + 最近项目卡片）
- `artifacts/app-smooth-final-align.png`：最终对齐页（3 秒夹具、流畅优先、默认 2×、两条音频轨）
- `artifacts/app-lumo-final-05-loaded.png`：Lumo 对齐工作台，默认 2×，固定刻度条、缩放 Slider、两条音频轨
- `artifacts/app-lumo-final-06-swiped.png`：轨道横向滑动到 6–14s，刻度尺同步
- `artifacts/app-lumo-final-10-zoom4.png`：4× 缩放并保持播放头在可视区
- `artifacts/app-lumo-final-11-audiodrag.png`：4× 下拖动原片音频，原片偏移 +0.45s
- `artifacts/app-lumo-final-13-playfollow.png`：播放中自动跟随播放头
- `artifacts/app-lumo-final-14-params.png`：Lumo 参数 Chip
- `artifacts/app-lumo-final-15-progress.png`：Lumo 进度条
- `artifacts/app-lumo-final-17-result.png`：20 秒夹具的模型对齐结果（cost 1.630、98% / 99%、Lumo 映射卡片）
- `artifacts/app-smooth-final-params.png`：最终流畅参数抽屉（默认流畅优先、模式提示、速度双 Slider、默认值下禁用的恢复默认）
- `artifacts/app-smooth-final-precise-params.png`：最终精确对齐参数（速度控件禁用）
- `artifacts/app-smooth-final-result.png`：最终 3 秒夹具流畅结果（cost 1.552、93% / 77%、原始与平滑曲线叠加）
- `artifacts/app-smooth-13-adjusted-result.png`：3 秒夹具在 80%–148% / 0.93/s 策略下的流畅结果
- `artifacts/app-smooth-08-precise-result.png`：精确对齐结果（仅原始映射）
- 之前：`artifacts/app-align-final-02-align.png`、`app-align-new-18-result.png` 等旧版对齐页截图。

## 关键实现说明与踩过的坑

- **Lumo UI 是生成代码，不是依赖**：生成器不会覆盖已存在文件。要重新生成组件，先删对应文件或手工合并；插件命令见 [docs/lumo-ui.md](lumo-ui.md)。`Color.kt` / `Theme.kt` 是手工定制过的，不要直接让生成器覆盖。
- **Lumo 主题不要再全局提供 `LocalTextStyle`**：它会和 Material 3 `Text` 共享 Compose 的 LocalTextStyle，导致尚未迁移的 11–14sp 文案被 16sp/24sp 的 body 样式撑高。当前 `Theme.kt` 已去掉这行，Lumo Button/Text 里需要样式的地方都显式传 `style`。
- **Material 3 的 `Icon` 读的是 Material 3 的 LocalContentColor，不是 Lumo 的**：Lumo Button 里的可选图标需要在 `HepaiPrimaryButton` 中用 `CompositionLocalProvider` 同步 content color；已处理。以后在 Lumo 组件里放 Material 图标时注意同样问题；或者显式传 tint。
- **时间线横向滚动是共享的 `ScrollState`**：每个视频轨 / 音频轨各有一个 `horizontalScroll` 节点，使用同一个 state；所有视口宽度必须一致，所以音频轴去掉了左侧标签列，改成全宽 + 顶部图例。音频文字标签若再加回固定列，会破坏同步和播放头对齐。
- **不要把 seek 手势再加回视频轨背景**：当前视频轨单指横向拖动用于滑动；seek 由顶部 `TimelineRuler` 负责（点击/拖动），并会暂停/恢复播放。若以后想“拖动缩略图定位”，需要重新设计手势（长按区分或模式切换），否则会和横向滚动冲突。这是本次为了满足用户“轨道可滑动”做的明确取舍。
- **原片音频轴的拖动只在它的片段覆盖层上触发**：所以原片音频轴的大部分区域不会抢走滑轨手势；滑轨可以用视频轨或参考音频轨。若后续要让原片音频轴也能滑动，建议加专用拖动手柄而不是恢复整条轴可拖。
- **缩放 Slider 的默认值为 2.0×**，内容宽度 = 视口 × zoom，`1.0×` 等于 fit。缩放变化时用 effect 等待 scrollState.maxValue 更新，再把当前 playhead 放到可视区；播放中使用 `snapshotFlow` 在 playhead 接近视口边缘时滚动跟随。
- **时间线缩放仍按并集时长做相对适配**：`contentWidth = viewportWidth × timelineZoom`，所以音频偏移改变并集跨度时，整个时间线仍会重新映射（px/s 会变）。为了不重新引入“整段缩放看不到局部”，已经增加了 zoom + 横向滚动；如果以后要求音频拖动时绝对固定时间比例，需要把内容宽度改成 span × 固定 px/ms，并一起改滑动和缩放。
- **BoxWithConstraints 是 Box，不是 Column**：在时间线内容里曾把多个子项直接塞进 BoxWithConstraints，结果所有轨道重叠；现在内部必须有 `Column`。修改这段布局时注意。
- **Audio / 视频轨高度被压到 34dp / 32dp**，内容区域最大 360dp；为了在常规 20s 素材下同时展示两条音频轨，不要随意把行高或提示行加回来，否则会需要上下滚动。
- **共同时间线的视口不再固定为“适配整屏”**：`timelineZoom` 默认 2×；滑动时 1.0× 仍可回到 fit。播放中自动滚动到当前播放头；不要改回整体重新缩放。
- **不要再把音频偏移写回选区起点**：旧 `withAudioStarts` 会把两边 start 改成音频重叠起点，用户明确反馈视频轨被截断、视频不跟手。现在参考固定、原片整条移动；`AudioAlignment.kt` 里没有 `withAudioStarts`。
- **预览只播放重叠窗口**：共同播放头是参考绝对时间；音频偏移把播放头挤出重叠窗口时会自动夹取。预览主时钟是参考播放器，原片目标时间是 `common - audioOffsetMs`，偏差超过 120ms 会 seek 纠正。
- **两路预览都用 `TextureView`**：SurfaceView 会跳到 Compose 视图之上，破坏小窗和手势排序。`view_texture_player.xml` 背景为黑色。小窗手势是整块预览的一个顶层 `pointerInput`，按小窗矩形区分 tap（换位）/ drag（移动）；不要在移动窗口内部处理拖动。
- **小窗和音频偏移状态用 `rememberSaveable` / ViewModel**：旋转保留；进程被杀回首页。对齐结果也在 ViewModel，旋转不丢。
- **对齐进度回调来自后台线程**：`AlignmentEngine` 的姿态进度可能从推理线程回调；ViewModel 用主线程 Handler post 并检查运行 token，取消时递增 token 并 cancel Job。
- **`FrameExtractor` 只能在单一应用线程访问**（构造 / 取帧 / 关闭都走 `Dispatchers.Main.immediate`）；MediaPipe 推理在独立单线程；不要挪到任意后台线程。
- **JNI 符号依赖类名**：`NativeAligner` 的包名 / 类名不能改，否则 `Java_com_hepai_mobile_engine_NativeAligner_align` 找不到。
- **Media3 常量与 UnstableApi**：`setUsage` / `setContentType` 用 `androidx.media3.common.C.USAGE_MEDIA` / `C.AUDIO_CONTENT_TYPE_MOVIE`；`FrameExtractor` 和 `PlayerView.setKeepContentOnPlayerReset` 需要 `@androidx.annotation.OptIn(UnstableApi::class)`。
- **Photo Picker 有时从顶部弹出、有时从底部半屏弹出**：手动测试时先看 UI dump/截图再点缩略图，不要假设固定坐标；这也会影响机械化点击。
- **配置缓存仍关闭**：`gradle.properties` 中 `org.gradle.configuration-cache=false`；Gradle 9.6 / AGP 9.5 在 externalNativeBuild + AndroidTest 下保存任务图会卡住。Lumo 插件命令使用 `--no-configuration-cache` 也安全。
- **引擎测试完成后 Gradle 会卸载 app**：手工验收前需要重装 APK 并重新选片；本轮临时 3 秒夹具仍在模拟器相册。
- **Android / 桌面端姿态推理存在差异**（见上）；不要把端到端不一致误判成核心或 JNI 问题。

- **流畅 / 精确是「计算 + 结果」，别再改写预览**：`AlignmentTiming.apply` 在原始 mapping 上计算当前显示 mapping；`ModelAlignmentResult.rawMapping*` 永远保留原始模型结果，`mapping*` 才是当前模式的有效结果。ViewModel 的原始结果缓存命中时只重算 timing，不重新抽姿态；改区间通过 `updateRange` / `resetRanges` 清空缓存，改素材同样清空。切模式 / 调速度参数后需要再按一次「开始对齐」才会应用并显示结果。
- **精确对齐直接沿用原始模型 mapping**：不调用 HiGHS，不把 practice 选区首尾写进 mapping。流畅对齐按桌面 `prepare_timing` 语义，把原片选区的两端作为固定端点并施加速度约束；因此同一个 3 秒夹具在流畅模式下可能得到较大的 `max_offset`，这是端点 / 速度约束的结果。若要改成精确模式也强制端点，需要和桌面行为一起再定。
- **HiGHS 是预编译库，不要在日常构建里重新生成**：`third_party/highs/lib/<abi>/libhighs.a` 来自 HiGHS 1.12.0；每个 ABI 的 `HConfig.h` 不同（x86_64 启用 `HIGHS_HAVE_MM_PAUSE`），不要共用。重建用 `scripts/build-highs-android.sh`（`HIGHS_SRC` 指向 1.12.0 源码），构建参数必须保持 `ANDROID_STL=c++_static`，否则和 App 的 native STL 不匹配。源码包 SHA-256 和许可见 `third_party/highs/README.md`。
- **HiGHS 带 ZLIB 支持**：静态库会引用 `libz.so`，`app/src/main/cpp/CMakeLists.txt` 已链接；如果以后用 `-DZLIB=OFF` 重新构建，要同时更新这里和文档。三个 ABI 都能编译，但运行时只在 arm64 模拟器验证过。
- **平滑调用在主线程之外**：`smoothTiming` 的内部流程是 `prepare_timing` → `alignment_map`，ViewModel 用 `Dispatchers.Default` 调用。当前 20 秒形规模的 201 点合成 LP 在 arm64 模拟器约几毫秒；JNI 异常沿现有 `IllegalStateException` 通道回传，保存 raw 结果后再显示错误。
- **UI 的稳定性约定**：对齐模式切换时保留两组禁用速度 Slider，避免抽屉高度跳动；「恢复默认」按钮用 `enabled` 表示是否可用，不要直接删除控件，否则 Sheet 会重新测高、滑杆会移动。`恢复默认` 只在流畅且策略不是默认值时可用。
- **结果曲线轴以选区归一化**：`MappingCurve` 的 x/y 分别用参考 / 原片选区；`max_offset` 也是相对原始映射的数值。结果里显示原始线与平滑线的图例仅平滑模式有，精确模式只画当前（原始）映射。

## 用户当前偏好与约束

- 环境安装由用户手动控制；涉及系统级安装 / 卸载先问，不要默认自行装软件。
- 素材本机处理、不上传；测试 / 原型素材不要打进正式 APK。
- 技术栈：Kotlin + Compose + Material3 + Media3 + MediaPipe Tasks + NDK/JNI 复用 `hepai` C++ 核心；使用 Lumo UI 时走其 Gradle 生成器，保留品牌色，不把生成代码当黑盒。
- **最新 UI 改造要求**：试用 Lumo UI 改造页面；当前已接入 Lumo 的组件与主题体系，但品牌色保留，弹层 / 顶栏 / Hero 还没有全部迁移。
- **最新时间线要求**：轨道不再只做整屏缩放，而是支持横向滑动和 1–4× 缩放；当前视频轨 / 参考音频轨负责横滑，固定刻度尺负责点击/拖动定位并更新预览。原片音频轴仍负责整条拖动偏移。若用户进一步要求“拖动视频轨本身也要更新预览”，需要重新设计手势，不能简单把 seek 加回背景。
- **预览要求**：只保留一个悬浮在主画面上的小窗；点击小窗交换两个视频的展示顺序；小窗可拖动；预览不显示「原片 / 参考」文字标签。之前「全屏半透明 35–50%、叠加 / 画中画切换」的要求已被覆盖，不要再加回。
- **选区要求**：参考 / 原片各自独立起止点；音频轴只改变原片的共同时间偏移，不自动改选区；不要再做旧的「取起点 / 取终点」。
- 音频产品边界：参考音频固定；原片音频整体偏移；0.05s 步进、接近 0 吸附；不拉伸 / 变速；只辅助选择视频区间。自动对齐只用视频动作，不用音频做模型对齐。
- 模型对齐入口：默认 10 fps、自动镜像；可改 5/10/15、同侧/自动/镜像；流畅优先（HiGHS）已接入计算 + 结果层，回写 / 变速率预览是下一步。
- **流畅对齐确认（本轮）**：默认模式为流畅优先；速度范围、速度变化上限开放可调；当前先把「计算 + 结果」接完整，预览回写 / 变速播放第二阶段再做。结果只用于展示，不要把它显示成已应用到预览。
- 交付习惯：涉及长期任务时先有最小可验证链路，再扩 UI；新增环境 / 系统级变动前先确认；文档、测试和提交保持同步。

## 下一步建议

1. **模型结果回写预览 / 时间线**：把当前有效映射（流畅或精确）接入预览同步，按映射实现变速率播放与音轨处理；之后补速度带 / 映射曲线的交互。目前结果只展示，预览仍是固定速率。
2. **真机与引擎一致性**：在真机上测 1080p / 4K、长时间素材；继续评估 MediaPipe 颜色 / 版本差异；确认是否需要统一解码路径。
3. **项目状态与持久化**：项目列表、自动保存、撤销 / 重做、把素材复制进应用存储；现在模型结果、区间、波形和视频都只在内存 / 单次流程里。
4. **成片编辑 / 配乐 / 对比 / 导出**：Media3 Transformer、音频混音、导出规格。
5. **Lumo 深化 / 测试**：迁移 Lumo ModalBottomSheet / TopBar，视需要切到 Lumo 默认黑白主题；补模型对齐与滑动手势的 UI / instrumented 测试；横屏 / 平板布局。
6. **时间线细节**：若需要绝对固定 px/s 或“拖动轨道即 seek”，先和用户确认交互取舍再改。

## 常用命令

```sh
# Shell 里若没加载 .zshrc，先执行
export ANDROID_HOME="$HOME/Library/Android/sdk"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

# 构建 / 测试 / lint
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug

# 引擎 / 波形 / HiGHS smooth instrumented 测试（会卸载 app）
./gradlew :app:connectedDebugAndroidTest

# 重建预编译 HiGHS（NDK / CMake；可选，产物已提交）
HIGHS_SRC=/path/to/HiGHS-1.12.0 ./scripts/build-highs-android.sh

# Lumo 组件生成（根工程任务）
./gradlew lumo --plugin-help --no-configuration-cache
./gradlew lumo --setup --no-configuration-cache
./gradlew lumo --add Button --no-configuration-cache

# 模拟器 / 安装
emulator -avd Medium_Phone_API_37.0 -no-boot-anim -no-snapshot-save -gpu auto
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.hepai.mobile/.MainActivity
adb -s emulator-5554 emu kill
```

## 关键文件

- `README.md`：当前概览、已实现功能、测试和截图
- `docs/environment.md`：环境安装步骤与手工复现
- `docs/lumo-ui.md`：Lumo UI 集成、生成命令、定制和许可说明
- `docs/highs.md`：HiGHS smooth 对齐的接入说明、JNI 请求 / 返回和结果策略
- `docs/licenses/`：Lumo UI / composables / HiGHS 的许可与 notice
- `scripts/build-highs-android.sh`：HiGHS 1.12.0 三 ABI 重建脚本
- `lumo.properties`：Lumo UI 生成配置
- `app/src/main/kotlin/com/hepai/mobile/ui/lumo/`：Lumo 生成的 Theme / 组件源码（已做品牌色与本项目适配）
- `app/src/main/kotlin/com/hepai/mobile/HepaiApp.kt`：页面切换、Photo Picker launcher、对齐状态回调
- `app/src/main/kotlin/com/hepai/mobile/HepaiViewModel.kt`：草稿、选区、缩略图、波形、音频偏移、模型对齐状态 / 任务
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignScreen.kt`：对齐工作台主页面、播放时钟、缩放 / 自动跟随、参数入口 / CTA
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignPreview.kt`：主画面 + 可拖动小窗
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignTimeline.kt`：视频轨、把手、固定刻度条、Lumo 缩放 Slider
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignAudioAxis.kt`：音频轴图例、波形与原片音频拖动
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignModelSheets.kt`：参数 / 进度 / 结果抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AudioAlignment.kt`：偏移吸附、边界、重叠窗口、共同时间线
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignRanges.kt`：独立选区和最短选区约束
- `app/src/main/kotlin/com/hepai/mobile/ui/components/HepaiPrimaryButton.kt`：Lumo Button 包装（含图标颜色同步）
- `app/src/main/kotlin/com/hepai/mobile/ui/theme/Theme.kt`：Hepai 品牌色 + Lumo / Material 3 主题嵌套
- `app/src/main/kotlin/com/hepai/mobile/media/AudioWaveformLoader.kt`：真实音频波形解码
- `app/src/main/kotlin/com/hepai/mobile/media/VideoFrameStripLoader.kt` / `VideoMetadataLoader.kt` / `BitmapRotation.kt`：缩略图、元数据、旋转
- `app/src/main/kotlin/com/hepai/mobile/engine/`：`AlignmentEngine`、`PoseExtractor`、`NativeAligner`、`PoseSequenceData`、`ModelAlignmentResult`、`ModelTiming`
- `app/src/main/cpp/core/mapping.cpp` / `timing.cpp`：桌面平滑与映射代码（未改逻辑）
- `app/src/main/cpp/third_party/highs/`：HiGHS 1.12.0 头文件、每 ABI 生成头文件、静态库和 MIT 许可
- `app/src/main/kotlin/com/hepai/mobile/ui/import/ImportSheet.kt`：选片抽屉（Lumo Card / Button / IconButton / Progress）
- `app/src/main/kotlin/com/hepai/mobile/ui/home/HomeScreen.kt`：首页（Lumo Button / Card）
- `app/src/main/cpp/`：核心切片、JNI、CMake、来源与许可
- `app/src/main/assets/models/pose_landmarker_full.task`：9MB 模型
- `app/src/androidTest/`：引擎 / 波形测试和 3 秒夹具
- `app/src/test/`：单元测试
- `gradle.properties`：configuration cache 暂时关闭
- 桌面参考：`hepai/docs/合拍使用说明书.md` 第 3–5 节；`hepai/desktop/src/features/project/` 下 `Timeline.tsx`、`Workspace.tsx`、`alignment-target.ts`、`timeline-layout.ts`、`audio-selection.ts`

# hepai-mobile 交接（新会话入口）

更新时间：2027-01-01。新会话先读本文件，再读 [README.md](../README.md)、[docs/environment.md](environment.md) 和 [docs/lumo-ui.md](lumo-ui.md)。

> 2027-01-01 真机修复：Xiaomi 17（Android 17 / API 37）上顺序解码校验发现练习轨末尾少一个采样点（51.007s 选区的最后一个目标在 51.000s），触发整轨 FrameExtractor 回退，51s 视频长时间停在进度页。现在末尾 250ms 内的尾部缺口直接截短（至少保留 5 帧）并发日志，只有更大缺口或真实异常才回退。真机复测顺序解码成功。
>
> 最新状态：已接入真实编码导出、线性对齐、姿态缓存与顺序解码、对齐结果撤销、本地草稿保存与切后台自动保存、项目删除。Photo Picker URI 在选片和保存时会申请持久化读取权限；当前保留一个最近草稿。以下 2026-12-27 的段落保留当时的实现背景，部分“下一步”已经完成。

## 一句话现状

合拍 Android 已打通**首页 → 系统选片 → 对齐工作台 → 模型对齐任务 → 效果对比 → 保存作品（演示）→ 再练一次**的完整原型流程：对齐页有可缩放、可横向滑动的时间线、固定刻度定位、独立视频区间、真实音频辅助轴、可拖动小窗预览和共享播放头；`AlignmentEngine` 已接到「开始对齐」，带参数、进度、取消和结果；效果对比页用模型时间映射实时变速预览原片，并补齐配乐、并排对比、详情、导出演示、完成页分享和再练一次。页面已接入 Lumo UI 的组件与主题（保留 Hepai 品牌色）。**真实编码导出 / 混音、分享、项目持久化**和“把映射回写到工作台时间线”还没做。


## 2026-12-27 深夜：原型第 5–7 页（结果 / 导出 / 再练一次）

- 用户要求实现浏览器原型第 5、6、7 页及相关功能。原型对应：5「效果对比」、6「保存作品（导出规格 + 进度）」、7「再练一次（完成页）」。
- 导航：`AppScreen` 增加 `Result / Export / Done`。模型对齐完成或从工作台「查看」都不会再弹旧的结果抽屉，而是进入结果页；效果页的「详情」抽屉复用 `ModelAlignmentResultContent`。
- 结果页（`ui/result/ResultScreen.kt`）：
  - 复用 `AlignPreview`，增加 `compare`（并排）和 `onHoldStart / onHoldEnd`（长按原片），标签可传「原片 / 对齐后」。
  - 两个 ExoPlayer 都关掉自动 audio focus 管理（`handleAudioFocus=false`）并手动音量；否则两路请求音频焦点会互相暂停，页面时间线会卡在 0。
  - 新增 `AlignmentPreviewMap`：模型毫秒时间映射 → 原片播放器变速曲线；参考播放器是母钟，原片播放器按映射变速并在偏差 >140ms 时纠正。可切原片（1×）、对齐后（映射）、并排、长按看原片。
  - 配乐抽屉可切示范原声 / 我的原声 / 静音 + 音量 + 试听；打开抽屉会暂停，试听复用结果播放器。详情、导出规格、配乐都用 Material 3 底部抽屉。
  - 底部工具为「对比 / 配乐 / 调整 / 详情 / 保存」；调整或返回回到工作台并保留结果。结果失效时自动退回工作台。
- 导出（`ui/export/ExportScreen.kt`，演示）：规格抽屉（缩略图、时长、画幅、720p/1080p/4K、当前配乐、演示说明）→ 全屏阶段进度（合成视频 / 混合音轨 / 保存到相册）→ 完成。ViewModel 管进度和阶段，旋转不丢；取消 / 系统返回均先确认，确认后回结果页。**没有 Media3 Transformer 编码、没有写 MediaStore**。
- 完成页（`ui/export/DoneScreen.kt`）：封面、已保存到相册（标注模拟导出）、首页 / 分享 / 再练一次；分享抽屉选择任意项只提示“已演示分享流程”，不发 Intent。
- 再练一次：`ImportSheetMode` 增加 `Again`；选片抽屉预填示范、标题「再练一次」、说明沿用示范与设置。确认后通过 `repeatedPracticeRanges` 保留示范区间（示范未换时）、重置我的视频区间 / 偏移 / 结果 / 导出，保留对齐设置、配乐选择和导出规格；选片抽屉取消不会改完成页。
- 保持文档诚实：结果页的「对齐后」是实时变速预览（不是编码成片）；导出和分享仍是原型演示。完成页标题沿用原型「已保存到相册」，同时在下方明确写「演示流程不会真的写入相册」。
- 验证：`testDebugUnitTest` 33 个通过（新增 `AlignmentPreviewMapTest` 4 个、`AlignRangesTest` 的再练一次规则 3 个）；`lintDebug` 通过。模拟器用 Photo Picker 推入 3 秒引擎夹具实测：选片 → 对齐 3 秒 → 自动进结果页 → 原片 / 对齐后、并排、配乐试听、详情、保存规格、导出进度、完成页分享抽屉、再练一次预填示范；“再练一次”后确认进入工作台。结果页自动播放、暂停/继续和进度均正常。
- 最新本地截图：`artifacts/result-flow-03-result.png`（结果页）、`result-flow-08-music.png`（配乐抽屉）、`result-flow-10-export-sheet.png`（导出规格）、`result-flow-11-export-progress.png`（导出进度）、`result-flow-12-done.png`（完成页）、`result-flow-19-share-sheet.png`（分享抽屉）、`result-flow-13-again-sheet.png`（再练一次）。
- ABI 拆分：`app/build.gradle.kts` 增加 `splits.abi`（arm64-v8a / armeabi-v7a / x86_64，`isUniversalApk=false`），移除 `defaultConfig.ndk.abiFilters`（AGP 不允许两处同时设置）。产物在 `app/build/outputs/apk/debug/`：`app-arm64-v8a-debug.apk` 79MB、`app-armeabi-v7a-debug.apk` 73MB、`app-x86_64-debug.apk` 83MB；模拟器已安装 arm64-v8a 版本并验证首页。dex 46MB、模型 8MB、原生库按 ABI 21.5/15.5/25.9MB 的基本体积结构不变；后续压缩空间主要在 R8。


## 2026-12-27 晚：按 `artifacts/Hepai.html` 对齐视觉（最新一轮）

- 用户要求 app 前端参考 `artifacts/Hepai.html`（桌面原型 `../hepai/artifacts/prototypes/mobile-interaction/index.html` 的本地快照）调整；这一轮以**视觉对齐**为主，没有引入新功能。
- 首页恢复设计稿的舞蹈主视觉、大标题「跟上每一拍」、荧光绿「开始合拍」、「体验示例」、最近练习；「本机处理」改成盾牌图标胶囊；「最近练习」空态改成缩略图 + 文案 + 「新建」胶囊的裸列表行，不再用大卡片。
- 全局颜色向设计稿收敛：背景 `#0B0C0F`、面板 `#15161A`、卡片/surface `#1A1B20`、荧光绿 `#CEFA56`、弱文字 `#A5A6AE`；Lumo `DarkColors` 与 Material 3 配色同步。
- 弹层标题右侧关闭按钮改成设计稿的 32dp 圆形浅底 + 18dp 图标；选片卡片圆角 17dp、缩略图 65×76dp、空位虚线边框；底部主操作禁用态改为设计稿的 38% 荧光绿；导入下一步按钮带右箭头。
- 视频轨：区间标题改成白色 13sp + 角色色圆点，选区把手改为设计稿的彩色宽把手（中间深色细条）；预览视频画面继续显示「我的视频」/「示范」标签，音频辅助 sheet 的两条波形标题不带圆点。
- 对齐设置两个模式采用设计稿描述：「减少突然变速，让动作更连贯」「更严格地贴合示范的动作时机」；「高级」改为「高级设置」。
- 第二轮按用户反馈精简：对齐设置折叠态只保留两张模式卡、「高级设置」和底部操作；移出分析区间、复用说明、高级摘要和所有辅助小字；镜像方向 / 采样率改成设计稿的透明选项按钮（未选深灰底、选中荧光绿边和文字）；底部「恢复默认」加重置图标。
- 速度范围改成单滑块 ±N%：范围 ±5%–±50%（步进 5%），滑块 10 → `90% – 110%`，默认 20 → `80% – 120%`；速度变化上限 Slider 保留。用户确认按原型的 ± 映射，不采用只放慢的 90%–100% 版本。
- 对齐设置和音频辅助的间距按原型收紧：标题 / 关闭按钮居中、模式卡间距 12、模式卡到高级设置 12、内容到操作区 18；弹层操作区左右 20、工作台底栏保留原型 18；选项胶囊 14sp、48dp 命中区。
- 音频辅助 sheet 再次按原型对齐：波形标题 15sp 粗体、波形轨道 12dp 间距、`0.00 s` / `20.00 秒` 格式、±0.05s 胶囊样式、重置图标、14sp 说明文字；去掉音频 sheet 的播放头线。
- 修复音频拖动时两段波形一起缩放：音频 sheet 改用**示范片段时长**作为固定时间轴，练习波形只按 offset 平移并在边缘裁切；`audioAxisPlacement` + `audioSheetTimeline` 有单元测试覆盖。
- 所有 Lumo Slider 的默认滑块改为白色、活动滑轨荧光绿、非活动滑轨浅灰，贴近原型 range input。
- 最新本地截图：`artifacts/design-final-home.png`、`design-final-import.png`、`design-final-align.png`、`design-final-settings.png`、`design-final-audio.png`、`design-final-progress.png`、`design-final-result.png`、`design-final-settings-expanded.png`、`design-final-audio-dragged.png`；200% 字号首页为 `design-final-home-font200.png`（`artifacts/` 不提交）。
- 与本文后面旧描述冲突时，以本节和代码为准，特别是：首页 Hero 重新保留、预览会显示「我的视频/示范」标签、选片与工作台的显示名称为「示范视频/我的视频」「自然流畅/紧跟示范」。

## 项目信息

- 根目录：`/Users/lishengxie/video-align/hepai-mobile`
- 包名 / namespace：`com.hepai.mobile`
- 应用名：合拍
- 桌面参考 / 旧工程：`/Users/lishengxie/video-align/hepai`（C++ core、桌面端、原型素材；不要修改旧 MotionCoach 源码）
- 产品原型：`/Users/lishengxie/video-align/hepai/artifacts/prototypes/mobile-interaction/index.html`
- 本地设计稿快照：`/Users/lishengxie/video-align/hepai-mobile/artifacts/Hepai.html`（不提交）
- 当前 Git 状态：`main` 上已有初始工程、Media3 预览、动作区间面板、「MediaPipe + C++ 核心」最小引擎（`56b063d`）、上一轮对齐工作台 / 模型对齐（`d814f47`）；本轮 Lumo UI、可滑动时间线和 HiGHS 流畅对齐在最新提交中，最新 commit 以 `git log` 为准。
- 测试素材：模拟器相册里有 20 秒测试视频（ID 23/24 等），另有临时推入的 `engine-reference.mp4` / `engine-practice.mp4`（3 秒，androidTest 夹具）；这些都**没有打进 APK**。

## 已完成

### 1. 工程、首页与系统选片

- 单模块 `:app`，Kotlin + Jetpack Compose + Material 3。
- 首页：以 `Hepai.html` 设计稿为准，保留舞蹈主视觉、主按钮、体验示例、最近练习空态行和「继续上次对齐」入口；有草稿时新建先确认。（2026-12-27 晚设计稿对齐覆盖了此前“移除 Hero”的结论。）
- 选片抽屉：Material3 `ModalBottomSheet`，两个槽位（参考 / 跟跳原片）调用 `ActivityResultContracts.PickVisualMedia()` 的 `VideoOnly`，不申请相册存储权限，系统 Photo Picker 不可用时回退文档选择器。抽屉放在 `HepaiApp` 根层（新建 / 更换素材共用），编辑 `importDraft` 副本；取消 / 返回不提交。素材卡片、关闭按钮、下一步主按钮已换成 Lumo 组件。
- `media/VideoMetadataLoader.kt`：读显示名、时长、宽高、旋转和首帧缩略图（API 29+ 优先 `ContentResolver.loadThumbnail`）；读不到时长或宽高直接失败。
- Photo Picker 返回的 URI 在选片和保存时会调用 `takePersistableUriPermission`，草稿通过应用私有文件 `saved-project.json` 恢复；素材目前仍引用原 URI，不复制进应用存储。

### 2. UI 基础：Lumo UI

- 使用 [nomanr/lumo-ui](https://github.com/nomanr/lumo-ui) 的 Gradle 插件 `com.nomanr.plugin.lumo` **1.2.5** 生成组件源码；Lumo UI 不是运行时依赖。
- 配置在根目录 `lumo.properties`：`ThemeName=HepaiLumoTheme`、`ComponentsDir=app/src/main/kotlin/com/hepai/mobile/ui/lumo`、`PackageName=com.hepai.mobile.ui.lumo`、`KotlinMultiplatform=false`。
- 已生成：Theme / Color / Typography、Button、Surface、Text、Card、Chip、Slider、ProgressIndicators、IconButton 及 foundation 文件。运行时 `com.nomanr:composables` 1.1.0 提供 Slider 滑块实现；`material-ripple` 由 Compose BOM 管理。
- 主题 `HepaiLumoTheme` 使用 Hepai 暗色令牌（背景 `#0B0C0F`、surface/卡片 `#1A1B20`、面板 `#15161A`、primary `#CEFA56`、onPrimary `#0B1008`）。`HepaiTheme` 把 Lumo 主题放外层、Material 3 主题放内层。
- 生成后手动调整：`Theme.kt` 移除全局 `LocalTextStyle` 覆盖（否则 Lumo 的 16sp/24sp body 样式会影响尚未迁移的 Material 3 文案），修正深色下文字选择手柄颜色；`Color.kt` 的 `DarkColors` 换成品牌色。
- 已用 Lumo 的位置：`HepaiPrimaryButton`、对齐页返回（IconButton）/ 换素材（Ghost 文本按钮包装）、底部对齐选项（outlined Button）/ 开始对齐、参数选项 Chip、时间线缩放 Slider、对齐进度条和加载转圈、选片素材卡片、结果映射曲线卡片、弹层关闭按钮。Lumo Button 最小高度和 IconButton 命中尺寸已统一到 48dp；弹层选项 Chip 由公共 `HepaiOptionPill` 包装并加高到 48dp。
- 弹层仍使用 Material 3 `ModalBottomSheet`，自定义顶栏、播放按钮和大段文案保留原实现，尚未全部迁移。完整说明、生成命令和许可文件见 [docs/lumo-ui.md](lumo-ui.md) 与 `docs/licenses/`。

### 3. 对齐工作台（Lumo + 可滑动时间线）

文件拆分：

- `ui/align/AlignScreen.kt`：页面状态、共享播放、时间线几何、播放器、设置抽屉、模型对齐 CTA、缩放 / 自动跟随。
- `ui/align/AlignPreview.kt`：主画面 + 可拖动小窗、点击交换显示顺序、预览播放 / 换位手势。
- `ui/align/AlignTimeline.kt`：两段视频轨、独立区间把手、固定刻度条、Lumo 缩放 Slider。
- `ui/align/AlignAudioAxis.kt`：音频轴、图例、波形、原片音频拖动。
- `ui/align/AlignModelSheets.kt`：对齐参数抽屉、进度 / 失败抽屉、取消确认与阶段列表。
- `ui/align/AlignResultContent.kt`：结果摘要、警告、映射曲线、技术详情。
- `ui/align/AudioAlignment.kt`：音频偏移吸附 / 边界 / 重叠窗口 / 共同时间线几何。
- `ui/align/AlignRanges.kt`：独立选区模型与最短选区约束（0.5 秒）。

当前行为：

- **预览**：
  - 跟跳原片是主画面；参考视频以 92×164dp 上限、按素材比例缩放的圆角小窗浮在主画面上方，默认右上角。
  - 拖动小窗可在预览区域内移动；点击小窗（或其右上角的双向箭头提示）交换两个视频的显示顺序；显示顺序只影响画面，不改变参考 / 原片的音频和引擎角色。
  - 预览主画面和小窗显示「我的视频」/「示范」标签；原片有声、参考静音。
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
  - 头部：共享播放键、预览进度、重置、收起 / 展开；标题为「轨道与预览」。
  - 中部：Lumo 缩放 Slider、固定刻度条、两条视频轨、音频轴、提示；最大高度 360dp，纵向可滚动。轨道 / 波形已加高到 48dp 触控目标，常规 20 秒素材的内容可能需要在抽屉内纵向滚动。
  - 底部始终显示「对齐选项」（Lumo outlined）和主按钮，收起时仍可见；页面默认展开。已有结果时主按钮为「重新对齐」。
  - 重置按钮会先确认，再重置两段选区和音频偏移，不改变对齐参数；音频轴里的「复位」只重置音频偏移。−/+ 按钮按 50ms 调整偏移。
  - 结果状态条在操作区上方：`上次结果已生成 · 查看` 或 `设置已修改，需要重新对齐`。改区间 / 素材 / 采样率 / 镜像 / 时序参数会令结果失效；改音频偏移不会。
  - 小窗右上角的交换图标变成 48dp 可点击按钮；播放键、刻度尺、把手、轨道拖拽区和 Dock 文本操作均有 48dp 命中区，并有读屏自定义动作。
- **播放**：共享播放 / 暂停；生命周期 `ON_STOP` 时暂停；离开页面释放两路播放器。

### 4. 模型对齐

- `engine/ModelAlignmentResult.kt`：结果数据模型（含原始 / 有效 mapping、timing 模式 / 策略 / 统计）和 JSON 解析；`engine/ModelTiming.kt`：timing 模式 / 策略数据类、校验和 JNI 平滑包装；`HepaiViewModel` 持有 `ModelAlignmentState`（`Idle / Running / Completed / Failed`）、任务 Job、运行 token、主线程 Handler 和原始模型结果缓存。
- 交互链路：
  - 参数抽屉：对齐模式 `自然流畅 / 紧跟示范` 常显；采样率 5/10/15 fps、镜像方向 自动 / 同侧 / 镜像 收在默认折叠的「高级设置」区域，均用自绘透明选项按钮，选中项带荧光绿描边和文字。默认 10fps / 自动。
  - 自然流畅下显示速度范围（单滑块 ±N%，±5%–±50%，默认 20 → 80%–120%；滑块 10 → 90%–110%）和速度变化上限（Lumo Slider，0.1–2.0/s，默认 0.5/s）；紧跟示范不显示速度滑块。速度策略随底部「恢复默认」一起恢复。
  - 参数属于项目状态（`AlignmentSettings`，在 ViewModel 中）；标题、关闭、底部「恢复默认 / 完成」固定，不再重复底部关闭。参数抽屉不再重复显示分析区间、复用说明和辅助小字。
  - 开始对齐前暂停预览；更换素材 / 改区间 / 改 fps 或镜像时清空原始结果缓存和可见结果；只改时序模式 / 速度策略时保留姿态缓存。
  - 进度抽屉：按「提取动作 → 计算动作映射 → 应用时序参数」展示阶段，百分比单调递增（Lumo LinearProgressIndicator）。取消、返回键、遮罩统一走确认；确认取消后保留仍可复用的姿态缓存和上一份结果，并给「已取消对齐」Snackbar。失败状态提供「重试 / 返回调整」。
  - 结果详情抽屉：顶部给出「已生成动作时间映射」说明；摘要卡先给模式、变速范围、平均速度、动作识别率；警告 / fallback 在摘要与曲线之间；映射曲线带横纵轴、原始（虚线）/ 平滑（亮线）图例和读屏描述；技术详情（镜像、代价、耗时、区间、速度策略、受限段等）默认折叠。
  - 关闭结果后仍保留上次结果，可从工作台「查看」再次打开；输入变化后作废并显示「需要重新对齐」。旋转时结果保留。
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

- JUnit 4.13.2，`app/src/test/kotlin/` 共 **26** 个纯逻辑测试：
  - `AlignRangesTest`（5）：整段初始化、边界夹取、0.5 秒最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4）：时间格式化、负数夹取、秒数格式、粗粒度时长。
  - `AudioAlignmentTest`（6）：偏移吸附 / 区间边界 / 音频重叠、共同时间线视口 / 预览重叠窗口，以及音频 sheet 拖动时两段波形保持固定比例。
  - `ModelTimingTest`（2）：速度策略校验、精确模式从已有结果恢复原始映射。
  - `AlignmentSettingsTest`（3）：默认参数、仅 fps / 镜像需要重提取、非法参数拒绝。
  - `ImportDraftTest`（3）：就绪状态、空 / 读取中不能提交、换素材判定。
  - `AlignmentResultStateTest`（3）：结果保留 / 失效、无效输入不误报、新结果清除失效标记。
- instrumented 测试共 **4** 个，在 `Medium_Phone_API_37.0` 上通过：
  - `EnginePipelineTest`（3）：3 秒夹具端到端姿态 + 核心、桌面姿态序列核心一致性、HiGHS 平滑映射与桌面 golden 一致性。
  - `AudioWaveformLoaderTest`（1）：真实波形解码 / 归一化。
- `./gradlew :app:lintDebug`：最终通过（只有非阻断 warning；Lumo 生成文件也一起过了 lint）。
- `./gradlew :app:assembleDebug`：按 ABI 生成 3 个 debug APK（arm64-v8a 约 79MB / armeabi-v7a 约 73MB / x86_64 约 83MB），Kotlin 编译无 warning。
- 最终 HiGHS / smooth 构建后，`testDebugUnitTest`、`assembleDebug`、`connectedDebugAndroidTest`、`lintDebug` 全部通过。
- 2026-12-27 改造后已复跑 `:app:testDebugUnitTest`、`:app:assembleDebug`、`:app:lintDebug`、`:app:connectedDebugAndroidTest`，全部通过。
- 在模拟器上手工验证过：
  - 2026-12-27 改造后的新建 / 继续上次、新建确认、更换素材关闭取消、结果关闭 / 再次查看、改区间后结果失效、重置确认、取消确认 / 返回确认后继续、Snackbar；
  - 200% 字体下首页、选片、工作台（顶栏提示按设计省略；轨道时间行会自动换行）；
  - 选片 → 对齐；
  - 小窗点击交换、拖动小窗；
  - 视频轨 / 参考音频轨横向滑动，ruler 同步；视频轨滑动不改播放头；
  - 点击 / 拖动固定刻度定位，预览实时更新；
  - 缩放 Slider 1.0×–4.0×，缩放后播放头仍在可视区；
  - 播放时横向跟随播放头；
  - 拖动原片音频（含 4× 缩放）使原片视频 / 音频一起移动、选区把手不被改写；
  - 拖动选区把手；
  - 打开参数抽屉、透明参数选项、进度 / 取消、结果抽屉；3 秒和 20 秒夹具都完整跑完；
  - 默认流畅优先，速度范围 / 变化上限可调，恢复默认；精确 / 流畅切换；
  - 结果中显示平均 / 局部速度、最大偏移、受限段、fallback，并叠加原始 / 平滑曲线；
  - 只改模式或速度参数后再次开始，复用原始模型结果，仅重算 timing（3 秒夹具约几秒内出结果，不重跑姿态提取）；
  - `logcat` 未见 FATAL。
- `connectedDebugAndroidTest` 会卸载 debug / test APK；每次跑完需要重装 debug 包。模拟器 AVD 仍在。

## 已验证

- `./gradlew :app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug`、`:app:connectedDebugAndroidTest` 全部通过（当前 33 个单元测试、4 个 instrumented 测试；2026-12-27 深夜新增结果映射与再练一次规则后已复跑 `testDebugUnitTest`、`assembleDebug`、`lintDebug`）。
- 模拟器手工测试覆盖见上一节。没有做 UI 自动化，也没有真机验证；横屏布局仍然很挤，未专门优化。

当前本地截图（`artifacts/` 在 `.gitignore` 里，不提交）：

- `artifacts/app-redesign-home-continue.png`：有草稿时的首页（继续上次对齐卡）
- `artifacts/app-redesign-import.png`：全局选片抽屉 / 就绪状态
- `artifacts/app-redesign-replace-warning.png`：更换素材时“换了素材会重置区间与结果”的提示
- `artifacts/app-redesign-params.png`：对齐选项（高级折叠）
- `artifacts/app-redesign-progress.png`：三步进度与取消
- `artifacts/app-redesign-result.png`：摘要优先的结果抽屉
- `artifacts/app-redesign-result-technical.png`：展开后的技术详情
- `artifacts/app-redesign-result-invalidated.png`：改区间后结果失效提示
- `artifacts/app-redesign-home-font200.png`：200% 字体下的首页

以下为 2026-12-26 Lumo 轮次的历史截图：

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
- **最新 UI 改造要求（2026-12-27 晚）**：以 `artifacts/Hepai.html` 设计稿为准调整前端视觉；保留 Lumo 暗色组件和现有主结构，不引入底部导航 / 线性向导；弹层仍用 Material 3 `ModalBottomSheet`，统一标题、圆形关闭、底部固定操作和 48dp 触控目标。
- **第 5–7 页（2026-12-27 深夜）**：效果对比页的「对齐后」用模型映射实时变速预览；结果「详情」抽屉顶部仍以「已生成动作时间映射」说明，但工作台时间线和编码成片都还没有应用这份映射。导出和分享按原型做演示，界面必须明确标注，不要假装已经写入相册或发送。
- **最新时间线要求**：轨道不再只做整屏缩放，而是支持横向滑动和 1–4× 缩放；当前视频轨 / 参考音频轨负责横滑，固定刻度尺负责点击/拖动定位并更新预览。原片音频轴仍负责整条拖动偏移。若用户进一步要求“拖动视频轨本身也要更新预览”，需要重新设计手势，不能简单把 seek 加回背景。
- **预览要求**：只保留一个悬浮在主画面上的小窗；点击小窗交换两个视频的展示顺序；小窗可拖动；按设计稿显示「我的视频」/「示范」标签（不再使用「原片/参考」文案）。之前「全屏半透明 35–50%、叠加 / 画中画切换」的要求已被覆盖，不要再加回。
- **选区要求**：参考 / 原片各自独立起止点；音频轴只改变原片的共同时间偏移，不自动改选区；不要再做旧的「取起点 / 取终点」。
- 音频产品边界：参考音频固定；原片音频整体偏移；0.05s 步进、接近 0 吸附；不拉伸 / 变速；只辅助选择视频区间。自动对齐只用视频动作，不用音频做模型对齐。
- 模型对齐入口：默认 10 fps、自动镜像；可改 5/10/15、同侧/自动/镜像；流畅优先（HiGHS）已接入计算 + 结果层和效果对比页实时变速预览。工作台时间线回写与真实编码导出还没做。
- **流畅对齐确认（本轮）**：默认模式为流畅优先；速度范围、速度变化上限开放可调；工作台的预览仍按原片与音频偏移播放，效果对比页才使用模型映射实时变速。不要把效果对比页说成已经生成编码成片。
- 交付习惯：涉及长期任务时先有最小可验证链路，再扩 UI；新增环境 / 系统级变动前先确认；文档、测试和提交保持同步。

## 下一步建议

1. **真实导出与分享**：把 `ExportScreen` 的演示进度换成 Media3 Transformer 编码（映射变速 + 配乐选择 + 清晰度），写入 MediaStore 并用 FileProvider / 系统分享；完成页去掉“模拟导出”标注。
2. **工作台时间线回写**：把效果对比页的映射变速能力接到工作台预览，而不只作用于结果页。
3. **真机与引擎一致性**：在真机上测 1080p / 4K、长时间素材；继续评估 MediaPipe 颜色 / 版本差异；确认是否需要统一解码路径。
4. **项目状态与持久化**：当前支持单个草稿的本地保存、恢复、退出提示和切后台自动保存；后续可补多项目列表，以及把素材复制进应用存储。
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
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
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
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignModelSheets.kt`：参数 / 进度 / 失败抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/align/AlignResultContent.kt`：结果抽屉内容、曲线、技术详情
- `app/src/main/kotlin/com/hepai/mobile/AlignmentSettings.kt` / `AlignmentResultState.kt`：项目参数与结果保留 / 失效状态
- `app/src/main/kotlin/com/hepai/mobile/ui/components/HepaiSheetComponents.kt` / `HepaiDialogs.kt` / `HepaiTextButton.kt`：公共弹层、提示、选项、按钮与确认对话框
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

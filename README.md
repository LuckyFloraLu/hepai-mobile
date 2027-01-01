# hepai-mobile

合拍 Android 移动端使用 MediaPipe 和 JNI C++ 核心在本机对齐动作。选好两段视频后，时长不同会直接打开双轨时间轴，时长相同则先进入合拍效果页。支持公共选区和两轨分别选段。时长不同时，先将原片选段匀速缩放到示范选段的时长，再由模型匹配动作。预览和 MP4 导出使用同一份整片时间映射。

- 产品原型：`../hepai/artifacts/prototypes/mobile-interaction/index.html`
- 包名：`com.hepai.mobile`
- 应用名：合拍
- 新会话交接：见 [docs/handoff.md](docs/handoff.md)

## 当前已实现

### 首页与选片

- 首页沿用浏览器原型的舞蹈主视觉，包含「开始合拍」「体验示例」和真实草稿入口。示例使用原型自带的两段视频及其音轨，进入合拍效果页。
- 新建与更换素材共用根层的全局选片抽屉：从首页打开是新建，从工作台打开是更换素材。抽屉只编辑副本，取消 / 返回不会改动当前项目；两段素材都在时才提交。选齐后可交换两段素材，同一会话内的新项目可沿用上次示范。
- 首页有草稿时点「新建」会先确认；确认后清空草稿、区间、偏移和对齐参数，再打开空白抽屉。返回首页不会丢草稿，继续入口会恢复素材、区间、偏移、对齐参数、对齐结果和撤销对齐快照。
- 草稿需要时写入应用私有目录 `saved-project.json`，重启后可在首页「最近练习」继续。首页项目行、对齐页和结果页顶部都提供删除入口；确认后清除当前项目与本地草稿，原视频和已导出的视频不会被删除。离开项目、回首页以及使用返回键退出应用时，未保存的修改会先弹出「取消 / 暂不保存 / 保存」提示；已保存的草稿不会再次提示。直接按 Home 或从最近任务离开时无法弹窗，会在后台自动保存（用户明确选过「暂不保存」的本次离开除外）。当前只保留最近一个草稿，不维护多项目列表。
- 两个槽位：**示范视频**和**我的视频**，分别调用系统 Photo Picker（`ActivityResultContracts.PickVisualMedia`，只允许视频）；设备没有系统 Photo Picker 时自动回退到系统文档选择器。
- 选中后在后台读取视频元数据：显示名、时长、分辨率、旋转和首帧缩略图；读不到时长或画面尺寸的视频不会被接受。
- 就绪状态行会说明还差哪一段；读取失败会保留旧素材，在对应卡片下方给出错误和「重新选择」。更换素材时，如果选了不同视频，提交前会提示区间 / 偏移 / 结果将重置。

### UI 基础：Lumo UI

- 已接入 [nomanr/lumo-ui](https://github.com/nomanr/lumo-ui) **1.2.5** 的 Gradle 插件。Lumo UI 是代码生成式组件库，不是运行时依赖：主题、按钮、卡片、Chip、Slider、进度指示等源码生成在 `ui/lumo/` 下，工程可以按需要直接修改。
- 主题 `HepaiLumoTheme` 使用 Hepai 的品牌色（深色背景、荧光绿 primary），外层同时保留 Material 3 主题；配色集中在 `ui/lumo/Color.kt` 和 `ui/theme/Theme.kt`。
- 已使用 Lumo 的位置：次级文本按钮、返回 / 关闭图标按钮、时间线缩放 / 速度 / 进度滑块与音频偏移滑块、进度条与加载转圈、选片素材卡片、对齐结果映射曲线卡片。参数选项胶囊（`HepaiOptionPill`）按设计稿改成自绘的透明单选按钮；Lumo Slider 的默认滑块改为白色、活动滑轨为荧光绿、非活动滑轨为浅灰。
- 运行时依赖 `com.nomanr:composables` 1.1.0 提供 Slider 的滑块实现；Lumo 的主题移除全局 `LocalTextStyle` 覆盖，避免影响尚未迁移的 Material 3 文案。
- 完整说明、重新生成命令和许可信息见 [docs/lumo-ui.md](docs/lumo-ui.md)；当前弹层仍使用 Material 3 `ModalBottomSheet`，尚未全面替换成 Lumo 弹层。

### 对齐工作台

- **预览**：两路 ExoPlayer，「我的视频」作为主画面，「示范视频」以可拖动小窗浮在主画面上方。
  - 单击小窗或右上角按钮可交换画面。拖动小窗调整位置，拖左下角或双指缩放，双击恢复默认位置和大小。小窗默认宽度为预览的 28%，尺寸受预览边界和素材宽高比约束。
  - 主画面和悬浮小窗分别显示「我的视频」「示范」标签；预览默认静音。打开声音后播放原片原声，移轨时可选中示范轨试听示范原声。
  - 两路播放器都使用 `TextureView`，以便小窗、主画面和点击层按 Z 轴正确叠放。
  - 点击主画面任意非小窗区域播放 / 暂停；顶部栏和小窗都有无障碍描述。
- 拖动白色播放头或点按刻度定位。选区模式下滑动视频轨浏览，移轨模式下拖动示范或原片改变相对位置。双指捏合或点按加减号缩放，点倍率适配选区，点刻度左侧图标显示全部素材。
- 合拍效果页与对齐页共用示范和原片的起点，包括负时间。切页、返回和完成公共选区对齐都会保留双轨位置，独立配乐位置单独保存。公共选区需要至少 0.5 秒重叠。也可点「分开选」，直接选择各自的片段。
- 预览右下角可切换静音。时间线上方有播放、撤销和重做按钮。
- 等长素材默认的「选区」模式下，两条轨道共用一对选区手柄，也可以在播放头处点「设起点」「设终点」。只有靠近选区边缘才会改选区；拖动选区带中间或轨道空白都只定位。选区限制在两条轨道的重叠部分。
- 每条视频轨下方显示素材的真实音频波形，点「波形」可以放大查看。移轨时，波形跟随所属视频，支持 50 毫秒微调。
- 可以多次对齐：每次对齐只替换当前映射中选定原片区间的对应关系，未选中区间和旧段中未覆盖的映射都保留；新选区与旧段重叠时，重叠部分由新结果覆盖。它不是在已生成的变速画面上再次变速。修改草稿、取消任务或返回预览均保留已提交的替换。

### 不等长片段对齐

[查看界面设计稿](prototype/linear-alignment.html)

1. 按素材元数据中的毫秒时长判断。导入、更换或「再练一次」时，两段时长不同会自动进入「分开选」，默认选择两段完整视频。点播放即可按示范时长预览一次，点「线性循环」可循环对照。每段至少 0.5 秒。
2. 可拖动各轨手柄，也可点轨道名后使用「设起点」「设终点」。例如原片 12 秒、示范 8 秒，基础速度为 1.50×。首次模型对齐前，不等长素材每次改选都会从源文件重新计算线性映射，选区外恢复原速。点「查看」可对比原片并直接导出。切回公共「选区」会停用自动拉伸。继续草稿保留手动选择。
3. 点「智能对齐」会自动完成线性对齐和动作匹配，可以跳过预览。自然流畅模式的速度范围相对基础速度计算，上例默认 80%–120% 对应 1.20×–1.80×。在「详情」中可查看对应倍率和实际变速范围。
4. 完成后，成片的起点不变，示范轨起点按选中片段在成片中的位置调整。跟随示范的音轨同步移动，独立调过位置的音轨保持原位。整片导出仍取画面与音频两者中较晚的结束点，配乐较长时可在「选段」中裁掉尾部黑场。

不等长选段共享示范时间上的采样点，原片按相同进度解码。MediaPipe 和 JNI 匹配使用示范时钟，匹配后把原片时间换回源文件坐标并固定两个端点。只在最终导出时编码视频。取消或识别失败不会提交中间结果。

### 模型对齐

- `AlignmentEngine` 已经从测试链路接到界面上：
  - 参数：采样率 `5 / 10 / 15 fps`、镜像方向 `自动 / 同侧 / 镜像` 收在默认折叠的「高级设置」区域；对齐模式 `自然流畅 / 紧跟示范`（默认自然流畅，即 HiGHS 平滑 / 精确映射）常显并带勾选标记；默认 `10 fps`、`自动`。参数属于当前项目，随草稿一起保留。
  - 自然流畅的速度范围默认 `80% – 120%`；按设计稿用单滑块 ±N% 调节（范围 ±5%–±50%，滑块 10 → `90% – 110%`，滑块 20 → `80% – 120%`，默认 20）。速度变化上限默认 `0.5/s`，用 Lumo Slider 调节；紧跟示范不显示速度滑块。
  - 参数抽屉按设计稿精简：折叠态只保留两张模式卡、「高级设置」和底部「恢复默认 / 完成」；展开后只有镜像 / 采样率 / 速度控件，不再重复显示分析区间、复用说明、摘要和辅助小字。镜像方向、采样率用透明选项按钮；底部左操作带重置图标。点「完成」才提交设置，从工作台的「智能对齐」启动任务。
  - 点击「开始对齐」后暂停预览，在 `HepaiViewModel` 中启动可取消的任务；进度抽屉按「提取动作 → 计算动作映射 → 应用时序参数」展示阶段，取消、返回键和遮罩统一走确认；取消后给轻提示。
  - 完成后自动进入「合拍效果」页（原型第 5 页）；技术指标仍在「详情」抽屉里：顶部给出「已生成动作时间映射，可查看识别率和节奏变化」说明，摘要卡优先给出模式、变速范围、平均速度和动作识别率；警告 / fallback 在摘要与曲线之间；技术详情默认折叠。
  - 「参考 → 原片时间映射」曲线带横纵轴标签、原始 / 平滑线型图例和读屏描述；流畅结果保留最大偏移、受限段数量等原始数据在技术详情里。
- **引擎能力**：
  - C++ 数学核心：桌面 `hepai` 的 `types / pose / alignment / mapping / timing` 切片通过 NDK + CMake 编译；`NativeAligner.align` 输出原始 `mapping / cost / mirrored / quality / warnings`，`NativeAligner.smoothTiming` 用 HiGHS 1.12.0 计算 `smooth-v1` 平滑映射与速度统计。
  - JNI 平滑请求包含原始映射、素材时长、原片选区和速度策略；实现与桌面 `/timing` 相同的 `prepare_timing` / `alignment_map` 流程。3 个 ABI 都已编译 HiGHS 静态库；模拟器运行验证的是 `arm64-v8a`。
  - Media3 Analyzer 对选区顺序解码，只将网格命中的画面读回 CPU。沿用 FrameExtractor 的解码器选择顺序和色彩处理，保留原始 5 / 10 / 15 fps 网格和短边 1080 像素上限。选区末尾 250 ms 内的采样点如果早于最后可解码画面，会截短尾部并继续（至少保留 5 帧）；只有更大的缺口、停滞或解码失败才回退到 FrameExtractor 重跑整轨。
  - 每轨独立使用 MediaPipe Pose Full 的 VIDEO 模式，优先 GPU，失败时使用 CPU。姿态推理在独立单线程执行，缺失的人体记为 33 组空点。
  - 顺序解码或 GPU 推理失败时会自动切换兼容路径；进度会退回当前轨道起点并显示切换提示，不再停在 69%。
  - 每轨只在当前编辑会话中保留最近一次完整的姿态序列。素材、选区、采样率和完整采样时间表相同才会复用。改镜像只重算匹配和时序，改流畅度只重算时序。更换一轨或“再练一次”时可复用采样网格未变的另一轨。
  - Xiaomi 17（Android 17 / API 37，HyperOS 4.0）验证：51.007 秒练习轨的最后一个采样点 51.000 秒没有匹配画面，曾触发整轨回退并长时间停在进度页；改为截短 7 ms 尾部后，同一项目顺序解码完成（示范 8.8 秒 + 练习 9.5 秒 + 匹配 45 毫秒），不再显示兼容提示。
  - [真机测速和精度对照](docs/alignment-performance.md) 使用独立测试包，避免覆盖日常使用的合拍。OnePlus 8T 上 1080p 压力素材的首次对齐中位数从 167.98 秒降至 22.36 秒，仅改镜像从 167.43 秒降至 19 毫秒；基线和优化版各三轮的原始匹配结果和平滑时间轴逐字段一致。
  - 已知差异：Android 端姿态检测率与桌面端不一致（测试夹具 0.77 / 0.93 对桌面 0.57 / 0.90），但把桌面姿态序列直接喂给 Android JNI 核心时，mapping 与 cost 在误差内一致；问题定位在 MediaPipe / 帧颜色路径，而不是 C++ 核心或 JNI。


### 效果对比、导出与再练一次（原型第 5–7 页）

- 导入后可以预览原片与示范。完成首次对齐后可切换原片和对齐后、长按看原片，或打开最近一次对齐的详情。
- 合拍效果页默认进入「浏览」。滑动任意轨道浏览画面，拖白色播放头定位，双指缩放时间线。
- 点「移轨」或左侧轨道名，可以分别拖动示范、原片或成片、音频。点两侧按钮以 0.05 秒为单位微调，点中间的偏移值归零。示范画面仅用于对比，移动它不会改变原片、独立音轨或已完成的对齐映射。
- 三条轨道均可移到 0 秒左侧。点刻度左侧的「显示全部」可以查看负时间。虚线标出 0 秒，之前的内容仅供预览。例如视频偏移为 −2 秒时，从 0 秒导出会从视频第 2 秒开始。
- 「选段」下拖动绿色手柄设置导出范围，点中间的时长循环预览，点复位图标恢复整片导出。
- 「配乐」默认使用示范视频原声，可改为我的视频原声或静音。两种原声都是按 1 倍速播放的独立音轨，可在结果时间线上拖动；配乐面板还能设置「音频起点」和「对齐到结果」，并用「取当前」取值。
- 有声预览优先跟随音频播放进度。拖动时暂停配乐，恢复播放时再定位，静音切换复用已加载的同一音源。
- Media3 Transformer 按当前对齐映射、结果视频偏移和音频对齐导出所选范围，生成 H.264 MP4。可选择输出清晰度、音源和音量；视频偏移造成的黑场会按范围保留，所选音源从对应位置混入，静音时移除音轨。
- Android 10 起保存到相册的 Movies/Hepai，Android 9 通过系统文件选择器保存。编码或保存失败会返回预览并清理未完成的文件。
- 导出规格只读显示结果时间线上选中的起止点，也可一键恢复全片；导出只编码选中的结果区间。
- 完成后可以调用系统分享面板，也可点「再练一次」沿用示范和设置。
- 对齐完成后，效果页顶部提供「撤销对齐」，调整页时间线的撤销按钮也会先撤回最近一次模型对齐；撤销会恢复对齐前的时间映射、对齐结果、示范定位和跟随示范的音频设置，当前选区和对齐参数保留。
- 对齐结果的撤销快照随草稿保存，重新打开后仍可撤销；手动修改选区或参数不会丢掉这个撤销入口。

### 还没有做

- 多项目列表；把 Photo Picker 返回的素材复制进应用存储（当前通过持久化 URI 授权保存草稿）。
- 从本机导入自定义配乐文件。
- 真机性能与兼容性验证：MediaPipe 样本仍然较少，1080p / 4K 长视频需要真机测试；debug 已按 ABI 拆分，`arm64-v8a` 约 79MB（其余体积主要是 MediaPipe / HiGHS 原生库与 46MB 未压缩代码）。release 还未开启 R8，正式发行仍需压缩、签名或 App Bundle。
- 横屏 / 平板布局（当前只按手机竖屏设计）。
- Lumo 的 ModalBottomSheet / TopBar 等其余组件还没有全面替换，当前仍使用 Material 3 弹层与自定义顶栏。

## 测试与验证

- `./gradlew :app:testDebugUnitTest`：运行纯逻辑测试。
  - `AlignRangesTest`（5）：整段初始化、边界夹取、最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（5）：时间格式化、负数夹取、秒数格式、粗粒度时长。
  - `AudioAlignmentTest`（6）：偏移吸附 / 区间边界 / 音频重叠、共同时间线视口，以及音频 sheet 拖动时波形保持固定比例。
  - `ModelTimingTest`（2）：流畅速度策略校验、精确模式从已有结果恢复原始映射。
  - `AlignmentSettingsTest`（3）：默认参数、仅 fps / 镜像需要重提取、非法参数拒绝。
  - `ImportDraftTest`（3）：就绪状态、空 / 读取中不能提交、换素材判定。
  - `AlignmentResultStateTest`（3）：结果保留 / 失效、无效输入不误报、新结果清除失效标记。
  - `AlignmentPreviewMapTest`（4）：结果预览映射的插值、速度、越界夹取和重复点处理。
  - `AlignRangesTest` 增补「再练一次」规则：保留示范区间、更换示范时重置、旧区间夹到新时长。
  - `LinearAlignmentTest` 覆盖双轨采样、独立选区、偏移、撤销重做和最短时长。
  - `TimelineGestureTest` 覆盖指针定位、手势分配、选区边界、移轨与撤销重做。
  - `ResultTimelineTest` 覆盖效果页三种模式、负时间预览、示范轨偏移与波形采样。
  - `ResultExportTest` 覆盖音频起点、正负偏移、预览与导出的源时间换算和选段裁剪。
  - `PracticeTimelineTest`（2）：重复对齐保留外侧片段和旧映射、重叠部分由新结果覆盖、公共选区换算。
- `./gradlew :app:connectedDebugAndroidTest`：instrumented 测试通过；本轮在模拟器单独跑过 `ExportRangeTest`、`ExportOffsetTest` 和 `FullVideoEditTest`。
  - `DefaultLinearImportTest` 覆盖不等长视频首次导入、手动调整和恢复、互换素材与切回等长。
  - `ProjectDraftTest` 覆盖草稿落盘与恢复、模型结果和对齐撤销快照的保存、离开/退出保存提示、撤销对齐、返回栈和项目删除。
  - `LinearAlignmentDeviceTest` 验证加速和减速时的实际模型、切换时序模式与片段导出。`TimelinePreviewTest` 验证双轨循环与线性预览。
  - `EnginePipelineTest`（3）：3 秒夹具端到端姿态 + 核心链路、桌面姿态序列核心一致性、HiGHS 平滑映射与桌面 golden 一致性。
  - `AudioWaveformLoaderTest`（1）：真实波形解码和归一化。
  - `ExportRangeTest`（1）：带变速映射的结果片段按选定结果区间导出，校验时长与音轨。
  - `ExportOffsetTest` 覆盖正偏移的黑场和画幅、独立音轨以及负偏移后的源画面校验。
- `./gradlew :app:lintDebug`：通过（仍会有版本更新、InflateParams、Overdraw 等非阻断 warning）。
- `./gradlew :app:assembleDebug`：生成 3 个按 ABI 拆分的 debug APK（arm64-v8a 约 79MB / armeabi-v7a 约 73MB / x86_64 约 83MB），Kotlin 编译无 warning。
- `FullVideoEditTest` 在设备上运行真实模型，检查导入后的页面、返回路径、公共选区换算、MP4 时长与音轨，并将选区前后的画面与原片逐帧抽样比较。


当前有一台 OnePlus 8T（Android 14，arm64-v8a）通过 USB 连接，模拟器 `Medium_Phone_API_37.0` 也在用。模拟器相册里有 20 秒测试视频，另有临时推入的 3 秒引擎夹具（只在模拟器里，没有打进 APK）。

## 截图

最新一轮按 `artifacts/Hepai.html` 设计稿对齐后的模拟器截图（2026-12-27，本地、不提交）：

| 首页 | 选片抽屉 | 对齐工作台 |
| --- | --- | --- |
| ![首页](artifacts/design-final-home.png) | ![选片](artifacts/design-final-import.png) | ![工作台](artifacts/design-final-align.png) |

| 对齐设置 | 音频辅助 | 对齐结果 |
| --- | --- | --- |
| ![对齐设置](artifacts/design-final-settings.png) | ![音频辅助](artifacts/design-final-audio.png) | ![对齐结果](artifacts/design-final-result.png) |

> 高级设置展开、音频拖动后的本地截图：`artifacts/design-final-settings-expanded.png`、`artifacts/design-final-audio-dragged.png`（`artifacts/` 不提交）。

原型第 5–7 页的模拟器截图（2026-12-27，本地、不提交）：

| 效果对比 | 配乐 | 保存规格 |
| --- | --- | --- |
| ![效果对比](artifacts/result-flow-03-result.png) | ![配乐](artifacts/result-flow-08-music.png) | ![保存规格](artifacts/result-flow-10-export-sheet.png) |

| 导出进度 | 完成页 | 分享 |
| --- | --- | --- |
| ![导出进度](artifacts/result-flow-11-export-progress.png) | ![完成页](artifacts/result-flow-12-done.png) | ![分享](artifacts/result-flow-19-share-sheet.png) |

> 下面的历史截图来自 2026-12-26 的 Lumo 轮次；2026-12-27 流程 / UI 改造后的首页继续卡、选片、参数、进度、结果与技术详情、结果失效提示截图在 `artifacts/app-redesign-*.png`（本地、不提交）。

| Lumo 对齐工作台 | 自然流畅参数（默认 80%–120% / 0.5/s） | 紧跟示范参数（速度控件禁用） |
| --- | --- | --- |
| ![对齐](artifacts/app-smooth-final-align.png) | ![流畅参数](artifacts/app-smooth-final-params.png) | ![精确参数](artifacts/app-smooth-final-precise-params.png) |

| 流畅对齐结果（原始 / 平滑曲线叠加） | 4× 缩放与刻度定位 | 音频偏移后共同时间线 |
| --- | --- | --- |
| ![流畅结果](artifacts/app-smooth-final-result.png) | ![缩放](artifacts/app-lumo-final-10-zoom4.png) | ![音频拖动](artifacts/app-lumo-final-11-audiodrag.png) |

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

APK 按 ABI 拆分在 `app/build/outputs/apk/debug/`：

| 文件 | 适用设备 | 大小 |
| --- | --- | ---: |
| `app-arm64-v8a-debug.apk` | 现代真机、当前模拟器 | 约 79MB |
| `app-armeabi-v7a-debug.apk` | 32 位 ARM 设备 | 约 73MB |
| `app-x86_64-debug.apk` | x86_64 模拟器 | 约 83MB |

`app/build.gradle.kts` 的 `splits.abi` 负责这三份产物，不再生成通用 APK。设备用哪一份由 `adb` / 应用商店按 ABI 选择。

引擎 / 波形测试需要模拟器或真机：

```sh
./gradlew :app:connectedDebugAndroidTest
```

当前有 4 个 instrumented 测试，在 `Medium_Phone_API_37.0` 上通过。`gradle.properties` 已暂时关闭 configuration cache：Gradle 9.6 / AGP 9.5 在加入 externalNativeBuild / AndroidTest 后曾在保存任务图时卡住。

在本机模拟器上验证：

```sh
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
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
| HiGHS | 1.12.0（MIT，预编译静态库；smooth 对齐） |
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
│   │   └── third_party/highs/          # HiGHS 1.12.0 预编译库 / 头文件 / 许可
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
├── docs/highs.md
├── docs/lumo-ui.md
├── docs/licenses/
├── gradle/libs.versions.toml
├── scripts/build-highs-android.sh
└── scripts/check-android-env.sh
```

## 下一步

1. 速度带与曲线交互。
2. 引擎一致性 / 真机性能：继续评估 Android / 桌面姿态差异，做 1080p / 4K 长视频和真机性能测试。
3. 多项目列表，以及把 Photo Picker 素材复制进应用私有存储（当前保留单个已保存草稿，使用持久化 URI 授权）。
4. Lumo 弹层 / 顶栏迁移，以及参数 / 结果 / 取消流程的 UI / instrumented 测试；处理横屏 / 平板布局。

# hepai-mobile

合拍 Android 移动端。当前已经打通**首页 → 系统选片 → 对齐工作台（可缩放的共同时间线 + 音频辅助轴 + 共同播放头）→ 模型对齐任务（参数 / 进度 / 取消 / 结果）→ 效果对比 → 保存作品（演示）→ 再练一次**的完整原型流程，并使用**MediaPipe 姿态推理 + JNI C++ 数学核心**在设备上执行模型对齐。界面以 [Hepai 移动端设计稿](artifacts/Hepai.html) 的视觉语言为准（暗色背景、荧光绿主操作、圆角面板与紧凑底部工具栏），组件继续沿用 [Lumo UI](docs/lumo-ui.md)，模型对齐已经接入桌面同款 HiGHS「自然流畅」时间映射（计算 + 结果层）。

效果对比页的「对齐后」直接用模型时间映射驱动原片实时变速播放；导出与分享仍按原型是**演示流程**，还没有编码或写出视频文件。

- 产品原型：`../hepai/artifacts/prototypes/mobile-interaction/index.html`
- 包名：`com.hepai.mobile`
- 应用名：合拍
- 新会话交接：见 [docs/handoff.md](docs/handoff.md)

## 当前已实现

### 首页与选片

- 首页沿用浏览器原型的舞蹈主视觉，包含「开始合拍」「体验示例」和真实草稿入口。示例使用原型自带的两段视频及其音轨，进入 Android 对齐工作台。
- 新建与更换素材共用根层的全局选片抽屉：从首页打开是新建，从工作台打开是更换素材。抽屉只编辑副本，取消 / 返回不会改动当前项目；两段素材都在时才提交。选齐后可交换两段素材，同一会话内的新项目可沿用上次示范。
- 首页有草稿时点「新建」会先确认；确认后清空草稿、区间、偏移和对齐参数，再打开空白抽屉。返回首页不会丢草稿，继续入口会恢复素材、区间、偏移、对齐参数和仍有效的结果（仅本次打开期间保留）。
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
  - 主画面和悬浮小窗分别显示「我的视频」「示范」标签；原片有声、参考静音。
  - 两路播放器都使用 `TextureView`，以便小窗、主画面和点击层按 Z 轴正确叠放。
  - 点击主画面任意非小窗区域播放 / 暂停；顶部栏和小窗都有无障碍描述。
- **共同时间线**：
  - 参考片段固定在共同时间 0；原片片段整体放在 `audioOffsetMs` 上。
  - 时间线内容宽度 = 视口宽度 × 缩放，默认 `1.0×`、可调 `1.0×–4.0×`。`1.0×` 时整段适应屏幕，放大后左右滑动浏览；两条视频轨共用同一个水平滚动位置。
  - 顶部固定时间刻度条：点击 / 拖动刻度定位共同播放头并实时更新预览；拖动视频轨只滑动时间线，不改变播放头。视频轨背景这次也和播放头脱钩，避免“滑动 / 定位”手势冲突。
  - 示范视频 / 我的视频各自保留独立起止点把手；音频偏移只移动原片片段，不改写选区。音频辅助抽屉里的「我的视频」音频可以整条拖动。点击「应用重叠区间」会将两个选区设置为对应的重叠部分。
  - 播放时以参考时间为时钟，预览期间会自动横向跟随播放头；缩放变化时会把当前播放头保持到可视区。时间轴不再出现“整段都在屏幕上缩放、无法滚动”的限制。
- **音频辅助轴**：
  - `AudioWaveformLoader` 用 `MediaExtractor` + `MediaCodec` 解码真实波形（240 个归一化采样）。
  - 示范视频音频固定，「我的视频」音频（连同原片视频）整条拖动；偏移按 50ms 步进，接近 0 时吸附到 0。
  - 音频辅助 sheet 以示范片段的时长作为固定时间轴：拖动偏移时两段波形只平移、移出边缘时裁切，不会一起缩放。
  - 偏移只用于预览和选区辅助，不做拉伸 / 变速；原片拖动时共同播放头尽量保持，若落到新的重叠窗口外则自动夹取。
  - 音频辅助抽屉用两条带色波形区分「示范视频 · 固定」/「我的视频 · 可拖动」；偏移和重叠时长按设计稿显示为 `0.00 s` / `20.00 秒`。
  - 偏移、视频轨和小窗状态都保存在内存 / `rememberSaveable` 中，旋转不丢；进程被杀回到首页。
- **对齐设置抽屉**：
  - 头部共享播放键、预览进度、重置、收起 / 展开；标题改为「轨道与预览」。
  - 重置区间 / 偏移会先确认；音频偏移增加了 −/+ 50ms 微调按钮，且明确只影响预览时间线、不改变模型结果。
  - 结果状态条显示「上次结果已生成 · 查看」或「设置已修改，需要重新对齐」；主按钮在已有结果 / 结果失效时变为「重新对齐」。
  - 底部单行工具栏固定显示「音频辅助」「对齐设置」和右侧胶囊主按钮。选片、设置和任务弹层使用同样的紧凑操作区。
  - 缩放 Slider、固定刻度条、两条视频轨、音频轴和提示保持在同一可视区域；内容超出时仍可上下滚动。
  - 预览播放键、区间把手、刻度尺、轨道拖拽区和底部文本操作都至少有 48dp 命中区；小窗有独立的「交换画面」按钮，区间把手和刻度尺提供读屏自定义动作。

### 模型对齐

- `AlignmentEngine` 已经从测试链路接到界面上：
  - 参数：采样率 `5 / 10 / 15 fps`、镜像方向 `自动 / 同侧 / 镜像` 收在默认折叠的「高级设置」区域；对齐模式 `自然流畅 / 紧跟示范`（默认自然流畅，即 HiGHS 平滑 / 精确映射）常显并带勾选标记；默认 `10 fps`、`自动`。参数属于当前项目，随草稿一起保留。
  - 自然流畅的速度范围默认 `80% – 120%`；按设计稿用单滑块 ±N% 调节（范围 ±5%–±50%，滑块 10 → `90% – 110%`，滑块 20 → `80% – 120%`，默认 20）。速度变化上限默认 `0.5/s`，用 Lumo Slider 调节；紧跟示范不显示速度滑块。
  - 参数抽屉按设计稿精简：折叠态只保留两张模式卡、「高级设置」和底部「恢复默认 / 完成」；展开后只有镜像 / 采样率 / 速度控件，不再重复显示分析区间、复用说明、摘要和辅助小字。镜像方向、采样率用透明选项按钮；底部左操作带重置图标。点「完成」才提交设置，从工作台的「智能对齐」启动任务。
  - 点击「开始对齐」后暂停预览，在 `HepaiViewModel` 中启动可取消的任务；进度抽屉按「提取动作 → 计算动作映射 → 应用时序参数」展示阶段，取消、返回键和遮罩统一走确认；取消后给轻提示。
  - 完成后自动进入「合拍效果」页（原型第 5 页）；技术指标仍在「详情」抽屉里：顶部给出「已生成动作时间映射，可查看识别率和节奏变化」说明，摘要卡优先给出模式、变速范围、平均速度和动作识别率；警告 / fallback 在摘要与曲线之间；技术详情默认折叠。
  - 「参考 → 原片时间映射」曲线带横纵轴标签、原始 / 平滑线型图例和读屏描述；流畅结果保留最大偏移、受限段数量等原始数据在技术详情里。
  - 改区间、素材、采样率、镜像或时序参数会让结果失效并显示「设置已修改，需要重新对齐」；音频偏移不参与结果失效判断。回到工作台后可从结果状态条重新进入效果页。
  - 模型结果保存在 ViewModel，旋转不丢。模型映射目前接到**效果对比页的实时变速预览**，还没有写回工作台时间线，也没有生成编码成片。
- **引擎能力**：
  - C++ 数学核心：桌面 `hepai` 的 `types / pose / alignment / mapping / timing` 切片通过 NDK + CMake 编译；`NativeAligner.align` 输出原始 `mapping / cost / mirrored / quality / warnings`，`NativeAligner.smoothTiming` 用 HiGHS 1.12.0 计算 `smooth-v1` 平滑映射与速度统计。
  - JNI 平滑请求包含原始映射、素材时长、原片选区和速度策略；实现与桌面 `/timing` 相同的 `prepare_timing` / `alignment_map` 流程。3 个 ABI 都已编译 HiGHS 静态库；模拟器运行验证的是 `arm64-v8a`。
  - 姿态推理：Media3 `FrameExtractor` 在 `5/10/15 fps` 网格抽帧，交给 MediaPipe Tasks Vision 1.4.0 的 PoseLandmarker（CPU / VIDEO，33 landmarks）。
  - `PoseExtractor` 把缺帧写成 33 组空点；姿态推理放在独立单线程，`FrameExtractor` 的构造 / 取帧 / 关闭始终在主线程。
  - 模拟器实测：3 秒 × 2 段、10fps、自动镜像时 UI 约 18 秒（冷） / 9.9 秒（热），匹配代价 1.590、自动判断为同侧、检测率参考 77% / 原片 93%；20 秒 × 2 段、10fps、自动镜像时约 107 秒，匹配代价 1.630、检测率参考 98% / 原片 99%。
  - 已知差异：Android 端姿态检测率与桌面端不一致（测试夹具 0.77 / 0.93 对桌面 0.57 / 0.90），但把桌面姿态序列直接喂给 Android JNI 核心时，mapping 与 cost 在误差内一致；问题定位在 MediaPipe / 帧颜色路径，而不是 C++ 核心或 JNI。


### 效果对比、导出与再练一次（原型第 5–7 页）

- **合拍效果页**（只在有效模型结果下进入）：
  - 双播放器：我的视频为主画面，示范为可拖动小窗；支持交换、拖动、缩放和双击复位。角标显示「对齐后 / 原片」与「示范」。
  - 「对齐后」按模型输出的参考→原片时间映射，在播放过程中改变原片播放器速度并纠正漂移；「原片」按源区间 1× 播放。参考视频是结果时间线的母钟。
  - 原片 / 对齐后 tabs、并排对比（示范在左、我的视频在右）、长按画面临时看原片，松开恢复。
  - 共享播放键、进度 Slider、声音开关；配乐抽屉可选示范原声、我的原声或静音并调音量，试听复用结果预览播放器。
  - 底部保留「对比 / 配乐 / 调整 / 详情 / 保存」；调整和返回都回工作台并保留结果，详情抽屉复用现有模型结果内容。
  - 结果页进入时给「长按画面查看原片，松开恢复」提示；模型结果失效时自动退回工作台。
- **保存作品（第 6 页，演示）**：
  - 规格抽屉展示素材缩略图、时长、画幅、清晰度 `720p / 1080p / 4K`、配乐来源和「本次为演示导出，不会写入相册」。
  - 导出页按「合成视频 → 混合音轨 → 保存到相册」显示阶段和百分比；取消、系统返回键都先确认，确认后回结果页并保留结果。进度和阶段保存在 ViewModel，旋转不丢。
  - 目前不会编码视频、混音或写入 MediaStore，界面显式标注「模拟导出」。
- **再练一次（第 7 页）**：
  - 封面缩略图、画幅/时长/模拟导出规格，提供首页、分享和再练一次。
  - 分享抽屉保留原型里的微信好友 / 朋友圈 / 更多选项，点击只提示已演示分享流程，不发送任何内容。
  - 「再练一次」打开预填示范的选片抽屉（新 `Again` 模式）；确认后保留示范片段、对齐设置、配乐选择和导出规格，重置我的视频区间、偏移、结果和导出状态。若替换了示范，则两边区间都重置。
- 新增测试：`AlignmentPreviewMapTest`（4，映射插值 / 速度 / 越界 / 去重）和 `AlignRangesTest` 的再练一次选区规则（3）。

### 还没有做

- 把模型对齐结果回写到工作台时间线，并实现真正变速的时间线 / 音频处理；目前映射只驱动效果对比页预览。
- 多段替换、局部对齐和桌面端的高级对齐能力。
- 真实成片导出 / 混音 / 写入相册 / 系统分享：当前「保存」和「分享」都严格按原型做演示流程，没有 Media3 Transformer 编码。
- 项目列表持久化、自动保存、撤销 / 重做；把 Photo Picker 返回的素材复制进应用存储。
- 真机性能与兼容性验证：MediaPipe 样本仍然较少，1080p / 4K 长视频需要真机测试；debug 已按 ABI 拆分，`arm64-v8a` 约 79MB（其余体积主要是 MediaPipe / HiGHS 原生库与 46MB 未压缩代码）。release 还未开启 R8，正式发行仍需压缩、签名或 App Bundle。
- 横屏 / 平板布局（当前只按手机竖屏设计）。
- Lumo 的 ModalBottomSheet / TopBar 等其余组件还没有全面替换，当前仍使用 Material 3 弹层与自定义顶栏。

## 测试与验证

- `./gradlew :app:testDebugUnitTest`：33 个纯逻辑测试全部通过。
  - `AlignRangesTest`（5）：整段初始化、边界夹取、最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4）：时间格式化、负数夹取、秒数格式、粗粒度时长。
  - `AudioAlignmentTest`（6）：偏移吸附 / 区间边界 / 音频重叠、共同时间线视口，以及音频 sheet 拖动时波形保持固定比例。
  - `ModelTimingTest`（2）：流畅速度策略校验、精确模式从已有结果恢复原始映射。
  - `AlignmentSettingsTest`（3）：默认参数、仅 fps / 镜像需要重提取、非法参数拒绝。
  - `ImportDraftTest`（3）：就绪状态、空 / 读取中不能提交、换素材判定。
  - `AlignmentResultStateTest`（3）：结果保留 / 失效、无效输入不误报、新结果清除失效标记。
  - `AlignmentPreviewMapTest`（4）：结果预览映射的插值、速度、越界夹取和重复点处理。
  - `AlignRangesTest` 增补「再练一次」规则：保留示范区间、更换示范时重置、旧区间夹到新时长。
- `./gradlew :app:connectedDebugAndroidTest`：4 个 instrumented 测试通过。
  - `EnginePipelineTest`（3）：3 秒夹具端到端姿态 + 核心链路、桌面姿态序列核心一致性、HiGHS 平滑映射与桌面 golden 一致性。
  - `AudioWaveformLoaderTest`（1）：真实波形解码和归一化。
- `./gradlew :app:lintDebug`：通过（仍会有版本更新、InflateParams、Overdraw 等非阻断 warning）。
- `./gradlew :app:assembleDebug`：生成 3 个按 ABI 拆分的 debug APK（arm64-v8a 约 79MB / armeabi-v7a 约 73MB / x86_64 约 83MB），Kotlin 编译无 warning。
- 模拟器上手工验证过：选片 → 对齐；小窗点击交换、拖动小窗；轨道横向滑动与刻度尺同步；点击 / 拖动刻度更新预览；缩放 Slider 1–4× 且保持播放头可见；播放时自动跟随；拖动原片音频使原片视频 / 音频一起移动且不改写选区；拖动选区把手；透明参数选项；默认自然流畅、紧跟示范切换；速度范围为单滑块（10 → 90%–110%）、速度变化上限调整、恢复默认；音频辅助的 ±50ms、偏移/重叠显示和重置；只改 timing 的快速重应用；进度 / 取消；3 秒与 20 秒夹具完整跑完模型对齐；自动进入效果页、原片 / 对齐后、并排对比、长按原片、配乐抽屉试听、详情、保存规格、导出进程、取消确认、完成页分享抽屉、再练一次预填示范和保留设置。

当前机器没有连接 Android 真机；模拟器 `Medium_Phone_API_37.0` 在用。模拟器相册里有 20 秒测试视频，另有临时推入的 3 秒引擎夹具（只在模拟器里，没有打进 APK）。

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

1. 模型结果回写：把有效映射（流畅 / 精确）接到预览 / 时间线，并实现变速率预览 / 音轨处理；之后补速度带 / 曲线交互。
2. 引擎一致性 / 真机性能：继续评估 Android / 桌面姿态差异，做 1080p / 4K 长视频和真机性能测试。
3. 项目状态与持久化：项目列表、自动保存、撤销 / 重做、素材复制到应用存储。
4. 成片编辑 / 配乐 / 对比 / 导出：Media3 Transformer 接入。
5. Lumo 弹层 / 顶栏迁移，以及参数 / 结果 / 取消流程的 UI / instrumented 测试；处理横屏 / 平板布局。

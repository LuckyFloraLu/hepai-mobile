# hepai-mobile 交接（新会话入口）

更新时间：2026-12-26。新会话先读本文件，再读 [README.md](../README.md) 和 [docs/environment.md](environment.md)。

## 一句话现状

合拍 Android 项目已完成**开发环境、Compose 工程骨架、系统选片入口、Media3 双路预览**和**对齐面板的「动作区间选择」**；本轮进一步接入了**「MediaPipe PoseLandmarker + NDK/JNI C++ 数学核心」的最小对齐引擎探测链路**（引擎尚未接到界面）。**对齐页按新方案的改造、对齐任务 / 参数、音频对齐、项目持久化、成片编辑 / 导出、HiGHS 流畅平滑**还没开始。

## 项目信息

- 根目录：`/Users/lishengxie/video-align/hepai-mobile`
- 包名 / namespace：`com.hepai.mobile`
- 应用名：合拍
- 现有旧工程：`/Users/lishengxie/video-align/hepai`（C++ core、桌面端、原型素材；不要修改旧 MotionCoach 源码）
- 产品原型：`/Users/lishengxie/video-align/hepai/artifacts/prototypes/mobile-interaction/index.html`
  - 配套文件同目录：`preview.png`、`styles.css`、`app.js`、`README.md`
  - 原型素材仅供设计评审，**没有打进 APK**；模拟器系统相册里另有测试视频。
- 当前 Git 状态：`main` 已提交，包含初始工程与 Media3 预览（`45e10d9`）、动作区间面板（`84124db`）、帧旋转修复和本轮对齐引擎探测链路；最新 commit 以 `git log` 为准。

## 已完成

### 1. 工程、首页与系统选片

- 单模块 `:app`，Kotlin + Jetpack Compose + Material 3。
- 首页按原型重做：品牌头、Hero 渐变卡片（Canvas 曲线）、主按钮、标签、最近项目空状态。
- 选片抽屉：Material3 `ModalBottomSheet`，两个槽位（参考 / 跟跳原片）各自调用 `ActivityResultContracts.PickVisualMedia()` 的 `VideoOnly`；不申请相册存储权限，Picker 不可用时由契约回退系统文档选择器。
- `media/VideoMetadataLoader.kt`：读显示名、时长、宽高、旋转和首帧缩略图（API 29+ 优先 `ContentResolver.loadThumbnail`）；读不到时长或宽高就直接判为失败。
- 抽屉使用 `rememberBottomSheetState(initialValue = Hidden, enabledValues = {Hidden, Expanded})`（Material3 1.5 中旧的 `rememberModalBottomSheetState` 已弃用）。
- 选片抽屉的「下一步」文案已改为「下一步 · 选择动作区间」，直接进入对齐页。

### 2. 对齐面板与动作区间（已完成，下一轮按新方案重做）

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

### 3. 对齐引擎探测链路（本轮重点）

- **原生核心**：`app/src/main/cpp/` 从桌面 `hepai` 拷入未改逻辑的 `types.cpp`、`pose.cpp`、`alignment.cpp` 及头文件，加 `alignment_jni.cpp`；CMake / NDK r30 / C++20 / 静态 `libc++`。只包含原始对齐所需的数学核心，**没有** `mapping.cpp` / `timing.cpp` / `audio.cpp` 和 HiGHS。MIT 许可放在 `app/src/main/cpp/LICENSE`，来源说明见 `app/src/main/cpp/README.md`。
- **JNI 契约**：Kotlin `com.hepai.mobile.engine.NativeAligner.align` ↔ C++ `Java_com_hepai_mobile_engine_NativeAligner_align`。输入是秒时间戳、每帧 33 个 landmark 的 `[x, y, confidence, worldX, worldY, worldZ]` 和原视频分析尺寸；输出 JSON 包含 `mapping`、`cost`、`mirrored`、`mirror_ratio`、`coarse_cost`、`quality`、`samples`、`fps`、`warnings`。JNI 内部复现桌面服务端的 quality 阈值、`clean`、feature 可用性检查和 `two_stage(..., .6, {}, false)` 参数。
- **姿态链路**：`PoseExtractor` 用 Media3 `media3-inspector-frame` 的 `FrameExtractor` 按桌面端 `ceil(start*fps)` 网格抽帧（默认 5/10/15 fps），每帧转 MediaPipe `BitmapImageBuilder`，以 CPU / VIDEO 模式调用 PoseLandmarker 1.4.0（33 landmarks，`numPoses=1`，检测 / presence / tracking 阈值均为 0.5）。分析尺寸按桌面逻辑将短边限制为 1080 并取偶数。
- **线程**：`FrameExtractor` 的构造、取帧和关闭全部在 `Dispatchers.Main.immediate` 单线程上；MediaPipe 推理和 landmarker 生命周期在独立单线程 dispatcher；两边通过容量 4 的 Channel 传递。时间戳按桌面逻辑用实际帧时间并保证严格递增。
- **编排**：`AlignmentEngine` 先逐路提取（当前串行，真机相机 / CPU 资源考虑后可以改并行），再在 `Dispatchers.Default` 调 JNI；`EngineRunResult` 包含输出 JSON、两边帧数、各阶段耗时、分析尺寸和总耗时。`MAX_SAMPLE_PAIRS = 12,000,000` 与桌面服务端一致。
- **素材 / 依赖**：模型 `app/src/main/assets/models/pose_landmarker_full.task`（9MB，sha 与桌面锁文件一致）从 `hepai` 依赖目录拷入；新增 MediaPipe Tasks Vision 1.4.0、media3-inspector-frame 1.11.2、androidx.concurrent:concurrent-futures-ktx 1.3.0、AndroidX test runner 1.7.0 / ext-junit 1.3.0。MediaPipe 版本特意固定 1.4.0 与桌面锁文件一致，1.5.0 未做一致性验证。ABI 过滤为 arm64-v8a、armeabi-v7a、x86_64。
- **测试夹具**：`app/src/androidTest/assets/engine/` 放桌面 `artifacts/fixtures/` 的 3 秒 reference.mp4 / practice.mp4（只进 androidTest APK）和 `desktop-golden.json`（桌面后端 fps=10、mirror=auto、0–3s 的完整姿态序列 + 预期原始 mapping / cost / mirrored）。来源与重新生成方法见同目录 README。
- **实测结果（模拟器 `Medium_Phone_API_37.0`，3 秒 × 2 段，10fps）**：
  - 端到端：参考 / 原片各 30 帧；首次姿态提取约 5.6s / 段、总耗时约 11.2s，复跑约 3.3s / 段、总耗时约 6.5s；JNI 对齐约 6–7ms；输出 cost 1.589545、mirrored false、检测率 0.7667 / 0.9333。
  - 桌面同素材：cost 1.682198、mirrored false、检测率 0.5667 / 0.9000；由于 `skeletons` 导出把归一化坐标舍入到 4 位、confidence 舍入到 2 位，直接喂给 Android JNI 核心得到 cost 1.680982、mapping 在 5ms（参考 / 原片）内、mirrored 一致。
  - 结论：**数学核心 / JNI 与桌面一致**；端到端映射尾部与检测率有差异，来源是 Android MediaPipe / 帧颜色路径与桌面端的姿态推理差异，而不是 C++ 算法。该差异需要在真机、更多素材上继续评估；如要强行对齐，需进一步统一帧颜色转换 / MediaPipe 运行库版本。
- **构建**：configuration cache 在加入 externalNativeBuild / AndroidTest 后会卡在保存任务图，`gradle.properties` 已把 `org.gradle.configuration-cache` 设为 `false`。本轮首次构建下载依赖 / native 编译约 10 分钟，之后增量很快。debug APK 约 102MB（MediaPipe native + 模型 + 3 个 ABI）。
- **未做**：引擎还没有开始对齐入口、进度、参数、任务取消和结果回写；HiGHS 流畅平滑、映射曲线 / 速度带、多段替换、Media3 Transformer 导出都还没接入。真机性能尚未测试。

### 4. 测试

- JUnit 4.13.2 + `app/src/test/kotlin/` 下 9 个纯逻辑测试：
  - `AlignRangesTest`（5 个）：整段初始化、边界夹取、0.5 秒最短选区、极短视频、按角色更新。
  - `MediaFormattingTest`（4 个）：十分之一秒时间文本、负数夹取、秒数格式、粗粒度时长。
- 新增 instrumented 测试 `app/src/androidTest/kotlin/com/hepai/mobile/engine/EnginePipelineTest.kt`（2 个）：
  - `alignsFixtureClipsWithOnDeviceCore`：两段夹具真正走 FrameExtractor → MediaPipe → JNI 全链路，验证 mapping 长度 / 单调 / 范围、quality、cost，并把 JSON 写进 `files/engine-probe.json`、把完整 alignment JSON 打到 logcat。
  - `desktopPoseSequenceMatchesDesktopAlignment`：把 `desktop-golden.json` 中桌面端的姿态序列直接喂给 Android JNI 核心，校验 mapping（参考 1e-6、原片 5e-3）、cost（5e-3）和 mirrored。
  - 在 `Medium_Phone_API_37.0` 上 `./gradlew :app:connectedDebugAndroidTest` 通过（2 / 2）；Gradle 在 connected 测试后会卸载应用，取产物请从 logcat / 测试结果文件看。

## 已验证

- `./gradlew :app:assembleDebug`：`BUILD SUCCESSFUL`，无 Kotlin 编译警告；加入引擎后 debug APK 约 102MB。
- `./gradlew :app:testDebugUnitTest`：9 个测试全部通过（5 + 4）。
- `./gradlew :app:connectedDebugAndroidTest`：在模拟器 `Medium_Phone_API_37.0` 上 2 个引擎测试通过；端到端 3 秒夹具首次姿态提取约 5.6 秒 / 段（总约 11.2 秒），复跑约 3.3 秒 / 段（总约 6.5 秒），JNI 对齐约 6–7ms。
- 模拟器上已实测过的对齐面板行为（本轮引擎改动未改 UI）：
  - 选片 → 对齐页，两段缩略图条正常显示；
  - 点主画面只播放原片，点画中画只播放参考；两个编辑器的播放图标和播放头随之更新；
  - 拖动参考起点把手、终点把手，区间时间、选区时长和摘要同步更新；
  - 点原片缩略图条定位后「取起点」，得到 10.0–20.0；「取终点」也可用；
  - 「重置」恢复两段整段；「收起 / 展开」正常；
  - 点「更换素材」回到选片抽屉，直接「下一步」返回对齐页时区间保留；换成不同素材时会重置（代码路径已实现）；
  - 旋转横屏再回竖屏，参考区间仍在；
  - `logcat` 未见 `PlaybackException` / FATAL。
- 没有跑通 lint：`:app:lintDebug` 之前在 configuration cache 锁处卡住，被停掉；configuration cache 现已关闭，但 lint 仍待重跑。
- 没有 UI 自动化测试；新增的 instrumented 测试只覆盖引擎链路。没有真机验证，横屏布局很挤，未做专门优化。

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
- **FrameExtractor 只能在单一应用线程**访问（构造、取帧、关闭都在主线程）；MediaPipe 推理放在独立单线程。不要为了“并行”把 FrameExtractor 调用挪到任意后台线程。
- **JNI 符号依赖类名**：`NativeAligner` 的包名 / 类名不能随意改，否则 C++ 侧的 `Java_com_hepai_mobile_engine_NativeAligner_align` 会找不到；改包名时一并改 JNI 函数名。
- 引擎测试后 Gradle 会卸载应用，测试写的 `files/engine-probe.json` 会随之消失；完整结果看 logcat 或 `app/build/outputs/androidTest-results/` 下的测试结果。
- Android 端姿态推理与桌面端不完全一致：同一素材检测率 0.77 / 0.93 对桌面 0.57 / 0.90，端到端 mapping 尾部也不同；但同一份姿态序列喂给 Android JNI 核心时 mapping / cost 与桌面基本一致。不要把“端到端不一致”误判为 C++ 核心或 JNI 问题。
- `gradle.properties` 的 configuration cache 已关闭；重新打开前先验证 Gradle 9.6 / AGP 9.5 不会在 externalNativeBuild + AndroidTest 的任务图保存阶段卡住。
- 引擎首次构建需要下载 MediaPipe / NDK 原生依赖；之后增量构建很快。debug APK 102MB 主要是 MediaPipe native 和 9MB 模型，发行前应做 ABI 拆分 / App Bundle。

## 用户当前偏好与约束

- 面向 Android 移动端，优先简洁、快速的动作对齐工作台；视觉方向以现有原型为准。
- 用户此前明确表示**环境安装希望手动控制**，后续涉及系统级安装/卸载前先询问，不要默认自行装软件。
- 技术方向：Kotlin + Jetpack Compose + Material 3 + Media3 + MediaPipe Tasks；复用 `hepai` 的 C++ 核心时走 NDK/JNI，**不依赖桌面端 HTTP 服务**。
- 音频对齐的产品边界已经确认：它只辅助选择视频对齐区间，不是单独的最终对齐结果；当前只做整体偏移，不做拉伸/变速；参考音频固定，原片音频可横向拖动；具体步进 / 吸附待实现时再定。
- 旧 MotionCoach / MotionCoachDesktop 只作迁移对照，不修改其源码。
- 素材本机处理、不上传是产品基调。
- 下一轮对齐页改造已确认的方向（来自前几轮反馈，尚未实现）：
  - 删除当前「取起点 / 取终点」和选区选择按钮；压缩视频时间轴，把音频轴放到视频轴下面；整条原片音频轴可拖动来对齐起点，再从起点取一段时间对齐两段视频，参考桌面版时间轴。
  - 拖动视频时间轴时，上方预览必须跟着实时更新。
  - **参考 / 原片各自保留独立的起止点**。
  - 参考视频**默认全屏半透明叠加**在预览上（约 35–50% 透明度，可调），保留画中画切换；预览画面上不再显示「原片 / 参考」文字标签。
  - 已确认先做最小引擎链路（已完成），再改对齐页；模型对齐的主要能力如何呈现在移动端仍待设计（分析区间、5/10/15fps、镜像、流畅 / 精准、速度范围、多段替换等）。
- 上面「默认全屏半透明」和「保留独立起止点」是用户原话确认的；不要在没有重新确认的情况下改成联动区间。

## 下一步建议

1. **对齐页改造 + 接引擎（优先）**：按上面「用户当前偏好与约束」中已确认的方案重做对齐页：共同播放头、压缩视频轴、下方音频辅助轴、独立起止点、参考全屏半透明叠加 / 画中画切换；再把 `AlignmentEngine` 接到「开始对齐」，补分析区间、采样率、镜像、流畅 / 精准和进度 / 取消。先跑通同一组素材，再决定结果展示和时间轴回写。
2. **引擎一致性 / 真机性能 / 平滑**：继续评估 Android 与桌面端 MediaPipe 姿态差异，做真机性能与兼容性测试；随后接入桌面端的 HiGHS 流畅优先平滑、映射曲线 / 速度带和多段替换等高级能力。
3. **音频辅助轴**：按已确认边界做参考音频固定、原片音频可整体拖动，只辅助视频区间选择；原计划的独立「音频对齐 tab」是否保留，需要结合新方案再确认。
4. **项目状态与持久化**：项目列表、自动保存、撤销 / 重做、把素材复制到应用存储；`HepaiViewModel` 目前是本次新建流程的临时状态，适合换成仓库层 + `SavedStateHandle` / DataStore / 项目 JSON。
5. **成片编辑 / 配乐 / 对比 / 导出**：Media3 Transformer 已预留；导出前要定混音和编码规格。
6. **测试**：继续补选片草稿、缩略图条加载失败、播放错误等纯逻辑测试；有真机后补 UI / instrumented 测试（Photo Picker 回调、播放器生命周期、手势拖动）。
7. **体验细节**：横屏 / 平板布局；对齐页是否要保留「返回首页」之外的回看路径；引擎首次分析耗时较长时如何给进度和取消。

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

# 引擎 instrumented 测试（需要模拟器 / 真机；会安装并卸载 debug + test APK）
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
- `app/src/main/kotlin/com/hepai/mobile/engine/`：`PoseExtractor`、`NativeAligner`、`AlignmentEngine`、`PoseSequenceData`
- `app/src/main/cpp/`：桌面核心切片、JNI 包装、CMake、来源说明与 MIT 许可
- `app/src/main/assets/models/pose_landmarker_full.task`：MediaPipe 姿态模型（9MB，随 APK）
- `app/src/androidTest/kotlin/com/hepai/mobile/engine/EnginePipelineTest.kt`：引擎链路与桌面姿态一致性测试
- `app/src/androidTest/assets/engine/`：3 秒测试夹具和桌面 golden 数据（只进 test APK）
- `gradle.properties`：configuration cache 暂时关闭
- `app/src/test/kotlin/`：单元测试
- 桌面参考（做对齐页时看）：`hepai/docs/合拍使用说明书.md` 第 3–5 节；`hepai/desktop/src/features/project/` 下 `Timeline.tsx`、`Workspace.tsx`、`alignment-target.ts`、`timeline-layout.ts`、`audio-selection.ts`

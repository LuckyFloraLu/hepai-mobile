# hepai-mobile 交接（新会话入口）

更新时间：2026-12-26。新会话先读本文件，再读 [README.md](../README.md) 和 [docs/environment.md](environment.md)。

## 一句话现状

合拍 Android 项目已完成**开发环境、Compose 工程骨架**，并在本次会话接入 **Media3 播放预览 + 系统选片入口**，跑通了首条业务流：**首页 → 底部选片抽屉 → 系统 Photo Picker 选两段视频 → Media3 双路预览**。业务后续（动作区间 / 对齐面板、项目持久化、成片编辑、导出、C++ 核心）尚未开始。

## 项目信息

- 根目录：`/Users/lishengxie/video-align/hepai-mobile`
- 包名 / namespace：`com.hepai.mobile`
- 应用名：合拍
- 现有旧工程：`/Users/lishengxie/video-align/hepai`（C++ core、桌面端、原型素材；不要修改旧 MotionCoach 源码）
- 产品原型：`/Users/lishengxie/video-align/hepai/artifacts/prototypes/mobile-interaction/index.html`
  - 配套文件同目录：`preview.png`、`styles.css`、`app.js`、`README.md`
  - 原型素材仅供设计评审，**没有打进 APK**；模拟器里另有测试视频。
- 当前 Git 状态：`hepai-mobile` 已 `git init` 到 `main`，**还没有任何 commit**。

## 本次会话完成的内容

### 1. Media3 接入

- 依赖（`gradle/libs.versions.toml` + `app/build.gradle.kts`）：
  - `media3-common`、`media3-exoplayer`、`media3-ui`，版本 **1.11.2**。
  - `lifecycle-runtime-compose`、`lifecycle-viewmodel-compose`、`lifecycle-viewmodel-ktx`，版本 **2.10.0**（与工程的 lifecycle 传递版本对齐）。
  - 版本目录里原有的 `media3-ui-compose`、`media3-transformer` 保留未用，供后续时间线 / 导出使用。
- 预览页 `ui/preview/MediaPreviewScreen.kt`：
  - 两路 `ExoPlayer` + `PlayerView`（通过 `AndroidView`）。
  - 跟跳原片全屏，参考视频右上角 84×149dp 圆角画中画；原片有声，参考静音。
  - 点画面或底部圆形按钮同时播放 / 暂停两路；`repeatMode = REPEAT_MODE_ONE`。
  - 进入后台（`ON_STOP`）时两路暂停；离开页面时移除 listener 并 `release()`。
  - 原片准备完成前显示转圈；`Player.Listener` 的播放错误会显示错误提示。
  - 用 `PlayerView.resizeMode = RESIZE_MODE_FIT`，不是原型的 `cover`。见下方「坑」。

### 2. 系统选片入口

- `HepaiApp.kt` 中为两个槽位各注册一个 `ActivityResultContracts.PickVisualMedia()`，请求类型 `VideoOnly`。
- 不使用相册存储权限；Photo Picker 不可用时，Activity Result 契约会自动回退到系统文档选择器。
- `ui/import/ImportSheet.kt`：Material3 `ModalBottomSheet` + 两个槽位卡片，显示缩略图、文件名、`00:20 · 360×640` 这类摘要、更换 / 读取中状态和读取失败提示。
- 抽屉使用新的 `rememberBottomSheetState(initialValue = Hidden, enabledValues = {Hidden, Expanded})`；旧的 `rememberModalBottomSheetState` 在 Material3 1.5 已弃用。收起时先 `hide()` 再切状态，避免闪掉。
- `HepaiViewModel.kt`：`screen`、`draft`、`isImportSheetOpen`、`failedRole` 用 Compose state 保存；读取元数据在 `Dispatchers.IO` 上做，按素材角色分别保留加载 Job。
- `media/VideoMetadataLoader.kt`：用平台 `MediaMetadataRetriever` 读时长、宽高、旋转和首帧缩略图（API 29+ 优先 `ContentResolver.loadThumbnail`）；失败返回 `null`。显示名从 `OpenableColumns.DISPLAY_NAME` 读取，失败时回退。
- `media/MediaFormatting.kt`：时长 / 分辨率 / 摘要格式化。
- 读取到的视频 URI 与缩略图只存在 ViewModel 里；**旋转屏幕不丢**，**进程被杀后丢**（没有持久化）。
- 选片抽屉关闭后重新打开、预览页点「更换素材」都会保留已有选择，方便更换单段素材。

### 3. 首页与视觉

- `ui/home/HomeScreen.kt` 按原型重做：品牌头、Hero 渐变卡片（曲线用 Canvas 画）、主按钮、标签、最近项目空状态和脚注。
- 主题补充了 `surfaceContainer*` 等 Material3 色槽；品牌色集中在 `ui/theme/Theme.kt` 的 `HepaiColors`。
- 新增矢量图标：`ic_play`、`ic_pause`、`ic_close`、`ic_chevron_left`、`ic_plus`、`ic_warning`。

## 已验证

- `./gradlew :app:assembleDebug`：`BUILD SUCCESSFUL`，无 Kotlin 编译警告。
- 模拟器 `Medium_Phone_API_37.0`：
  - 首页 → 新建对齐项目 → 两个槽位分别打开系统 Photo Picker；
  - 选择视频后缩略图、文件名、时长、分辨率显示正常，两个都选好后「下一步」启用；
  - 进入预览页；点播放 / 暂停，两路 `ExoPlayer` 都正常起播 / 暂停，画面推进；日志无 `PlaybackException`；
  - 返回首页、重新进入预览、重新打开选片抽屉，选择都保留；
  - 旋转到横屏后仍停留在预览页且状态保留（布局按竖屏设计，横屏很挤，属于已知未优化项）；
  - 模拟器上安装的是最新 debug APK。
- **没有跑通 lint**：`:app:lintDebug` 在 `Calculating task graph` / configuration cache 锁处卡了很久，最后停掉。不要把它当成验证门槛；需要 lint 时先 `./gradlew --stop`，再试 `./gradlew :app:lintDebug --no-configuration-cache`，并设好超时。
- 没有单元测试 / UI 自动化测试。

截图（本次会话末尾重新截的）：

- `artifacts/app-on-emulator.png`：首页
- `artifacts/app-import-sheet.png`：两段素材已选中的选片抽屉
- `artifacts/app-preview.png`：Media3 预览播放中

## 关键实现说明与踩过的坑

- **`PlayerView` + `SurfaceView` 的 ZOOM 会溢出到顶部栏**：最初用 `RESIZE_MODE_ZOOM`（跟原型的 `object-fit: cover` 一致），SurfaceView 按视频比例放大后超出预览区域，视频画面盖住了顶部「素材预览」栏（UI 树里文字还在，但被 Surface 盖住）。改成 `RESIZE_MODE_FIT` 后正常。后续如果要恢复 cover：考虑 `media3-ui-compose` 的 `PlayerSurface` + TextureView，或者在 Compose 层真正裁剪；不要直接改回 ZOOM。
- 预览页把主画面和画中画做成两个独立播放器，分别循环；**时长不同时会各自循环、逐渐错位**。这只是一个素材预览，不是最终对齐播放器；做对齐面板时要用统一播放头 / 时间轴。
- Photo Picker 返回的 URI 目前只在本次 Activity/进程内可用，没有调用 `takePersistableUriPermission`，也没有复制文件进应用存储。做项目持久化时，应优先把素材复制进 app 内部存储（或至少在会话结束后仍能访问的方式），不能直接把临时 URI 存进项目文件。
- 选片抽屉的「下一步」是 `hide()` 动画结束后再切屏；改这块时注意 composable 被提前移除会让协程取消、回调不触发。
- `HepaiViewModel` 持有草稿和缩略图，屏幕旋转会重建 Activity 但 ViewModel 保留；进程重建没有 `SavedStateHandle` 或项目持久化，会回到首页。
- 首页「最近项目」目前是静态空状态，数量固定 0，不是真实项目库。

## 用户当前偏好与约束

- 面向 Android 移动端，优先简洁、快速的动作对齐工作台；视觉方向以现有原型为准。
- 用户此前明确表示**环境安装希望手动控制**，后续涉及系统级安装/卸载前先询问，不要默认自行装软件。
- 技术方向：Kotlin + Jetpack Compose + Material 3 + Media3 + MediaPipe Tasks；复用 `hepai` 的 C++ 核心时走 NDK/JNI，**不依赖桌面端 HTTP 服务**。
- 音频对齐的产品边界已经确认：它只辅助选择视频对齐区间，不是单独的最终对齐结果；当前只做整体偏移，不做拉伸/变速。
- 旧 MotionCoach / MotionCoachDesktop 只作迁移对照，不修改其源码。
- 素材本机处理、不上传是产品基调。

## 下一步建议

1. **对齐面板 / 动作区间**：把预览页扩展为原型的「对齐」页。至少需要：
   - 统一时间轴和播放头（两路同步），区间起止把手、缩略图条、取起点 / 取终点；
   - 底部设置抽屉（视频对齐 / 音频对齐两个 tab 先做视频 tab）；
   - 现在的两路独立 `ExoPlayer` 可以直接复用，但同步逻辑要重做。
2. **项目状态与持久化**：项目列表、自动保存、撤销 / 重做、把素材复制到应用存储；`HepaiViewModel` 目前只是本次新建流程的临时状态，可在这里改用仓库层 + `SavedStateHandle` / DataStore / 项目 JSON。
3. **音频对齐 tab**：参考音频固定、原片波形可拖动、结果只读、代入视频区间；试听可用 Media3 播放音频，同步对听需要统一播放头。
4. **成片编辑 / 配乐 / 对比 / 导出**：Media3 Transformer 已预留；导出前要定混音和编码规格。
5. **C++ 核心 / MediaPipe**：NDK r30、CMake 已装。这是大块工作，应单独拆任务并补原生层接口和测试。
6. **测试**：补 `formatDuration`、选片草稿状态等纯逻辑单元测试；在有真机后补 instrumentation / UI 测试，尤其是 Photo Picker 回调和播放器生命周期。
7. **Git**：仍然没有初始 commit。是否提交由用户决定。

## 常用命令

```sh
# Shell 里若没加载 .zshrc，先执行
export ANDROID_HOME="$HOME/Library/Android/sdk"
export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

# 构建
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew :app:assembleDebug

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
- `app/src/main/kotlin/com/hepai/mobile/HepaiViewModel.kt`：本次新建流程状态
- `app/src/main/kotlin/com/hepai/mobile/media/VideoMetadataLoader.kt`：元数据与缩略图
- `app/src/main/kotlin/com/hepai/mobile/ui/import/ImportSheet.kt`：选片抽屉
- `app/src/main/kotlin/com/hepai/mobile/ui/preview/MediaPreviewScreen.kt`：Media3 双路预览
- `app/src/main/kotlin/com/hepai/mobile/ui/home/HomeScreen.kt`：首页
- `app/src/main/kotlin/com/hepai/mobile/ui/theme/Theme.kt`：配色

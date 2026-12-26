# Lumo UI 集成说明

项目使用 [nomanr/lumo-ui](https://github.com/nomanr/lumo-ui)（Apache License 2.0）的 Gradle 插件生成 UI 基础组件。Lumo UI 不是运行时组件库，而是把源码生成到应用工程里，方便按项目主题直接修改。

## 已接入的内容

- Gradle 插件：`com.nomanr.plugin.lumo` **1.2.5**（`gradle/libs.versions.toml`、`app/build.gradle.kts`）。
- 配置文件：根目录 [`lumo.properties`](../lumo.properties)
  - `ThemeName=HepaiLumoTheme`
  - `ComponentsDir=app/src/main/kotlin/com/hepai/mobile/ui/lumo`
  - `PackageName=com.hepai.mobile.ui.lumo`
  - `KotlinMultiplatform=false`
- 生成了：Theme / Color / Typography、Button、Surface、Text、Card、Chip、Slider、ProgressIndicators、IconButton，以及对应的 foundation 文件。
- 运行时依赖：`com.nomanr:composables` **1.1.0**（Slider 的滑块实现，Apache License 2.0）、Compose BOM 管理的 `material-ripple`。
- 主题：`HepaiLumoTheme` 的暗色令牌已改成 Hepai 品牌色（深色背景 + 荧光绿 primary），`HepaiTheme` 在外层同时提供 Lumo 主题和 Material 3 主题。
  - 生成后手动做了两处调整：`Theme.kt` 不再向全局提供 `LocalTextStyle`（避免 Lumo 的 16sp/24sp body 样式影响尚未迁移的 Material 3 文案），并修正了深色主题下文字选择手柄使用 light 颜色的问题。
  - `Color.kt` 的 `DarkColors` 是品牌色来源，和 `ui/theme/Theme.kt` 的 `HepaiColors` / Material 3 配色保持一致。
- 页面里使用 Lumo 的地方：
  - 主按钮（`HepaiPrimaryButton`）、对齐页顶部返回 / 更换素材、底部「参数」/「开始对齐」/取消/关闭按钮。
  - 首页最近项目卡片、选片抽屉的素材卡片、对齐结果里的映射曲线卡片。
  - 参数抽屉的可选 Chip。
  - 对齐进度条、加载转圈。
  - 时间线缩放 Slider（`TimelineZoomRow`）。
  - 选片抽屉关闭按钮、对齐页返回按钮。

## 为什么没有完全替换 Material 3

当前 Lumo UI 的组件覆盖不只包含按钮/卡片，也包含 ModalBottomSheet、TopBar、TextField 等。为了让本次改造可控：

- 弹层仍使用 Material 3 `ModalBottomSheet`（Lumo 的 ModalBottomSheet 依赖 `com.nomanr:composables` 的另一个 sheet 实现，替换涉及进出场与返回键行为，单独安排）。
- 大量正文和视频预览仍使用 Material 3 / 自定义 Canvas；它们与 Lumo 令牌共用同一套品牌色。
- 这保证了生成组件和现有播放器、Photo Picker、引擎任务互不影响。

## 重新生成 / 升级

插件任务在根工程注册：

```sh
cd /Users/lishengxie/video-align/hepai-mobile
./gradlew lumo --plugin-help --no-configuration-cache
./gradlew lumo --setup --no-configuration-cache
./gradlew lumo --add <Component> --no-configuration-cache
```

生成器**不会覆盖已存在的文件**；如果要重新生成某个组件，先删除对应文件再运行，或者手工合并。升级插件版本后，优先在临时分支里重新生成组件并对比后再替换。

## 许可

- Lumo UI：Apache License 2.0（[LICENSE](licenses/lumo-ui-APACHE-2.0.txt)）
- composables（Slider 运行时）：Apache License 2.0，Copyright 2024 nomanr
- 生成源码保留了 Lumo UI 的原始结构，并在 `Color.kt` / `Theme.kt` 中按本项目做了主题和布局调整。

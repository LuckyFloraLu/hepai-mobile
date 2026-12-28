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
- 主题：`HepaiLumoTheme` 的暗色令牌已改成 Hepai 品牌色（背景 `#0B0C0F`、surface `#1A1B20`、primary `#CEFA56`），`HepaiTheme` 在外层同时提供 Lumo 主题和 Material 3 主题。
  - 生成后手动做了以下调整：`Theme.kt` 不再向全局提供 `LocalTextStyle`（避免 Lumo 的 16sp/24sp body 样式影响尚未迁移的 Material 3 文案），并修正了深色主题下文字选择手柄使用 light 颜色的问题；`Button.kt` 的最小高度与 `IconButton.kt` 的命中尺寸改为 48dp（2026-12-27，满足触控目标要求）；参数选项不再使用 Lumo Chip，改由 `HepaiOptionPill` 自绘成设计稿的透明单选按钮（48dp 命中区、未选深灰底、选中荧光绿边和文字）；`Slider.kt` 的默认滑块颜色改为白色、活动滑轨荧光绿、非活动滑轨浅灰，贴合原型；`Typography.kt` 的 `label3` 从 10sp 提升到 11sp，避免误导信息性小字继续低于最小字号。
  - `Color.kt` 的 `DarkColors` 是品牌色来源，和 `ui/theme/Theme.kt` 的 `HepaiColors` / Material 3 配色保持一致。
- 页面里使用 Lumo 的地方：
  - 次级文本按钮（`HepaiTextButton`，用于更换视频、重置、取消等）、弹层关闭 / 对齐页返回图标按钮。
  - 选片抽屉的素材卡片、对齐结果里的映射曲线卡片；首页「最近练习」空态行已改为设计稿的裸列表行。
  - 对齐进度条、加载转圈。
  - 时间线缩放 Slider、对齐页播放进度、对齐设置的 ±N% 速度范围和速度变化上限 Slider、音频辅助的偏移 Slider。
  - 参数选项使用自绘透明按钮，不再使用生成的 Chip。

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

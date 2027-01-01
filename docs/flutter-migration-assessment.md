# 合拍移动端迁移 Flutter 成本评估

评估日期：2026-12-29。基于当前工作区（含未提交改动）和 [README](../README.md)、[handoff](handoff.md) 的实际实现，不含尚未规划的新功能。

## 结论

1. **Flutter 只能把「界面」变成一套，不能减少 iPhone 端的主要工作量。** 这个应用的难点是双路视频同步变速预览、按对齐映射导出、波形、姿态抽取、动作对齐引擎；这些都在 Android 原生层和 C++ 里，Flutter 没有对应替代品。换成 Flutter 后，iOS 端仍要从头写一遍 AVFoundation / MediaPipe / C++ 桥接。
2. **全量迁移 Flutter 的基准成本约 10 人月（区间 8–13 人月），2–3 人团队约 5–7 个月。** 其中 iOS 原生音视频与引擎占一半以上，重写 Android 界面本身只占约 1/4。
3. **如果目标只是「支持 iPhone」，不建议为此把 Android 全量重写成 Flutter。** 更省的路线是保留现有 Android 工程，单独做原生 iOS，并共享 C++ 对齐核心；如果长期一定要统一 UI，代码复用最多的方案是 Compose Multiplatform，而不是 Flutter。详见[路线对比](#路线对比)。
4. 如果 Flutter 是已经确定的团队/公司技术决策，那么**先做 2–3 周技术验证再全面开工**，不要直接启动界面重写。验证项见[下一步](#建议的下一步)。

## 现状盘点

| 项目 | 当前情况 |
| --- | --- |
| 平台 | 只有 Android。Kotlin + Jetpack Compose + Material 3，单模块 `:app`，minSdk 28 / targetSdk 36 |
| 自研 Kotlin | 主代码约 10,080 行（不含 4,459 行 Lumo 生成组件） |
| 其中 UI / 状态 | 约 8,000 行：首页、选片抽屉、对齐工作台、结果页、导出页、完成页，以及 `HepaiViewModel` |
| 其中引擎 / 媒体 / 导出 | 约 1,500 行：Media3 双路播放、`FrameExtractor` 抽帧、MediaPipe PoseLandmarker、音频波形 / 帧条带、Media3 Transformer 导出 |
| 其中纯逻辑 | 约 1,000 行：时间映射、选区、音频对齐、导出范围、预览速度曲线、重复对齐规则 |
| C++ 核心 | 1,267 行（types / pose / alignment / mapping / timing）+ JNI 223 行；HiGHS 1.12 只编了 3 个 Android ABI 的静态库 |
| 模型与依赖 | MediaPipe Tasks Vision 1.4.0、Media3 1.11.2、`pose_landmarker_full.task` 9.4 MB |
| 测试 | 66 个：55 个 JVM 单测 + 11 个 instrumented 测试（其中 4 个在 README 中列出，含引擎 golden、导出、波形） |
| 未完成 | 项目持久化、持久化素材权限、真机长视频/4K 验证、R8 与正式签名、平板/横屏 |

判断依据：git 历史只有 3 天；如果最终确定要跨平台，现在是重做成本最低的时点，之后每加一个功能，迁移成本都会继续增加。

## 为什么 Flutter 省不了

| 能力 | Android 现状 | Flutter 后 iOS 需要什么 |
| --- | --- | --- |
| 双路视频预览 + 小窗拖动 / 缩放 / 点击交换 | 两个 ExoPlayer TextureView 加自定义叠层 | AVPlayer 双实例 + 自定义 UIKit/Flutter 叠层；同步、变速映射、音频焦点全部自己处理 |
| 双轨时间线 + 音频轴 | Compose 手势与自绘 | Flutter 可重写；波形数据、拖动、偏移规则从 Kotlin 移植 |
| 按映射实时变速预览 | ExoPlayer `PlaybackParameters` 按映射调速并纠偏 | AVPlayer `rate` 需自建周期性纠偏；帧精度弱于 ExoPlayer，可能要做 `AVSampleBufferDisplayLayer` |
| 姿态抽取 | Media3 `FrameExtractor` + MediaPipe Android | AVAssetReader 按 5/10/15 fps 抽帧 + MediaPipe iOS，重写旋转、缺帧、GPU/CPU 回退逻辑 |
| 对齐计算 | JNI + HiGHS 静态库 | 重新编译 HiGHS iOS 版本，JNI 换成 ObjC++ 桥 |
| 导出 | Media3 Transformer，逐段 `SpeedProvider` + 双轨音频 + 黑场 gap + 写入相册 | AVAssetReader/Writer 或 AVFoundation Composition 重写；Media3 没有 iOS 版本，逐段变速语义也不能直接照搬 |
| 选片 / 保存相册 / 分享 | Photo Picker、MediaStore、Share Intent | PHPicker、Photos 写入、UIActivityViewController，另做权限与隐私清单 |
| Flutter 侧 | — | 平台通道、视频纹理 / PlatformView、生命周期、后台处理、大数组传输 |

关键点：Flutter 生态已经有基于 Media3 / AVFoundation 的剪辑插件（例如 [`native_video_editor`](https://pub.dev/packages/native_video_editor)、[`pro_video_editor`](https://github.com/hm21/pro_video_editor)），能覆盖裁剪、单段变速、静音、合并音轨、缩略图等基础能力。但本应用需要的是「按时间映射连续变速 + 双音源带偏移混音 + 前导黑场 + 导出范围」的组合，以及双路同步预览，这些插件只能作为基础或被改造的对象，不能直接替代。采用时还要承担第三方维护、性能、许可和长期可控性的风险。

## 目标架构

```text
Flutter (Dart)
  ├─ 页面 / 状态 / 时间轴交互 / 纯逻辑
  └─ 平台通道
        ├─ Android 适配层：现有 Media3 / MediaPipe / JNI（改动较小）
        └─ iOS 适配层：AVFoundation / MediaPipe iOS / ObjC++ 桥（全新）
              └─ 两端共享：C++ 对齐核心 + HiGHS + JSON 契约 + 测试夹具
```

C++ 核心和算法契约可以保留；不能直接复用的是 Compose 界面、Media3 和 Android 的媒体管线。

## 工作量估算

单位：人日（1 人日 ≈ 8 小时，按 20 人日 ≈ 1 人月）。仅估算工程投入，不含设计改版、产品和 Apple 审核等待时间。

| 工作包 | 内容 | 乐观 | 基准 | 悲观 |
| --- | --- | ---: | ---: | ---: |
| A. 架构与边界 | Flutter 工程、插件接口、生命周期、数据契约、大数组/视频Surface 方案 | 6 | 10 | 14 |
| B. Flutter UI / 状态 | 重写约 8,000 行 Compose：首页、选片、工作台、结果、导出、完成页；移植约 1,000 行纯逻辑和单测 | 35 | 48 | 62 |
| C. Android 原生适配 | Media3 / MediaPipe / JNI 封装成插件，处理线程、URI 权限、取消、音量、后台暂停 | 18 | 26 | 34 |
| D. iOS 原生能力 | C++/HiGHS 构建与桥接 8–12；姿态 10–15；双路同步预览 20–30；导出 20–30；波形/帧条带/元数据 8–12；选片/相册/分享 5–8 | 71 | 89 | 107 |
| E. iOS 工程 | Xcode 工程、签名、隐私清单、TestFlight、App Store 提交 | 5 | 7 | 9 |
| F. 双端验证与发布 | 纯逻辑/映射一致性与帧级导出对照、真机兼容、性能、包体、回归 | 20 | 28 | 40 |
| **合计** | | **155** | **208** | **266** |

- 合计约 **8–13 人月，基准约 10 人月**。
- 如果团队此前没有 Flutter 经验，再加 15–25 人日学习与踩坑成本（不在上表内）。
- 若能把 iOS 导出建立在一个可改造的原生剪辑插件上，D 包乐观可再省 1–2 人月；但验证插件是否支持逐段变速和双音轨，本身也需要 1–2 周。
- 按内部综合成本 3–6 万元/人月粗算，基准投入量级约 30–60 万元；另需苹果开发者年费、测试机、CI 等硬件与运营成本。

### 日历时间

| 团队配置 | 预计日历周期 | 关键制约 |
| --- | --- | --- |
| 1 名资深移动工程师 | 约 9–12 个月 | iOS 音视频栈串行推进 |
| 2 人：1 名 Flutter/Android + 1 名 iOS | 约 6–8 个月 | iOS 原生能力（D 包）是关键路径 |
| 3 人：2 名 iOS + 1 名 Flutter | 约 5–6 个月 | 预览/导出/姿态可以并行，但真机验证仍有限 |

日历估算已包含界面重写与 iOS 原生的并行；如果先做完界面再开始 iOS，时间会接近直接相加。

## 路线对比

| 路线 | 一次性投入 | 与现有 Android 的关系 | 长期维护 | 主要风险 |
| --- | --- | --- | --- | --- |
| **Flutter 全量迁移** | 约 8–13 人月（基准 10） | 重写约 8,000 行 UI/状态；保留 C++ 核心，Android 媒体层需封装 | 一套 UI，平台层两端各一套 | iOS 音视频重写；双端平台通道维护；Flutter 与原生视频表面/手势磨合 |
| **保留 Android，原生 iOS（SwiftUI + AVFoundation）** | 约 6.5–11 人月（基准约 8.5） | Android 零改动；只新增 iOS | 两套 UI，平台能力各自维护 | 两套 UI 长期分叉；但每端体验最好、调试最直接 |
| **Compose Multiplatform** | 约 6–10 人月（基准约 8；其中 UI 迁移 15–25 人日、KMP 平台抽象 10–15 人日） | 大部分 Compose UI 可沿用，改 `expect/actual`；iOS 端媒体仍需原生实现 | 一套 Kotlin UI，接近单一语言栈 | iOS 侧手势/性能/视频层互操作需要验证；团队需要 KMP 经验 |
| 只做 Flutter 且只跑 Android | 约 3–4 人月 | 全部重写，只替换 UI 层 | 为未来 iOS 铺路但不能验证 iOS | 投入后没有获得 iOS 能力，最不推荐 |

Compose Multiplatform 的 iOS 目标从 2025 年起已经稳定（当前版本持续发布，见 [JetBrains 公告](https://blog.jetbrains.com/kotlin/2026/12/compose-multiplatform-turns-5-stories-from-the-team-and-the-community/)），因此「唯一 UI 技术栈」这个目标不必只能选 Flutter。它保留现有 Compose 代码的程度最高，但前提是团队接受 Kotlin 跨端，并接受 iOS 原生媒体层仍需手写。

## 建议

1. **如果要把 iPhone 作为正式产品，而不是只做验证版**：优先「保留 Android + 原生 iOS」，或「Compose Multiplatform 统一 UI」。这两条路都比全量迁移 Flutter 少付一次 Android 界面重写的成本，且不改变 iOS 难点的投入。
2. **如果 Flutter 是团队既定方向**（已有 Flutter 基建/人员、或明确要求一套 UI）：可以做，按上面 10 人月基准立项。但要把预算放在 iOS 原生媒体能力上，并明确接受「Android UI 重写 + 双端原生层长期维护」这两项额外成本。
3. **无论选哪条路，先做 2–3 周技术验证 spike**，用真机/真素材而不是 mock 验证 iOS 端四个最高风险点；spike 不通过前不要批量迁移界面。
4. 如果继续用当前 AI 辅助开发节奏，编码时间会明显压缩，但真机、长视频性能、AVFoundation 导出边界、App Store 审核这些环节不会同比压缩。上面的估算是按常规资深工程师团队校准的；AI 辅助可以让编码和测试编写阶段更快，但不能把 iOS 媒体适配的验证风险当作零。

## 建议的下一步（2–3 周 spike）

目标：用最小代码确认 iOS 路线可行，并给出可信的后续排期。

1. **C++ / HiGHS iOS 构建**：交叉编译 arm64 真机 + 模拟器库，将 JNI 桥替换为 ObjC++ 桥，跑通现有 `smoothTiming` golden 用例，比较目标函数、约束和各控制点映射。
2. **MediaPipe iOS 一致性**：用现有 3 秒夹具，在 iOS 上跑 5/10/15 fps 抽帧 + 姿态 + C++ 对齐，和 Android / 桌面基线比较检测率、mapping、cost；记录 CPU/GPU、耗时、内存。
3. **导出原型**：取 10 秒素材，验证「分段变速 + 前导黑场 + 双音源带偏移混音 + 指定范围」的 AVFoundation 导出；检查时长、音画同步、帧取样与 Android Media3 输出是否一致。
4. **预览原型**：双路 AVPlayer 按映射变速 + 小窗叠层，测 30 秒播放的漂移、CPU、发热和后台切换。
5. **Flutter 表面集成**：验证视频画面在 Flutter 中走纹理/PlatformView 时，小窗拖动缩放手势和双路同步是否满足要求；不满足就换方案（这会影响 B/C 包）。
6. **选型结论**：基于以上结果，在 Flutter / Compose Multiplatform / 原生 iOS 之间做最终决定，并输出分期计划和验收标准。

通过标准建议定为：iOS 对齐结果与 Android 在既有误差内一致；10 秒导出时长误差 < 1 帧、音画偏差在可接受范围；双路预览 30 秒漂移不造成肉眼可见错位；包体和处理耗时满足真机可用。

## 假设与边界

- 按「延续当前产品范围，不做新功能」估算；项目持久化、自定义配乐、横屏/平板等「未完成」项不计入。
- 估算以当前工作区和现有依赖版本为准；依赖升级、Xcode 大版本、iOS 最低版本要求变化会影响结果。
- iOS 最低版本建议先按 iOS 15/16 评估（受 MediaPipe 与第三方依赖约束），最终在 spike 中定稿。
- 未包含苹果开发者账号费用、测试机、CI 机器、设计改版、市场与运营成本。
- 桌面项目 `../hepai` 已有 C++ FFmpeg + Metal 媒体后端（macOS / Windows），理论上可把导出与部分预览迁移到 iOS，从而不只依赖 AVFoundation。但它是独立进程 / HTTP 服务架构，iOS 需要改为进程内，并重新构建 FFmpeg、MediaPipe、OpenH264/Kvazaar 等 iOS 依赖（同时处理 LGPL 与 App Store 合规）。本估算**没有**假定复用这条管线，D 包按 AVFoundation 路线计算；如果考虑复用，应单独做一个 spike 对比，可能改变导出部分的实现分工与成本。
- 工作量区间是基于类似复杂度应用的经验估算，误差约 ±30%–40%；spike 的作用就是把其中最大的不确定性变成实测数据。

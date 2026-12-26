# HiGHS 流畅对齐（smooth-v1）

移动端已经接入桌面 `hepai` 的 HiGHS 流畅映射。本文只描述**计算 + 结果层**：结果曲线 / 统计使用流畅映射，预览尚未回写为变速率播放。

## 原生侧

- `mapping.cpp`、`timing.cpp` 从桌面 `hepai` 原样复制到 `app/src/main/cpp/core/`。
- `timing.cpp` 依赖 HiGHS 1.12.0；构建产物、头文件、许可与重建脚本见
  [third_party/highs/README.md](../app/src/main/cpp/third_party/highs/README.md)。
- `hepai_jni.cpp` 新增 `NativeAligner.smoothTiming(requestJson)`。请求 JSON：
  - `mapping`（原始 reference/practice 数组）
  - `referenceDuration`、`practiceDuration`
  - `practiceStart`、`practiceEnd`（当前原片选区）
  - `minRate`、`maxRate`、`maxRateChange`
- JNI 内部构造与桌面 `/timing` 相同的文档，调用 `prepare_timing` / `alignment_map`，返回：
  - `mapping`（应用有效速度策略后的映射）
  - `average`、`min_speed`、`max_speed`
  - `max_offset`
  - `fallback`、`issues`
- 桌面 `smooth-v1` 的默认规则：局部速度限制在平均速度的 `80%–120%`，速度变化上限 `0.5/s`（相对平均速度/秒）。这三个值在移动端参数面板可调。

## 移动端结果策略

- **流畅优先**（默认）：调用 JNI 的 `smoothTiming`；结果曲线使用得到的平滑映射。
- **精确对齐**：沿用原始模型映射，不调用 HiGHS，不限制局部速度。
- 结果界面显示模式、所选速度策略、实际平均速度、局部速度范围、最大偏移、受限段数量、fallback 提示；曲线同时画出原始映射（灰）和平滑映射（亮色）。
- 只切换模式或改速度参数时，如果模型输入（素材、区间、fps、镜像）未变，ViewModel 复用上次的**原始模型结果**，只重算 timing，不重新抽姿态/跑 MediaPipe。改区间或素材会清空这个缓存。
- 预览、时间线和导出目前**没有应用**这个映射。播放仍是原来的共享播放头 / 音频偏移逻辑；变速率预览属于下一阶段。

## 许可

- HiGHS 1.12.0：MIT，许可见 [docs/licenses/highs-MIT.txt](licenses/highs-MIT.txt) 和 `third_party/highs/LICENSE.txt`。
- hepai 原生核心源码沿用 `app/src/main/cpp/LICENSE`（MIT）。

## 验证

- `EnginePipelineTest.smoothTimingMatchesDesktop` 使用桌面生成的 `timing-golden.json` 对照平滑映射 / 速度统计 / issues。
- `ModelTimingTest` 覆盖速度策略校验和精确模式回退原始映射。
- 模拟器 UI 验证了默认流畅、精确切换、速度范围/变化上限调整、重置默认值、以及只重算 timing 的快速重应用。

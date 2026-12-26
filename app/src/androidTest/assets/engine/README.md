# 引擎探测测试素材

这些文件只存在于 androidTest APK，不会打进正式应用 APK。

- `reference.mp4`、`practice.mp4`：来自 `hepai/artifacts/fixtures/` 的 3 秒测试夹具，
  用于跑通「FrameExtractor → MediaPipe → JNI → 映射」链路，并与桌面版比对。
- `desktop-golden.json`：用桌面版后端处理同一对夹具的结果，参数为
  `fps=10`、`mirror=auto`、参考/原片区间均为 `0–3s`。其中保存了桌面版的姿态序列，
  以及桌面版原始对齐 `mapping / cost / mirrored`，用于验证同一个姿态输入在 Android
  JNI 核心上得到相同的映射。

要重新生成 golden 文件，需要先启动桌面后端，依次 `POST /inputs` 导入两段夹具、`POST /jobs`
执行对齐，然后取 `/jobs/<id>` 和 `/jobs/<id>/skeletons` 的返回结果合并。

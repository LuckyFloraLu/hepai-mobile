# 智能对齐真机对照

测试包沿用 release 配置，使用单独包名和本机调试签名。测试不访问用户相册。每轮先清空姿态缓存，用示范前 10 秒和练习前 12 秒做自动镜像对齐，再把镜像改为同侧，最后把练习选区缩短为 11 秒。三个场景分别计时。计时从调用引擎到得到自然流畅映射为止，包含初始化、解码、姿态推理、匹配、解析、平滑，排除素材复制、界面刷新和视频导出。解码和推理有重叠，不能将二者的耗时相加。

## 本轮实测

设备是 OnePlus 8T（KB2000），Android 16，采样率 10 fps，使用 MediaPipe Pose Full 和 GPU delegate。解码压力素材为 1080 × 1920、30 fps，由上文的命令生成。基线和优化版各连续测三轮，九组原始匹配输出及平滑后的时间轴逐字段一致。

| 场景 | 优化前（中位数，范围） | 优化后（中位数，范围） | 耗时下降 |
|---|---:|---:|---:|
| 首次对齐：示范 10 秒、练习 12 秒 | 167.98 秒（160.90–167.98） | 22.36 秒（13.99–23.23） | 86.69% |
| 只把镜像从自动改为同侧 | 167.43 秒（164.13–167.94） | 19 毫秒（9–29） | 99.99% |
| 只把练习选区缩短 1 秒 | 169.63 秒（168.63–171.69） | 11.00 秒（9.89–11.07） | 93.51% |

优化版首次对齐的两轨姿态阶段中位数分别是 10.41 秒和 11.93 秒。只改镜像时两轨姿态都直接复用，只有 19 毫秒用于重算匹配和时序。缩短练习选区时示范姿态复用，只重新提取练习轨。

这组数据来自优化前后各一次完整测量，手机保持同一套 1080p 素材和相同的三轮顺序。首次试跑因测速包被系统启动器移除而中断，没有用于对照。绝对耗时受手机状态影响：更早的一次试跑中，同样的基线首次对齐约 99 秒，重新测试时为 168 秒。因此上表用同状态的基线和候选版本对比，比例是本轮结果，不代表所有设备的固定提速倍数。测试包验证后已从手机移除，安装前后的正式版和用户数据未被测试包修改。

## 复测

默认素材为应用自带的 360 × 640、30 fps 演示视频。使用以下命令制作 1080 × 1920 解码压力样本，画面内容来自相同的演示视频，无法代表原生高清素材的细节。基线和候选版本应使用相同的文件。

```sh
mkdir -p artifacts/oneplus-perf/assets/hd
for name in reference practice; do
  ffmpeg -y -i "app/src/main/assets/demo/$name-20s.mp4" -an -vf scale=1080:1920 \
    -pix_fmt yuv420p -c:v libx264 -preset veryfast -crf 19 -g 90 \
    "artifacts/oneplus-perf/assets/hd/$name.mp4"
done
```

为两个版本各执行一次以下命令，分别使用 before.txt 和 after.txt 保存结果。选择设备时设置 ANDROID_SERIAL。使用原尺寸时去掉 `-e hd true`。

```sh
./gradlew -PhepaiBenchmark :app:assembleBenchmark :app:assembleBenchmarkAndroidTest
adb install -r -t app/build/outputs/apk/benchmark/app-arm64-v8a-benchmark.apk
adb install -r -t app/build/outputs/apk/androidTest/benchmark/app-benchmark-androidTest.apk
adb shell am instrument -w -r -e class com.hepai.mobile.engine.AlignmentBenchmarkTest \
  -e hd true -e rounds 3 com.hepai.mobile.benchmark.test/androidx.test.runner.AndroidJUnitRunner \
  > artifacts/oneplus-perf/after.txt
python3 scripts/compare-alignment.py artifacts/oneplus-perf/before.txt artifacts/oneplus-perf/after.txt
```

对照脚本检查每一轮完整的原始匹配输出及平滑后的两条时间轴。输出相同只能证明样本没有发生回归，无法说明动作匹配的绝对误差。若输出不同，脚本会失败并列出变化字段。

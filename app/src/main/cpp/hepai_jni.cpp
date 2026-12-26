#include "hepai/core.hpp"
#include <jni.h>
#include <algorithm>
#include <cmath>
#include <exception>
#include <string>
#include <utility>
#include <vector>

using namespace hepai;

namespace {
constexpr size_t kLandmarks = 33;
constexpr size_t kPointFields = 6;

PoseSequence to_pose(JNIEnv* env, jdoubleArray timesArray, jfloatArray pointsArray, jint width,
                     jint height) {
  if (timesArray == nullptr || pointsArray == nullptr)
    throw std::invalid_argument("姿态数组为空");
  if (width <= 0 || height <= 0) throw std::invalid_argument("分析帧尺寸无效");
  const jsize count = env->GetArrayLength(timesArray);
  if (count <= 0) throw std::invalid_argument("没有姿态采样");
  const jsize fields = env->GetArrayLength(pointsArray);
  if (fields != count * static_cast<jsize>(kLandmarks * kPointFields))
    throw std::invalid_argument("姿态数组尺寸不匹配");

  PoseSequence seq;
  seq.t.resize(static_cast<size_t>(count));
  seq.width = width;
  seq.height = height;
  env->GetDoubleArrayRegion(timesArray, 0, count, seq.t.data());
  std::vector<float> flat(static_cast<size_t>(fields));
  env->GetFloatArrayRegion(pointsArray, 0, fields, flat.data());
  if (env->ExceptionCheck()) throw std::runtime_error("读取姿态数组失败");

  seq.frames.resize(seq.t.size());
  size_t at = 0;
  for (auto& frame : seq.frames) {
    for (auto& point : frame) {
      point.x = flat[at++];
      point.y = flat[at++];
      point.confidence = flat[at++];
      point.wx = flat[at++];
      point.wy = flat[at++];
      point.wz = flat[at++];
    }
  }
  seq.validate();
  return seq;
}

void require_quality(const Json& q) {
  if (q.at("detection_rate").get<double>() < .2 ||
      q.at("visible_rate").at("torso").get<double>() < .2)
    throw std::invalid_argument("人体检测率不足，请选择人物清晰的片段");
}

void require_features(const Features& features) {
  size_t usable = 0;
  for (const auto& row : features) {
    size_t finite = 0;
    for (double value : row) finite += std::isfinite(value);
    usable += finite >= 3;
  }
  if (usable < 5 || usable < double(features.size()) * .2)
    throw std::invalid_argument("缺少足够的有效人体关键点，请选择人物清晰的片段");
}

std::string read_string(JNIEnv* env, jstring value) {
  if (value == nullptr) return "no";
  const char* text = env->GetStringUTFChars(value, nullptr);
  if (text == nullptr) throw std::runtime_error("读取字符串失败");
  std::string result(text);
  env->ReleaseStringUTFChars(value, text);
  return result;
}

void throw_java(JNIEnv* env, const std::exception& error) {
  if (env->ExceptionCheck()) return;
  jclass type = env->FindClass("java/lang/IllegalStateException");
  if (type != nullptr) {
    env->ThrowNew(type, error.what());
    env->DeleteLocalRef(type);
  }
}
} // namespace

extern "C" JNIEXPORT jstring JNICALL Java_com_hepai_mobile_engine_NativeAligner_align(
    JNIEnv* env, jobject, jdoubleArray referenceTimes, jfloatArray referencePoints,
    jint referenceWidth, jint referenceHeight, jdoubleArray practiceTimes,
    jfloatArray practicePoints, jint practiceWidth, jint practiceHeight, jdouble referenceStart,
    jdouble referenceEnd, jdouble fps, jstring mirrorValue) {
  try {
    auto reference = to_pose(env, referenceTimes, referencePoints, referenceWidth, referenceHeight);
    auto practice = to_pose(env, practiceTimes, practicePoints, practiceWidth, practiceHeight);
    if (!std::isfinite(referenceStart) || !std::isfinite(referenceEnd) || referenceStart < 0 ||
        referenceEnd - referenceStart < .5 || !std::isfinite(fps))
      throw std::invalid_argument("参考分析区间无效");
    const std::string mirror = read_string(env, mirrorValue);
    if (mirror != "no" && mirror != "yes" && mirror != "auto")
      throw std::invalid_argument("镜像参数无效");

    Json referenceQuality = quality(reference);
    Json practiceQuality = quality(practice);
    require_quality(referenceQuality);
    require_quality(practiceQuality);

    auto referenceClean = clean(reference);
    auto practiceClean = clean(practice);
    auto referenceFeatures = features(referenceClean);
    auto practiceFeatures = features(practiceClean);
    require_features(referenceFeatures);
    require_features(practiceFeatures);

    std::vector<std::pair<double, double>> bounds{{referenceStart, referenceEnd}};
    auto matched = two_stage(referenceFeatures, practiceFeatures, referenceClean.t, bounds, mirror,
                             .6, {}, false);
    Mapping mapping = build_mapping(referenceClean.t, practiceClean.t, matched.alignment);

    Json warnings = Json::array(
        {"整段参考区间都会参与匹配；不同动作或无对应的结尾也可能被强制匹配，请检查时间映射并调整区间。"});
    const double worst =
        std::min(referenceQuality.at("detection_rate").get<double>(),
                 practiceQuality.at("detection_rate").get<double>());
    if (worst < .8) warnings.push_back("部分区间人物检测率偏低，对齐结果可能不可靠。");
    if (matched.alignment.cost > 1.5) warnings.push_back("动作差异较大，请检查动作、镜像设置和区间。");

    Json out = {
        {"mapping", mapping},
        {"cost", matched.alignment.cost},
        {"mirrored", matched.mirrored},
        {"mirror_ratio", matched.ratio},
        {"coarse_cost", matched.coarse_cost},
        {"quality", Json::array({referenceQuality, practiceQuality})},
        {"samples", {{"reference", referenceClean.t.size()}, {"practice", practiceClean.t.size()}}},
        {"fps", fps},
        {"warnings", warnings},
    };
    const std::string text = out.dump();
    return env->NewStringUTF(text.c_str());
  } catch (const std::exception& error) {
    throw_java(env, error);
    return nullptr;
  }
}

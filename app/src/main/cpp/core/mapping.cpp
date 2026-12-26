#include "hepai/core.hpp"
#include <algorithm>
#include <cmath>
#include <map>
#include <set>
namespace hepai {
Json source_range(const Json &d) {
  if (!present(d, "mapping") || !present(d, "model") || !present(d["model"], "sourceRange"))
    return nullptr;
  auto r = d["model"]["sourceRange"];
  double a = r.at("start"), b = r.at("end");
  if (!present(d, "practice") || !std::isfinite(a) || !std::isfinite(b) || a < 0 || a >= b ||
      b > real(d["practice"], "duration"))
    throw std::invalid_argument("原片保留区间无效");
  return r;
}
Json target_media(const Json &d) {
  bool audio = false;
  if (present(d, "manualRange") && present(d["manualRange"], "target"))
    audio = d["manualRange"]["target"] == "audio";
  else if (!present(d, "mapping") && !present(d, "model") &&
           d.value("anchors", Json::array()).empty() && !present(d, "manualRange"))
    audio = d.value("alignmentTarget", Json()) == "audio";
  return d.value(audio ? "audio" : "reference", Json());
}
Mapping precise_map(const Json &d) {
  Mapping m;
  bool aligned = present(d, "mapping") || !d.value("anchors", Json::array()).empty() ||
                 present(d, "manualRange");
  auto target = target_media(d);
  double duration = target.is_null() ? 0. : real(target, "duration");
  if (!present(d, "practice"))
    throw std::invalid_argument("请先导入原视频");
  double length = d["practice"].at("duration");
  if (present(d, "mapping"))
    m = d["mapping"].get<Mapping>();
  else if (!aligned)
    m = {{0., length}, {0., length}};
  else {
    const auto &a = present(d, "manualRange") ? d["manualRange"] : d.at("analysis");
    double r0 = a.at("refStart"), r1 = real(a, "refEnd", duration), p0 = a.at("practiceStart"),
           p1 = real(a, "practiceEnd", length);
    if (target.is_null() || r0 < 0 || r0 >= r1 || r1 > duration || p0 < 0 || p0 >= p1 ||
        p1 > length)
      throw std::invalid_argument("请选择有效的参考与原视频区间");
    m = {{r0, r1}, {p0, p1}};
  }
  m.validate();
  auto &x = m.reference;
  auto &y = m.practice;
  if (x.front() < 0 || (aligned && (target.is_null() || x.back() > duration + 1e-6)))
    throw std::invalid_argument("参考时间超出素材范围");
  auto bounds = source_range(d);
  std::map<double, double> points = {
      {x.front(), bounds.is_null() ? y.front() : double(bounds["start"])},
      {x.back(), bounds.is_null() ? y.back() : double(bounds["end"])}};
  std::set<double> seen;
  for (auto &a : d.value("anchors", Json::array())) {
    double r = a.at("reference"), p = a.at("practice");
    if (!std::isfinite(r) || !std::isfinite(p) || r < x.front() || r > x.back() ||
        !seen.insert(r).second)
      throw std::invalid_argument("手工对齐点无效或重复");
    points[r] = p;
  }
  std::vector<double> ax, ay, xx = x;
  double last = -INFINITY;
  for (auto [r, p] : points) {
    if (p < last || p < 0 || p > length)
      throw std::invalid_argument("对齐点必须单调且位于原视频范围内");
    last = p;
    ax.push_back(r);
    ay.push_back(p);
    xx.push_back(r);
  }
  xx = unique_sorted(xx);
  Mapping out{xx, {}};
  for (double t : xx) {
    size_t i = std::min(
        ax.size() - 2,
        size_t(std::max<ptrdiff_t>(0, std::upper_bound(ax.begin(), ax.end(), t) - ax.begin() - 1)));
    double a = interpolate(ax[i], x, y), b = interpolate(ax[i + 1], x, y);
    double amount =
        b - a > 1e-9 ? (interpolate(t, x, y) - a) / (b - a) : (t - ax[i]) / (ax[i + 1] - ax[i]);
    out.practice.push_back(ay[i] + amount * (ay[i + 1] - ay[i]));
  }
  out.validate();
  if (out.practice.front() < 0 || out.practice.back() > length + 1e-6)
    throw std::invalid_argument("修正映射超出原视频范围");
  return out;
}
Json replacement_context(const Json &d, const Json &i) {
  auto out = d;
  out.erase("replacements");
  out["reference"] = i.at("reference");
  bool audio = i["reference"].value("kind", std::string()) == "audio";
  out["alignmentTarget"] = audio ? "audio" : "video";
  if (audio)
    out["audio"] = i["reference"];
  for (const char *k : {"analysis", "mapping", "model", "timing", "anchors", "manualRange"})
    out[k] = i.value(k, Json());
  if (out["anchors"].is_null())
    out["anchors"] = Json::array();
  return out;
}
Json replacement_plan(const Json &d) {
  if (!present(d, "practice") || !present(d, "replacements"))
    throw std::invalid_argument("替换段或原视频不存在");
  auto items = d["replacements"];
  if (items.size() > 128)
    throw std::invalid_argument("替换片段数量超出上限");
  std::sort(items.begin(), items.end(), [](auto &a, auto &b) {
    return double(a.at("sourceStart")) < double(b.at("sourceStart"));
  });
  std::set<std::string> ids;
  double cursor = 0, output = 0, length = d["practice"]["duration"];
  Json plan = Json::array();
  auto append = [&](Json id, double a, double b, Mapping m) {
    double duration = m.reference.back() - m.reference.front(), origin = m.reference.front();
    for (double &t : m.reference)
      t = output + t - origin;
    plan.push_back({{"id", id},
                    {"sourceStart", a},
                    {"sourceEnd", b},
                    {"start", output},
                    {"end", output + duration},
                    {"mapping", m}});
    output += duration;
  };
  for (auto &i : items) {
    std::string id = i.at("id");
    double a = i.at("sourceStart"), b = i.at("sourceEnd");
    if (id.empty() || !ids.insert(id).second || !std::isfinite(a) || !std::isfinite(b) || a < 0 ||
        a >= b || b > length || a < cursor - 1e-7)
      throw std::invalid_argument("替换片段标识、范围或重叠无效");
    if (i["reference"].value("kind", std::string()) == "audio" && present(i, "model"))
      throw std::invalid_argument("音频目标不能包含动作模型结果");
    auto m = alignment_map(replacement_context(d, i));
    if (std::abs(m.practice.front() - a) > 1e-7 || std::abs(m.practice.back() - b) > 1e-7)
      throw std::invalid_argument("替换片段端点与原片区间不一致");
    if (a > cursor + 1e-7)
      append(nullptr, cursor, a, {{0., a - cursor}, {cursor, a}});
    append(id, a, b, std::move(m));
    cursor = b;
  }
  if (cursor < length - 1e-7)
    append(nullptr, cursor, length, {{0., length - cursor}, {cursor, length}});
  return plan;
}
Mapping effective_map(const Json &d) {
  if (!present(d, "replacements"))
    return alignment_map(d);
  Mapping m;
  for (auto &p : replacement_plan(d)) {
    auto part = p["mapping"].get<Mapping>();
    for (size_t i = 0; i < part.reference.size(); ++i) {
      double r = part.reference[i], v = part.practice[i];
      if (!m.reference.empty() && std::abs(r - m.reference.back()) < 1e-7) {
        if (std::abs(v - m.practice.back()) > 1e-7)
          throw std::invalid_argument("替换片段连接不连续");
        continue;
      }
      m.reference.push_back(r);
      m.practice.push_back(v);
    }
  }
  m.validate();
  return m;
}
Mapping export_mapping(const Mapping &m, const Json &o) {
  m.validate();
  std::string format = o.is_null() ? "mp4" : o.value("format", std::string("mp4"));
  if (format != "mp4" && format != "mov")
    throw std::invalid_argument("导出格式仅支持 MP4 或 MOV");
  constexpr double maximum_export_seconds = 4 * 60 * 60;
  double duration = m.reference.back() - m.reference.front(),
         start = o.is_null() ? 0 : real(o, "start"),
         end = o.is_null() ? duration : real(o, "end", duration);
  if (!std::isfinite(start) || !std::isfinite(end) || start < 0 || start >= end ||
      end - start > maximum_export_seconds + 1e-7)
    throw std::invalid_argument("导出范围无效或超过最长 4 小时");
  double origin = m.reference.front(), a = origin + start, video_end = m.reference.back(),
         b = origin + end;
  Mapping out{{a}, {interpolate(a, m.reference, m.practice)}};
  // A range that ends after the video retains its result-clock length. The
  // renderer turns the tail into black frames; keeping the practice value flat
  // also lets the audio plan continue the accompaniment and then fall to silence.
  for (size_t i = 0; i < m.reference.size(); ++i)
    if (m.reference[i] > a && m.reference[i] < std::min(b, video_end)) {
      out.reference.push_back(m.reference[i]);
      out.practice.push_back(m.practice[i]);
    }
  double base_end = std::min(b, video_end);
  if (base_end > out.reference.back()) {
    out.reference.push_back(base_end);
    out.practice.push_back(interpolate(base_end, m.reference, m.practice));
  }
  if (b > base_end) {
    out.reference.push_back(b);
    out.practice.push_back(out.practice.back());
  }
  if (out.reference.size() < 2) {
    out.reference.push_back(b);
    out.practice.push_back(out.practice.front());
  }
  return out;
}
} // namespace hepai

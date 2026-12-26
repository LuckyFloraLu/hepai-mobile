#include "hepai/core.hpp"
#include <Highs.h>
#include <algorithm>
#include <cmath>
#include <map>
#include <set>
namespace hepai {
namespace {
constexpr double tol = 1e-6;
struct Fixed {
  std::vector<double> x, y;
  double g;
};
void policy(const Json &t) {
  double lo = t.at("minRate"), hi = t.at("maxRate"), acc = t.at("maxRateChange");
  if (!std::isfinite(lo) || !std::isfinite(hi) || !std::isfinite(acc) || lo <= 0 || lo > 1 ||
      hi < 1 || acc <= 0)
    throw std::invalid_argument("流畅策略参数无效");
}
Mapping raw(const Json &d) {
  if (!present(d, "reference") || !present(d, "practice"))
    throw std::invalid_argument("流畅对齐需要参考视频和原片");
  auto m = d.at("mapping").get<Mapping>();
  if (m.reference.size() > 20000 || m.reference.front() < 0 ||
      m.reference.back() > real(d["reference"], "duration") + tol || m.practice.front() < 0 ||
      m.practice.back() > real(d["practice"], "duration") + tol)
    throw std::invalid_argument("模型时间映射超出素材范围");
  return m;
}
Fixed fixed(const Json &d, const Mapping &m) {
  auto range = source_range(d);
  std::map<double, double> p = {
      {m.reference.front(), range.is_null() ? m.practice.front() : double(range["start"])},
      {m.reference.back(), range.is_null() ? m.practice.back() : double(range["end"])}};
  std::set<double> seen;
  for (auto &a : d.value("anchors", Json::array())) {
    double r = a.at("reference"), v = a.at("practice");
    if (!std::isfinite(r) || !std::isfinite(v) || r < m.reference.front() ||
        r > m.reference.back() || v < 0 || v > real(d["practice"], "duration") ||
        !seen.insert(r).second)
      throw std::invalid_argument("对齐点无效、重复或超出范围");
    p[r] = v;
  }
  Fixed f;
  for (auto [x, y] : p) {
    f.x.push_back(x);
    f.y.push_back(y);
  }
  f.g = (f.y.back() - f.y.front()) / (m.reference.back() - m.reference.front());
  if (!std::isfinite(f.g) || f.g <= 0)
    throw std::invalid_argument("流畅对齐需要向前推进的原片区间");
  auto t = d.at("timing");
  policy(t);
  std::vector<double> h, v;
  for (size_t i = 1; i < f.x.size(); ++i) {
    h.push_back(f.x[i] - f.x[i - 1]);
    v.push_back((f.y[i] - f.y[i - 1]) / h.back());
    if (v.back() < double(t["minRate"]) * f.g - tol || v.back() > double(t["maxRate"]) * f.g + tol)
      throw std::invalid_argument("对齐点与流畅速度约束冲突");
  }
  for (size_t i = 1; i < v.size(); ++i)
    if (std::abs((v[i] - v[i - 1]) / f.g) >
        double(t["maxRateChange"]) * (h[i - 1] + h[i]) / 2 + tol)
      throw std::invalid_argument("对齐点与流畅速度变化约束冲突");
  return f;
}
std::vector<double> check(const Mapping &m, const Fixed &f, const Json &t) {
  m.validate(true);
  if (m.reference.front() != f.x.front() || m.reference.back() != f.x.back())
    throw std::invalid_argument("流畅映射未保持区间首尾");
  for (size_t j = 0; j < f.x.size(); ++j) {
    auto it = std::lower_bound(m.reference.begin(), m.reference.end(), f.x[j]);
    size_t i = it - m.reference.begin();
    if (it == m.reference.end() || *it != f.x[j] || m.practice[i] != f.y[j])
      throw std::invalid_argument("流畅映射未精确保持手动对齐点");
  }
  policy(t);
  std::vector<double> v, h;
  for (size_t i = 1; i < m.reference.size(); ++i) {
    h.push_back(m.reference[i] - m.reference[i - 1]);
    v.push_back((m.practice[i] - m.practice[i - 1]) / h.back());
    if (v.back() < double(t["minRate"]) * f.g - tol || v.back() > double(t["maxRate"]) * f.g + tol)
      throw std::invalid_argument("流畅映射局部速度超出限制");
  }
  for (size_t i = 1; i < v.size(); ++i)
    if (std::abs((v[i] - v[i - 1]) / f.g) >
        double(t["maxRateChange"]) * (h[i - 1] + h[i]) / 2 + tol)
      throw std::invalid_argument("流畅映射速度变化超出限制");
  return v;
}
Mapping applied(const Json &d) {
  auto m = raw(d);
  auto f = fixed(d, m);
  const auto &t = d.at("timing");
  if (!present(t, "applied") || t["applied"].at("source") != timing_source(d))
    throw std::invalid_argument("流畅映射尚未更新或快照失效");
  auto result = t["applied"].at("mapping").get<Mapping>();
  check(result, f, t);
  return result;
}
struct Solve {
  bool success = false, infeasible = false;
  Mapping mapping;
};
Solve solve(const Mapping &candidate, const Fixed &f, const Json &t) {
  std::set<double> pinned(f.x.begin(), f.x.end());
  std::vector<double> x;
  for (double v : candidate.reference) {
    if (!x.empty() && v - x.back() < 1e-7) {
      if (!pinned.contains(v))
        continue;
      if (!pinned.contains(x.back())) {
        x.back() = v;
        continue;
      }
    }
    x.push_back(v);
  }
  size_t n = x.size();
  std::vector<double> h;
  for (size_t i = 1; i < n; ++i)
    h.push_back(x[i] - x[i - 1]);
  HighsModel model;
  auto &lp = model.lp_;
  lp.num_col_ = n * 2;
  lp.col_cost_.assign(n * 2, 0);
  lp.col_lower_.assign(n * 2, 0);
  lp.col_upper_.assign(n * 2, kHighsInf);
  double duration = x.back() - x.front();
  for (size_t i = 0; i < n; ++i) {
    lp.col_upper_[i] = duration;
    lp.col_cost_[n + i] = (i == 0       ? h.front() / 2
                           : i == n - 1 ? h.back() / 2
                                        : (h[i - 1] + h[i]) / 2) /
                          duration;
  }
  for (size_t k = 0; k < f.x.size(); ++k) {
    size_t i = std::lower_bound(x.begin(), x.end(), f.x[k]) - x.begin();
    lp.col_lower_[i] = lp.col_upper_[i] = (f.y[k] - f.y.front()) / f.g;
  }
  lp.a_matrix_.format_ = MatrixFormat::kRowwise;
  lp.a_matrix_.start_.assign(1, 0);
  auto row = [&](std::initializer_list<std::pair<size_t, double>> a, double upper) {
    for (auto [i, v] : a) {
      lp.a_matrix_.index_.push_back(i);
      lp.a_matrix_.value_.push_back(v);
    }
    lp.a_matrix_.start_.push_back(lp.a_matrix_.value_.size());
    lp.row_lower_.push_back(-kHighsInf);
    lp.row_upper_.push_back(upper);
  };
  for (int sign : {1, -1})
    for (size_t i = 0; i + 1 < n; ++i)
      row({{i, -sign / h[i]}, {i + 1, sign / h[i]}},
          sign == 1 ? double(t["maxRate"]) : -double(t["minRate"]));
  for (int sign : {1, -1})
    for (size_t i = 0; i + 2 < n; ++i)
      row({{i, sign / h[i]}, {i + 1, -sign * (1 / h[i] + 1 / h[i + 1])}, {i + 2, sign / h[i + 1]}},
          double(t["maxRateChange"]) * (h[i] + h[i + 1]) / 2);
  for (int sign : {1, -1})
    for (size_t i = 0; i < n; ++i)
      row({{i, double(sign)}, {n + i, -1.}},
          sign * (interpolate(x[i], candidate.reference, candidate.practice) - f.y.front()) / f.g);
  lp.num_row_ = lp.row_upper_.size();
  Highs highs;
  highs.setOptionValue("output_flag", false);
  highs.setOptionValue("threads", 1);
  highs.setOptionValue("time_limit", 10.);
  highs.setOptionValue("primal_feasibility_tolerance", 1e-9);
  highs.setOptionValue("dual_feasibility_tolerance", 1e-9);
  if (highs.passModel(model) == HighsStatus::kError)
    return {};
  highs.run();
  Solve result;
  auto status = highs.getModelStatus();
  result.success = status == HighsModelStatus::kOptimal;
  result.infeasible = status == HighsModelStatus::kInfeasible;
  if (result.success) {
    result.mapping.reference = x;
    const auto &y = highs.getSolution().col_value;
    for (size_t i = 0; i < n; ++i)
      result.mapping.practice.push_back(f.y.front() + f.g * y[i]);
    for (size_t k = 0; k < f.x.size(); ++k)
      result.mapping.practice[std::lower_bound(x.begin(), x.end(), f.x[k]) - x.begin()] = f.y[k];
  }
  return result;
}
} // namespace
Json default_timing() {
  return {{"mode", "smooth"}, {"algorithm", "smooth-v1"}, {"minRate", .8},
          {"maxRate", 1.2},   {"maxRateChange", .5},      {"applied", nullptr}};
}
Json timing_source(const Json &d) {
  auto anchors = d.value("anchors", Json::array());
  std::sort(anchors.begin(), anchors.end(),
            [](auto &a, auto &b) { return double(a.at("reference")) < double(b.at("reference")); });
  Json out = {{"mapping", d.at("mapping")},
              {"anchors", anchors},
              {"referenceDuration", d.at("reference").at("duration")},
              {"practiceDuration", d.at("practice").at("duration")}};
  for (auto k : {"algorithm", "minRate", "maxRate", "maxRateChange"})
    out[k] = d.at("timing").at(k);
  auto r = source_range(d);
  if (!r.is_null())
    out["sourceRange"] = r;
  return out;
}
Mapping alignment_map(const Json &d) {
  return present(d, "mapping") && present(d, "timing") &&
                 d["timing"].value("mode", std::string()) == "smooth"
             ? applied(d)
             : precise_map(d);
}
Json prepare_timing(Json d) {
  if (!present(d, "timing"))
    return d;
  auto &t = d["timing"];
  policy(t);
  if (!present(d, "mapping") || t.value("mode", std::string()) != "smooth") {
    t["applied"] = nullptr;
    return d;
  }
  if (t.at("algorithm") != "smooth-v1") {
    applied(d);
    return d;
  }
  if (present(t, "applied") && t["applied"].at("source") == timing_source(d)) {
    applied(d);
    return d;
  }
  auto m = raw(d);
  auto f = fixed(d, m);
  auto candidate = precise_map(d);
  for (size_t k = 0; k < f.x.size(); ++k)
    candidate
        .practice[std::lower_bound(candidate.reference.begin(), candidate.reference.end(), f.x[k]) -
                  candidate.reference.begin()] = f.y[k];
  bool fallback = false;
  try {
    check(candidate, f, t);
  } catch (const std::invalid_argument &) {
    auto solved = solve(candidate, f, t);
    if (solved.success) {
      candidate = std::move(solved.mapping);
      try {
        check(candidate, f, t);
      } catch (const std::invalid_argument &) {
        if (f.x.size() > 2)
          throw std::invalid_argument("流畅映射数值校验失败，原结果已保留");
        fallback = true;
      }
    } else if (f.x.size() > 2)
      throw std::invalid_argument(solved.infeasible ? "手动对齐点约束无法同时满足"
                                                    : "流畅映射计算失败，原结果已保留");
    else
      fallback = true;
    if (fallback)
      candidate = {{f.x.front(), f.x.back()}, {f.y.front(), f.y.back()}};
  }
  auto v = check(candidate, f, t);
  Json issues = Json::array();
  double lo = t["minRate"], hi = t["maxRate"];
  for (size_t i = 1; i < m.reference.size(); ++i) {
    double rate = (m.practice[i] - m.practice[i - 1]) / (m.reference[i] - m.reference[i - 1]);
    if (rate < lo * f.g - tol || rate > hi * f.g + tol) {
      std::string kind = rate == 0 ? "plateau" : "speed";
      if (!issues.empty() && issues.back()["kind"] == kind &&
          double(issues.back()["end"]) == m.reference[i - 1])
        issues.back()["end"] = m.reference[i];
      else
        issues.push_back({{"start", m.reference[i - 1]}, {"end", m.reference[i]}, {"kind", kind}});
    }
  }
  auto grid = m.reference;
  grid.insert(grid.end(), candidate.reference.begin(), candidate.reference.end());
  double offset = 0;
  for (double x : grid)
    offset = std::max(offset, std::abs(interpolate(x, candidate.reference, candidate.practice) -
                                       interpolate(x, m.reference, m.practice)));
  if (issues.size() > 64)
    issues.erase(issues.begin() + 64, issues.end());
  t["applied"] = {{"source", timing_source(d)},
                  {"mapping", candidate},
                  {"average", f.g},
                  {"minSpeed", *std::min_element(v.begin(), v.end())},
                  {"maxSpeed", *std::max_element(v.begin(), v.end())},
                  {"maxOffset", offset},
                  {"fallback", fallback},
                  {"issues", issues}};
  return d;
}
} // namespace hepai

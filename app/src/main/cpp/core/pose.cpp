#include "hepai/core.hpp"
#include <algorithm>
#include <cmath>
#include <numbers>
namespace hepai {
namespace {
struct V {
  double x, y;
  V operator-(V b) const { return {x - b.x, y - b.y}; }
  V operator+(V b) const { return {x + b.x, y + b.y}; }
  V operator*(double a) const { return {x * a, y * a}; }
};
double norm(V a) { return std::hypot(a.x, a.y); }
double dot(V a, V b) { return a.x * b.x + a.y * b.y; }
double deg(double r) { return r * 180 / std::numbers::pi; }
bool finite(V p) { return std::isfinite(p.x) && std::isfinite(p.y); }
V point(const std::array<Point, 33> &f, int j) { return {f[j].x, f[j].y}; }
double angle(V a, V b, V c) {
  auto u = a - b, v = c - b;
  double n = norm(u) * norm(v);
  return n > 0 ? deg(std::acos(std::clamp(dot(u, v) / n, -1., 1.))) : missing;
}
} // namespace
PoseSequence clean(const PoseSequence &seq, double confidence, double gap, double window) {
  seq.validate();
  auto out = seq;
  if (seq.t.empty())
    return out;
  std::vector<double> d;
  for (size_t i = 1; i < seq.t.size(); ++i)
    d.push_back(seq.t[i] - seq.t[i - 1]);
  double dt = d.empty() ? 1 : median(d);
  int win = std::max(3, int(std::nearbyint(window / dt)) | 1);
  for (size_t j = 0; j < 33; ++j) {
    std::vector<size_t> valid;
    for (size_t i = 0; i < seq.t.size(); ++i) {
      auto &p = out.frames[i][j];
      if (p.confidence < confidence || !finite({p.x, p.y})) {
        p.x = p.y = missing;
      } else
        valid.push_back(i);
    }
    if (valid.size() < 2)
      continue;
    for (size_t k = 1; k < valid.size(); ++k) {
      size_t a = valid[k - 1], b = valid[k];
      if (b > a + 1 && seq.t[b] - seq.t[a] <= gap + 1e-9)
        for (size_t i = a + 1; i < b; ++i) {
          double w = (seq.t[i] - seq.t[a]) / (seq.t[b] - seq.t[a]);
          out.frames[i][j].x = float(seq.frames[a][j].x * (1 - w) + seq.frames[b][j].x * w);
          out.frames[i][j].y = float(seq.frames[a][j].y * (1 - w) + seq.frames[b][j].y * w);
        }
    }
    // Interpolate in double precision, then filter before the final float32 store.
    std::vector<V> values(seq.t.size());
    for (size_t i = 0; i < values.size(); ++i)
      values[i] = point(out.frames[i], j);
    for (size_t k = 1; k < valid.size(); ++k) {
      size_t a = valid[k - 1], b = valid[k];
      if (b > a + 1 && seq.t[b] - seq.t[a] <= gap + 1e-9)
        for (size_t i = a + 1; i < b; ++i) {
          double w = (seq.t[i] - seq.t[a]) / (seq.t[b] - seq.t[a]);
          values[i] = point(seq.frames[a], j) * (1 - w) + point(seq.frames[b], j) * w;
        }
    }
    for (size_t begin = 0; begin < values.size();) {
      while (begin < values.size() && !finite(values[begin]))
        ++begin;
      size_t end = begin;
      while (end < values.size() && finite(values[end]))
        ++end;
      if (end - begin >= size_t(win))
        for (size_t i = begin; i < end; ++i) {
          size_t start =
              std::clamp<long long>(static_cast<long long>(i) - win / 2, begin, end - win);
          double s2 = 0, s4 = 0;
          V t0{}, t1{}, t2{};
          for (int k = 0; k < win; ++k) {
            double x = k - win / 2;
            s2 += x * x;
            s4 += x * x * x * x;
            t0 = t0 + values[start + k];
            t1 = t1 + values[start + k] * x;
            t2 = t2 + values[start + k] * (x * x);
          }
          // win is odd; its symmetric abscissae are integers.
          double denom = win * s4 - s2 * s2;
          V a = (t0 * s4 - t2 * s2) * (1 / denom), b = t1 * (1 / s2),
            c = (t2 * win - t0 * s2) * (1 / denom);
          double x = double(i - start) - win / 2;
          V v = a + b * x + c * (x * x);
          out.frames[i][j].x = float(v.x);
          out.frames[i][j].y = float(v.y);
        }
      else
        for (size_t i = begin; i < end; ++i) {
          out.frames[i][j].x = float(values[i].x);
          out.frames[i][j].y = float(values[i].y);
        }
      begin = end;
    }
  }
  return out;
}
Features features(const PoseSequence &seq) {
  seq.validate();
  std::vector<double> upright, all;
  for (const auto &f : seq.frames) {
    V v = (point(f, 11) + point(f, 12)) * .5 - (point(f, 23) + point(f, 24)) * .5;
    double length = norm(v);
    if (std::isfinite(length)) {
      all.push_back(length);
      if (std::abs(deg(std::atan2(v.x, -v.y))) < 20)
        upright.push_back(length);
    }
  }
  double scale = median(upright.size() >= 5 ? upright : all);
  if (!std::isfinite(scale))
    throw std::invalid_argument("躯干不可见，无法计算人体比例");
  Features result;
  for (const auto &f : seq.frames) {
    std::vector<double> v(14);
    V sm = (point(f, 11) + point(f, 12)) * .5, hm = (point(f, 23) + point(f, 24)) * .5,
      am = (point(f, 27) + point(f, 28)) * .5;
    for (int s = 0; s < 2; ++s) {
      int sh = 11 + s, el = 13 + s, wr = 15 + s, hip = 23 + s, kn = 25 + s, an = 27 + s;
      size_t b = s * 5;
      v[b] = angle(point(f, sh), point(f, el), point(f, wr));
      v[b + 1] = angle(point(f, hip), point(f, sh), point(f, el));
      v[b + 2] = angle(point(f, sh), point(f, hip), point(f, kn));
      v[b + 3] = angle(point(f, hip), point(f, kn), point(f, an));
      v[b + 4] = (sm.y - f[wr].y) / scale;
    }
    V torso = sm - hm, lat = point(f, 23) - point(f, 24), shoulder = point(f, 11) - point(f, 12);
    double sign = dot(torso, lat) * (1 / norm(lat));
    v[10] = deg(std::acos(std::clamp(-torso.y / norm(torso), -1., 1.))) * (sign > 0   ? 1
                                                                           : sign < 0 ? -1
                                                                                      : 0);
    v[11] = dot(point(f, 0) - sm, shoulder) / (norm(shoulder) * norm(shoulder));
    v[12] = norm(point(f, 27) - point(f, 28)) / scale;
    v[13] = (am.y - hm.y) / scale;
    for (double &a : v)
      if (!std::isfinite(a))
        a = missing;
    result.push_back(std::move(v));
  }
  return result;
}
std::vector<double> feature_scales() {
  return {20, 20, 20, 20, .25, 20, 20, 20, 20, .25, 20, .25, .25, .25};
}
Json quality(const PoseSequence &s) {
  s.validate();
  size_t detected = 0, longest = 0, run = 0, edge = 0;
  std::vector<double> heights;
  Json visible = Json::object();
  std::vector<std::pair<std::string, std::vector<int>>> groups = {{"arms", {13, 14, 15, 16}},
                                                                  {"torso", {11, 12, 23, 24}},
                                                                  {"legs", {25, 26, 27, 28}},
                                                                  {"feet", {29, 30, 31, 32}}};
  for (auto &[name, joints] : groups) {
    size_t count = 0;
    for (auto &f : s.frames)
      for (int j : joints)
        count += f[j].confidence >= .5f;
    visible[name] = s.t.empty() ? 0. : double(count) / (s.t.size() * joints.size());
  }
  for (auto &f : s.frames) {
    bool ok = false, out = false;
    double lo = INFINITY, hi = -INFINITY;
    for (auto &p : f) {
      if (finite({p.x, p.y})) {
        ok = true;
        lo = std::min(lo, double(p.y));
        hi = std::max(hi, double(p.y));
      }
      out |= p.x < s.width * .01 || p.x > s.width * .99 || p.y < s.height * .01 ||
             p.y > s.height * .99;
    }
    if (ok) {
      ++detected;
      heights.push_back((hi - lo) / s.height);
      edge += out;
      run = 0;
    } else
      longest = std::max(longest, ++run);
  }
  std::vector<double> dt;
  for (size_t i = 1; i < s.t.size(); ++i)
    dt.push_back(s.t[i] - s.t[i - 1]);
  return {{"samples", s.t.size()},
          {"duration_s", s.t.size() > 1 ? s.t.back() - s.t.front() : 0.},
          {"frame_size", {s.width, s.height}},
          {"detection_rate", s.t.empty() ? 0. : double(detected) / s.t.size()},
          {"visible_rate", visible},
          {"person_height_frac", heights.empty() ? 0. : median(heights)},
          {"touching_edge_rate", detected ? double(edge) / detected : 1.},
          {"longest_gap_s", dt.empty() ? 0. : longest * median(dt)}};
}
} // namespace hepai

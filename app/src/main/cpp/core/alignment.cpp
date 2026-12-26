#include "hepai/core.hpp"
#include <algorithm>
#include <cmath>
#include <numeric>
namespace hepai {
namespace {
float sum_float(const std::vector<float> &v) {
  if (v.size() < 8)
    return std::accumulate(v.begin(), v.end(), -0.f);
  float s[8];
  std::copy_n(v.begin(), 8, s);
  size_t i = 8;
  for (; i + 7 < v.size(); i += 8)
    for (size_t k = 0; k < 8; ++k)
      s[k] += v[i + k];
  float r = ((s[0] + s[1]) + (s[2] + s[3])) + ((s[4] + s[5]) + (s[6] + s[7]));
  for (; i < v.size(); ++i)
    r += v[i];
  return r;
}
Features swap(const Features &f) {
  auto out = f;
  for (auto &v : out) {
    for (size_t j = 0; j < 5; ++j)
      std::swap(v[j], v[j + 5]);
    v[10] = -v[10];
    v[11] = -v[11];
  }
  return out;
}
Features invariant(const Features &f) {
  auto out = f;
  for (size_t i = 0; i < f.size(); ++i) {
    for (size_t j = 0; j < 5; ++j) {
      out[i][2 * j] = (f[i][j] + f[i][j + 5]) / 2;
      out[i][2 * j + 1] = std::abs(f[i][j] - f[i][j + 5]);
    }
    out[i][10] = std::abs(f[i][10]);
    out[i][11] = std::abs(f[i][11]);
  }
  return out;
}
Features smooth(const Features &f, int win) {
  if (win <= 1)
    return f;
  auto out = f;
  int n = f.size();
  if (win > n)
    throw std::invalid_argument("粗对齐平滑窗口超过采样长度");
  for (int i = 0; i < n; ++i)
    for (size_t j = 0; j < f[0].size(); ++j) {
      double sum = 0;
      int count = 0;
      for (int k = i - win / 2; k <= i + (win - 1) / 2; ++k)
        if (k >= 0 && k < n && std::isfinite(f[k][j])) {
          sum += f[k][j];
          ++count;
        }
      out[i][j] = count >= win * .3 ? sum / count : missing;
    }
  return out;
}
Features slice(const Features &f, size_t a, size_t b) {
  if (a >= b || b > f.size())
    throw std::invalid_argument("对齐窗口无效");
  return Features(f.begin() + a, f.begin() + b);
}
} // namespace
Alignment align(const Features &r, const Features &u, const std::vector<double> &scales,
                double step, double skip, const Cancellation &cancel,
                const std::function<void(double)> &progress) {
  size_t n = r.size(), m = u.size(), k = scales.size();
  if (n < 2 || m < 2 || !k || n > 12000000 / m)
    throw std::invalid_argument("序列太短或采样点对超过 1200 万");
  for (auto &row : r)
    if (row.size() != k)
      throw std::invalid_argument("特征列数不一致");
  for (auto &row : u)
    if (row.size() != k)
      throw std::invalid_argument("特征列数不一致");
  for (double s : scales)
    if (!std::isfinite(s) || s <= 0)
      throw std::invalid_argument("特征尺度无效");
  std::vector<float> R(n * k), U(m * k), c(n * m), d(n * m), dif(k);
  std::vector<uint8_t> b(n * m);
  for (size_t i = 0; i < n; ++i)
    for (size_t z = 0; z < k; ++z)
      R[i * k + z] = r[i][z] / scales[z];
  for (size_t i = 0; i < m; ++i)
    for (size_t z = 0; z < k; ++z)
      U[i * k + z] = u[i][z] / scales[z];
  for (size_t i = 0; i < n; ++i) {
    check_cancel(cancel);
    for (size_t j = 0; j < m; ++j) {
      size_t count = 0;
      for (size_t z = 0; z < k; ++z) {
        float a = R[i * k + z], v = U[j * k + z];
        bool ok = std::isfinite(a) && std::isfinite(v);
        dif[z] = ok ? std::abs(a - v) : 0.f;
        count += ok;
      }
      c[i * m + j] = count < std::min(size_t(3), k)
                         ? 2.f
                         : float(std::min(double(sum_float(dif)) / count, 3.));
    }
    if (progress && (i + 1) % 32 == 0)
      progress(.75 * (i + 1) / n);
  }
  float penalty = step, sk = skip;
  d[0] = 2 * c[0];
  b[0] = 3;
  for (size_t j = 1; j < m; ++j) {
    double start = double(sk) * j + 2. * c[j];
    float cont = (d[j - 1] + c[j]) + penalty;
    d[j] = start <= cont ? start : cont;
    b[j] = start <= cont ? 3 : 2;
  }
  for (size_t i = 1; i < n; ++i) {
    check_cancel(cancel);
    size_t row = i * m;
    d[row] = (d[row - m] + c[row]) + penalty;
    b[row] = 1;
    for (size_t j = 1; j < m; ++j) {
      size_t p = row + j;
      double diag = d[p - m - 1] + 2. * c[p];
      float v = (d[p - m] + c[p]) + penalty, h = (d[p - 1] + c[p]) + penalty;
      if (diag <= v && diag <= h) {
        d[p] = diag;
        b[p] = 0;
      } else if (v <= h) {
        d[p] = v;
        b[p] = 1;
      } else {
        d[p] = h;
        b[p] = 2;
      }
    }
    if (progress && (i + 1) % 32 == 0)
      progress(.75 + .25 * (i + 1) / n);
  }
  size_t end = 0;
  double best = INFINITY;
  for (size_t j = 0; j < m; ++j) {
    double v = d[(n - 1) * m + j] + skip * (m - 1 - j);
    if (v < best) {
      best = v;
      end = j;
    }
  }
  Alignment result;
  size_t i = n - 1, j = end;
  while (true) {
    result.reference.push_back(i);
    result.practice.push_back(j);
    result.costs.push_back(c[i * m + j]);
    int q = b[i * m + j];
    if (q == 3)
      break;
    if (q == 0) {
      --i;
      --j;
    } else if (q == 1)
      --i;
    else
      --j;
  }
  std::reverse(result.reference.begin(), result.reference.end());
  std::reverse(result.practice.begin(), result.practice.end());
  std::reverse(result.costs.begin(), result.costs.end());
  result.cost = double(sum_float(result.costs) / float(result.costs.size()));
  if (progress)
    progress(1.);
  return result;
}
TwoStage two_stage(const Features &r, const Features &u, const std::vector<double> &t,
                   const std::vector<std::pair<double, double>> &bounds, const std::string &mirror,
                   double window, const Cancellation &cancel, bool measure_mirror_ratio,
                   const Progress &progress) {
  for (const auto *matrix : {&r, &u})
    for (const auto &row : *matrix)
      if (row.size() != 14)
        throw std::invalid_argument("两阶段对齐需要 14 项特征");
  if (t.size() != r.size() || t.size() < 2 ||
      (mirror != "auto" && mirror != "yes" && mirror != "no"))
    throw std::invalid_argument("两阶段对齐参数无效");
  std::vector<double> dt;
  for (size_t i = 1; i < t.size(); ++i)
    dt.push_back(t[i] - t[i - 1]);
  double interval = median(dt);
  if (interval <= 0)
    throw std::invalid_argument("采样时间必须递增");
  int win = std::max(1, int(std::nearbyint(window / interval)));
  auto scales = feature_scales();
  std::vector<double> gs;
  for (size_t k = 0; k < 5; ++k) {
    gs.push_back(scales[k]);
    gs.push_back(scales[k]);
  }
  gs.insert(gs.end(), scales.begin() + 10, scales.end());
  constexpr double coarse_share = .35;
  auto coarse_progress = [&](double fraction) {
    if (progress)
      progress("粗略匹配动作", coarse_share * fraction);
  };
  coarse_progress(0.);
  auto coarse = align(smooth(invariant(r), win), smooth(invariant(u), win), gs, .02, 2., cancel,
                      coarse_progress);
  std::vector<size_t> first(r.size());
  for (size_t k = coarse.reference.size(); k-- > 0;)
    first[coarse.reference[k]] = coarse.practice[k];
  std::vector<std::pair<size_t, size_t>> rb;
  std::vector<size_t> ub;
  for (auto [a, b] : bounds) {
    size_t lo = std::lower_bound(t.begin(), t.end(), a) - t.begin(),
           hi = std::lower_bound(t.begin(), t.end(), b) - t.begin();
    if (hi - lo >= 2) {
      rb.emplace_back(lo, hi);
      ub.push_back(first[lo]);
    }
  }
  if (rb.empty())
    throw std::invalid_argument("没有足够的分段采样");
  ub.push_back(coarse.practice.back() + 1);
  for (size_t k = 1; k < ub.size(); ++k)
    ub[k] = std::max(ub[k], ub[k - 1]);
  bool compare = mirror == "auto" || measure_mirror_ratio;
  size_t first_side = !compare && mirror == "yes" ? 1 : 0, side_count = compare ? 2 : 1;
  auto swapped = compare || first_side == 1 ? swap(u) : Features{};
  std::array<Alignment, 2> parts;
  std::array<double, 2> totals{};
  for (size_t k = 0; k < rb.size(); ++k) {
    auto [r0, r1] = rb[k];
    size_t u0 = ub[k], u1 = std::min(u.size(), std::max(ub[k + 1], u0 + 2));
    auto reference = slice(r, r0, r1);
    for (size_t i = 0; i < side_count; ++i) {
      size_t sw = first_side + i;
      auto refine = [&](double fraction) {
        if (progress) {
          double done = (k * side_count + i + fraction) / (rb.size() * side_count);
          progress(sw ? "精细匹配镜像动作" : "精细匹配同侧动作",
                   coarse_share + (1 - coarse_share) * done);
        }
      };
      refine(0.);
      auto a = align(reference, slice(sw ? swapped : u, u0, u1), scales, .02, 1e4, cancel, refine);
      totals[sw] += a.cost * (r1 - r0);
      for (size_t q = 0; q < a.reference.size(); ++q) {
        parts[sw].reference.push_back(a.reference[q] + r0);
        parts[sw].practice.push_back(a.practice[q] + u0);
        parts[sw].costs.push_back(a.costs[q]);
      }
    }
  }
  double ratio = compare && totals[0] > 0 ? totals[1] / totals[0] : 1.;
  bool mirrored = mirror == "yes" || (mirror == "auto" && ratio < .95);
  auto chosen = std::move(parts[mirrored]);
  chosen.cost = sum_float(chosen.costs) / float(chosen.costs.size());
  return {std::move(chosen), mirrored, ratio, coarse.cost};
}
Mapping build_mapping(const std::vector<double> &rt, const std::vector<double> &ut,
                      const Alignment &a) {
  std::vector<std::vector<double>> buckets(rt.size());
  for (size_t k = 0; k < a.reference.size(); ++k)
    buckets.at(a.reference[k]).push_back(ut.at(a.practice[k]));
  std::vector<double> x, y;
  for (size_t i = 0; i < buckets.size(); ++i)
    if (!buckets[i].empty()) {
      x.push_back(rt[i]);
      y.push_back(median(buckets[i]));
    }
  if (x.size() < 2)
    throw std::invalid_argument("没有足够的动作对应关系");
  Mapping m{rt, {}};
  double last = -INFINITY;
  for (double t : rt) {
    last = std::max(last, interpolate(t, x, y));
    m.practice.push_back(last);
  }
  return m;
}
} // namespace hepai

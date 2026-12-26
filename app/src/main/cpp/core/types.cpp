#include "hepai/types.hpp"
#include <algorithm>
#include <cmath>
#include <iomanip>
#include <sstream>
namespace hepai {
void PoseSequence::validate() const {
  if (t.size() != frames.size() || width <= 0 || height <= 0)
    throw std::invalid_argument("姿态序列尺寸无效");
  for (size_t i = 0; i < t.size(); ++i)
    if (!std::isfinite(t[i]) || (i && t[i] <= t[i - 1]))
      throw std::invalid_argument("姿态时间戳必须递增");
}
void Mapping::validate(bool strict) const {
  if (reference.size() < 2 || reference.size() != practice.size() || reference.size() > 24000)
    throw std::invalid_argument("时间映射尺寸无效");
  for (size_t i = 0; i < reference.size(); ++i)
    if (!std::isfinite(reference[i]) || !std::isfinite(practice[i]) ||
        (i && (reference[i] <= reference[i - 1] || practice[i] < practice[i - 1] ||
               (strict && practice[i] == practice[i - 1]))))
      throw std::invalid_argument("时间映射必须有限且单调");
}
void to_json(Json &j, const Mapping &m) {
  j = {{"reference", m.reference}, {"practice", m.practice}};
}
void from_json(const Json &j, Mapping &m) {
  j.at("reference").get_to(m.reference);
  j.at("practice").get_to(m.practice);
  m.validate();
}
double median(std::vector<double> v) {
  if (v.empty())
    return std::numeric_limits<double>::quiet_NaN();
  std::sort(v.begin(), v.end());
  size_t n = v.size();
  return n % 2 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2;
}
double interpolate(double t, const std::vector<double> &x, const std::vector<double> &y) {
  if (x.empty() || x.size() != y.size())
    throw std::invalid_argument("插值输入无效");
  if (t <= x.front())
    return y.front();
  if (t >= x.back())
    return y.back();
  size_t i = std::upper_bound(x.begin(), x.end(), t) - x.begin() - 1;
  return y[i] + (t - x[i]) / (x[i + 1] - x[i]) * (y[i + 1] - y[i]);
}
std::vector<double> unique_sorted(std::vector<double> v) {
  std::sort(v.begin(), v.end());
  v.erase(std::unique(v.begin(), v.end()), v.end());
  return v;
}
std::string number(double v) {
  if (!std::isfinite(v))
    throw std::invalid_argument("非有限数字");
  std::ostringstream s;
  s << std::setprecision(12) << v;
  return s.str();
}
bool present(const Json &j, const std::string &k) { return j.contains(k) && !j[k].is_null(); }
double real(const Json &j, const std::string &k, double fallback) {
  return present(j, k) ? j[k].get<double>() : fallback;
}
} // namespace hepai

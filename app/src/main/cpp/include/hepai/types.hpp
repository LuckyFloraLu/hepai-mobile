#pragma once
#include <array>
#include <atomic>
#include <filesystem>
#include <functional>
#include <limits>
#include <memory>
#include <nlohmann/json.hpp>
#include <stdexcept>
#include <string>
#include <vector>

namespace hepai {
using Json = nlohmann::json;
namespace fs = std::filesystem;
using Progress = std::function<void(const std::string &, double)>;
struct Cancelled : std::runtime_error {
  Cancelled() : runtime_error("已取消处理") {}
};
using Cancellation = std::shared_ptr<std::atomic_bool>;
inline void check_cancel(const Cancellation &c) {
  if (c && c->load())
    throw Cancelled();
}
inline constexpr float missing = std::numeric_limits<float>::quiet_NaN();
struct Point {
  float x = missing, y = missing, confidence = 0, wx = missing, wy = missing, wz = missing;
};
struct PoseSequence {
  std::vector<double> t;
  std::vector<std::array<Point, 33>> frames;
  int width = 0, height = 0;
  void validate() const;
};
using Features = std::vector<std::vector<double>>;
struct Mapping {
  std::vector<double> reference, practice;
  void validate(bool strict = false) const;
};
struct Alignment {
  std::vector<size_t> reference, practice;
  std::vector<float> costs;
  double cost = 0;
};
struct TwoStage {
  Alignment alignment;
  bool mirrored = false;
  double ratio = 1, coarse_cost = 0;
};
void to_json(Json &, const Mapping &);
void from_json(const Json &, Mapping &);
double median(std::vector<double> values);
double interpolate(double, const std::vector<double> &, const std::vector<double> &);
std::vector<double> unique_sorted(std::vector<double>);
std::string number(double);
std::string uuid();
std::string sha256(const fs::path &);
std::string copy_and_sha256(const fs::path &source, const fs::path &target);
// Paths cross JSON, HTTP and subprocess boundaries as UTF-8. Convert at the edge instead
// of using fs::path::string(), which is the ANSI code page on Windows.
std::string path_text(const fs::path &);
fs::path path_from_utf8(const std::string &);
std::string platform_tool_name(const std::string &);
std::string platform_mediapipe_name();
Json read_json(const fs::path &, size_t max_bytes = 10'000'000);
void atomic_json(const fs::path &, const Json &);
bool present(const Json &, const std::string &);
double real(const Json &, const std::string &, double fallback = 0);
struct Config {
  fs::path data, models, tools, mediapipe, contracts;
  std::string token;
  bool watch_parent = false;
};
} // namespace hepai

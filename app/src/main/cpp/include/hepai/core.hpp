#pragma once
#include "hepai/types.hpp"
namespace hepai {
PoseSequence clean(const PoseSequence &, double confidence = .5, double gap = .4,
                   double window = .3);
Features features(const PoseSequence &);
Json quality(const PoseSequence &);
std::vector<double> feature_scales();
Alignment align(const Features &, const Features &, const std::vector<double> &, double step = .02,
                double skip = 1., const Cancellation &cancel = {},
                const std::function<void(double)> &progress = {});
TwoStage two_stage(const Features &, const Features &, const std::vector<double> &,
                   const std::vector<std::pair<double, double>> &,
                   const std::string &mirror = "auto", double window = .6,
                   const Cancellation &cancel = {}, bool measure_mirror_ratio = true,
                   const Progress &progress = {});
Mapping build_mapping(const std::vector<double> &, const std::vector<double> &, const Alignment &);
Mapping precise_map(const Json &);
Mapping alignment_map(const Json &);
Mapping effective_map(const Json &);
Json replacement_context(const Json &, const Json &);
Json replacement_plan(const Json &);
Json timing_source(const Json &);
Json default_timing();
Json prepare_timing(Json);
Json source_range(const Json &);
Json target_media(const Json &);
Json audio_track(const Json &);
Json audio_segments(const Json &, const Mapping &);
void validate_audio(const Json &, const Mapping &);
Mapping export_mapping(const Mapping &, const Json &options = nullptr);
Json clip_audio(const Json &, double, double);
} // namespace hepai

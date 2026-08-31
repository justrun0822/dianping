#!/usr/bin/env python3
import argparse
import json
import statistics
from pathlib import Path


def metric_value(summary, metric, key):
    values = summary.get("metrics", {}).get(metric, {}).get("values", {})
    value = values.get(key)
    return float(value) if value is not None else None


def median_non_null(values):
    present = [value for value in values if value is not None]
    return statistics.median(present) if present else None


parser = argparse.ArgumentParser(description="Build the median report from three k6 summary files")
parser.add_argument("scenario")
parser.add_argument("files", nargs=3, type=Path)
parser.add_argument("--baseline", type=Path)
parser.add_argument("--output", type=Path)
parser.add_argument("--environment", type=Path)
args = parser.parse_args()

runs = [json.loads(path.read_text(encoding="utf-8")) for path in args.files]
measurements = {
    "http_req_duration.p50_ms": ("http_req_duration", "p(50)"),
    "http_req_duration.p95_ms": ("http_req_duration", "p(95)"),
    "http_req_duration.p99_ms": ("http_req_duration", "p(99)"),
    "throughput.requests_per_second": ("http_reqs", "rate"),
    "system_error_rate": ("system_error_rate", "rate"),
    "check_success_rate": ("checks", "rate"),
}

per_run = []
for run in runs:
    per_run.append({
        label: metric_value(run, metric, key)
        for label, (metric, key) in measurements.items()
    })

report = {
    "scenario": args.scenario,
    "aggregation": "median of three formal runs",
    "runs": per_run,
    "median": {
        label: median_non_null([run[label] for run in per_run])
        for label in measurements
    },
}
if args.environment:
    report["environment_file"] = str(args.environment)
    report["environment"] = args.environment.read_text(encoding="utf-8").splitlines()

regression = None
if args.baseline:
    baseline = json.loads(args.baseline.read_text(encoding="utf-8"))
    baseline_p95 = baseline.get("median", {}).get("http_req_duration.p95_ms")
    current_p95 = report["median"]["http_req_duration.p95_ms"]
    if baseline_p95 is not None and current_p95 is not None and baseline_p95 > 0:
        regression = (current_p95 - baseline_p95) / baseline_p95
        report["p95_change_from_baseline"] = regression

rendered = json.dumps(report, ensure_ascii=False, indent=2)
print(rendered)
if args.output:
    args.output.write_text(rendered + "\n", encoding="utf-8")
if regression is not None and regression > 0.10:
    raise SystemExit("p95 regressed by more than 10%; investigate before acceptance")

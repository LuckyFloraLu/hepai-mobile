"""Compare two raw AndroidJUnitRunner (-w -r) AlignmentBenchmarkTest reports."""
import argparse
import json
from pathlib import Path
from statistics import median


def load_runs(path):
    text = path.read_text()
    if 'OK (1 test)' not in text or 'FAILURES' in text:
        raise ValueError(f'{path}: incomplete benchmark')
    runs = {}
    for line in text.splitlines():
        if 'hepaiPerf=' not in line:
            continue
        run = json.loads(line.split('hepaiPerf=', 1)[1])
        key = (run['hd'], run['case'], run['round'])
        if key in runs:
            raise ValueError(f'{path}: duplicate {key}')
        runs[key] = run
    if not runs:
        raise ValueError(f'{path}: no timings')
    return runs


def compare(before, after):
    if before.keys() != after.keys():
        raise ValueError('Different fixtures, cases or round counts')
    identical = True
    for case in dict.fromkeys(key[1] for key in before):
        keys = [key for key in before if key[1] == case]
        old = [before[key]['total'] for key in keys]
        new = [after[key]['total'] for key in keys]
        reduction = 100 * (1 - median(new) / median(old))
        print(f'{case}: {old} -> {new} ms, median {median(old)} -> {median(new)} ms, {reduction:.2f}% less')
        for key in keys:
            a, b = before[key], after[key]
            for field in ('raw', 'x', 'y'):
                if a[field] != b[field]:
                    identical = False
                    if field == 'raw':
                        diff = [k for k in a[field] if a[field][k] != b[field].get(k)]
                        print(f'{key}: changed raw fields {diff}')
                    else:
                        print(f'{key}: changed smoothed axis {field}')
    if not identical:
        raise SystemExit('Output differs. Inspect mappings and detection quality before accepting.')
    print(f'{len(before)} paired runs with identical raw results and smoothed mappings')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('before', type=Path)
    parser.add_argument('after', type=Path)
    args = parser.parse_args()
    compare(load_runs(args.before), load_runs(args.after))

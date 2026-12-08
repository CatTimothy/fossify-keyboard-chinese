#!/usr/bin/env python3
"""Validates the assets built by build_rime.py before they are merged.

    python3 scripts/language/chinese/validate_rime_assets.py <chinese assets dir> [--baseline <chinese assets dir>]

The directory is laid out like app/src/main/assets/language/chinese, with only the files that
build_rime.py writes. Checks the same things as zh-Hant-TW/validate_assets.py: the exact format
the app reads, no hidden or control characters, SOURCE naming the given commits, and with
--baseline, no file changing in line count by more than MAX_CHANGE.
"""

import argparse
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "zh-Hant-TW"))
import validate_assets as v  # noqa: E402

REPOS = ("rime-luna-pinyin", "rime-essay", "rime-cantonese", "rime-cangjie", "rime-stroke")

# (region, method) -> (key pattern, sources, has syllables)
PHONETIC = re.compile(r"[a-z]+(?:-[a-z]+)*")
SYLLABLE = re.compile(r"[a-z]+")
HAN = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff\U00020000-\U0003134f]+")
METHODS = {
    ("zh-Hans", "pinyin"): (PHONETIC, ("rime-luna-pinyin", "rime-essay"), True),
    ("zh-Hant-TW", "pinyin"): (PHONETIC, ("rime-luna-pinyin", "rime-essay"), True),
    ("zh-Hant-HK", "jyutping"): (PHONETIC, ("rime-cantonese", "rime-essay"), True),
}
for _region in ("zh-Hans", "zh-Hant-TW", "zh-Hant-HK"):
    METHODS[(_region, "cangjie")] = (re.compile(r"[a-y]{1,5}"), ("rime-cangjie", "rime-essay"), False)
    METHODS[(_region, "stroke")] = (re.compile(r"[hspnz]+"), ("rime-stroke", "rime-essay"), False)
ASSOCIATED_REGIONS = ("zh-Hans", "zh-Hant-HK")


def expected_files() -> list[str]:
    files = [f"{region}/associated.txt" for region in ASSOCIATED_REGIONS]
    for (region, method), (_, _, has_syllables) in METHODS.items():
        files += [f"{region}/{method}/lexicon.txt", f"{region}/{method}/SOURCE"]
        if has_syllables:
            files.append(f"{region}/{method}/syllables.txt")
    return sorted(files)


def check_files(base: Path):
    actual = sorted(p.relative_to(base).as_posix() for p in base.rglob("*") if p.is_file() or p.is_symlink())
    if actual != expected_files():
        v.error(str(base), 0, f"unexpected files: {sorted(set(actual) ^ set(expected_files()))}")
    for p in base.rglob("*"):
        if p.is_symlink():
            v.error(str(p), 0, "symbolic link")


def check_lexicon(base: Path, name: str, key: re.Pattern) -> int:
    lines = v.read_lines(base, name)
    keys = []
    for number, line in enumerate(lines, 1):
        parts = line.split(" ")
        if len(parts) < 3 or len(parts) % 2 == 0:
            v.error(name, number, "expected '<key> <value> <score> [<value> <score> ...]'")
            continue
        keys.append(parts[0])
        if not key.fullmatch(parts[0]):
            v.error(name, number, f"invalid key {parts[0]!r}")
        if len(parts) // 2 > v.MAX_VALUES_PER_READING:
            v.error(name, number, "too many values")
        scores = []
        for value, score in zip(parts[1::2], parts[2::2]):
            if not HAN.fullmatch(value):
                v.error(name, number, f"value is not Han characters: {value!r}")
            if len(value) > v.MAX_VALUE_CHARS:
                v.error(name, number, f"value too long: {value!r}")
            parsed = v.parse_number(name, number, score, -20.0, 0.0)
            if parsed is not None:
                scores.append(parsed)
        if scores != sorted(scores, reverse=True):
            v.error(name, number, "values are not sorted by score, highest first")
    v.check_sorted_unique(name, keys)
    return len(lines)


def check_syllables(base: Path, name: str) -> int:
    lines = v.read_lines(base, name)
    keys = []
    for number, line in enumerate(lines, 1):
        parts = line.split(" ")
        if len(parts) != 2 or not SYLLABLE.fullmatch(parts[0]):
            v.error(name, number, "expected '<syllable> <weight>'")
            continue
        keys.append(parts[0])
        v.parse_number(name, number, parts[1], 0.0, 1.0)
    v.check_sorted_unique(name, keys)
    return len(lines)


def check_source(base: Path, name: str, repos: tuple[str, ...], commits: dict[str, str]):
    path = base / name
    if not path.is_file():
        v.error(name, 0, "missing")
        return
    expected = "".join(
        f"Generated from {repo} commit {commits.get(repo, '')} by scripts/language/chinese/build_rime.py\n"
        for repo in repos
    )
    if path.read_text(encoding="utf-8") != expected:
        v.error(name, 1, "does not name the expected commits")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("assets", type=Path)
    parser.add_argument("--baseline", type=Path)
    for repo in REPOS:
        parser.add_argument(f"--{repo}", required=True, metavar="COMMIT")
    args = parser.parse_args()
    commits = {repo: getattr(args, repo.replace("-", "_")) for repo in REPOS}
    for repo, commit in commits.items():
        if not re.fullmatch(r"[0-9a-f]{40}", commit):
            v.error(repo, 0, f"invalid commit {commit!r}")

    check_files(args.assets)
    counts = {}
    for (region, method), (key, repos, has_syllables) in METHODS.items():
        lexicon = f"{region}/{method}/lexicon.txt"
        counts[lexicon] = check_lexicon(args.assets, lexicon, key)
        if has_syllables:
            syllables = f"{region}/{method}/syllables.txt"
            counts[syllables] = check_syllables(args.assets, syllables)
        check_source(args.assets, f"{region}/{method}/SOURCE", repos, commits)
    for region in ASSOCIATED_REGIONS:
        name = f"{region}/associated.txt"
        v.ASSOCIATED = name  # check_associated reports and reads this name
        counts[name] = v.check_associated(args.assets)

    if args.baseline:
        for name, count in counts.items():
            if (args.baseline / name).is_file():
                old = v.count_lines(args.baseline, name)
                if old and abs(count - old) / old > v.MAX_CHANGE:
                    v.error(name, 0, f"line count changed from {old} to {count}, more than {v.MAX_CHANGE:.0%}")

    if v.errors:
        v.report()
    print(f"{len(counts)} files, {sum(counts.values())} lines, all valid")


if __name__ == "__main__":
    main()

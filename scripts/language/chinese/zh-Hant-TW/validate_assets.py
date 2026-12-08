#!/usr/bin/env python3
"""Validates the zh-Hant-TW assets built by build_lexicon.py before they are merged.

    python3 scripts/language/chinese/zh-Hant-TW/validate_assets.py <assets dir> [--baseline <assets dir>]

Checks that every file has the exact format the app reads, contains no control,
bidirectional or invisible characters that could hide content, and, with
--baseline, did not change in size by more than MAX_CHANGE compared to the
current assets. Exits with status 1 and lists the problems if any check fails.
"""

import argparse
import math
import re
import sys
import unicodedata
from pathlib import Path

LEXICON = "bopomofo/lexicon.txt"
SYLLABLES = "bopomofo/syllables.txt"
ASSOCIATED = "associated.txt"
SOURCE = "SOURCE"
DATA_FILES = [LEXICON, SYLLABLES, ASSOCIATED]

READING = re.compile(r"[ㄅ-ㄯˊˇˋ˙]+(?:-[ㄅ-ㄯˊˇˋ˙]+)*")
HAN = re.compile(r"[㐀-䶿一-鿿豈-﫿]+")
NUMBER = re.compile(r"-?\d+(?:\.\d+)?(?:e-?\d+)?")
SOURCE_LINE = re.compile(
    r"Generated from McBopomofo commit [0-9a-f]{40} by scripts/language/chinese/zh-Hant-TW/build_lexicon\.py\n"
)

# Format characters that legitimately appear in emoji values: zero width joiner and emoji tag sequences.
ALLOWED_FORMAT = {0x200D} | set(range(0xE0020, 0xE0080))
# Private use characters already in the lexicon (the Apple logo).
ALLOWED_PRIVATE_USE = {0xF8FF}

MAX_FILE_BYTES = 16 * 1024 * 1024
MAX_LINE_CHARS = 20_000
MAX_VALUES_PER_READING = 1_000
MAX_VALUE_CHARS = 32
MAX_ASSOCIATED_PHRASES = 30
MAX_CHANGE = 0.05  # at most 5% more or fewer lines than the baseline

errors: list[str] = []


def error(path: str, line: int, message: str):
    errors.append(f"{path}:{line}: {message}")
    if len(errors) > 200:
        report()


def report():
    for e in errors[:200]:
        print(e, file=sys.stderr)
    print(f"{len(errors)} problem(s) found", file=sys.stderr)
    sys.exit(1)


def read_lines(base: Path, name: str) -> list[str]:
    path = base / name
    if not path.is_file() or path.is_symlink():
        error(name, 0, "missing or not a regular file")
        return []
    data = path.read_bytes()
    if len(data) > MAX_FILE_BYTES:
        error(name, 0, f"larger than {MAX_FILE_BYTES} bytes")
        return []
    try:
        text = data.decode("utf-8", errors="strict")
    except UnicodeDecodeError as e:
        error(name, 0, f"not valid UTF-8: {e}")
        return []
    if not text.endswith("\n"):
        error(name, 0, "does not end with a newline")
    lines = text[:-1].split("\n") if text.endswith("\n") else text.split("\n")
    for number, line in enumerate(lines, 1):
        check_characters(name, number, line)
    return lines


def check_characters(name: str, number: int, line: str):
    if not line:
        error(name, number, "empty line")
    if len(line) > MAX_LINE_CHARS:
        error(name, number, "line too long")
    if line != line.strip(" ") or "  " in line:
        error(name, number, "leading, trailing or repeated spaces")
    for char in line:
        code = ord(char)
        category = unicodedata.category(char)
        if char == " ":
            continue
        if category in ("Cc", "Cs", "Zs", "Zl", "Zp"):
            error(name, number, f"forbidden character U+{code:04X} ({category})")
        elif category == "Cf" and code not in ALLOWED_FORMAT:
            error(name, number, f"forbidden format character U+{code:04X}")
        elif category == "Co" and code not in ALLOWED_PRIVATE_USE:
            error(name, number, f"forbidden private use character U+{code:04X}")


def check_sorted_unique(name: str, keys: list[str]):
    encoded = [k.encode("utf-8") for k in keys]
    for i in range(1, len(encoded)):
        if encoded[i - 1] >= encoded[i]:
            error(name, i + 1, f"key {keys[i]!r} is not after {keys[i - 1]!r} in UTF-8 byte order")


def parse_number(name: str, number: int, text: str, low: float, high: float) -> float | None:
    if not NUMBER.fullmatch(text):
        error(name, number, f"not a number: {text!r}")
        return None
    value = float(text)
    if not math.isfinite(value) or not low <= value <= high:
        error(name, number, f"number {value} outside [{low}, {high}]")
        return None
    return value


def check_lexicon(base: Path) -> int:
    lines = read_lines(base, LEXICON)
    keys = []
    for number, line in enumerate(lines, 1):
        parts = line.split(" ")
        if len(parts) < 3 or len(parts) % 2 == 0:
            error(LEXICON, number, "expected '<reading> <value> <score> [<value> <score> ...]'")
            continue
        reading, pairs = parts[0], parts[1:]
        keys.append(reading)
        if not READING.fullmatch(reading):
            error(LEXICON, number, f"invalid reading {reading!r}")
        if len(pairs) // 2 > MAX_VALUES_PER_READING:
            error(LEXICON, number, "too many values")
        scores = []
        for value, score in zip(pairs[::2], pairs[1::2]):
            if len(value) > MAX_VALUE_CHARS:
                error(LEXICON, number, f"value too long: {value!r}")
            if value.startswith("MACRO@"):
                error(LEXICON, number, f"macro value: {value!r}")
            parsed = parse_number(LEXICON, number, score, -20.0, 0.0)
            if parsed is not None:
                scores.append(parsed)
        if scores != sorted(scores, reverse=True):
            error(LEXICON, number, "values are not sorted by score, highest first")
    check_sorted_unique(LEXICON, keys)
    return len(lines)


def check_syllables(base: Path) -> int:
    lines = read_lines(base, SYLLABLES)
    keys = []
    for number, line in enumerate(lines, 1):
        parts = line.split(" ")
        if len(parts) != 2:
            error(SYLLABLES, number, "expected '<reading> <weight>'")
            continue
        keys.append(parts[0])
        if not READING.fullmatch(parts[0]) or "-" in parts[0]:
            error(SYLLABLES, number, f"invalid syllable {parts[0]!r}")
        parse_number(SYLLABLES, number, parts[1], 0.0, 1.0)
    check_sorted_unique(SYLLABLES, keys)
    return len(lines)


def check_associated(base: Path) -> int:
    lines = read_lines(base, ASSOCIATED)
    keys = []
    for number, line in enumerate(lines, 1):
        parts = line.split(" ")
        if len(parts) < 2:
            error(ASSOCIATED, number, "expected '<key> <ending> [<ending> ...]'")
            continue
        keys.append(parts[0])
        if not HAN.fullmatch(parts[0]) or len(parts[0]) > 2:
            error(ASSOCIATED, number, f"invalid key {parts[0]!r}")
        endings = parts[1:]
        if len(endings) > MAX_ASSOCIATED_PHRASES:
            error(ASSOCIATED, number, "too many endings")
        if len(set(endings)) != len(endings):
            error(ASSOCIATED, number, "repeated ending")
        for ending in endings:
            if not HAN.fullmatch(ending) or len(ending) > MAX_VALUE_CHARS:
                error(ASSOCIATED, number, f"invalid ending {ending!r}")
    check_sorted_unique(ASSOCIATED, keys)
    return len(lines)


def check_source(base: Path):
    path = base / SOURCE
    if not path.is_file() or path.is_symlink():
        error(SOURCE, 0, "missing or not a regular file")
    elif not SOURCE_LINE.fullmatch(path.read_text(encoding="utf-8")):
        error(SOURCE, 1, "unexpected content")


def count_lines(base: Path, name: str) -> int:
    with (base / name).open("rb") as f:
        return sum(1 for _ in f)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("assets", type=Path)
    parser.add_argument("--baseline", type=Path)
    args = parser.parse_args()

    counts = {
        LEXICON: check_lexicon(args.assets),
        SYLLABLES: check_syllables(args.assets),
        ASSOCIATED: check_associated(args.assets),
    }
    check_source(args.assets)

    if args.baseline:
        for name, count in counts.items():
            old = count_lines(args.baseline, name)
            if old and abs(count - old) / old > MAX_CHANGE:
                error(name, 0, f"line count changed from {old} to {count}, more than {MAX_CHANGE:.0%}")

    if errors:
        report()
    print(", ".join(f"{name}: {count} lines" for name, count in counts.items()) + ", all valid")


if __name__ == "__main__":
    main()

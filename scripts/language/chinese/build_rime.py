#!/usr/bin/env python3
"""Builds the Pinyin, Jyutping, Cangjie and stroke assets from Rime's dictionaries.

Sources (clone them into one directory):

    https://github.com/rime/rime-luna-pinyin  (LGPL-3.0)  Pinyin readings
    https://github.com/rime/rime-essay        (LGPL-3.0)  phrase frequencies
    https://github.com/rime/rime-cantonese    (CC BY 4.0) Jyutping readings
    https://github.com/rime/rime-cangjie      (LGPL-3.0)  Cangjie 5 codes
    https://github.com/rime/rime-stroke       (LGPL-3.0)  stroke codes

Requires the `opencc` Python package, at the version pinned in requirements.txt, to convert
between character sets. Run:

    pip install --require-hashes -r scripts/language/chinese/requirements.txt
    python3 scripts/language/chinese/build_rime.py <directory with the clones>

Cangjie phrases get codes from the encoder rules in cangjie5.dict.yaml, as Rime gives them, for
the essay phrases it would include.

Output, under app/src/main/assets/language/chinese/<region>/<method>/:

    lexicon.txt    <reading> <value> <score> [<value> <score> ...]
    syllables.txt  <syllable> <weight>                      (Pinyin and Jyutping only)

and <region>/associated.txt for the regions without one. The format is the same as the
Bopomofo assets built by zh-Hant-TW/build_lexicon.py: lines are sorted by the UTF-8 bytes of
the key and scores are log10 probabilities. Pinyin and Jyutping readings are toneless
syllables joined by "-", e.g. "ni-hao". Cangjie codes are the letters a-y and stroke codes
are h (一), s (丨), p (丿), n (丶) and z (乛).
"""

import importlib.metadata
import math
import re
import subprocess
import sys
from pathlib import Path

import opencc

sys.path.insert(0, str(Path(__file__).resolve().parent / "zh-Hant-TW"))
from build_lexicon import build_associated  # noqa: E402

OPENCC_VERSION = "1.4.2"  # Keep in sync with requirements.txt
ASSETS = Path(__file__).resolve().parents[3] / "app/src/main/assets/language/chinese"
HAN = re.compile(r"[㐀-䶿一-鿿豈-﫿\U00020000-\U0003134f]+")
PINYIN = re.compile(r"[a-z]+")
CANGJIE = re.compile(r"[a-y]{1,5}")
STROKE = re.compile(r"[hspnz]+")

MAX_VALUES_PER_READING = 60
MAX_TABLE_VALUES_PER_CODE = 40
MAX_CANGJIE_PHRASES = 60_000
MIN_CANGJIE_PHRASE_WEIGHT = 100  # min_phrase_weight in cangjie5.dict.yaml
MAX_CANGJIE_PHRASE_LENGTH = 7  # max_phrase_length in cangjie5.dict.yaml
MAX_CODES_PER_PHRASE = 4
MAX_PHRASES = 160_000
MAX_PHRASE_LENGTH = 6
DEFAULT_PHRASE_WEIGHT = 1.0

REGIONS = {
    "zh-Hans": "t2s",
    "zh-Hant-TW": "t2tw",
    "zh-Hant-HK": "t2hk",
}


def read_dict(path: Path) -> list[list[str]]:
    """Returns the tab separated rows after the YAML header of a Rime .dict.yaml file."""
    rows = []
    in_body = False
    with path.open(encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\r\n")
            if not in_body:
                in_body = line == "..."
                continue
            if not line or line.startswith("#"):
                continue
            rows.append(line.split("\t"))
    return rows


def percent(field: str | None) -> float | None:
    if not field:
        return None
    try:
        return float(field.rstrip("%")) / 100 if field.endswith("%") else float(field)
    except ValueError:
        return None


def read_essay(path: Path) -> dict[str, float]:
    weights = {}
    with path.open(encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) == 2 and HAN.fullmatch(parts[0]):
                weights[parts[0]] = float(parts[1])
    return weights


def git_commit(repo: Path) -> str:
    return subprocess.run(["git", "-C", str(repo), "rev-parse", "HEAD"], capture_output=True, text=True,
                          check=True).stdout.strip()


class Phonetic:
    """Readings of characters and phrases for one phonetic scheme."""

    def __init__(self) -> None:
        # char -> {syllable: share}
        self.char_readings: dict[str, dict[str, float]] = {}
        # phrase -> set of readings ("ni-hao")
        self.phrase_readings: dict[str, set[str]] = {}

    def add_char(self, char: str, syllable: str, share: float | None) -> None:
        readings = self.char_readings.setdefault(char, {})
        value = share if share is not None else -1.0
        readings[syllable] = max(readings[syllable], value) if syllable in readings else value

    def add_phrase(self, phrase: str, reading: str) -> None:
        self.phrase_readings.setdefault(phrase, set()).add(reading)

    def normalize(self) -> None:
        """Turns unknown shares into an even split of what is left."""
        for readings in self.char_readings.values():
            known = sum(v for v in readings.values() if v >= 0)
            unknown = [k for k, v in readings.items() if v < 0]
            rest = max(1.0 - known, 0.0)
            for k in unknown:
                readings[k] = rest / len(unknown) if rest > 0 else 1.0 / len(readings)
            total = sum(readings.values()) or 1.0
            for k in readings:
                readings[k] /= total

    def guess_reading(self, phrase: str) -> str | None:
        """The reading of a phrase made of each character's most common reading."""
        syllables = []
        for char in phrase:
            readings = self.char_readings.get(char)
            if not readings:
                return None
            syllables.append(max(readings.items(), key=lambda kv: kv[1])[0])
        return "-".join(syllables)

    def build(self, essay: dict[str, float], convert) -> dict[str, dict[str, float]]:
        """Scores every (reading, value) by the essay frequency, with values converted by [convert]."""
        self.normalize()
        total = sum(essay.values())
        floor = DEFAULT_PHRASE_WEIGHT

        weights: dict[tuple[str, str], float] = {}

        def add(reading: str, value: str, weight: float) -> None:
            value = convert(value)
            key = (reading, value)
            weights[key] = weights.get(key, 0.0) + weight

        for char, readings in self.char_readings.items():
            weight = essay.get(char, floor)
            for syllable, share in readings.items():
                add(syllable, char, max(weight * share, floor * 0.1))

        phrases = {p for p in essay if 2 <= len(p) <= MAX_PHRASE_LENGTH}
        phrases |= {p for p in self.phrase_readings if 2 <= len(p) <= MAX_PHRASE_LENGTH}
        ranked = sorted(phrases, key=lambda p: (-essay.get(p, floor), p))[:MAX_PHRASES]
        for phrase in ranked:
            readings = self.phrase_readings.get(phrase)
            if not readings:
                guessed = self.guess_reading(phrase)
                readings = {guessed} if guessed else set()
            weight = essay.get(phrase, floor)
            for reading in sorted(readings):
                add(reading, phrase, weight / len(readings))

        entries: dict[str, dict[str, float]] = {}
        for (reading, value), weight in weights.items():
            entries.setdefault(reading, {})[value] = math.log10(max(weight, floor * 0.01) / total)
        return entries


def load_pinyin(rime: Path) -> Phonetic:
    phonetic = Phonetic()
    for row in read_dict(rime / "rime-luna-pinyin/luna_pinyin.dict.yaml"):
        if len(row) < 2 or not HAN.fullmatch(row[0]):
            continue
        syllables = row[1].split(" ")
        if not all(PINYIN.fullmatch(s) for s in syllables) or len(syllables) != len(row[0]):
            continue
        if len(row[0]) == 1:
            phonetic.add_char(row[0], syllables[0], percent(row[2] if len(row) > 2 else None))
        else:
            phonetic.add_phrase(row[0], "-".join(syllables))
    return phonetic


def load_jyutping(rime: Path) -> Phonetic:
    phonetic = Phonetic()
    base = rime / "rime-cantonese"
    for name in ("chars", "words", "phrase"):
        for row in read_dict(base / f"jyut6ping3.{name}.dict.yaml"):
            if not HAN.fullmatch(row[0]):
                continue
            if len(row) < 2 or not row[1]:
                if len(row[0]) > 1:
                    phonetic.phrase_readings.setdefault(row[0], set())
                continue
            syllables = [re.sub(r"[1-6]$", "", s) for s in row[1].split(" ")]
            if not all(PINYIN.fullmatch(s) for s in syllables) or len(syllables) != len(row[0]):
                continue
            if len(row[0]) == 1:
                phonetic.add_char(row[0], syllables[0], percent(row[2] if len(row) > 2 else None))
            else:
                phonetic.add_phrase(row[0], "-".join(syllables))
    # Phrases listed without readings are guessed when built.
    phonetic.phrase_readings = {k: v for k, v in phonetic.phrase_readings.items() if v} | {
        k: set() for k, v in phonetic.phrase_readings.items() if not v
    }
    return phonetic


def load_table(rows: list[list[str]], code_pattern: re.Pattern) -> dict[str, set[str]]:
    """char -> codes"""
    codes: dict[str, set[str]] = {}
    for row in rows:
        if len(row) >= 2 and len(row[0]) == 1 and HAN.fullmatch(row[0]) and code_pattern.fullmatch(row[1]):
            codes.setdefault(row[0], set()).add(row[1])
    return codes


def read_yaml_header(path: Path) -> str:
    with path.open(encoding="utf-8") as f:
        return f.read().split("\n...", 1)[0]


class PhraseEncoder:
    """Rime's table encoder: makes phrase codes from the codes of their characters.

    A rule such as "AaAzBaBbBz" takes, for each upper/lower case pair, the character (A first,
    Z last, Y second to last) and the letter of its code (a first, z last). A letter is left out
    when it is not after the one taken before from the same character, as in the one letter code
    of 中. Counting from the end starts before the first tail anchor in a stem, such as "ybb'r"
    for 過, found after the letter taken before and the one following it, as librime does.
    """

    def __init__(self, header: str) -> None:
        self.rules: list[tuple[int, int, str]] = []
        for match in re.finditer(r"- length_equal: (\d+)\s+formula: \"(\w+)\"", header):
            self.rules.append((int(match[1]), int(match[1]), match[2]))
        for match in re.finditer(r"- length_in_range: \[(\d+), (\d+)\]\s+formula: \"(\w+)\"", header):
            self.rules.append((int(match[1]), int(match[2]), match[3]))
        self.excludes = [re.compile(p) for p in re.findall(r"- '(\^[^']*)'", header)]
        anchor = re.search(r"tail_anchor: \"(.)\"|tail_anchor: '(.)'", header)
        self.tail_anchor = (anchor[1] or anchor[2]) if anchor else None
        if not self.rules:
            raise ValueError("No encoder rules found")

    def encode(self, codes: list[str]) -> str | None:
        formula = next((f for low, high, f in self.rules if low <= len(codes) <= high), None)
        if formula is None:
            return None
        result = []
        last_char, last_pos = -1, -1
        for i in range(0, len(formula), 2):
            char_index = self._index(formula[i].lower(), len(codes))
            if not 0 <= char_index < len(codes):
                return None
            code = codes[char_index]
            start = last_pos + 1 if char_index == last_char else 0
            pos = self._position(code, formula[i + 1], start)
            if pos is None or (char_index == last_char and pos <= last_pos):
                continue
            result.append(code[pos])
            last_char, last_pos = char_index, pos
        return "".join(result)

    def _position(self, code: str, letter: str, start: int) -> int | None:
        """Where in [code] the letter that [letter] selects is, skipping tail anchors."""
        end = len(code)
        if letter > "u" and self.tail_anchor:
            tail = code.find(self.tail_anchor, start + 1)
            end = tail if tail >= 0 else end
        letters = [i for i in range(end) if code[i] != self.tail_anchor]
        index = self._index(letter, len(letters))
        return letters[index] if 0 <= index < len(letters) else None

    @staticmethod
    def _index(letter: str, size: int) -> int:
        # a to u count from the start, v to z from the end.
        return ord(letter) - ord("a") if letter <= "u" else size - (ord("z") - ord(letter)) - 1

    def phrase_codes(self, phrase: str, char_codes: dict[str, set[str]]) -> set[str]:
        options = []
        for char in phrase:
            codes = sorted(c for c in char_codes.get(char, ()) if not any(p.match(c) for p in self.excludes))
            if not codes:
                return set()
            options.append(codes)
        combinations: list[list[str]] = [[]]
        for codes in options:
            combinations = [c + [code] for c in combinations for code in codes][:MAX_CODES_PER_PHRASE * 4]
        encoded = {self.encode(c) for c in combinations}
        return {c for c in encoded if c}


def load_cangjie_encoding_codes(rows: list[list[str]]) -> dict[str, set[str]]:
    """char -> the codes phrases are made of: its stems where it has them, else its codes."""
    codes: dict[str, set[str]] = {}
    stems: dict[str, set[str]] = {}
    for row in rows:
        if len(row) >= 2 and len(row[0]) == 1 and CANGJIE.fullmatch(row[1]):
            codes.setdefault(row[0], set()).add(row[1])
            if len(row) >= 3 and row[2]:
                stems.setdefault(row[0], set()).add(row[2])
    return codes | stems


def add_table_phrases(entries: dict[str, dict[str, float]], encoder: PhraseEncoder,
                      char_codes: dict[str, set[str]], essay: dict[str, float], convert) -> int:
    """Adds the most common essay phrases, in a region's characters, under their codes."""
    total = sum(essay.values())
    phrases: dict[str, float] = {}
    for phrase, weight in essay.items():
        if 2 <= len(phrase) <= MAX_CANGJIE_PHRASE_LENGTH and weight >= MIN_CANGJIE_PHRASE_WEIGHT:
            value = convert(phrase)
            phrases[value] = phrases.get(value, 0.0) + weight
    added = 0
    for phrase, weight in sorted(phrases.items(), key=lambda kv: (-kv[1], kv[0])):
        codes = sorted(encoder.phrase_codes(phrase, char_codes))[:MAX_CODES_PER_PHRASE]
        if not codes:
            continue
        score = math.log10(weight / total)
        for code in codes:
            entries.setdefault(code, {})[phrase] = max(entries.get(code, {}).get(phrase, score), score)
        added += 1
        if added >= MAX_CANGJIE_PHRASES:
            break
    return added


def build_table(codes: dict[str, set[str]], essay: dict[str, float], keep) -> dict[str, dict[str, float]]:
    total = sum(essay.values())
    entries: dict[str, dict[str, float]] = {}
    for char, char_codes in codes.items():
        if not keep(char):
            continue
        score = math.log10(max(essay.get(char, 0.0), DEFAULT_PHRASE_WEIGHT * 0.1) / total)
        for code in char_codes:
            entries.setdefault(code, {})[char] = score
    return entries


def write_lexicon(entries: dict[str, dict[str, float]], path: Path, limit: int) -> int:
    lines = []
    for reading in sorted(entries, key=lambda r: r.encode("utf-8")):
        ranked = sorted(entries[reading].items(), key=lambda kv: (-kv[1], kv[0]))[:limit]
        lines.append(f"{reading} {' '.join(f'{value} {score:.4g}' for value, score in ranked)}\n")
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="\n") as f:
        f.writelines(lines)
    return len(lines)


def write_syllables(entries: dict[str, dict[str, float]], path: Path) -> None:
    lines = []
    for reading in sorted(entries, key=lambda r: r.encode("utf-8")):
        if "-" in reading:
            continue
        weight = sum(10 ** float(f"{score:.4g}") for score in entries[reading].values())
        lines.append(f"{reading} {weight:.4g}\n")
    with path.open("w", encoding="utf-8", newline="\n") as f:
        f.writelines(lines)


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    rime = Path(sys.argv[1])
    installed = importlib.metadata.version("opencc")
    if installed != OPENCC_VERSION:
        sys.exit(f"opencc {OPENCC_VERSION} is required, found {installed}")
    essay = read_essay(rime / "rime-essay/essay.txt")
    converters = {region: opencc.OpenCC(config).convert for region, config in REGIONS.items()}
    commits = {repo: git_commit(rime / repo) for repo in
               ("rime-luna-pinyin", "rime-essay", "rime-cantonese", "rime-cangjie", "rime-stroke")}

    # Essay frequencies are in traditional characters; index them by each region's characters too.
    region_essay = {}
    for region, convert in converters.items():
        converted: dict[str, float] = {}
        for phrase, weight in essay.items():
            value = convert(phrase)
            converted[value] = converted.get(value, 0.0) + weight
        region_essay[region] = converted

    pinyin = load_pinyin(rime)
    jyutping = load_jyutping(rime)
    cangjie_rows = sum((read_dict(rime / f"rime-cangjie/cangjie5.{part}.dict.yaml")
                        for part in ("base", "stem", "extended")), [])
    cangjie = load_table(cangjie_rows, CANGJIE)
    cangjie_encoding = load_cangjie_encoding_codes(cangjie_rows)
    cangjie_encoder = PhraseEncoder(read_yaml_header(rime / "rime-cangjie/cangjie5.dict.yaml"))
    stroke = load_table(read_dict(rime / "rime-stroke/stroke.dict.yaml"), STROKE)

    to_traditional = opencc.OpenCC("s2t").convert

    def same_in(region):
        convert = converters[region]
        if region == "zh-Hans":
            return lambda char: convert(char) == char
        # Leave out simplified characters, which t2tw and t2hk keep as they are.
        return lambda char: convert(char) == char and to_traditional(char) == char

    outputs = {
        ("zh-Hans", "pinyin"): (pinyin.build(essay, converters["zh-Hans"]), True),
        ("zh-Hant-TW", "pinyin"): (pinyin.build(essay, converters["zh-Hant-TW"]), True),
        ("zh-Hant-HK", "jyutping"): (jyutping.build(essay, converters["zh-Hant-HK"]), True),
    }
    for region in REGIONS:
        table = build_table(cangjie, region_essay[region], same_in(region))
        added = add_table_phrases(table, cangjie_encoder, cangjie_encoding, essay, converters[region])
        print(f"{added} Cangjie phrases added for {region}")
        outputs[(region, "cangjie")] = (table, False)
        outputs[(region, "stroke")] = (build_table(stroke, region_essay[region], same_in(region)), False)

    sources = {
        "pinyin": ["rime-luna-pinyin", "rime-essay"],
        "jyutping": ["rime-cantonese", "rime-essay"],
        "cangjie": ["rime-cangjie", "rime-essay"],
        "stroke": ["rime-stroke", "rime-essay"],
    }
    for (region, method), (entries, phonetic) in outputs.items():
        directory = ASSETS / region / method
        limit = MAX_VALUES_PER_READING if phonetic else MAX_TABLE_VALUES_PER_CODE
        count = write_lexicon(entries, directory / "lexicon.txt", limit)
        if phonetic:
            write_syllables(entries, directory / "syllables.txt")
        (directory / "SOURCE").write_text(
            "".join(f"Generated from {repo} commit {commits[repo]} by scripts/language/chinese/build_rime.py\n"
                    for repo in sources[method]),
            encoding="utf-8",
        )
        print(f"{count} keys written to {directory / 'lexicon.txt'}")

    # Bopomofo already provides zh-Hant-TW/associated.txt.
    for region, entries in (("zh-Hans", outputs[("zh-Hans", "pinyin")][0]),
                            ("zh-Hant-HK", outputs[("zh-Hant-HK", "jyutping")][0])):
        associated = build_associated(entries)
        with (ASSETS / region / "associated.txt").open("w", encoding="utf-8", newline="\n") as f:
            f.writelines(associated)
        print(f"{len(associated)} associated phrase keys written for {region}")


if __name__ == "__main__":
    main()

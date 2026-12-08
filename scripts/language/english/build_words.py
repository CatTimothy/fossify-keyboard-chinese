#!/usr/bin/env python3
"""Builds the English word list used for word suggestions and key hit areas.

The source is en_50k.txt from FrequencyWords (https://github.com/hermitdave/FrequencyWords),
word frequencies from OpenSubtitles 2018. Its code is MIT licensed and its content is
licensed under CC-BY-SA 4.0. Run:

    python3 scripts/language/english/build_words.py <path/to/en_50k.txt> <FrequencyWords commit>

Output (app/src/main/assets/language/english/words.txt), one word per line, sorted by the word:

    <word> <count>
"""

import re
import sys
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[3] / "app/src/main/assets/language/english/words.txt"
WORD = re.compile(r"[a-z]+(?:'[a-z]+)?")
MAX_WORDS = 30000
# Words that are always capitalized.
CAPITALIZED = {"i", "i'm", "i'll", "i've", "i'd"}


def main() -> None:
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    source, commit = Path(sys.argv[1]), sys.argv[2]

    counts: dict[str, int] = {}
    with source.open(encoding="utf-8") as f:
        for line in f:
            parts = line.split()
            if len(parts) != 2 or not WORD.fullmatch(parts[0]):
                continue
            word = parts[0]
            if word in CAPITALIZED:
                word = word[0].upper() + word[1:]
            counts[word] = counts.get(word, 0) + int(parts[1])
            if len(counts) >= MAX_WORDS:
                break

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with OUTPUT.open("w", encoding="utf-8", newline="\n") as f:
        for word in sorted(counts, key=str.lower):
            f.write(f"{word} {counts[word]}\n")
    (OUTPUT.parent / "SOURCE").write_text(
        f"Generated from FrequencyWords commit {commit} (content/2018/en/en_50k.txt) "
        "by scripts/language/english/build_words.py\n",
        encoding="utf-8",
    )
    print(f"{len(counts)} words written to {OUTPUT}")


if __name__ == "__main__":
    main()

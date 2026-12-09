# Kitty Keyboard (Fossify fork)

Fork of Fossify Keyboard. Keep every change as close to upstream's code and folder style as possible,
so that upstream merges stay easy.

## Code style
- Follow `.editorconfig` (4 spaces, LF) and `detekt.yml` (max line length 120 in detekt, no magic numbers,
  complex conditions extracted into named vals). `./gradlew detekt` must pass with zero issues.
- Kotlin only, under `app/src/main/kotlin/org/fossify/keyboard/`, using upstream's top-level packages
  (`activities`, `helpers`, `extensions`, `services`, `views`, …). Don't add new top-level packages for
  generic code; put it where upstream would.
- Keyboard language IDs go in `helpers/Constants.kt` (`LANGUAGE_*`), settings in `helpers/Config.kt`,
  language names in `extensions/KeyboardLanguageExt.kt`, user-visible text in `res/values*/strings.xml`.
- `@Suppress("TooManyFunctions")` is acceptable only for classes implementing a wide interface/handler.

## Per-language code: one folder per language
- `inputmethods/<language>/` holds everything specific to one language, e.g. `inputmethods/english/`,
  `inputmethods/chinese/`. `SimpleKeyboardIME` only dispatches to the language's handler; no
  language logic in `services/`.
- Inside a language, group by method family and keep shared code in `core/`:
  `chinese/core/` (engine interface, handler, lexicon, reading grid — region/method neutral),
  `chinese/bopomofo/`, `chinese/phonetic/` (Pinyin, Jyutping), `chinese/table/` (Cangjie, stroke).
- `core/` must not contain region- or method-specific asset paths. Asset paths for Chinese are owned by
  `chinese/ChineseInputMethods.kt` (the registry mapping `LANGUAGE_*` → `ChineseInputSpec`); a single-
  method language may keep its path as `ASSET_PATH` in its own class (e.g. `EnglishWords`).
- Adding a Chinese method: add a `LANGUAGE_*` constant, register it in `ChineseInputMethods`, add the
  key layout as `res/xml/keys_letters_chinese_<method>.xml`, and the name in `KeyboardLanguageExt`.

## Assets, scripts, tests mirror the same layout
- Data: `app/src/main/assets/language/<language>/[<region>/][<method>/]` (e.g. `chinese/zh-Hant-TW/bopomofo/lexicon.txt`).
  Each imported data set carries `LICENSE` and `SOURCE` files next to it.
- Generators/validators: `scripts/language/<language>/[<region>/]`, Python run with `python3 -I`;
  dependencies pinned by hash in `requirements.txt`. Never commit `__pycache__`.
- Tests: `app/src/test/kotlin/.../inputmethods/<language>/<family>/` mirroring main, fixtures in
  `app/src/test/resources/language/<language>/...`. Run `./gradlew testFossDebugUnitTest`.
- Asset updates go through `.github/workflows/update-language-assets.yml` (upstream code runs without tokens).

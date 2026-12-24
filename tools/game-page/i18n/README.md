# Language files (game screen)

Every word the player sees comes from these files. The code never contains display text.

| File | What |
|---|---|
| `ko.json` | Korean, the **source** language. Every key starts here. |
| `en.json` | English (default for non-Korean devices). |
| `<lang>.json` | Any new language: same keys as `ko.json`, plus `lang_name` (the language's own name, shown in Settings). |
| `core-<lang>.json` | Labels the core engine sends in Korean, swapped on screen: `apps` (app id → name), `byId` (`backup.<id>`, `cloud.<id>`, `ad.<id>`, `item.<id>`, `ach.<id>`), `text` (core vocabulary that has no id yet: regions, categories, missions, tickets; numbers are `#`). Korean needs no core file. |
| `brand-swap.json` | Spare app names for a trademark complaint. Off by default; `python3 tools/game-page/build.py --swap-names` puts them on every screen. When to use them: `docs/content/play/brand-check.md`. |

App names, notification lines and unique-effect lines live with the content: `docs/content/l10n/<lang>.json`, `docs/content/app-effects.<lang>.json`.

## In code
- `$t('key')`, `$t('key', a, b)` with placeholders `{0}`, `{1}`. Static HTML: `data-i18n="key"`, `data-i18n-aria="key"`.
- Never compare against display text; compare ids and kinds.

## The build refuses to ship a hole (`python3 tools/game-page/build.py`, or `python3 tools/game-page/i18n/check.py` for a report)
Every language other than Korean is checked the same way (`i18n/check.py`):
- every key of `ko.json`, no extra keys, the same `{n}` placeholders;
- every label the core engine sends (`core-catalog.json`) is covered by `core-<lang>.json` — by id or by text;
- no Korean letters in a translation (only `lang_name` may be Korean);
- `docs/content/l10n/<lang>.json` and `docs/content/app-effects.<lang>.json` exist and cover every app;
- **stale guard** (`lock.json`): each translation remembers a fingerprint of the Korean it was made from. Change the Korean
  without the translation and the build stops and names the key. Change both (normal) and the fingerprint updates itself.
  If the old translation still fits: `check.py ok <lang> <key>`.
- the core engine changed since `core-catalog.json` was made → rerun `python3 tools/game-page/i18n/core_catalog.py`
  (builds `core/`, plays a few states on the dev server and lists every Korean label it sends).
Plus, for the page itself: Korean text in `game.tpl.html` code (comments are fine), or `$t('…')` / `data-i18n` with an
unknown key, fails. At runtime a hole falls back to English, then Korean, and is listed in `I18N.missing`.

## Language choice
Settings → Language lists every language file by its `lang_name`. Order: Settings choice → `?lang=` → device language → English.

## Per-language settings (keys in each language file)
- `lang_name`: the language's own name.
- `lang_line_chars`: characters per Miru dialogue line (Korean 17, English 32; CJK languages ≈ 17).

## Data that is not translated
- `syn-colors.json`: synergy colour per Korean region/category (+ English ids). The build adds each language's translated
  label from `core-<lang>.json`, so a new language needs nothing here.
- Title logo: `docs/design/title/logo-<lang>.webp` if it exists, otherwise the English logo.

## Adding a language (e.g. `ja`)
1. `python3 tools/game-page/i18n/check.py new ja 日本語` — copies the English files to fill in:
   `i18n/ja.json`, `i18n/core-ja.json`, `docs/content/l10n/ja.json`, `docs/content/app-effects.ja.json`.
2. Translate them (set `lang_line_chars`). `check.py` shows how many strings are still the same as English.
3. Optional: `docs/design/title/logo-ja.webp`.
4. Build, then run the language crawl in both themes.
Outside this page (not covered here): Android `res/values-<lang>/strings.xml` and the Play store listing.

"""Language-pack checks, shared by build.py and the command line.

  python3 tools/game-page/i18n/check.py              # coverage report for every language (exit 1 on a hole)
  python3 tools/game-page/i18n/check.py new ja 日本語  # start a language: copies the English files to fill in
  python3 tools/game-page/i18n/check.py ok en KEY…   # the Korean changed but this translation still fits: accept it

What a language must have (Korean is the source; every other language is checked the same way):
  i18n/<lang>.json                   every key of ko.json, same {n} placeholders, no Korean letters, lang_name
  i18n/core-<lang>.json              every label in core-catalog.json (what the core engine sends in Korean)
  docs/content/l10n/<lang>.json      app notification lines ("lines": app id → messages)
  docs/content/app-effects.<lang>.json   unique-effect lines (when / then / note)
Stale guard (lock.json): for each translated string we keep a fingerprint of the Korean it was made from. If the
Korean changes and the translation does not, the build stops and names the key, so no language keeps an old meaning.
Changing both together (the normal case) updates the fingerprint by itself.
"""
import hashlib, json, pathlib, re, shutil, sys

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[2]
CONTENT = ROOT / "docs/content"
LOCK = HERE / "lock.json"
CATALOG = HERE / "core-catalog.json"
SWAP = HERE / "brand-swap.json"   # spare names for a trademark complaint, shown only by build.py --swap-names
HAN = re.compile(r"[가-힣ㄱ-ㆎ]")
PH = re.compile(r"\{\d\}")
TOK = re.compile(r"[+\-−×÷₩$~]?[0-9A-Za-z][0-9A-Za-z.,:%/'’]*(?: [0-9A-Za-z][0-9A-Za-z.,:%/'’]*)*%?")  # = page coreText()
LANG_FILE = re.compile(r"[a-z]{2}(-[A-Za-z]{2,4})?")
KO_OK = {"lang_name"}   # keys whose value may be Korean in any language (none today besides the language's own name)


def fp(s):
    return hashlib.sha1(json.dumps(s, ensure_ascii=False, sort_keys=True).encode()).hexdigest()[:10]


def load():
    locs = {f.stem: json.loads(f.read_text()) for f in sorted(HERE.glob("*.json")) if LANG_FILE.fullmatch(f.stem)}
    core = {f.stem[5:]: json.loads(f.read_text()) for f in sorted(HERE.glob("core-*.json")) if LANG_FILE.fullmatch(f.stem[5:])}
    return locs, core


def core_hash():
    h = hashlib.sha256()
    for f in sorted((ROOT / "core/src/main").rglob("*.kt")):
        h.update(f.relative_to(ROOT).as_posix().encode()); h.update(f.read_bytes())
    return h.hexdigest()[:16]


def sources(lang, locs, core, cat):
    """(key → (Korean source, this language's value)) for everything a translator owns; value None = missing."""
    out, ko, tbl, c = {}, locs["ko"], locs.get(lang, {}), core.get(lang, {})
    for k, v in ko.items(): out["ui:" + k] = (v, tbl.get(k))
    by, tx, ap = c.get("byId", {}), c.get("text", {}), c.get("apps", {})
    for k, v in cat.get("byId", {}).items():   # page: byId first, then the normalized text
        out["core:" + k] = (v, by.get(k, tx.get(TOK.sub("#", v.strip()))))
    for k, v in cat.get("text", {}).items(): out["text:" + k] = (k, tx.get(k))
    for k, v in cat.get("apps", {}).items(): out["app:" + k] = (v, ap.get(k))
    for k, v in (core.get("ko", {}).get("text") or {}).items():   # vocabulary the page swaps that the crawl may not reach
        out.setdefault("text:" + k, (k, tx.get(k)))
    return out


def content_files(lang):
    return CONTENT / "l10n" / f"{lang}.json", CONTENT / f"app-effects.{lang}.json"


def swap_problems(core, cat):
    """The spare names stay usable while nobody uses them: real app ids, short enough for the board, not taken by another app."""
    out, spare, ko, en = [], json.loads(SWAP.read_text()), cat.get("apps", {}), core.get("en", {}).get("apps", {})
    for k, a in spare["apps"].items():
        if k not in ko: out.append(f"brand-swap: no app {k!r}")
        if len(a["ko"]) > 6 or len(a["en"]) > 12: out.append(f"brand-swap: {k} is too long for the board (6 Korean, 12 English letters)")
        if HAN.search(a["en"]): out.append(f"brand-swap: Korean letters in the English name of {k}")
        if a["ko"] in ko.values() or a["en"] in en.values(): out.append(f"brand-swap: {k} takes a name another app has")
    for x in spare["lines"]:
        if x["app"] not in spare["apps"] or HAN.search(x["en"]): out.append(f"brand-swap: bad line for {x['app']}")
    return out


def check(locs, core, page="", write_lock=True):
    """Returns (problems, notes). problems stop the build; notes are informational (untranslated counts)."""
    problems, notes = [], []
    if "ko" not in locs: return ["i18n/ko.json is missing (Korean is the source language)"], notes
    base = locs["ko"]
    cat = json.loads(CATALOG.read_text()) if CATALOG.exists() else {}
    if not cat: problems.append("i18n/core-catalog.json missing — run python3 tools/game-page/i18n/core_catalog.py")
    elif cat.get("coreHash") != core_hash():
        problems.append("the core engine changed since core-catalog.json was made — run python3 tools/game-page/i18n/core_catalog.py")
    if cat: problems += swap_problems(core, cat)
    lock = json.loads(LOCK.read_text()) if LOCK.exists() else {}
    changed = False
    for k in set(re.findall(r"\$t\('([^']+)'", page)) - base.keys(): problems.append(f"code uses unknown key {k!r}")
    for k in set(re.findall(r'data-i18n(?:-aria)?="([^"]+)"', page)) - base.keys(): problems.append(f"html uses unknown key {k!r}")
    if "lang_name" not in base: problems.append("ko.json needs lang_name")
    for lang, tbl in locs.items():
        if lang == "ko": continue
        for k in tbl.keys() - base.keys(): problems.append(f"{lang}: extra key {k!r} (not in ko.json)")
        for k in base.keys() & tbl.keys():
            if set(PH.findall(base[k])) != set(PH.findall(tbl[k])): problems.append(f"{lang}: placeholders differ in {k!r}")
        if lang not in core: problems.append(f"{lang}: i18n/core-{lang}.json is missing")
        for f in content_files(lang):
            if not f.exists(): problems.append(f"{lang}: {f.relative_to(ROOT)} is missing")
        src = sources(lang, locs, core, cat)
        miss = [k for k, (_, v) in src.items() if v is None]
        for k in miss[:40]: problems.append(f"{lang}: missing {k} (ko: {src[k][0]!r})")
        if len(miss) > 40: problems.append(f"{lang}: … {len(miss) - 40} more missing")
        for k, (_, v) in src.items():
            if isinstance(v, str) and HAN.search(v) and k.split(":", 1)[1] not in KO_OK: problems.append(f"{lang}: Korean letters in {k}: {v!r}")
        L = lock.setdefault(lang, {})
        for k, (s, v) in src.items():
            if v is None: continue
            now = [fp(s), fp(v)]; was = L.get(k)
            if was is None or was == now: L[k] = now; changed |= was is None; continue
            if was[0] != now[0] and was[1] == now[1]:
                problems.append(f"{lang}: Korean changed but the translation did not — {k}: {s!r} → {v!r}  "
                                f"(update i18n file, or if it still fits: check.py ok {lang} {k})")
            else: L[k] = now; changed = True
        for k in list(L):
            if k not in src: del L[k]; changed = True
        if "en" in locs and lang != "en":
            same = sum(1 for k, v in tbl.items() if v == locs["en"].get(k) and v != base.get(k))
            if same: notes.append(f"{lang}: {same} strings still the same as English (untranslated?)")
        notes.append(f"{lang}: {len(src) - len(miss)}/{len(src)} strings")
    for lang in list(lock):
        if lang not in locs: del lock[lang]; changed = True
    if changed and write_lock and not problems: LOCK.write_text(json.dumps(lock, ensure_ascii=False, indent=0, sort_keys=True) + "\n")
    return problems, notes


def main(argv):
    if argv[:1] == ["new"] and len(argv) == 3:
        lang, name = argv[1], argv[2]
        assert LANG_FILE.fullmatch(lang), "language code like ja, zh-TW, pt-BR"
        en = json.loads((HERE / "en.json").read_text()); en["lang_name"] = name
        (HERE / f"{lang}.json").write_text(json.dumps(en, ensure_ascii=False, indent=1) + "\n")
        shutil.copy(HERE / "core-en.json", HERE / f"core-{lang}.json")
        for a, b in zip(content_files("en"), content_files(lang)): shutil.copy(a, b)
        print(f"{lang}: copied the English files — translate i18n/{lang}.json, i18n/core-{lang}.json, "
              f"docs/content/l10n/{lang}.json, docs/content/app-effects.{lang}.json; optional art: docs/design/title/logo-{lang}.webp")
        return 0
    if argv[:1] == ["ok"] and len(argv) >= 3:
        lock = json.loads(LOCK.read_text()); locs, core = load(); cat = json.loads(CATALOG.read_text())
        src = sources(argv[1], locs, core, cat)
        for k in argv[2:]:
            s, v = src[k]; lock[argv[1]][k] = [fp(s), fp(v)]; print("accepted", k)
        LOCK.write_text(json.dumps(lock, ensure_ascii=False, indent=0, sort_keys=True) + "\n"); return 0
    locs, core = load()
    page = (ROOT / "tools/game-page/game.tpl.html").read_text()
    problems, notes = check(locs, core, page)
    print("\n".join(notes))
    if problems: print("problems:\n  " + "\n  ".join(problems)); return 1
    print("ok"); return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

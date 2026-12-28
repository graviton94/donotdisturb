"""Compares the game calls of the page (game.tpl.html), the desktop dev server (DevServer.kt) and the phone (GameBridge.kt).
The page is played and tested against the dev server, so a call or an argument the phone does not know would only fail on a phone.
Run it after a change to any of the three; it needs no build:
  python3 tools/bridge_check.py          # the differences; exit code 1 when there are any
  python3 tools/bridge_check.py --list   # every call with its arguments
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main/java/com/graviton94/notificationcleaner"
PAGE = ROOT / "tools/game-page/game.tpl.html"
DEV = ROOT / "core/src/main/kotlin/com/graviton94/notificationcleaner/core/DevServer.kt"
HOST = APP / "GameBridge.kt"
SHELL = APP / "MainActivity.kt"
DUNGEON = DEV.with_name("Dungeon.kt")

# Dev server only, on purpose: fixtures, cheats, and pilots that are off in the growth rules. The page must not call them.
DEV_ONLY = {"refill", "new", "devSocial", "v19Fixture", "growthFixture", "batteryReturnFixture", "givePieces", "tune", "row", "bigWallet", "cheat", "offline",
            "startRecoveryJob", "swapNotifications", "startSpamShield", "feverInputReady"}
# The phone knows by itself whether the server opened the run, so it does not take the page's word for "counted".
DEV_ONLY_ARGS = {("swipe", "playback"), ("contestEnd", "counted")}
# Left in the page but never reached: auto-clean was removed and autoOn stays false.
UNREACHED = {"auto"}
# Buttons the page answers itself: they open and confirm the sync plan, which then calls syncConfirmed or syncWithUpgrade.
PAGE_ACTS = {"sync", "syncGo"}
# The page's own functions that hand a call on to api(), with the name of the parameter that carries it.
FORWARDS = {"gCall": "method", "bondCore": "route", "submitSheetAction": "act"}


class Unreadable(Exception): pass


def skip(text, i):
    """Index after the string, template, comment or bracket group that starts at [i], else after one character."""
    c = text[i]
    if c in "'\"`":
        i += 1
        while text[i] != c:
            if text[i] == "\\": i += 2
            elif c == "`" and text.startswith("${", i): i = skip(text, i + 1)
            else: i += 1
        return i + 1
    if text.startswith("// ", i): return text.index("\n", i)
    if c in "([{":
        i += 1
        while text[i] not in ")]}": i = skip(text, i)
    return i + 1


def split(text, marks=","):
    """The pieces between [marks], brackets and strings kept whole."""
    out, start, i = [], 0, 0
    while i < len(text):
        if text[i:i + 2] in ("?.", "??"): i += 2; continue
        if text[i] in marks: out.append(text[start:i]); start = i + 1
        i = skip(text, i)
    return [x.strip() for x in out + [text[start:]]]


def choices(expr):
    """The values of a plain expression or of a chain of a ? b : c ? d : e."""
    while expr.startswith("(") and skip(expr, 0) == len(expr): expr = expr[1:-1].strip()
    parts = split(expr, "?:")
    return [expr] if len(parts) == 1 else [y for x in parts[1::2] + parts[-1:] for y in choices(x)]


def names(expr):
    """Quoted names a call can start with, or None when it is not written out."""
    found = [re.fullmatch(r"'(\w+)'", x) for x in choices(expr)]
    return [m[1] for m in found] if all(found) else None


def definition(page, name):
    m = re.search(rf"(?:function {name}\(|const {name} = (?:async )?\(?)", page)
    if not m: raise Unreadable(f"{name} is not defined")
    at = page.index("{", skip(page, m.end() - 1) if page[m.end() - 1] == "(" else page.index("=>", m.end()))
    return page[at:skip(page, at)]


def keys(page, expr):
    """Argument names of an object literal, of a choice between literals, or of a page function that returns one."""
    out = set()
    for value in choices(expr):
        call = re.match(r"(\w+)\(", value)
        if value.startswith("{"):
            for entry in filter(None, split(value[1:-1])):
                if entry.startswith("..."): out |= keys(page, entry[3:])
                else: out.add(re.match(r"['\"]?(\w+)", entry)[1])
        elif call:
            body = definition(page, call[1])
            for m in re.finditer(r"return (?=\{)", body): out |= keys(page, body[m.end():skip(body, m.end())])
        else: raise Unreadable(value[:60])
    return out


def sheet_calls(page):
    """Buttons with data-act go through submitSheetAction, which builds the arguments from the act."""
    acts = set(re.findall(r'data-act="(\w+)"', page))
    for m in re.finditer(r'data-act="\$\{(\w+)\}"', page):   # a row builder that takes the act as a parameter
        maker = list(re.finditer(r"(?:function (\w+)\(|const (\w+) = \()([^)]*)\)", page[:m.start()]))[-1]
        name, at = maker[1] or maker[2], [x.strip() for x in maker[3].split(",")].index(m[1])
        for use in re.finditer(rf"(?<!function ){name}\(", page):
            act = names(split(page[use.end():skip(page, use.end() - 1) - 1])[at])
            if act is None: raise Unreadable(f"the act given to {name}")
            acts.update(act)
    for m in re.finditer(r"dataset\.act = ", page): acts.update(names(split(page[m.end():m.end() + 200], ";")[0]) or [])
    body = definition(page, "submitSheetAction")
    args = {act: set() for act in acts - PAGE_ACTS}
    chain = split(split(body[body.index("const args = ") + len("const args = "):], ";")[0], "?:")
    for test, value in zip(chain[::2], chain[1::2]):
        for act in re.findall(r"act === '(\w+)'", test): args.setdefault(act, set()).update(keys(page, value))
    for act, extra in re.findall(r"if \(act === '(\w+)'\) Object\.assign\(args, (.+?)\);", body): args[act] |= keys(page, extra)
    return args


def page_calls(page):
    calls, wrong = {}, []
    for name in ("api", *FORWARDS):
        for m in re.finditer(rf"(?<!function )(?<![\w.$]){name}\(", page):
            head, *rest = split(page[m.end():skip(page, m.end() - 1) - 1])
            if head in FORWARDS.values() or name == "submitSheetAction": continue
            at = f"game.tpl.html:{page.count(chr(10), 0, m.start()) + 1}"
            try:
                for call in names(head) or []: calls.setdefault(call, set()).update(keys(page, rest[0]) if rest else set())
                if names(head) is None: wrong.append(f"{at}: {name}({head[:40]}) - write the call out, or add its wrapper to FORWARDS")
            except Unreadable as e: wrong.append(f"{at}: cannot read the arguments of {name}({head[:40]}): {e}")
    try:
        for act, args in sheet_calls(page).items(): calls.setdefault(act, set()).update(args)
    except (Unreadable, ValueError) as e: wrong.append(f"game.tpl.html: cannot read the data-act buttons: {e}")
    return calls, wrong


def branches(code):
    """Bodies of the outermost when branches by label."""
    labels = list(re.finditer(r'^( +)((?:"\w+"(?:, )?)+|else) -> ', code, re.M))
    own = [m for m in labels if len(m[1]) == min(len(x[1]) for x in labels)]
    return {name: code[m.end():n.start() if n else len(code)] for m, n in zip(own, own[1:] + [None]) for name in re.findall(r"\w+", m[2])}


def kotlin_calls(code, opening, closing, reads):
    """label -> argument names. [reads] is how this file reads one argument; its small helpers are followed."""
    code = re.sub(r"(?m)^ *//.*\n|(?<= )// .*$", "", code)
    at = code.index(opening)
    start, level = at + len(opening), code[code.rindex("\n", 0, at) + 1:at]
    helper = {}
    for m in [*re.finditer(r"^( *)(?:private |internal )?fun (\w+)", code, re.M), *re.compile(rf"^({level})val (\w+)", re.M).finditer(code, 0, at)]:
        text = re.compile(rf".*\n(?:{m[1]}[ }}].*\n)*(?:{m[1]}else.*\n)?").match(code, m.end())[0]
        if opening not in text: helper[m[2]] = text   # the values read just above the branches win over a function of the same name

    def args(text, seen=()):
        found = set(re.findall(reads, text))
        for name in helper:
            if name not in seen and re.search(rf'(?<![\w."]){name}\b(?!")', text): found |= args(helper[name], (*seen, name))
        return found - {"now"}   # the dev server's clock can be moved, the phone's cannot

    out = {}
    for name, body in branches(code[start:code.index(closing, start)]).items():
        inner = re.search(r"when \(route\) \{\n", body)   # one branch for several routes that share their arguments
        if inner:
            own = branches(body[inner.end():])
            body = body[:inner.start()] + own.get(name, own["else"])
        out[name] = args(body)
    out.pop("else", None)
    return out


def native_calls(page):
    """(name, argument count) of every function the page calls or looks for on the native object."""
    out = set()
    count = lambda text: len([x for x in split(text) if x])
    alias = [(m.end(), page.index("\n", m.end()), m[1]) for m in re.finditer(r"const (\w+) = window\.Game;", page)]
    for start, end, name in [(0, len(page), r"window\.Game"), *alias]:
        for m in re.compile(rf"\b{name}\??\.(\w+)(?:\?\.)?").finditer(page, start, end):
            if page[m.end()] == "(": out.add((m[1], count(page[m.end() + 1:skip(page, m.end()) - 1])))
            else: out.add((m[1], None))
    for m in re.finditer(r"(?<![\w.$])(?:ask|rankAsk)\(", page):   # both put the answer id in front
        args = page[m.end():skip(page, m.end() - 1) - 1]
        for name in names(split(args)[0]) or ["?"]: out.add((name, count(args)))
    return out


def read():
    page, dev, host, shell = (f.read_text() for f in (PAGE, DEV, HOST, SHELL))
    calls, wrong = page_calls(page)
    # The dev server hands the dungeon every argument it got; the phone picks them. weekId is optional and the page does not send it.
    reads = " ".join(f'q["{x}"]' for x in sorted(set(re.findall(r'\bq\["(\w+)"\]', DUNGEON.read_text())) - {"weekId"}))
    dev = dev.replace('session.dungeon(q["op"].orEmpty(),q,now)', f'session.dungeon(q["op"].orEmpty(), {reads}, now)')
    return {
        "page": calls, "wrong": wrong, "natives": native_calls(page),
        "dev": kotlin_calls(dev, "val body = when (route) {\n", "}.toByteArray()", r'\bq(?:\.getValue\(|\[)"(\w+)"'),
        "host": kotlin_calls(host, "val out = when (method) {\n", "val changesState = ", r'\b(?:a|args)\.\w+\("(\w+)"'),
        "bridge": {m[1]: len([x for x in m[2].split(",") if x.strip()]) for m in re.finditer(r"@JavascriptInterface\s+fun (\w+)\(([^)]*)\)", host)},
        "answers": set(re.findall(r'\bcb\("(\w+)"|window\.(on[A-Z]\w+|setInsets)\b', host + shell)),
        "listens": set(re.findall(r"window\.(\w+) = ", page)),
    }


def problems():
    r = read()
    page, dev, host, out = r["page"], r["dev"], r["host"], list(r["wrong"])
    show = lambda x: ", ".join(sorted(x))
    for name in sorted(set(page) - UNREACHED):
        if name in DEV_ONLY: out.append(f"{name}: the page calls a development-only route")
        elif name not in host: out.append(f"{name}: the page calls it, GameBridge.kt does not know it")
        elif name not in dev: out.append(f"{name}: the page calls it, DevServer.kt does not know it")
        else:
            for file, args in (("GameBridge.kt", host[name]), ("DevServer.kt", dev[name])):
                lost = {x for x in page[name] - args if (name, x) not in DEV_ONLY_ARGS or file == "DevServer.kt"}
                if lost: out.append(f"{name}: the page sends {show(lost)}, {file} never reads it")
    for name in sorted(set(dev) - set(host) - DEV_ONLY): out.append(f"{name}: in DevServer.kt but not in GameBridge.kt (add it, or list it in DEV_ONLY)")
    for name in sorted(set(host) - set(dev)): out.append(f"{name}: in GameBridge.kt but not in DevServer.kt, so no desktop test reaches it")
    for name in sorted(set(host) & set(dev)):
        ours, theirs = host[name], {x for x in dev[name] if (name, x) not in DEV_ONLY_ARGS}
        if ours != theirs: out.append(f"{name}: GameBridge.kt reads ({show(ours)}), DevServer.kt reads ({show(theirs)})")
    for name in sorted({n for n, _ in r["natives"]} - set(r["bridge"])): out.append(f"window.Game.{name}: not a @JavascriptInterface function of GameBridge.kt")
    for name, count in sorted(r["natives"], key=str):
        if name in r["bridge"] and count is not None and count != r["bridge"][name]: out.append(f"window.Game.{name}: the page passes {count} values, GameBridge.kt takes {r['bridge'][name]}")
    for name in sorted({x or y for x, y in r["answers"]} - r["listens"]): out.append(f"window.{name}: the app calls it, the page does not define it")
    return out


if __name__ == "__main__":
    if "--list" in sys.argv:
        r = read()
        for name in sorted(set(r["page"]) | set(r["host"]) | set(r["dev"])):
            print(f"{name:24}" + " | ".join(f"{side} " + (("(" + ", ".join(sorted(r[side][name])) + ")") if name in r[side] else "-") for side in ("page", "dev", "host")))
        print("native:", ", ".join(f"{n}({c if c is not None else ''})" for n, c in sorted(r["natives"], key=str)))
        print("unused by the page:", ", ".join(sorted((set(r["host"]) - set(r["page"])) | (set(r["bridge"]) - {n for n, _ in r["natives"]}))))
        print("answers:", ", ".join(sorted({x or y for x, y in r["answers"]})))
    found = problems()
    if found: raise SystemExit("bridge check failed:\n  " + "\n  ".join(found))
    print("bridge check: page, dev server and phone agree")

"""Validate the edited Miru CSV and update its web and Android translations."""
import csv
import json
import re
from pathlib import Path
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "docs/design/mascot/miru-dialogue-revised-v5.csv"
LOCALES = ROOT / "tools/game-page/i18n"
NATIVE = ROOT / "app/src/main/res"


def load():
    web = {"ko": {}, "en": {}}
    push = {"ko": {}, "en": {}}
    with SOURCE.open(encoding="utf-8-sig", newline="") as source:
        rows = list(csv.DictReader(source))
    for row in rows:
        decision = row["판정(유지/수정/합침/미사용)"]
        if decision == "미사용":
            continue
        if decision not in {"유지", "수정", "합침"}:
            raise ValueError(f"Unknown decision: {decision}")
        key = row["키"]
        if row["판본"] == "확장 제안(신규)":
            key = "miru_" + key
        ko, en = (row[f"개정 {language}"].strip() for language in ("한국어", "영어"))
        if not ko or not en or "에잉" in ko or "미르" in ko or "…" in ko + en:
            raise ValueError(f"Unreviewed copy: {key}")
        if key.startswith("push_"):
            for language, line in (("ko", ko), ("en", en)):
                tags = ("제목", "본문") if language == "ko" else ("Title", "Body")
                match = re.fullmatch(rf"{tags[0]}: (.+) / {tags[1]}: (.+)", line)
                if not match:
                    raise ValueError(f"Expected title and body: {key} ({language})")
                push[language].update(zip((key + "_title", key + "_body"), match.groups()))
            continue
        if key in web["ko"] or len(ko.split("|")) != len(en.split("|")):
            raise ValueError(f"Duplicate active key or unpaired variants: {key}")
        if key != "onb_world" and any(len(v) > 17 for v in ko.split("|")):
            raise ValueError(f"Korean page too long: {key}")
        if any(len(v) > 32 for v in en.split("|")):
            raise ValueError(f"English page too long: {key}")
        web["ko"][key] = ko
        web["en"][key] = en
    return web, push


def native_strings(strings):
    def resource(key, value):
        plain = ' formatted="false"' if "%" in value else ""
        return f'    <string name="{key}"{plain}>"{escape(value)}"</string>'
    lines = "\n".join(resource(key, value) for key, value in strings.items())
    return '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + lines + "\n</resources>\n"


def sync(write=False):
    web, push = load()
    for language, strings in web.items():
        target = LOCALES / f"{language}.json"
        current = json.loads(target.read_text())
        removed = {"miru_" + suffix for suffix in ("world_greet", "world_home", "world_pile", "world_team")}
        expected = {key: value for key, value in current.items() if key not in removed}
        expected.update(strings)
        if current != expected:
            if not write:
                raise ValueError(f"Run miru_copy.py to update {target.name}")
            keys = list(expected)
            lines = [
                " " + json.dumps(key, ensure_ascii=False) + ": " + json.dumps(expected[key], ensure_ascii=False)
                for key in keys
            ]
            target.write_text("{\n" + ",\n".join(lines) + "\n}\n")
        locale_dir = NATIVE / ("values-ko" if language == "ko" else "values")
        target = locale_dir / "miru_push.xml"
        contents = native_strings(push[language])
        if write:
            locale_dir.mkdir(parents=True, exist_ok=True)
            target.write_text(contents)
        elif not target.exists() or target.read_text() != contents:
            raise ValueError(f"Run miru_copy.py to update {target}")


if __name__ == "__main__":
    sync(write=True)

"""Compare a second late record level in a temporary copy of the game engine."""
import argparse
import shutil
import subprocess
from os import environ
from pathlib import Path
from tempfile import TemporaryDirectory


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("cases", nargs="?", help="Comma-separated Profile:Seed pairs, or all profiles if omitted")
    args = parser.parse_args()
    sim = Path(__file__).resolve().parent
    repo = sim.parents[1]
    with TemporaryDirectory(prefix="replay-tail-probe-") as folder:
        root = Path(folder)
        project = root / "tools/economy-sim"
        project.mkdir(parents=True)
        for name in ("build.gradle.kts", "settings.gradle.kts"):
            shutil.copy2(sim / name, project / name)
        shutil.copytree(sim / "src", project / "src")
        core = root / "core/src/main/kotlin"
        shutil.copytree(repo / "core/src/main/kotlin", core)
        engine, = core.rglob("Engine.kt")
        source = engine.read_text()
        old_guard = "        if (r.wallLevel <= 1 || r.wallActiveMs <= 0 || s.level > r.wallLevel) return ZERO"
        old_target = "        val target = if (time >= .90) oldLevel + 1 else oldLevel"
        if source.count(old_guard) != 1 or source.count(old_target) != 1:
            raise RuntimeError("Could not locate the existing replay floor")
        engine.write_text(source.replace(old_guard, """        val lateRecord = r.wallLevel in 99..122
        val lastSupportedLevel = r.wallLevel + if (lateRecord) 1 else 0
        if (r.wallLevel <= 1 || r.wallActiveMs <= 0 || s.level > lastSupportedLevel) return ZERO""")
            .replace(old_target, """        val target = when {
            lateRecord && time >= .98 -> r.wallLevel + 2
            time >= .90 -> oldLevel + 1
            else -> oldLevel
        }"""))
        subprocess.run([str(repo / "gradlew"), "--offline", "-p", str(project), "installDist"], check=True)
        command = [str(project / "build/install/economy-sim/bin/economy-sim"), "late-reset-audit",
                   str(args.output.resolve()), "168", "baseline"]
        if args.cases:
            command.append(args.cases)
        subprocess.run(command, env={**environ, "SIM_SCREEN_ONLY": "1", "SIM_LIVE_RULES": "1"}, check=True)


if __name__ == "__main__":
    main()

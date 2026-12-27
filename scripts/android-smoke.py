"""Emulator smoke test for the web game screen: launch, swipe the board like a finger, check no JS errors and no crash,
then kill and relaunch from the save. Frames go to build/smoke/."""
import json
import pathlib
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

PACKAGE = "io.github.graviton94.donotdisturb"
ACTIVITY = "com.graviton94.notificationcleaner.MainActivity"
OUTPUT = pathlib.Path("build/smoke")
INFRA_EXIT = 75


class WindowFocusError(RuntimeError):
    """The app is running but the emulator did not foreground its window."""


def adb(*args, check=True, **options):
    return subprocess.run(("adb", *args), check=check, **options)


def screenshot(name):
    with (OUTPUT / name).open("wb") as f:
        adb("exec-out", "screencap", "-p", stdout=f)


def alive():
    return adb("shell", "pidof", PACKAGE, stdout=subprocess.PIPE, text=True, check=False).stdout.strip() != ""


def page_errors():
    log = adb("logcat", "-d", "-s", "GamePage:E", "AndroidRuntime:E", stdout=subprocess.PIPE, text=True, check=False).stdout
    return [l for l in log.splitlines() if (" E " in l or "FATAL" in l) and "/favicon.ico" not in l]


def start(*options):
    result = adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER",
                 "-f", "0x10200000", "-n", PACKAGE + "/" + ACTIVITY, *options,
                 capture_output=True, text=True, timeout=30)
    assert "Error" not in result.stdout, result.stdout


def stop():
    adb("shell", "am", "force-stop", PACKAGE, timeout=15)


def wait_for(check, message, timeout=45, failure=AssertionError):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if result := check():
            return result
        time.sleep(0.5)
    raise failure(message)


def game_pid():
    return adb("shell", "pidof", PACKAGE, capture_output=True, text=True, check=False, timeout=5).stdout.strip().split()


def focused_package():
    windows = adb("shell", "dumpsys", "window", capture_output=True, text=True, timeout=12).stdout
    focused = re.search(r"mCurrentFocus=Window\{[^}]*\s([\w.]+)/[\w.$]+\}", windows)
    return focused.group(1) if focused else None


def foreground_launch(*options, restart=False):
    # The software-GL CI emulator can take well over 8 s to hand focus to a new activity, and a slow system UI
    # sometimes leaves an "isn't responding" dialog on top. Wait longer, close system dialogs, try three times.
    for attempt in range(3):
        start(*options)
        try:
            wait_for(lambda: focused_package() == PACKAGE,
                     "Game did not get window focus after launch", timeout=20, failure=WindowFocusError)
            return attempt > 0
        except WindowFocusError:
            errors = page_errors()
            assert alive() and not errors, "App failed while starting:\n" + "\n".join(errors)
            if attempt == 2:
                raise
            print(f"::notice title=Android emulator infrastructure::Window focus missing (focus: {focused_package()}); retrying launch.")
            for nudge in (("input", "keyevent", "KEYCODE_WAKEUP"),
                          ("am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS"),
                          ("cmd", "statusbar", "collapse"), ("wm", "dismiss-keyguard")):
                try:   # best effort: a stalled emulator may not answer in time
                    adb("shell", *nudge, timeout=20, check=False)
                except subprocess.TimeoutExpired:
                    pass
            if restart:
                stop()


def run_balance_phase(phase):
    pid = wait_for(game_pid, "WebView app process did not start")[0]
    port = adb("forward", "tcp:0", f"localabstract:webview_devtools_remote_{pid}",
               capture_output=True, text=True, timeout=10).stdout.strip()
    assert port.isdigit(), f"adb did not assign a port: {port!r}"
    endpoint = f"http://127.0.0.1:{port}"
    url = "https://appassets.androidplatform.net/assets/game/index.html?auto=0"

    def webview_ready():
        try:
            with urllib.request.urlopen(endpoint + "/json/list", timeout=2) as response:
                return any(target.get("url") == url for target in json.load(response))
        except (OSError, urllib.error.URLError, ValueError):
            return False

    try:
        wait_for(webview_ready, "Debug WebView did not expose the game page")
        try:
            completed = subprocess.run(("node", "scripts/android-balance-smoke.cjs", endpoint, phase, str(OUTPUT), PACKAGE),
                                       capture_output=True, text=True, timeout=300 if phase == "purchase" else 420 if phase == "vfx" else 180)
        except subprocess.TimeoutExpired as error:
            trace = (error.stdout or b"").decode("utf-8", errors="replace")
            print(trace, end="")
            last_step = trace.splitlines()[-1] if trace else "CDP connection"
            raise AssertionError(f"Timed out after {last_step}") from error
        print(completed.stdout, end="")
        if completed.returncode:
            print(completed.stderr, file=sys.stderr, end="")
            reason = completed.stderr.splitlines()[0] if completed.stderr else "Playwright failed"
            raise AssertionError(reason)
    finally:
        adb("forward", "--remove", f"tcp:{port}", check=False, timeout=10)


def balance_flow(fixture):
    stop()
    for phase in ("vfx", "purchase", "reset", "verify", "v2"):
        if phase in ("vfx", "purchase", "v2"):
            save = pathlib.Path(fixture) if phase == "purchase" else pathlib.Path(fixture).with_name("v2-fixture.json")
            with save.open("rb") as source:
                adb("shell", "-T", "run-as", PACKAGE, "tee", "files/save.json", stdin=source,
                    stdout=subprocess.DEVNULL, timeout=15)
        try:
            foreground_launch("--ez", "balance_smoke", "true")
            run_balance_phase(phase)
        except (AssertionError, subprocess.SubprocessError) as error:
            screenshot(f"failure-{phase}.png")
            message = str(error).replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
            print(f"::error title=WebView balance {phase}::{message}")
            raise
        stop()


def set_debug_departure(away_ms):
    # Move only the moment the player left on the emulator's debug build. The game's own clock (trusted-clock.xml) stays:
    # what it does after a restart or a changed date is covered by the core clock tests.
    clock = "shared_prefs/clock.xml"
    saved = adb("exec-out", "run-as", PACKAGE, "cat", clock, capture_output=True, timeout=10).stdout
    root = ET.fromstring(saved)
    wall = root.find("./long[@name='wall']")
    assert wall is not None, "Missing persisted departure time"
    trusted = ET.fromstring(adb("exec-out", "run-as", PACKAGE, "cat", "shared_prefs/trusted-clock.xml",
                                capture_output=True, timeout=10).stdout).find("./string[@name='clock']")
    assert trusted is not None and trusted.text, "Missing persisted game clock"
    now, _, elapsed = (int(part) for part in trusted.text.split(",")[:3])
    uptime = float(adb("shell", "cat", "/proc/uptime", capture_output=True, text=True, timeout=10).stdout.split()[0])
    wall.set("value", str(now + int(uptime * 1000) - elapsed - away_ms))
    adb("shell", "-T", "run-as", PACKAGE, "tee", clock, input=ET.tostring(root),
        stdout=subprocess.DEVNULL, timeout=10)


def verify_offline_return_window():
    set_debug_departure(240_000)
    adb("logcat", "-c", timeout=10)
    foreground_launch("--ez", "balance_smoke", "true")
    run_balance_phase("short-return")
    trace = adb("logcat", "-d", "-s", "OfflineReturn:D", capture_output=True, text=True, timeout=10).stdout
    assert "Settled " not in trace, "A return under five minutes paid a settlement"
    stop()

    set_debug_departure(305_000)
    adb("logcat", "-c", timeout=10)
    foreground_launch()

    def paid_and_delivered():
        trace = adb("logcat", "-d", "-s", "OfflineReturn:D", capture_output=True, text=True, timeout=10).stdout
        times = re.findall(r"Settled (\d+)ms, paid ", trace)
        return times and int(times[-1]) >= 300_000 and "WebView read settlement" in trace

    wait_for(paid_and_delivered, "Eligible offline settlement did not reach WebView")
    screenshot("long-offline-return.png")
    print("Verified an eligible cold return queues a settlement and WebView reads it.")


def fresh_touch_flow(apk, theme, minutes, mode):
    """The fresh-input job owns this emulator's app data and starts at the title."""
    global OUTPUT
    OUTPUT = pathlib.Path("build/fresh-touch") / theme
    OUTPUT.mkdir(parents=True, exist_ok=True)
    wait_for(lambda: adb("shell", "getprop", "sys.boot_completed", capture_output=True,
                         text=True, timeout=5).stdout.strip() == "1", "Android never finished booting")
    adb("shell", "svc", "power", "stayon", "true", timeout=10)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", timeout=10)
    adb("shell", "wm", "dismiss-keyguard", timeout=10)
    adb("shell", "cmd", "uimode", "night", "yes" if theme == "dark" else "no", timeout=10)
    adb("install", "-r", apk, timeout=90)
    assert "Success" in adb("shell", "pm", "clear", PACKAGE, text=True, capture_output=True, timeout=20).stdout
    adb("logcat", "-c")
    try:
        focus_retried = foreground_launch(restart=True)
    except (AssertionError, subprocess.SubprocessError, WindowFocusError):
        screenshot("failure-launch.png")
        raise
    pid = wait_for(game_pid, "Fresh WebView process did not start")[0]
    port = adb("forward", "tcp:0", f"localabstract:webview_devtools_remote_{pid}",
               capture_output=True, text=True, timeout=10).stdout.strip()
    endpoint = f"http://127.0.0.1:{port}"

    def webview_ready():
        try:
            with urllib.request.urlopen(endpoint + "/json/list", timeout=2) as response:
                return any("/assets/game/index.html" in target.get("url", "") for target in json.load(response))
        except (OSError, urllib.error.URLError, ValueError):
            return False

    try:
        wait_for(webview_ready, "Fresh WebView did not expose the game page")
        run = subprocess.run(("node", "scripts/android-fresh-touch.cjs", endpoint, str(OUTPUT), minutes, mode, theme,
                              "retried" if focus_retried else "initial"),
                             timeout=int(minutes) * 60 + 150)
        if run.returncode == INFRA_EXIT:
            raise WindowFocusError("Fresh install lost window focus before play could start.")
        run.check_returncode()
        assert alive(), "the app process exited during fresh touch play"
        errors = page_errors()
        assert not errors, "fresh-play errors:\n" + "\n".join(errors)
    except (AssertionError, subprocess.SubprocessError, WindowFocusError):
        screenshot("failure.png")
        raise
    finally:
        adb("forward", "--remove", f"tcp:{port}", check=False, timeout=10)


def vfx_only(apk, fixture):
    OUTPUT.mkdir(parents=True, exist_ok=True)
    wait_for(lambda: adb("shell", "getprop", "sys.boot_completed", capture_output=True,
                         text=True, timeout=5).stdout.strip() == "1", "Android never finished booting")
    adb("shell", "svc", "power", "stayon", "true", timeout=10)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP", timeout=10)
    adb("shell", "wm", "dismiss-keyguard", timeout=10)
    adb("install", "-r", apk, timeout=90)
    stop()
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "files", timeout=10)
    with pathlib.Path(fixture).with_name("v2-fixture.json").open("rb") as source:
        adb("shell", "-T", "run-as", PACKAGE, "tee", "files/save.json", stdin=source,
            stdout=subprocess.DEVNULL, timeout=15)
    try:
        foreground_launch("--ez", "balance_smoke", "true", restart=True)
        run_balance_phase("vfx")
    except (AssertionError, subprocess.SubprocessError, WindowFocusError):
        screenshot("failure-vfx.png")
        raise


def main(apk, fixture=None):
    OUTPUT.mkdir(parents=True, exist_ok=True)
    wait_for(lambda: adb("shell", "getprop", "sys.boot_completed", capture_output=True,
                         text=True, timeout=5).stdout.strip() == "1", "Android never finished booting")
    adb("shell", "svc", "power", "stayon", "true", timeout=10)
    adb("install", "-r", apk, timeout=90)
    # Warm-up launch: on a just-booted emulator the first WebView start (provider init under software GL)
    # can alone pass the app's 10 s splash timeout. Real devices start in about a second, so measure the second launch.
    foreground_launch(restart=True)
    time.sleep(12)
    stop()
    adb("logcat", "-c")
    foreground_launch(restart=True)
    time.sleep(8)
    screenshot("board.png")
    api = int(adb("shell", "getprop", "ro.build.version.sdk", capture_output=True, text=True, timeout=5).stdout)
    if api >= 31:
        def ready():
            trace = adb("logcat", "-d", "-s", "GameLaunch:D", capture_output=True, text=True, timeout=10).stdout
            if "splash timeout" in trace:
                raise AssertionError("Splash did not receive the WebView loading screen signal before its timeout")
            return "WebView loading screen ready" in trace

        wait_for(ready, "Splash never received the WebView loading screen signal", timeout=15)
        print("Verified Android SplashScreen received the WebView loading screen signal.")
    w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size", stdout=subprocess.PIPE, text=True).stdout)[-1])
    board_h = max(740, round(390 * h / w))
    row0 = 176 + round((board_h - 740) * .35)
    scale = w / 390
    for i in range(8):
        y = int((row0 + (2 + i % 4) * 72 + 30) * scale)
        adb("shell", "input", "swipe", str(int(300 * scale)), str(y), str(int(60 * scale)), str(y), "180")
        time.sleep(0.6 if i % 2 else 2.2)
        if i == 1:
            screenshot("after-swipe.png")
    time.sleep(3)
    screenshot("after-swipes.png")
    assert alive(), "app died during swipes"
    errors = page_errors()
    assert not errors, "page errors:\n" + "\n".join(errors)
    stop()
    foreground_launch()
    time.sleep(6)
    screenshot("after-restart.png")
    assert alive(), "app died on relaunch"
    errors = page_errors()
    assert not errors, "page errors after relaunch:\n" + "\n".join(errors)
    print("Verified the web board loads, eight swipes without errors, and relaunch from save.")
    if fixture:
        balance_flow(fixture)
        verify_offline_return_window()
        errors = page_errors()
        assert not errors, "page errors during balance flow:\n" + "\n".join(errors)


if __name__ == "__main__":
    try:
        if sys.argv[1] == "--fresh-touch":
            fresh_touch_flow(*sys.argv[2:])
        elif sys.argv[1] == "--vfx-only":
            vfx_only(*sys.argv[2:])
        else:
            main(*sys.argv[1:])
    except WindowFocusError as error:
        print(f"::error title=Android emulator infrastructure::{error} App verification incomplete.")
        sys.exit(INFRA_EXIT)
    except (AssertionError, subprocess.SubprocessError) as error:
        print(f"::error title=Android smoke::{str(error).splitlines()[0]}")
        raise

"""Only a disposable, freshly installed, unsigned-in debug AVD. No APK installation here."""
import re
import subprocess
import time

PKG = 'io.github.graviton94.donotdisturb'
ACTIVITY = PKG + '/com.graviton94.notificationcleaner.MainActivity'


def require(ok, reason):
    if not ok:
        raise RuntimeError(reason)


class Device:
    def __init__(self, serial):
        require(re.fullmatch(r'emulator-[0-9]+', serial), 'Only a local emulator is supported')
        self.serial = serial
        require(self.shell('getprop', 'ro.kernel.qemu') == '1', 'Expected an emulator')
        require(self.shell('run-as', PKG, 'id').startswith('uid='), 'Debug build required')
        require(not self.shell('pidof', PKG, check=False), 'Use a fresh emulator installation')
        # Refuse previously played installations even when the primary is absent.
        dirs = self.shell('run-as', PKG, 'ls', '-a').splitlines()
        for folder in ('files', 'shared_prefs', 'databases'):
            if folder in dirs:
                files = self.shell('run-as', PKG, 'ls', '-A', folder)
                require(not files, 'Existing app data detected. Use a fresh AVD.')

    def adb(self, *args, check=True, data=None):
        return subprocess.run(['adb', '-s', self.serial, *args], input=data, check=check,
                              capture_output=True, timeout=35).stdout

    def shell(self, *args, check=True):
        return self.adb('shell', *args, check=check).decode().strip()

    def stop(self):
        self.shell('am', 'force-stop', PKG)
        require(not self.shell('pidof', PKG, check=False), 'Process is still running')

    def launch(self, *args):
        out = self.shell('am', 'start', '-W', '-n', ACTIVITY, *args)
        require('Status: ok' in out, 'Launch failed')
        time.sleep(5)
        pid = self.shell('pidof', PKG)
        require(pid.isdigit(), 'Expected one app process')
        return pid

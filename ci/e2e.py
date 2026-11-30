"""End-to-end check of the published APK on an emulator, using real emulator phone calls.

Usage: python3 ci/e2e.py app.apk screenshot.png
Erases the emulator's call log. Never run it against a real phone.
"""
import re
import subprocess
import sys
import time

PKG = "com.calllogcleaner"
PROTECTED = "9876543210"
LOG_URI = "content://call_log/calls"
# Longest accepted time between hanging up and the call being gone. Telecom writes the entry
# during this window too, and shared CI machines are slow.
MAX_SECONDS = 6.0


def adb(*args, check=True):
    done = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=120)
    if check and done.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed: {done.stdout}{done.stderr}")
    return done.stdout


def shell(command, check=True):
    return adb("shell", command, check=check)


def wait_for(description, condition, seconds):
    deadline = time.time() + seconds
    while time.time() < deadline:
        if condition():
            return
        time.sleep(0.3)
    raise AssertionError(f"Timed out after {seconds}s waiting for: {description}")


def become_root():
    # Right after a reboot adbd can drop the connection, so keep asking until the shell is root.
    def rooted():
        adb("root", check=False)
        adb("wait-for-device")
        time.sleep(2)
        return shell("id -u", check=False).strip() == "0"

    wait_for("root shell", rooted, 90)


def find(pattern):
    """Centre of the first on-screen element whose attribute matches, or None."""
    shell("uiautomator dump /sdcard/ui.xml", check=False)
    xml = shell("cat /sdcard/ui.xml", check=False)
    for node in re.findall(r"<node [^>]*>", xml):
        if re.search(pattern, node, re.IGNORECASE):
            x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(pattern):
    found = []
    wait_for(f"element {pattern}", lambda: found.append(find(pattern)) or found[-1], 30)
    shell("input tap %d %d" % found[-1])
    time.sleep(1)


def element(view_id):
    return f'resource-id="{PKG}:id/{view_id}"'


def call_log():
    return shell(f"content query --uri {LOG_URI} --projection number")


def history():
    return shell(f"cat /data/data/{PKG}/files/history.json", check=False)


def service_running():
    return "WatchService" in shell(f"dumpsys activity services {PKG}", check=False)


def calls_in_progress():
    return "inbound from" in adb("emu", "gsm", "list", check=False)


def place_call(number, answer):
    """Rings the emulator. With answer=True the call is picked up and ended on the phone."""
    adb("emu", "gsm", "call", number)
    time.sleep(5)
    if answer:
        shell("input keyevent KEYCODE_CALL")
        time.sleep(5)
        shell("input keyevent KEYCODE_ENDCALL")
        time.sleep(1)
    if not answer or calls_in_progress():
        adb("emu", "gsm", "cancel", number, check=False)


def expect_deleted(number, answer, label):
    place_call(number, answer)
    ended = time.time()
    # The history entry proves the call really reached the log before the app removed it.
    wait_for(f"{label}: {number} saved to app history", lambda: number in history(), MAX_SECONDS)
    wait_for(f"{label}: {number} gone from call log", lambda: number not in call_log(), MAX_SECONDS)
    print(f"PASS {label}: {number} deleted, checked {time.time() - ended:.1f}s after the call ended")
    time.sleep(3)


def expect_missed_kept(number, label):
    place_call(number, answer=False)
    wait_for(f"{label}: {number} in call log", lambda: number in call_log(), 15)
    time.sleep(8)
    assert number in call_log(), f"{label}: missed call was deleted while the option is off"
    assert number not in history(), f"{label}: missed call appears in deleted history"
    print(f"PASS {label}: missed call from {number} kept")


def app_pid():
    return shell(f"pidof {PKG}", check=False).strip()


def kill_app_process():
    """Kills the app the way a memory cleanup would, then expects Android to bring it back."""
    old = app_pid()
    assert old, "app process is not running"
    shell(f"kill -9 {old}")
    wait_for("app to restart by itself", lambda: app_pid() not in ("", old) and service_running(), 90)
    time.sleep(3)


def open_app():
    shell(f"am start -W -n {PKG}/.MainActivity")
    time.sleep(3)


def go_home():
    shell("input keyevent KEYCODE_HOME")
    time.sleep(3)


def expect_kept(number, label):
    place_call(number, answer=True)
    wait_for(f"{label}: {number} in call log", lambda: number in call_log(), 15)
    time.sleep(8)
    assert number in call_log(), f"{label}: protected call was deleted"
    assert number not in history(), f"{label}: protected call appears in deleted history"
    print(f"PASS {label}: protected {number} kept")


def main(apk, screenshot):
    assert shell("getprop ro.hardware").strip() in ("ranchu", "goldfish"), "Emulator only"
    become_root()
    shell("settings put global hide_error_dialogs 1")
    adb("uninstall", PKG, check=False)
    adb("install", apk)
    for permission in ("READ_CALL_LOG", "WRITE_CALL_LOG"):
        shell(f"pm grant {PKG} android.permission.{permission}")
    shell(f"content delete --uri {LOG_URI}")
    shell(f"am start -W -n {PKG}/.MainActivity")

    # Set the app up the way a user would.
    tap(element("numberInput"))
    shell(f"input text {PROTECTED}")
    tap(element("addButton"))
    if "mInputShown=true" in shell("dumpsys input_method"):
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
    tap(element("autoSwitch"))
    tap(r'text="Turn on"')
    # Android's own question about running in the background.
    tap(r'text="(Allow|Yes)"')
    wait_for("battery exemption", lambda: PKG in shell("dumpsys deviceidle whitelist"), 15)
    wait_for("watch service to start", service_running, 15)
    go_home()

    # Default: missed calls stay, everything else goes.
    expect_missed_kept("5550100001", label="option off")
    expect_deleted("5550100002", answer=True, label="answered call")
    expect_kept(PROTECTED, label="protected call")

    # Turning the option on removes the missed call that was kept, and later ones too.
    open_app()
    tap(element("missedSwitch"))
    tap(r'text="Turn on"')
    wait_for("kept missed call to be deleted", lambda: "5550100001" not in call_log(), 15)
    assert PROTECTED in call_log(), "protected call disappeared when the option changed"
    print("PASS option on: earlier missed call deleted")
    go_home()
    expect_deleted("5550100004", answer=False, label="missed call, option on")

    kill_app_process()
    expect_deleted("5550100005", answer=False, label="after the app was killed")

    print("Rebooting")
    adb("reboot")
    time.sleep(10)
    adb("wait-for-device")
    wait_for("boot", lambda: shell("getprop sys.boot_completed", check=False).strip() == "1", 240)
    become_root()
    # Nothing opens the app here: it has to come back by itself.
    wait_for("watch service to restart after reboot", service_running, 240)
    time.sleep(20)
    expect_deleted("5550100003", answer=False, label="after reboot")
    assert PROTECTED in call_log(), "protected call disappeared after reboot"

    # An update must keep the settings and carry on without the app being opened.
    old = app_pid()
    adb("install", "-r", apk)
    wait_for("service to restart after update", lambda: app_pid() not in ("", old) and service_running(), 120)
    time.sleep(5)
    expect_deleted("5550100006", answer=False, label="after installing over the app")
    assert PROTECTED in call_log(), "protected call disappeared after update"

    shell(f"am start -W -n {PKG}/.MainActivity")
    time.sleep(5)
    with open(screenshot, "wb") as image:
        image.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    print("ALL END-TO-END CHECKS PASSED")


if __name__ == "__main__":
    try:
        main(*sys.argv[1:3])
    except Exception:
        print("CALL LOG:", shell(f"content query --uri {LOG_URI}", check=False))
        print("APP LOG:", adb("logcat", "-d", "-s", "WatchService:*", "AndroidRuntime:E", "ActivityManager:W", check=False)[-6000:])
        raise

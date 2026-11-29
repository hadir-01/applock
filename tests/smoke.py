# runs on a test device: set a password, lock one app, open it, unlock it
import re, subprocess, time
import xml.etree.ElementTree as ET

PKG = "org.local.applock"
PASSWORD = "test1234"

def adb(*args):
    return subprocess.run(["adb", "shell", *args], capture_output=True, text=True).stdout

def nodes():
    adb("uiautomator", "dump", "/sdcard/ui.xml")
    return list(ET.fromstring(adb("cat", "/sdcard/ui.xml")).iter("node"))

def find(value, key="text", tries=15):
    for _ in range(tries):
        try:
            for n in nodes():
                if n.get(key) == value:
                    return n
        except ET.ParseError:
            pass
        time.sleep(1)
    print("on screen:", [(n.get("package"), n.get("text")) for n in nodes() if n.get("text")])
    raise SystemExit("not found: " + value)

def tap(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(1)

def type_into(hint):
    tap(find(hint))
    adb("input", "text", PASSWORD)
    adb("input", "keyevent", "111")  # close keyboard
    time.sleep(1)

adb("am", "start", "-W", "-n", PKG + "/.MainActivity")
type_into("Password")
type_into("Repeat password")
tap(find("Save"))
find("Setup needed")
print("ok: password created, app list shown")

adb("settings", "put", "secure", "enabled_accessibility_services", PKG + "/" + PKG + ".LockService")
adb("settings", "put", "secure", "accessibility_enabled", "1")
time.sleep(3)
button = find("Settings")
print("settings button at", button.get("bounds"))
tap(button)
if not any(n.get("text") == "Change password" for n in nodes()):
    print("first tap did not open settings, trying again")
    print(adb("dumpsys", "window", "displays").split("mCurrentFocus")[-1][:300])
    print(adb("logcat", "-d", "-s", "AndroidRuntime:E"))
    tap(find("Settings"))
find("Change password")
adb("input", "keyevent", "4")
find("Protection is on")
print("ok: service on, settings page opens")

tap(find("Search apps"))
adb("input", "text", "Clock")
adb("input", "keyevent", "111")
tap(find("Lock Clock", "content-desc"))
find("Locked")
adb("input", "keyevent", "3")
time.sleep(2)
adb("monkey", "-p", "com.google.android.deskclock", "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(3)
if not any(n.get("text") == "Unlock" for n in nodes()):
    tap(find("Use password"))
find("Unlock")
print("ok: lock screen shown for locked app")

tap(find("Password"))
adb("input", "text", PASSWORD)
adb("input", "keyevent", "66")
time.sleep(3)
top = adb("dumpsys", "activity", "activities")
resumed = [l for l in top.splitlines() if "ResumedActivity" in l]
print("\n".join(resumed))
assert resumed and "deskclock" in resumed[0], "app did not open after unlock"
print("ok: unlocked")

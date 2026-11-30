# runs on a test device: lock the settings app and check the lock screen opens
import base64, hashlib, subprocess, time

PKG = "org.local.applock"

def adb(*args, data=None):
    return subprocess.run(["adb", "shell", *args], input=data, capture_output=True, text=True).stdout

def resumed():
    out = adb("dumpsys", "activity", "activities")
    return next((l.strip() for l in out.splitlines() if "ResumedActivity" in l), "")

def prefs(usage):
    salt = b"0123456789abcdef"
    digest = hashlib.pbkdf2_hmac("sha256", b"test1234", salt, 210000, 32)
    xml = ("<map><string name='salt'>%s</string><string name='hash'>%s</string>"
           "<set name='locked'><string>com.android.settings</string></set>"
           "<boolean name='usage' value='%s' /></map>") % (
        base64.b64encode(salt).decode(), base64.b64encode(digest).decode(), usage)
    adb("am", "force-stop", PKG)
    adb("run-as", PKG, "mkdir", "-p", "shared_prefs")
    adb("run-as", PKG, "sh", "-c", "'cat > shared_prefs/s.xml'", data=xml)

def check(name):
    adb("input", "keyevent", "3")
    time.sleep(3)
    adb("am", "force-stop", "com.android.settings")
    adb("am", "start", "-a", "android.settings.SETTINGS")
    time.sleep(8)
    top = resumed()
    print(name, "->", top)
    ok = PKG + "/.LockActivity" in top
    print(("ok: " if ok else "FAILED: ") + name)
    for line in adb("logcat", "-d").splitlines():
        if "Displayed " + PKG + "/.LockActivity" in line:
            print("timing " + line.split("Displayed ")[1])
        elif not ok and (PKG in line or "AndroidRuntime" in line):
            print("log " + line[-250:])
    if not ok:
        print("prefs " + adb("run-as", PKG, "cat", "shared_prefs/s.xml"))
        print("service " + " ".join(l.strip() for l in adb("dumpsys", "accessibility").splitlines() if "ervice" in l)[:600])
    adb("logcat", "-c")
    return ok

adb("logcat", "-c")
adb("appops", "set", PKG, "GET_USAGE_STATS", "allow")
adb("appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow")
prefs("true")
adb("am", "start", "-W", "-n", PKG + "/.MainActivity")
time.sleep(8)
usage = check("usage access method")

prefs("false")
adb("settings", "put", "secure", "enabled_accessibility_services", PKG + "/" + PKG + ".LockService")
adb("settings", "put", "secure", "accessibility_enabled", "1")
time.sleep(8)
access = check("accessibility method")
assert usage and access

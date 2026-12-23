"""Installs the APK on a running emulator, tilts it through the virtual sensors, and checks what the app does.

Screenshots and logs land in shots/. Exits with an error if the app crashes or an alert doesn't fire.
"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK = sys.argv[1]
PKG = "com.aswany.balance"
OUT = "shots"
os.makedirs(OUT, exist_ok=True)
failures = []

def adb(*a, check=False, binary=False):
    r = subprocess.run(["adb", *a], capture_output=True)
    if check and r.returncode: sys.exit(f"adb {a}: {r.stderr.decode()}")
    return r.stdout if binary else r.stdout.decode(errors="replace")

def tilt(x, y, z): adb("emu", "sensor", "set", "acceleration", f"{x}:{y}:{z}")

def shot(name):
    with open(f"{OUT}/{name}.png", "wb") as f: f.write(adb("exec-out", "screencap", "-p", binary=True))

def open_(screen=None, wait=2.5):
    a = ["shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity"]
    if screen: a += ["--es", "open", screen]
    adb(*a); time.sleep(wait)

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    try: root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
    except ET.ParseError: return []
    return list(root.iter("node"))

def tap(text):
    for n in nodes():
        if text in (n.get("text"), n.get("content-desc")):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)); return True
    failures.append(f"button not found: {text}")
    return False

def prefs(xml):
    adb("shell", "am", "force-stop", PKG)
    path = f"/data/data/{PKG}/shared_prefs/level.xml"
    body = f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>{xml}</map>"
    owner = adb("shell", "stat", "-c", "%u", f"/data/data/{PKG}").strip()
    adb("shell", f"mkdir -p /data/data/{PKG}/shared_prefs && echo \"{body}\" > {path} && chown -R {owner}:{owner} /data/data/{PKG}/shared_prefs && restorecon -R /data/data/{PKG}")

def vibrations():
    return len(re.findall(PKG, adb("shell", "dumpsys", "vibrator_manager")))

adb("root"); time.sleep(3); adb("wait-for-device")
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")  # the emulator's own launcher may stall
time.sleep(25)
adb("install", "-r", APK, check=True)
adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
adb("shell", "settings", "put", "system", "vibrate_on", "1")
adb("logcat", "-c")

tilt(-0.45, 0.30, 9.79); open_(wait=6); shot("01_surface_tilted")
before = vibrations()
tilt(0.0, 0.02, 9.81); time.sleep(5); shot("02_surface_level")
after = vibrations()
print("vibrations logged before/after reaching level:", before, after)
pid = adb("shell", "pidof", PKG).strip()
tracks = [l for l in adb("shell", "dumpsys", "media.audio_flinger").splitlines() if re.search(rf"\b{pid}\b", l)]
open(f"{OUT}/audio.txt", "w").write(f"pid {pid}\n" + "\n".join(tracks))
if not tracks: failures.append("no sound was played when the phone became level")
if after <= before: failures.append("no vibration when the phone became level")
if not any("مظبوط" in (n.get("content-desc") or "") for n in nodes()): failures.append("level state not announced")

tilt(0.30, 9.80, 0.25); time.sleep(5); shot("03_edge_upright")
tilt(9.80, -0.02, 0.10); time.sleep(5); shot("04_edge_side_level")
tilt(9.70, 1.20, 0.10); time.sleep(5); shot("05_edge_side_tilted")
tilt(-0.45, 0.30, 9.79); time.sleep(4)
tap("التوجيه بالكلام"); time.sleep(6); shot("05b_voice"); tap("التوجيه بالكلام"); time.sleep(1)
tap("ثبّت"); time.sleep(1); tilt(1.5, 0.3, 9.6); time.sleep(3); shot("05c_held"); tap("كمّل"); tilt(-0.45, 0.30, 9.79); time.sleep(3)
tap("زاوية هدف"); time.sleep(2); tap("صرف 2%"); time.sleep(1); shot("06_goal_sheet"); tap("تمام"); time.sleep(1.5); shot("07_goal")
tilt(0.196, 0.0, 9.81); time.sleep(5); shot("08_goal_reached")

adb("shell", "am", "force-stop", PKG)
tilt(-0.12, 0.10, 9.80); open_("assistant", 6); shot("10_assistant")
for n in nodes():
    if n.get("text") == "غسالة":
        y = int(re.findall(r"\d+", n.get("bounds"))[1]) + 30
        for _ in range(3): adb("shell", "input", "swipe", "200", str(y), "950", str(y), "250")
        time.sleep(1); break
tap("رف أو برواز"); tilt(9.80, 0.16, 0.1); time.sleep(5); shot("11_shelf")
tilt(0.25, 9.78, 0.4); open_("camera", 7); shot("12_camera")
tap("صوّر"); time.sleep(5); shot("13_camera_shot")
photos = adb("shell", "ls", "/sdcard/Pictures/Aswany Balance".replace(" ", "\\ ")).split()
print("photos:", photos)
if not photos: failures.append("no photo was saved")
else: adb("pull", f"/sdcard/Pictures/Aswany Balance/{photos[0]}", f"{OUT}/photo.jpg")
open_("tools", 3); shot("14_tools")
open_("shake", 4); shot("15_shake")
open_("ruler", 3); shot("16_ruler")

# Surface map: a floor that dips towards the front left.
tilt(0, 0, 9.81); open_("map", 3); shot("17_map_start")
tap("ابدأ"); time.sleep(1)
slopes = [(.06, .05), (.10, .04), (.12, .06), (.11, .10), (.08, .09), (.03, .12), (-.02, .10), (.05, .07), (.09, .03)]
for i, (x, y) in enumerate(slopes):
    tilt(2.5, 1.5, 9.4); time.sleep(0.7)
    tilt(x, y, 9.81); time.sleep(4.6)
    if i == 3: shot("18_map_walk")
time.sleep(2); shot("19_map_result")

tilt(0.05, 0.03, 9.81); open_("calibrate", 1.2); shot("20_calibrate"); time.sleep(4); shot("21_calibrate_turn")
open_("settings", 3); shot("22_settings")
adb("shell", "input", "swipe", "500", "1900", "500", "500", "300"); time.sleep(1.5); shot("23_settings_2")
adb("shell", "input", "swipe", "500", "1900", "500", "300", "300"); time.sleep(1.5); shot("24_settings_3")

prefs('<int name=\\"theme\\" value=\\"1\\" /><boolean name=\\"hintClosed\\" value=\\"true\\" />')
tilt(-0.45, 0.30, 9.79); open_(wait=6); shot("30_light")
open_("tools", 3); shot("31_light_tools")
prefs('<boolean name=\\"english\\" value=\\"true\\" /><int name=\\"unit\\" value=\\"2\\" />')
open_(wait=6); shot("32_english")
open_("assistant", 5); shot("33_english_assistant")
adb("shell", "am", "start", "-a", "android.settings.APPLICATION_DETAILS_SETTINGS", "-d", f"package:{PKG}"); time.sleep(4); shot("40_icon")

log = adb("logcat", "-d")
open(f"{OUT}/logcat.txt", "w").write(log)
open(f"{OUT}/vibrator.txt", "w").write(adb("shell", "dumpsys", "vibrator_manager"))
if "FATAL EXCEPTION" in log:
    at = log.index("FATAL EXCEPTION"); failures.append("crash: " + log[at:at + 1500])

for f in failures: print("::error::" + f.replace("\n", "%0A"))
sys.exit(1 if failures else 0)

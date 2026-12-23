#!/usr/bin/env python3
"""Connects wireless CarPlay over the TBox's own hotspot, as its stock receiver does (fork: tbox branch).

The box has one Wi-Fi radio. While its Wi-Fi is on and not joined it searches for networks, which stalls CarPlay's
picture for a moment, and joining one outside channels 36-48 closes the hotspot. So "on" turns the box's Wi-Fi off,
lets CarLink modify system settings (Android asks for that before an app may open the hotspot) and gives CarLink the
hotspot's saved name and password, which Android tells only the shell. To use the iPhone's internet on the box during
CarPlay, turn the box's Wi-Fi on again and join the iPhone's Personal Hotspot. The password is never printed. It needs a debug build of CarLink that was opened once.

Usage: scripts/tbox/hotspot.py on|off|status [serial]
"""
import base64
import re
import subprocess
import sys
from xml.sax.saxutils import escape

PACKAGE = "com.carlink.app.hudtest"
SETTINGS = "shared_prefs/carlink_unified.xml"
PREFERENCES = "shared_prefs/carlink.xml"
HELPER = "com.shilapi.xcertplay.network.CarHotspotStartMain"
AUTO = '    <boolean name="auto_car_hotspot" value="true" />\n'


def shell(command, data=None):
    adb = ["adb"] + (["-s", sys.argv[2]] if len(sys.argv) > 2 else [])
    result = subprocess.run(adb + ["shell", command], input=data, capture_output=True)
    if result.returncode and not result.stdout:
        sys.exit("adb: " + result.stderr.decode(errors="replace").strip())
    return result.stdout.decode(errors="replace").replace("\r", "")


def read(path):
    text = shell(f"run-as {PACKAGE} cat {path}")
    if "</map>" not in text:
        sys.exit(f"Cannot read CarLink's settings. Open CarLink ({PACKAGE}, a debug build) once, then run this again.")
    return text


def write(path, text):
    shell(f"run-as {PACKAGE} sh -c 'cat > {path}'", text.encode())
    if read(path).strip() != text.strip():
        sys.exit(f"{path} was not written completely; run this again.")


def with_string(text, name, value):
    changed, count = re.subn(rf'(<string name="{name}">)[^<]*(</string>)|<string name="{name}" */>',
                             lambda m: f'<string name="{name}">{escape(value)}</string>', text)
    if count != 1:
        sys.exit(f"{name} is not in CarLink's settings; change any setting in CarLink once, then run this again.")
    return changed


def saved_hotspot():
    answer = shell(f"CLASSPATH=$(pm path {PACKAGE} | head -1 | cut -d: -f2) app_process /system/bin {HELPER} apconfig-read")
    found = re.search(r"\|ok\|([^|\s]*)\|([^|\s]*)\|\d+", answer)
    if not found:
        sys.exit("The box did not give its saved hotspot. Open Settings > Hotspot on the box once and set a password.")
    name, password = (base64.b64decode(part).decode() for part in found.groups())
    if not 8 <= len(password) <= 63:
        sys.exit("The box's hotspot has no password. Set one in Settings > Hotspot on the box.")
    return name, password


def use_hotspot(method, name, password, automatic):
    settings, preferences = read(SETTINGS), read(PREFERENCES)
    for key, value in (("connection_method", method), ("car_hotspot_ssid", name), ("car_hotspot_password", password)):
        settings = with_string(settings, key, value)
    preferences = re.sub(r'\s*<boolean name="auto_car_hotspot"[^>]*/>', "", preferences)
    write(SETTINGS, settings)
    write(PREFERENCES, preferences.replace("</map>", AUTO + "</map>") if automatic else preferences)


def status():
    method = re.search(r'name="connection_method">(\w+)', read(SETTINGS))
    print("CarLink's connection:", method.group(1) if method else "unknown")
    print("May modify system settings:", "allow" in shell(f"appops get {PACKAGE} WRITE_SETTINGS"))
    print("The box's own Wi-Fi:", "on" if shell("settings get global wifi_on").strip() not in ("0", "") else "off")


def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else "status"
    if mode not in ("on", "off", "status"):
        sys.exit(__doc__)
    if mode != "status":
        shell(f"am force-stop {PACKAGE}")
    if mode == "on":
        name, password = saved_hotspot()
        use_hotspot("CAR_HOTSPOT", name, password, automatic=True)
        shell(f"appops set {PACKAGE} WRITE_SETTINGS allow; cmd wifi set-wifi-enabled disabled")
        print("Hotspot:", name)
    elif mode == "off":
        use_hotspot("AUTOMATIC", "", "", automatic=False)
        shell(f"appops set {PACKAGE} WRITE_SETTINGS default; cmd wifi set-wifi-enabled enabled")
    status()


main()

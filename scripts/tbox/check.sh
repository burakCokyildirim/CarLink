#!/usr/bin/env bash
# Read-only checks on a Carlinkit TBox over ADB (fork: tbox branch). Changes nothing on the device.
# Usage: scripts/tbox/check.sh [serial]   (serial from `adb devices`, e.g. 192.168.1.20:5555)
set -u
S=${1:-}
A=(adb); [ -n "$S" ] && A=(adb -s "$S")
sh() { "${A[@]}" shell "$@" 2>&1 | tr -d '\r'; }
section() { printf '\n== %s\n' "$1"; }

section "Device"
for p in ro.product.model ro.product.device ro.board.platform ro.build.version.release ro.build.display.id \
         ro.build.version.incremental ro.boot.flash.locked ro.boot.slot_suffix persist.sdcarplay.reverse.disable \
         persist.carplay.auto persist.local_car.gps; do
  printf '%-36s %s\n' "$p" "$(sh getprop "$p")"
done
printf '%-36s %s\n' "SELinux" "$(sh getenforce)"

section "CarPlay app (SpeedPlay / AutoKit)"
sh dumpsys package com.suding.speedplay | grep -E 'versionName|versionCode|codePath|userId=' | head -5

section "I2C buses (the MFi chip is on one of them)"
sh 'ls -lZ /dev/i2c-* 2>&1'
sh 'for f in /dev/i2c-*; do [ -r "$f" ] && [ -w "$f" ] && echo "shell can open $f"; done'

section "Wi-Fi interfaces and the TBox's own network"
sh 'ip -brief addr 2>/dev/null | grep -v -E "^lo|^dummy|^rmnet"'
sh dumpsys wifi | grep -i -E 'SoftAp|hotspot|p2p.*(Group|state)|mWifiState' | head -12

section "Location (the parked-video guard reads fresh fixes)"
sh dumpsys location | grep -i -E 'provider\[(gps|fused|network)\]|last location' | head -8

section "CarLink (if installed)"
sh dumpsys package com.carlink.app.hudtest | grep -E 'versionName|ACCESS_FINE_LOCATION: granted' | head -3

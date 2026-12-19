#!/usr/bin/env bash
# Suding's own switch in /system/bin/sd-reverse.sh: with persist.sdcarplay.reverse.disable=1 the TBox
# boots with USB ADB instead of acting as an iPhone towards the car, so it can be used on a desk
# (USB-C to a Mac, screen through scrcpy). The car gets NO CarPlay from the box while this is on.
# Usage: scripts/tbox/usb-adb-mode.sh on|off|status [serial]
set -eu
MODE=${1:-status}; S=${2:-}
A=(adb); [ -n "$S" ] && A=(adb -s "$S")
case "$MODE" in
  on)  "${A[@]}" shell setprop persist.sdcarplay.reverse.disable 1 ;;
  off) "${A[@]}" shell setprop persist.sdcarplay.reverse.disable 0 ;;
  status) ;;
  *) echo "usage: $0 on|off|status [serial]"; exit 2 ;;
esac
echo "persist.sdcarplay.reverse.disable=$("${A[@]}" shell getprop persist.sdcarplay.reverse.disable | tr -d '\r')"
[ "$MODE" = status ] || echo "Takes effect after the TBox restarts (unplug and plug it in)."

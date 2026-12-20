#!/usr/bin/env bash
set -x
mkdir -p preview-out
adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk
for s in home form chat tasks group; do
  adb shell am force-stop app.aristrabalho
  adb shell am start -n app.aristrabalho/.PreviewActivity --es screen "$s"
  sleep 12
  adb shell screencap -p "/sdcard/preview-$s.png"
  adb pull "/sdcard/preview-$s.png" "preview-out/$s.png"
done
ls -lh preview-out

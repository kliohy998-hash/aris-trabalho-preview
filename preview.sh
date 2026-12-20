#!/usr/bin/env bash
set -x
mkdir -p preview-out
adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk

dismiss_anr() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
  adb pull /sdcard/window_dump.xml /tmp/window_dump.xml >/dev/null 2>&1 || true
  python3 - <<'PY'
import re, subprocess, pathlib
p = pathlib.Path("/tmp/window_dump.xml")
if not p.exists():
    raise SystemExit
s = p.read_text(errors="ignore")
m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s)
if not m:
    raise SystemExit
x1, y1, x2, y2 = map(int, m.groups())
cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
print(f"Tapping Wait at {cx},{cy} to dismiss ANR dialog")
subprocess.run(["adb", "shell", "input", "tap", str(cx), str(cy)], check=False)
PY
  sleep 2
}

for s in home form chat tasks group; do
  adb shell am force-stop app.aristrabalho
  adb shell am start -n app.aristrabalho/.PreviewActivity --es screen "$s"
  sleep 12
  dismiss_anr
  adb shell screencap -p "/sdcard/preview-$s.png"
  adb pull "/sdcard/preview-$s.png" "preview-out/$s.png"
done
ls -lh preview-out

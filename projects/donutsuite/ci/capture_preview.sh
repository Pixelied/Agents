#!/usr/bin/env bash
set -euo pipefail
export LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null DONUTSUITE_CI_SMOKE=1
gradle --no-daemon runClient --args="--width 1280 --height 800" > runtime-preview.txt 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
capture() {
  local target="$1"
  local win
  win="$(xdotool search --onlyvisible --name 'Minecraft' 2>/dev/null | tail -1 || true)"
  if [ -n "$win" ]; then
    import -window "$win" "$target" || import -window root "$target"
  else
    import -window root "$target"
  fi
}
for i in $(seq 1 100); do
  if grep -Fq 'CI smoke PASS:' runtime-preview.txt; then break; fi
  if ! kill -0 "$pid" 2>/dev/null; then break; fi
  sleep 2
done
if ! grep -Fq 'CI smoke PASS:' runtime-preview.txt; then
  capture screenshots/startup-diagnostic.png
  tail -80 runtime-preview.txt | cut -c1-500
  exit 1
fi
sleep 6
capture screenshots/01-module-menu.png
touch run/preview-settings.flag
for i in $(seq 1 15); do
  grep -Fq 'PREVIEW SETTINGS OPEN' runtime-preview.txt && break
  sleep 2
done
grep -Fq 'PREVIEW SETTINGS OPEN' runtime-preview.txt
sleep 5
capture screenshots/02-ancient-debris-settings.png
grep -E 'CI smoke PASS:|PREVIEW SETTINGS OPEN|Using graphics backend' runtime-preview.txt

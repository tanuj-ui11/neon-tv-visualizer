#!/bin/sh
# Installs on a TV and makes it the screensaver:  sh install.sh <TV IP address>
# Undo with:  sh install.sh <TV IP address> undo
set -e
cd "$(dirname "$0")"
[ -n "$1" ] || { echo "Usage: sh install.sh <TV IP address> [undo]"; exit 1; }
TV="$1:5555"; OLD=build/previous-screensaver.txt
adb connect "$TV"
tv() { adb -s "$TV" shell "$@"; }
if [ "$2" = undo ]; then
  if [ -s "$OLD" ]; then tv "settings put secure screensaver_components $(cat "$OLD")"
  else echo "Previous screensaver not recorded; choose one in the TV's settings."; fi
  adb -s "$TV" uninstall com.tvvis.neon
  exit
fi
[ -f build/neon.apk ] || sh build.sh
adb -s "$TV" install -r build/neon.apk
now=$(tv settings get secure screensaver_components | tr -d '\r')
case "$now" in com.tvvis.neon/*|null|"") ;; *) echo "$now" > "$OLD";; esac
tv pm grant com.tvvis.neon android.permission.RECORD_AUDIO
tv cmd notification allow_listener com.tvvis.neon/com.tvvis.neon.NowPlaying
tv settings put secure screensaver_components com.tvvis.neon/com.tvvis.neon.NeonDream
echo "Done. Play some music, then open Music Visualiser from the TV's apps."

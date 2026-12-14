#!/usr/bin/env bash
# Walks through the app on each Android version and screen type, and saves screenshots and a summary.
#
# Usage (Git Bash):  tools/emulator-tests.sh [output folder]
# Requires: the virtual devices prueba26, prueba29, prueba35 and prueba36 already created, the debug
# APK built and the test music in D:/proyectos/musica-prueba.
#
# One virtual device per Android version; the screen type is simulated by changing the size and the
# density with `wm size` and `wm density`, instead of creating sixteen different devices.
export MSYS_NO_PATHCONV=1
SDK="$LOCALAPPDATA/Android/Sdk"
ADB="$SDK/platform-tools/adb.exe"
EMU="$SDK/emulator/emulator.exe"
APK="D:/proyectos/reproductor-android/app/build/outputs/apk/debug/app-debug.apk"
MUSIC="D:/proyectos/musica-prueba"
OUT="${1:-D:/proyectos/reproductor-android-pruebas}"
PKG=io.github.dfra.reproductor
PORT=5560
S="emulator-$PORT"

# name  width  height  density   (in dp: 320x533, 411x914, 448x997 and 800x1280)
SCREENS="${SCREENS:-small:480:800:240 medium:1080:2400:420 large:1344:2992:480 tablet:1600:2560:320}"
VERSIONS="${VERSIONS:-26 29 35 36}"

mkdir -p "$OUT"
REPORT="$OUT/results.txt"
: > "$REPORT"
say() { echo "$*" | tee -a "$REPORT"; }

a() { "$ADB" -s "$S" "$@"; }
ui() { a shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; a shell cat /sdcard/ui.xml 2>/dev/null; }
# Center of the first element whose attribute matches: center "<xml>" 'text="Albums"'
center() {
  echo "$1" | grep -o "$2[^>]*bounds=\"\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]\"" | head -1 |
    grep -o '\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]' |
    sed 's/\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]/\1 \2 \3 \4/' |
    awk '{print int(($1+$3)/2), int(($2+$4)/2)}'
}
tap_text() { local p; p=$(center "$(ui)" "$1"); [ -n "$p" ] && a shell input tap $p && sleep 2 && return 0; return 1; }
shot() { a shell screencap -p /sdcard/s.png && a pull /sdcard/s.png "$OUT/$1" >/dev/null 2>&1; }

for V in $VERSIONS; do
  say "=== Android API $V"
  "$EMU" -avd "prueba$V" -port $PORT -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect >"$OUT/emulator-$V.log" 2>&1 &
  EMU_PID=$!
  a wait-for-device
  for i in $(seq 1 100); do [ "$(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 3; done
  if [ "$(a shell getprop sys.boot_completed | tr -d '\r')" != 1 ]; then say "  DID NOT BOOT"; kill $EMU_PID 2>/dev/null; continue; fi
  say "  reported version: Android $(a shell getprop ro.build.version.release | tr -d '\r') (API $(a shell getprop ro.build.version.sdk | tr -d '\r'))"

  a uninstall $PKG >/dev/null 2>&1  # a build signed with another key would block the install
  say "  install: $(a install -r "$APK" 2>&1 | tail -1 | tr -d '\r')"
  a shell mkdir -p /sdcard/Music/Prueba
  for d in afm004_allmyfaults_neonoir Lethargie.LP diymAR06; do a push "$MUSIC/$d" /sdcard/Music/Prueba/ >/dev/null 2>&1; done
  a shell "content call --uri content://media --method scan_volume --arg external_primary" >/dev/null 2>&1
  for f in $(a shell 'find /sdcard/Music/Prueba -type f' | tr -d '\r'); do
    a shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$f" >/dev/null 2>&1
  done
  a shell pm grant $PKG android.permission.READ_MEDIA_AUDIO >/dev/null 2>&1
  a shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE >/dev/null 2>&1
  sleep 8

  for SC in $SCREENS; do
    IFS=: read -r NAME W H D <<<"$SC"
    a shell wm size ${W}x${H}; a shell wm density $D
    a logcat -c; a shell am force-stop $PKG
    a shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1; sleep 6
    X=$(ui)
    SONGS=$(echo "$X" | grep -o 'text="[^"]*"' | grep -c -E 'Abendgebet|Be Free|Martin|Lost Without You|The River|Intro / Im Herbst')
    shot "${V}_${NAME}_1_library.png"

    # Play a song and open the Now playing screen from the bottom bar.
    PLAY=no; NOW=no
    if tap_text 'text="Be Free"'; then
      sleep 2; X=$(ui); P=$(center "$X" 'content-desc="Pause"')
      [ -n "$P" ] && PLAY=yes
      if [ -n "$P" ]; then set -- $P; a shell input tap $(( W / 3 )) $2; sleep 3; echo "$(ui)" | grep -q 'text="Now playing"' && NOW=yes; fi
    fi
    shot "${V}_${NAME}_2_now_playing.png"
    a shell input keyevent KEYCODE_MEDIA_PAUSE
    [ "$NOW" = yes ] && a shell input keyevent KEYCODE_BACK && sleep 1

    # Albums: the music section opens its views menu.
    ALB=no
    if tap_text 'text="Songs"' && tap_text 'text="Albums"'; then echo "$(ui)" | grep -q 'text="Across Town"' && ALB=yes; fi
    shot "${V}_${NAME}_3_albums.png"
    tap_text 'text="Albums"' && tap_text 'text="Songs"'

    FATAL=$(a logcat -d -s AndroidRuntime:E | grep -c 'FATAL EXCEPTION')
    say "  $NAME (${W}x${H} at ${D} dpi): songs in view=$SONGS  plays=$PLAY  now playing screen=$NOW  albums=$ALB  crashes=$FATAL"
    [ "$FATAL" != 0 ] && a logcat -d -s AndroidRuntime:E | grep -A6 'FATAL EXCEPTION' | head -12 >>"$REPORT"
  done

  a shell wm size reset; a shell wm density reset
  a emu kill >/dev/null 2>&1; wait $EMU_PID 2>/dev/null; sleep 5
done
say "=== end"

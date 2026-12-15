#!/usr/bin/env bash
# Runs the instrumented tests (app/src/androidTest) on emulators, for each Android version, screen
# type and language, and collects the screenshots of the screen tour.
#
# Usage (Git Bash):  tools/ui-tests.sh [output folder]    run the tests
#                    tools/ui-tests.sh --stop             turn the emulators off
# Environment: VERSIONS="26 29 35 36"  SCREENS="small:480:800:240 ..."  LANGS="en es"
#              SHOTS=false leaves out the screen tour   JOBS=8   PORT=5570 (the first; see port_of)
#
# The progress window opens by itself and only shows what the run writes: see ui-tests-watch.py.
#
# Requires: the virtual devices prueba26, prueba29, prueba35 and prueba36, the test music in
# D:/proyectos/musica-prueba, and both APKs: gradlew assembleDebug assembleDebugAndroidTest
#
# Each Android version has one emulator per language, and all of them run at the same time, JOBS at
# most (8). The screens of one emulator go one after another. Two emulators share a virtual device
# because they open it read-only: what they write lasts until they are turned off.
#
# The emulators stay on after a run, so the next one starts right away; --stop turns them off.
# Only touches the emulators of its own ports that hold the expected virtual device. Every wait checks a condition; none is a fixed time.
export MSYS_NO_PATHCONV=1
SDK="$LOCALAPPDATA/Android/Sdk"
ADB="$SDK/platform-tools/adb.exe"
APKS="D:/proyectos/sola-lira-android/app/build/outputs/apk"
MUSIC="D:/proyectos/musica-prueba"
FOLDERS="afm004_allmyfaults_neonoir Lethargie.LP diymAR06"
STOP=false; [ "$1" = --stop ] && { STOP=true; shift; }
OUT="${1:-D:/proyectos/sola-lira-android-pruebas/ui-tests}"
PKG=io.github.df_ra.solalira
PORT="${PORT:-5570}"
JOBS="${JOBS:-8}"
LOGS="$(cygpath "$LOCALAPPDATA")/Temp/sola-lira-emulators"  # not in OUT: they stay open with the emulators
# name  width  height  density   (in dp: 320x533, 411x914, 448x997 and 800x1280)
SCREENS="${SCREENS:-small:480:800:240 medium:1080:2400:420 large:1344:2992:480 tablet:1600:2560:320}"
VERSIONS="${VERSIONS:-26 29 35 36}"
LANGS="${LANGS:-en es}"
SHOTS="${SHOTS:-true}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

mkdir -p "$OUT"
say() { echo "$*" | tee -a "$OUT/results.txt"; }
# progress <kind> <text> [result] [reason]: a step for the progress window.
progress() { printf '%s\t%s\t%s\t%s\t%s\n' "${EPOCHREALTIME/,/.}" "$1" "$2" "$3" "$4" >> "$OUT/progress.tsv"; }
a() { "$ADB" -s "$S" "$@" < /dev/null; }
sh_() { a shell "$@" | tr -d '\r'; }
# until_ok <seconds> <command...>: polls until the command succeeds.
until_ok() {
  local end=$((SECONDS + $1)); shift
  until "$@" >/dev/null 2>&1; do [ $SECONDS -ge $end ] && return 1; sleep 0.5; done
}
booted() { [ "$(sh_ getprop sys.boot_completed)" = 1 ] && sh_ pm path android | grep -q package: && sh_ "content query --uri content://media/external/audio/media --projection _id" | grep -qvi error; }
indexed() { [ "$(sh_ "content query --uri content://media/external/audio/media --projection _id --where \"_data like '%/Music/Prueba/%'\"" | grep -c '_id=')" -ge "$songs" ]; }
gone() { ! "$ADB" devices | grep -q "$S"; }
# The last line is the one in force. When it matches the physical screen (the tablet) there is no "Override" line.
resized() { sh_ wm size | tail -1 | grep -q "size: $1" && sh_ wm density | tail -1 | grep -q "density: $2"; }

language_saved() { sh_ "grep -a system_locales /data/system/users/0/settings_system.xml" | grep -q "value=\"$1\""; }

# Android 8 to 12 have no language per app: the whole system changes and restarts its services.
system_language() {
  [ "$(sh_ getprop persist.sys.locale)" = "$1" ] && return
  a root >/dev/null; until_ok 30 a shell true
  sh_ "setprop persist.sys.locale $1; settings put system system_locales $1" >/dev/null
  # The settings reach the disk a moment later; restarting before that brings the old language back.
  until_ok 20 language_saved "$1" || say "  $S: the language $1 was not saved"
  sh_ "setprop sys.boot_completed 0; stop; start" >/dev/null
  until_ok 180 booted || say "  $S: the system did not come back after changing the language to $1"
}

# Is the emulator of $S the virtual device of version $1?
ours() { [ "$(a emu avd name 2>/dev/null | head -1 | tr -d '\r')" = "prueba$1" ]; }

# Always the same port for a version and language, whatever others run: that is how the next run finds it on.
port_of() {
  local v l
  case $1 in 26) v=0 ;; 29) v=1 ;; 35) v=2 ;; 36) v=3 ;; *) v=4 ;; esac
  case $2 in en) l=0 ;; *) l=1 ;; esac
  echo $((PORT + v * 4 + l * 2))
}

for V in $VERSIONS; do for L in $LANGS; do
  S="emulator-$(port_of "$V" "$L")"
  "$ADB" devices | grep -q "$S" || continue
  if ! ours "$V"; then echo "$S is not prueba$V: not touching it"; exit 1; fi
  if $STOP; then a emu kill >/dev/null 2>&1; until_ok 60 gone && echo "$S (prueba$V, $L) is off"; fi
done; done
$STOP && exit 0
trap 'progress finish -' EXIT
: > "$OUT/results.txt"
plan=""
for V in $VERSIONS; do for L in $LANGS; do for SC in $SCREENS; do plan="$plan ${V}_${SC%%:*}_$L"; done; done; done
for ID in $plan; do rm -f "$OUT/$ID.txt"; done
: > "$OUT/progress.tsv"
progress plan "${plan# }"
(mintty -t "Sola Lira - pruebas" -s 92,62 -h always /usr/bin/bash -c 'python "$0" "$1"' "$(cygpath -m "$HERE")/ui-tests-watch.py" "$OUT" >/dev/null 2>&1 &)
# skip <version> <language> <reason>: marks every combination of an emulator that could not run.
skip() { say "API $1 $2: $3"; for ID in $plan; do case $ID in "$1"_*_"$2") progress begin "$ID"; progress end "$ID" failed "$3" ;; esac; done; }

# listed <port>: adb sees the emulator, even if Android is still starting on it.
listed() { "$ADB" devices | grep -q "emulator-$1"; }

# turn_on <version> <language> <port>: leaves the emulator of $S on and ready; tries again if it closes on opening.
turn_on() {
  local V=$1 L=$2 P=$3 other pid try end
  if ! gone; then until_ok 240 booted; return; fi
  mkdir -p "$LOGS"
  # Two emulators that open the same virtual device at the same instant can make each other close:
  # the one of the later language waits until the one before it is there.
  for other in $LANGS; do
    [ "$other" = "$L" ] && break
    progress note "${V}_$L" "esperando a que abra el otro emulador de esta versión"
    until_ok 60 listed "$(port_of "$V" "$other")"
  done
  for try in 1 2 3; do
    [ "$try" = 1 ] && progress note "${V}_$L" "encendiendo el emulador" || progress note "${V}_$L" "el emulador se cerró al abrir; intento $try de 3"
    "$SDK/emulator/emulator.exe" -avd "prueba$V" -port "$P" -no-window -no-audio -read-only -no-snapshot -no-boot-anim \
      -gpu swiftshader_indirect > "$LOGS/emulator-$V-$L.log" 2>&1 < /dev/null &
    pid=$!; end=$((SECONDS + 240))
    while kill -0 "$pid" 2>/dev/null && [ $SECONDS -lt $end ]; do booted && return 0; sleep 0.5; done
    # Still open after all that time: opening it again would not help.
    kill -0 "$pid" 2>/dev/null && return 1
    until_ok 30 gone
  done
  return 1
}

# Everything for one Android version in one language, on its own emulator: run_one <version> <language> <port>.
run_one() {
  local V=$1 L=$2 P=$3
  S="emulator-$P"
  if ! turn_on "$V" "$L" "$P"; then skip "$V" "$L" "DID NOT BOOT"; a emu kill >/dev/null; until_ok 60 gone; return; fi
  API=$(sh_ getprop ro.build.version.sdk)
  progress note "${V}_$L" "instalando la app"
  a uninstall $PKG >/dev/null 2>&1; a uninstall $PKG.test >/dev/null 2>&1
  a install "$APKS/debug/app-debug.apk" >/dev/null && a install -t "$APKS/androidTest/debug/app-debug-androidTest.apk" >/dev/null ||
    { skip "$V" "$L" "could not install"; a emu kill >/dev/null; until_ok 60 gone; return; }

  # The music stays in the emulator while it is on: it is only copied the first time.
  songs=0
  for d in $FOLDERS; do
    songs=$((songs + $(find "$(cygpath "$MUSIC")/$d" -type f \( -iname '*.mp3' -o -iname '*.ogg' -o -iname '*.flac' -o -iname '*.m4a' -o -iname '*.wav' \) | wc -l)))
  done
  if ! indexed; then
    progress note "${V}_$L" "copiando la música"
    sh_ mkdir -p /sdcard/Music/Prueba
    for d in $FOLDERS; do a push "$MUSIC/$d" /sdcard/Music/Prueba/ >/dev/null 2>&1; done
    a shell "content call --uri content://media --method scan_volume --arg external_primary" >/dev/null 2>&1
    a shell "find /sdcard/Music/Prueba -type f | while read -r f; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d \"file://\$f\" </dev/null; done" >/dev/null 2>&1
    until_ok 60 indexed || say "API $V ($S, $L): the music index is missing songs (expected $songs)"
  fi
  # The "isn't responding" notices of other apps (the launcher, on slow emulators) would cover ours.
  sh_ settings put global hide_error_dialogs 1
  # Android's own transitions, off: they only delay the tests.
  for s in window_animation_scale transition_animation_scale animator_duration_scale; do sh_ settings put global $s 0; done

  case $L in es) TAG=es-CO ;; *) TAG=en-US ;; esac
  if [ "$API" -ge 33 ]; then sh_ cmd locale set-app-locales $PKG --user 0 --locales "$L"; else progress note "${V}_$L" "cambiando el idioma del sistema"; system_language "$TAG"; fi
  for SC in $SCREENS; do
    IFS=: read -r NAME W H DENSITY <<< "$SC"
    ID="${V}_${NAME}_$L"
    sh_ "wm size ${W}x$H; wm density $DENSITY"; until_ok 20 resized "${W}x$H" "$DENSITY"
    sh_ "run-as $PKG rm -rf files/screenshots"
    begin=$SECONDS
    progress begin "$ID"
    a shell am instrument -r -w -e screenshots "$SHOTS" -e language "$L" $PKG.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/$ID.txt"
    took=$((SECONDS - begin))
    if grep -q '^OK (' "$OUT/$ID.txt"; then STATE=ok; RESULT=$(grep '^OK (' "$OUT/$ID.txt" | tr -d '\r'); else STATE=failed; RESULT="FAILED: $(grep -E '^Tests run|shortMsg|INSTRUMENTATION_FAILED' "$OUT/$ID.txt" | head -1 | tr -d '\r')"; fi
    rm -rf "${OUT:?}/$ID"; mkdir -p "$OUT/$ID"
    "$ADB" -s "$S" exec-out "run-as $PKG tar -cf - -C files screenshots 2>/dev/null" < /dev/null | tar -xf - -C "$(cygpath "$OUT")/$ID" --strip-components=1 2>/dev/null
    pictures=$(ls "$OUT/$ID" | wc -l)
    say "API $V  $NAME  $L: $RESULT, $pictures screenshots, $took s"
    progress end "$ID" "$STATE"
  done

  sh_ "wm size reset; wm density reset"
}

for V in $VERSIONS; do for L in $LANGS; do
  while [ "$(jobs -rp | wc -l)" -ge "$JOBS" ]; do sleep 1; done
  (trap - EXIT; run_one "$V" "$L" "$(port_of "$V" "$L")") &
done; done
wait
failures=$(awk -F'\t' '$2 == "end" && $4 != "ok"' "$OUT/progress.tsv" | wc -l)
say "Combinations with problems: $failures. Total: $SECONDS s"
[ "$failures" = 0 ]

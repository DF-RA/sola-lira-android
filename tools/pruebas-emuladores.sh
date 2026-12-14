#!/usr/bin/env bash
# Recorre la app en cada versión de Android y tipo de pantalla, y guarda capturas y un resumen.
#
# Uso (Git Bash):  tools/pruebas-emuladores.sh [carpeta de salida]
# Requiere: los dispositivos virtuales prueba26, prueba29, prueba35 y prueba36 ya creados, el APK de
# depuración compilado y la música de prueba en D:/proyectos/musica-prueba.
#
# Un dispositivo virtual por versión de Android; el tipo de pantalla se simula cambiando el tamaño y
# la densidad con `wm size` y `wm density`, en vez de crear dieciséis dispositivos distintos.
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

# nombre  ancho  alto  densidad   (en dp: 320x533, 411x914, 448x997 y 800x1280)
SCREENS="${SCREENS:-pequena:480:800:240 media:1080:2400:420 grande:1344:2992:480 tableta:1600:2560:320}"
VERSIONS="${VERSIONS:-26 29 35 36}"

mkdir -p "$OUT"
REPORT="$OUT/resultados.txt"
: > "$REPORT"
say() { echo "$*" | tee -a "$REPORT"; }

a() { "$ADB" -s "$S" "$@"; }
ui() { a shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; a shell cat /sdcard/ui.xml 2>/dev/null; }
# Centro del primer elemento cuyo atributo coincide: center "<xml>" 'text="Álbumes"'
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
  "$EMU" -avd "prueba$V" -port $PORT -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect >"$OUT/emulador-$V.log" 2>&1 &
  EMU_PID=$!
  a wait-for-device
  for i in $(seq 1 100); do [ "$(a shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 3; done
  if [ "$(a shell getprop sys.boot_completed | tr -d '\r')" != 1 ]; then say "  NO ARRANCÓ"; kill $EMU_PID 2>/dev/null; continue; fi
  say "  versión que reporta: Android $(a shell getprop ro.build.version.release | tr -d '\r') (API $(a shell getprop ro.build.version.sdk | tr -d '\r'))"

  say "  instalación: $(a install -r "$APK" 2>&1 | tail -1 | tr -d '\r')"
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
    shot "${V}_${NAME}_1_biblioteca.png"

    # Reproducir una canción y abrir la pantalla de reproducción desde la barra inferior.
    PLAY=no; NOW=no
    if tap_text 'text="Be Free"'; then
      sleep 2; X=$(ui); P=$(center "$X" 'content-desc="Pausar"')
      [ -n "$P" ] && PLAY=si
      if [ -n "$P" ]; then set -- $P; a shell input tap $(( W / 3 )) $2; sleep 3; echo "$(ui)" | grep -q 'text="Reproduciendo"' && NOW=si; fi
    fi
    shot "${V}_${NAME}_2_reproduciendo.png"
    a shell input keyevent KEYCODE_MEDIA_PAUSE
    [ "$NOW" = si ] && a shell input keyevent KEYCODE_BACK && sleep 1

    # Álbumes: el apartado de música abre su menú de vistas.
    ALB=no
    if tap_text 'text="Canciones"' && tap_text 'text="Álbumes"'; then echo "$(ui)" | grep -q 'text="Across Town"' && ALB=si; fi
    shot "${V}_${NAME}_3_albumes.png"
    tap_text 'text="Álbumes"' && tap_text 'text="Canciones"'

    FATAL=$(a logcat -d -s AndroidRuntime:E | grep -c 'FATAL EXCEPTION')
    say "  $NAME (${W}x${H} a ${D} ppp): canciones a la vista=$SONGS  reproduce=$PLAY  pantalla de reproducción=$NOW  álbumes=$ALB  cierres inesperados=$FATAL"
    [ "$FATAL" != 0 ] && a logcat -d -s AndroidRuntime:E | grep -A6 'FATAL EXCEPTION' | head -12 >>"$REPORT"
  done

  a shell wm size reset; a shell wm density reset
  a emu kill >/dev/null 2>&1; wait $EMU_PID 2>/dev/null; sleep 5
done
say "=== fin"

#!/bin/bash
# Instala y abre la app en un Android simulado
mkdir -p salida
prueba(){
  adb install -r "$1"
  # Reintenta: en un emulador nuevo se actualizan los servicios de Google y Android cierra las apps que los usan
  for n in 1 2 3 4; do
    adb logcat -c
    adb shell am start -W -n "$2/mx.misapps.MainActivity" > "salida/$3.txt" 2>&1
    sleep 15
    adb exec-out screencap -p > "salida/$3.png"
    adb logcat -d | grep -E "AndroidRuntime|FATAL|Fatal signal|chromium|$2" | tail -80 >> "salida/$3.txt"
    if grep -qE "FATAL EXCEPTION|Fatal signal|Uncaught" "salida/$3.txt"; then break; fi
    if adb shell pidof "$2"; then return; fi
  done
  cat "salida/$3.txt"; mal=1
}
prueba apk/Trivias.apk mx.trivias.app app
exit ${mal:-0}

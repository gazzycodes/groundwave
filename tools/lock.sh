# Sourced by the walks: locks and lights the phone the way people do, on every screen, slowly and in a hurry, with and without a PIN.
# lock_test PACKAGE: says LOCK CLEAN, or what went wrong.
alive() { adb shell pidof "$1" | tr -d '\r'; }
unlock() { adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard; sleep 1; if [ -n "${PIN:-}" ]; then adb shell input text "$PIN"; adb shell input keyevent 66; sleep 2; fi; }
lock_round() { # what: slow, blink, hurry
  case $1 in
    slow) adb shell input keyevent 26; sleep 3; adb shell input keyevent 26; sleep 2;;
    blink) adb shell "input keyevent 26; input keyevent 26; input keyevent 26; input keyevent 26"; sleep 2;;
    hurry) adb shell "input keyevent 223; sleep 0.6; input keyevent 224; sleep 0.3; input keyevent 223; sleep 0.4; input keyevent 224; sleep 0.8; input keyevent 223"; sleep 2;;
  esac
}
lock_test() {
  local P=$1 WAS NOW BADLOCK=0; WAS=$(alive $P); echo "lock test, process $WAS"
  for PIN in "" 1111; do
    [ -n "$PIN" ] && adb shell locksettings set-pin $PIN
    for how in slow blink hurry slow hurry; do
      lock_round $how; unlock; NOW=$(alive $P); echo "pin '${PIN}' $how: $(adb logcat -d -s Groundwave:I | grep -c 'GW resumed') resumed, $(adb logcat -d -s Groundwave:I | grep -c 'graphics rebuilt') rebuilt, process $NOW"
      [ "$NOW" = "$WAS" ] || { echo "GONE AFTER LOCK pin '$PIN' $how"; adb logcat -b crash -d | tail -25; BADLOCK=1; break 2; }
    done
  done
  adb shell locksettings clear --old 1111 >/dev/null 2>&1; [ $BADLOCK = 0 ] && echo "LOCK CLEAN"; return $BADLOCK
}

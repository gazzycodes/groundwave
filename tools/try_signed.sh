#!/usr/bin/env bash
# Runs inside a CI emulator with the exact signed APK people install: real touches only.
set -u
. tools/lock.sh; P=com.uruj.groundwave; mkdir -p shots; BAD=0; W=540; H=1200
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb shell wm size ${W}x${H}; adb shell wm density 210; sleep 12
adb logcat -G 4M; adb logcat -c; adb logcat -b crash -c
open() { adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; }
shot() { adb exec-out screencap -p > "shots/$1.png"; }
log() { adb logcat -d -s Groundwave:I | tr -d '\r'; }
bad() { echo "$1" | tee -a shots/wrong.txt; BAD=1; }
started() { for i in $(seq 1 60); do log | grep -q "GW open and drawing" && break; sleep 2; done; sleep 4; }
press() { for i in $(seq 1 30); do AT=$(log | grep "GW buttons" | tail -1 | sed 's/.*GW buttons //' | tr ';' '\n' | grep -i "^$1" | tail -1 | sed 's/.*=//'); [ -n "$AT" ] && { adb shell input tap ${AT%,*} ${AT#*,}; sleep 3; return 0; }; sleep 1; done; bad "NO BUTTON $1"; return 1; }
waitfor() { for i in $(seq 1 40); do log | grep -q "$1" && return 0; sleep 1.5; done; bad "$2"; }
now() { log | grep "GW buttons" | tail -1; }
# starts a run when one has just ended, and stops it while it is still flying
pausing() { for i in $(seq 1 12); do tap; sleep 0.8; AT=$(now | grep -o "pause=[0-9,]*" | sed 's/.*=//'); [ -n "$AT" ] && { adb shell input tap ${AT%,*} ${AT#*,}; sleep 1.5; now | grep -q RESUME && return 0; }; done; bad "NO PAUSE"; return 1; }
tap() { adb shell input tap $((W / 2)) $((H / 2)); }
if [ -f out/old.apk ]; then adb install -r out/old.apk || exit 1; open; started; if log | grep -q "PLAY="; then press PLAY; else press TAP_TO; fi; SAME=$(log | grep -c "rules=2"); waitfor "GW result" "NO RESULT IN THE OLD BUILD"; WAS=$(log | grep "GW result" | tail -1 | sed 's/.*best=//'); adb shell am force-stop $P; adb logcat -c; fi
adb install -r out/new.apk || { echo "DOES NOT INSTALL"; exit 1; }
open; started; shot 1_title; adb shell pidof $P >/dev/null || bad "NOT RUNNING"
[ -z "${WAS:-}" ] || [ "$SAME" = 0 ] || { log | grep "GW started" | grep -q "best=$WAS\b" || bad "BEST SCORE LOST"; }
press settings; shot 2_settings; press Copy; shot 2_copied; press DONE
press PLAY; waitfor "GW run started" "NO RUN"; sleep 1; shot 3_lesson; for i in $(seq 1 12); do tap; sleep 0.9; [ $i = 4 ] && shot 4_play; done
waitfor "GW result" "NO RESULT"; sleep 2; shot 5_result; tap; sleep 1; tap; shot 6_again
pausing && shot 7_paused; adb shell input keyevent HOME; sleep 3; open; sleep 3; shot 8_back; press RESUME
adb shell input keyevent BACK; sleep 1; shot 9_back_key
for r in 1 2 3; do adb shell input keyevent HOME; sleep 2; open; sleep 3; done; adb shell pidof $P >/dev/null || bad "GONE AFTER RESUME"
press RESUME; for where in playing paused title; do echo "== lock while $where"; lock_test $P 2>&1 | tee -a shots/lock.txt; [ ${PIPESTATUS[0]} = 0 ] || { bad "LOCK while $where"; open; sleep 8; }; shot 9_lock_$where; [ $where = playing ] && now | grep -q RESUME && press RESUME && sleep 1 && adb shell input keyevent BACK; [ $where = paused ] && press Main; done
adb shell am kill $P; adb shell am force-stop $P; open; sleep 12; shot 10_after_kill
adb logcat -d > shots/logcat.txt; adb logcat -b crash -d > shots/crash.txt; grep -E "Groundwave|AndroidRuntime|FATAL" shots/logcat.txt | grep -v "GW buttons" | tail -40
grep -q "$P" shots/crash.txt && { head -40 shots/crash.txt; bad CRASHED; }
adb shell am crash $P; sleep 2; open; sleep 4; shot 11_crash_report
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q "Copy report" && echo "REPORT SHOWN" || bad "NO CRASH REPORT"
[ $BAD = 0 ] && echo "SIGNED BUILD CLEAN" | tee shots/clean.txt
exit $BAD

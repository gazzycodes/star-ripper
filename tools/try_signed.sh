#!/usr/bin/env bash
# Runs inside a CI emulator with the exact signed APK people install: put it over the build before, check that the best score is still there,
# then open, play by holding, pause, leave, come back, and fail on any crash. try_signed.sh NEW.apk [OLD.apk]
set -u
P=com.uruj.starripper; mkdir -p shots; BAD=0
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
adb logcat -c; adb logcat -b crash -c
open() { adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; }
shot() { adb exec-out screencap -p > "shots/$1.png"; }
alive() { adb shell pidof $P >/dev/null || { echo "NOT RUNNING at $1"; BAD=1; }; }
size() { SIZE=$(adb shell wm size | tr -d '\r' | awk '{print $NF}'); W=${SIZE%x*}; H=${SIZE#*x}; }
started() { for i in $(seq 1 30); do adb logcat -d -s StarRipper:I | grep -q "SR started" && break; sleep 2; done; sleep 5; }
play() { for i in $(seq 1 8); do adb shell input tap $((W / 2)) $((H * 86 / 100)); sleep 2; adb logcat -d -s StarRipper:I | grep -q "SR run started" && break; done; }
OLD=${2:-}; SCORE=
if [ -n "$OLD" ]; then          # what someone with the build before goes through
  adb install -r "$OLD" || exit 1; size; open; started; play
  over() { adb logcat -d -s StarRipper:I | grep -q "SR result"; }
  for i in $(seq 1 12); do over && break; adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 1500; done
  for i in $(seq 1 60); do over && break; sleep 4; [ $((i % 15)) = 0 ] && adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 2500; done      # hands off: hunger ends it
  sleep 4; shot 0_before_update; SCORE=$(adb logcat -d -s StarRipper:I | grep "SR result" | tail -1 | sed 's/.*score=\([0-9]*\).*/\1/'); echo "score in the old build: $SCORE"
  [ -n "$SCORE" ] || { echo "NO SCORE IN OLD BUILD"; BAD=1; }
  adb logcat -c
fi
adb install -r "$1" || { echo "DOES NOT INSTALL OVER THE OLD BUILD"; exit 1; }
size; open
started; shot 1_title; alive title
if [ -n "$SCORE" ]; then adb logcat -d -s StarRipper:I | grep "SR started" | grep -q "best=$SCORE\b" && echo "BEST SCORE KEPT $SCORE" | tee shots/best.txt || { echo "BEST SCORE LOST" | tee shots/best.txt; BAD=1; }; fi
play; shot 2_run; alive run
for i in $(seq 1 14); do adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 1200; sleep 0.4; [ $i = 2 ] && shot 3_playing; done
shot 4_later; alive playing
for r in 1 2 3; do adb shell input keyevent HOME; sleep 2; open; sleep 3; done
shot 5_back_again; alive resume
adb shell input keyevent BACK; sleep 2; shot 6_back_key
adb logcat -d > shots/logcat.txt; adb logcat -b crash -d > shots/crash.txt
grep -E "StarRipper|AndroidRuntime|FATAL|GdxRuntime" shots/logcat.txt | tail -50; echo ---- crash buffer; head -60 shots/crash.txt
grep -q "$P" shots/crash.txt && { echo CRASHED; BAD=1; }
grep -q "SR run started" shots/logcat.txt || { echo "NO RUN STARTED"; BAD=1; }
# last: crash it on purpose and see that the next opening shows the report
adb shell am crash $P; sleep 2; open; sleep 4; shot 7_crash_report
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q "Copy report" && echo "REPORT SHOWN" | tee shots/report.txt || { echo "NO REPORT" | tee shots/report.txt; BAD=1; }
exit $BAD

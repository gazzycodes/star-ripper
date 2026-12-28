#!/usr/bin/env bash
# Runs inside a CI emulator with the exact signed APK people install.
# 1. Play the build before, put the new one over it: best score kept, no forced tutorial, every sheet opens.
# 2. Leave in the middle of a run and let Android kill the game: nothing earned may be lost.
# 3. A fresh install: the tutorial comes by itself and can be played and skipped.   try_signed.sh NEW.apk [OLD.apk]
set -u
P=com.uruj.starripper; mkdir -p shots; BAD=0
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
adb shell svc power stayon true
adb shell wm size 540x1200; adb shell wm density 210; sleep 12; W=540; H=1200
adb logcat -G 4M; adb logcat -c; adb logcat -b crash -c
open() { adb shell monkey -p $P -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; }
shot() { adb exec-out screencap -p > "shots/$1.png"; }
log() { adb logcat -d -s StarRipper:I | tr -d '\r'; }
alive() { adb shell pidof $P >/dev/null || { echo "NOT RUNNING at $1"; BAD=1; }; }
bad() { echo "$1" | tee -a shots/wrong.txt; BAD=1; }
started() { for i in $(seq 1 60); do log | grep -q "SR open and drawing" && break; sleep 2; done; sleep 4; }      # the first frames are slow here
# presses a button by its name, wherever the game says it is
press() {
  for i in $(seq 1 60); do
    AT=$(log | grep "SR buttons" | tail -1 | sed 's/.*SR buttons //' | tr ';' '\n' | grep -i "^$1" | tail -1 | sed 's/.*=//')
    [ -n "$AT" ] && { adb shell input tap ${AT%,*} ${AT#*,}; sleep 4; return 0; }; sleep 1
  done; bad "NO BUTTON $1"; return 1
}
waitfor() { for i in $(seq 1 60); do log | grep -q "$1" && return 0; sleep 1.5; done; bad "$2"; }
hold() { adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) $1; }
OLD=${2:-}; SCORE=
if [ -n "$OLD" ]; then          # what someone with the build before goes through
  adb install -r "$OLD" || exit 1; open; started
  # a slow machine needs its time: Back on the title would close the game
  press PLAY; for i in $(seq 1 80); do log | grep -qE "SR run started|tutorial started" && break; sleep 1.5; done
  if ! log | grep -q "SR run started"; then sleep 5; adb shell input keyevent BACK; sleep 4; press Leave; sleep 4; press PLAY; for i in $(seq 1 80); do log | grep -q "SR run started" && break; sleep 1.5; done; fi
  over() { log | grep -q "SR result"; }
  for i in $(seq 1 12); do over && break; hold 1500; done
  # keep holding until it ends: since build 10 a run that nobody touches pauses by itself
  for i in $(seq 1 200); do over && break; log | grep "SR buttons" | tail -1 | grep -q RESUME && press RESUME; hold 1700; sleep 0.4; done
  sleep 4; shot 0_before_update; SCORE=$(log | grep "SR result" | tail -1 | sed 's/.*score=\([0-9]*\).*/\1/'); echo "score in the old build: $SCORE"
  [ -n "$SCORE" ] || bad "NO SCORE IN OLD BUILD"
  adb logcat -c
fi
adb install -r "$1" || { echo "DOES NOT INSTALL OVER THE OLD BUILD"; exit 1; }
open; started; shot 1_title; alive title
if [ -n "$SCORE" ]; then log | grep "SR started" | grep -q "best=$SCORE\b" && echo "BEST SCORE KEPT $SCORE" | tee shots/best.txt || { echo "BEST SCORE LOST" > shots/best.txt; bad "BEST SCORE LOST"; }; fi
[ "$(log | grep "SR started" | tail -1 | sed 's/.*asked=//' | tr ',' '\n' | sort -u | grep -c .)" = 3 ] || bad "NOT THREE DIFFERENT MISSIONS"
press Guide && { shot 2_guide; press try_STAR && { waitfor "practice started 0" "NO PRACTICE"; sleep 1; hold 1500; shot 2_practice; press Leave; }; press RARE; shot 2_guide_rare; press POWERS; shot 2_guide_powers; press DONE; }
press Records && { shot 2_records; press DONE; }
press Missions && { shot 3_missions; press Swap; shot 3_missions_swapped; press DONE; }
press Tails && { shot 4_tails; press DONE; }
press Journey && { shot 5_map; press START; waitfor "SR run started depth=" "THE MAP DOES NOT START A RUN"; sleep 2; adb shell input keyevent BACK; sleep 2; press Main_menu; }
press Daily && { shot 5_daily; press Back; }
press PLAY; waitfor "SR run started" "NO RUN STARTED"; log | grep -q "tutorial started" && bad "TUTORIAL FORCED ON AN OLD PLAYER"
# a phone nobody touches: no flight, no points, no end; and a player who puts it down finds the run paused
sleep 45; shot 6_waits_for_a_touch; log | grep -qE "SR first touch|SR result" && bad "A RUN WENT ON WITHOUT A TOUCH"; adb shell pidof $P >/dev/null || bad "GONE WHILE WAITING"
hold 900; waitfor "SR first touch, score 0$" "THE FIRST TOUCH STARTS NOTHING"; for i in $(seq 1 40); do log | grep -qE "SR nobody there|SR result" && break; sleep 2; done; sleep 2; shot 6_nobody_there
if log | grep -q "SR nobody there"; then echo "PAUSED WHEN LEFT ALONE" | tee shots/waits.txt; press RESUME; else log | grep -q "SR result" && press PLAY_AGAIN || bad "NEVER PAUSED WHEN LEFT ALONE"; fi
for i in $(seq 1 10); do hold 1300; sleep 0.3; [ $i = 3 ] && shot 6_playing; done; alive playing
log | grep -q "SR result" && press PLAY_AGAIN; hold 1500; sleep 2
adb shell input keyevent BACK; sleep 2; shot 7_paused
if press Tutorial; then sleep 2; shot 8_tutorial_from_run; waitfor "tutorial started" "NO TUTORIAL"; adb shell input keyevent BACK; sleep 3; press Back_to; sleep 1; shot 9_run_waits; press RESUME; fi
hold 1500
# the screen is locked in the middle of the run and opened again
adb shell input keyevent 223; sleep 4; adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard; sleep 6; alive "after the lock"; shot 9_after_lock
log | grep "SR buttons" | tail -1 | grep -q RESUME || log | grep "SR buttons" | tail -1 | grep -q PLAY_AGAIN || bad "NOT WAITING AFTER THE LOCK"
log | grep "SR buttons" | tail -1 | grep -q RESUME && press RESUME; alive "going on after the lock"; hold 1500
# Android throws the game out of memory while it is in the background
adb shell input keyevent HOME; sleep 3; WAS=$(log | grep "SR written" | tail -1 | sed 's/.*points=\([0-9]*\) .*/\1/')
adb shell am kill $P; sleep 2; adb shell pidof $P >/dev/null && adb shell am force-stop $P; adb logcat -d >> shots/logcat.txt; adb logcat -c
open; started; NOW=$(log | grep "SR started" | tail -1 | sed 's/.*points=\([0-9]*\) .*/\1/'); echo "points before the kill $WAS, after $NOW" | tee shots/points.txt
[ -n "$WAS" ] && [ "$WAS" = "$NOW" ] || bad "POINTS LOST"
shot 10_after_kill
# the flight log: take it off the phone the way a player does, through Android's own file window, so it can be flown again on a computer
press settings && { shot 18_settings; press Flight_log; sleep 2; shot 18_flight_log
  adb shell rm -f /sdcard/Download/star-ripper-flights*; press Save_to_phone; sleep 8; shot 18_where_to
  for t in 1 2 3 4; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    B=$(adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -iE 'text="save"' | grep -o 'bounds="[^"]*"' | head -1 | grep -oE '[0-9]+' | tr '\n' ' ')
    [ -n "$B" ] && { set -- "$1" $B; adb shell input tap $((($2 + $4) / 2)) $((($3 + $5) / 2)); sleep 6; }
    F=$(adb shell find /sdcard/Download /sdcard/Documents -name 'star-ripper-flights*' 2>/dev/null | tr -d '\r' | head -1); [ -n "$F" ] && break; sleep 3
  done
  shot 18_saved; [ -n "$F" ] && adb pull "$F" shots/flights.txt; grep -q "^END" shots/flights.txt 2>/dev/null && echo "FLIGHTS SAVED $(grep -c '^END' shots/flights.txt)" | tee shots/flights_saved.txt || bad "FLIGHTS NOT SAVED"
  for t in 1 2 3; do log | grep "SR buttons" | tail -1 | grep -q DONE && break; open; sleep 4; done
  press Send; sleep 6; shot 18_send; adb shell dumpsys activity activities | grep -iE "ResumedActivity" | grep -qiE "chooser|resolver|intentresolver" && echo "SHARE WINDOW OPENS" | tee shots/share.txt || bad "NO SHARE WINDOW"
  adb shell input keyevent BACK; sleep 3; press DONE; }
for r in 1 2 3; do adb shell input keyevent HOME; sleep 2; open; sleep 3; done; alive resume
adb logcat -d >> shots/logcat.txt
# someone who never played
adb uninstall $P >/dev/null; adb logcat -c; adb install "$1" || exit 1; open; started; shot 11_new_title
press PLAY; waitfor "tutorial started" "NO TUTORIAL FOR A NEW PLAYER"; sleep 3; shot 12_lesson
for i in $(seq 1 6); do hold 2600; sleep 0.3; done; shot 13_lesson_later; alive tutorial
adb shell input keyevent HOME; sleep 2; open; sleep 3; shot 14_tutorial_after_leaving; press RESUME
adb shell input keyevent BACK; sleep 2; press Leave; sleep 2; shot 15_left;
press PLAY; waitfor "SR run started" "NO RUN AFTER THE TUTORIAL"; sleep 2; shot 16_first_run; alive end
# a first run by someone who left the lessons and only taps: stars must break for them
adb logcat -c; for i in $(seq 1 14); do adb shell input tap $((W / 2)) $((H / 2)); sleep 0.8; [ $i = 6 ] && shot 16_only_taps; done; alive tapping
log | grep -q "SR result" || for i in $(seq 1 45); do log | grep -q "SR result" && break; [ $((i % 2)) = 0 ] && adb shell input tap $((W / 2)) $((H / 2)); sleep 4; done; sleep 4; shot 16_first_result
adb logcat -d >> shots/logcat.txt; adb logcat -b crash -d > shots/crash.txt
grep -E "StarRipper|AndroidRuntime|FATAL|GdxRuntime" shots/logcat.txt | grep -v "SR buttons" | tail -60; echo ---- crash buffer; head -60 shots/crash.txt
grep -q "$P" shots/crash.txt && { echo CRASHED; BAD=1; }
# last: crash it on purpose and see that the next opening shows the report
adb shell am crash $P; sleep 2; open; sleep 4; shot 17_crash_report
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q "Copy report" && echo "REPORT SHOWN" | tee shots/report.txt || { echo "NO REPORT" | tee shots/report.txt; BAD=1; }
exit $BAD

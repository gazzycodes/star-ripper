#!/usr/bin/env bash
# Runs inside a CI emulator with the debug build: locks the screen on every screen of the game and opens it again, three times over:
# plain (an ordinary lock), all (Android throws the graphics away), blink (for the first pictures after the return there are none at all).
# The game must be where it was, with the same run, and its painting must come back.
set -u
P=com.uruj.starripper.debug; mkdir -p shots; BAD=0
adb install -r out/StarRipper-debug.apk
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb shell svc power stayon true; adb shell wm size 540x1200; adb shell wm density 210; sleep 12
adb logcat -G 4M; adb logcat -b crash -c
shot() { adb exec-out screencap -p > "shots/$1.png"; }
log() { adb logcat -d -s StarRipper:I | tr -d '\r'; }
bad() { echo "$L: $1" | tee -a shots/wrong.txt; BAD=1; }
press() {
  for i in $(seq 1 30); do
    AT=$(log | grep "SR buttons" | tail -1 | sed 's/.*SR buttons //' | tr ';' '\n' | grep -i "^$1" | tail -1 | sed 's/.*=//')
    [ -n "$AT" ] && { adb shell input tap ${AT%,*} ${AT#*,}; sleep 3; return 0; }; sleep 1
  done; bad "NO BUTTON $1"; return 1
}
waitfor() { for i in $(seq 1 ${3:-60}); do log | grep -q "$1" && return 0; sleep 1; done; bad "$2"; return 1; }
last() { log | grep "SR $1 mode" | tail -1 | sed "s/.*SR $1 //"; }
# the screen goes dark and comes back. $1 names it, $2 is the screen the game may have moved on to
lock() {
  N=$(log | grep -c "SR after mode"); adb shell input keyevent 223; sleep 3; adb shell input keyevent 224; sleep 1; adb shell wm dismiss-keyguard
  # these machines need up to a minute and a half for the first picture with new graphics
  for i in $(seq 1 180); do [ "$(log | grep -c 'SR after mode')" -gt "$N" ] && break; adb shell pidof $P >/dev/null || break; sleep 1; done
  adb shell pidof $P >/dev/null || { bad "GONE after the lock: $1"; return 1; }
  [ "$(log | grep -c 'SR after mode')" -gt "$N" ] || { bad "FROZEN after the lock: $1"; shot "${L}_$1"; return 1; }
  sleep 5; shot "${L}_$1"; A=$(last before); B=$(last after); [ -n "${2:-}" ] && B=$(echo "$B" | sed "s/mode=$2/$(echo "$A" | grep -o 'mode=[A-Z]*')/")
  [ "$A" = "$B" ] && echo "$L $1: same as before" | tee -a shots/same.txt || bad "CHANGED by the lock: $1: $A -> $B"
}
round() {
  lock menu || return; press Guide; lock guide || return; press DONE; press Tails; lock tails || return; press DONE; press Journey; lock map || return; adb shell input keyevent BACK; sleep 2
  press settings; lock settings || return; press DONE
  press PLAY; waitfor "SR run started" "NO RUN" || return; sleep 25; lock run || return; log | grep "SR buttons" | tail -1 | grep -q RESUME || bad "NOT PAUSED BY THE LOCK"
  lock paused || return; press RESUME; waitfor "SR now REPLAY" "NO REPLAY" 300 || return; lock replay RESULT || return
  waitfor "SR now RESULT" "NO RESULT" 60 || return; sleep 12; shot ${L}_result_before; lock result || return; press PLAY; sleep 4; log | grep "SR now" | tail -1 | grep -q PLAY || bad "NO NEW RUN AFTER THE LOCK"
  shot ${L}_new_run
}
for L in plain all blink; do
  adb shell am force-stop $P; adb shell pm clear $P >/dev/null; adb logcat -c
  adb shell am start -n $P/com.uruj.starripper.android.StartActivity --es lose $L
  for i in $(seq 1 60); do log | grep -q "SR open and drawing" && break; sleep 2; done; sleep 4
  round; log | grep -E "rebuilt|not ready|dark is over" | sed "s/.*SR /$L: /" | cut -c1-120 | sort | uniq -c | tee -a shots/lost.txt; adb logcat -d > shots/logcat_$L.txt
  [ $L = plain ] || [ "$(log | grep -c 'graphics rebuilt')" -ge 9 ] || bad "NOT REBUILT EVERY TIME"
done
adb logcat -d -b crash > shots/crash.txt; grep -v "SR buttons" shots/logcat_*.txt | grep -E "StarRipper|AndroidRuntime|FATAL" | tail -60; head -40 shots/crash.txt
grep -q $P shots/crash.txt && { echo CRASHED; BAD=1; }
exit $BAD

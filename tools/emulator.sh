#!/usr/bin/env bash
# Runs inside the CI emulator: opens the game, lets it play, sends it to the background and back, and fails on any crash.
set -u
mkdir -p shots
P=com.uruj.starripper.debug
adb install -r out/StarRipper-debug.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb logcat -c
shot() { adb exec-out screencap -p > "shots/$1.png"; }
adb shell am start -n $P/com.uruj.starripper.android.StartActivity
for i in $(seq 1 40); do adb logcat -d -s StarRipper:I | grep -q "SR started" && break; sleep 2; done
sleep 6; shot 1_title
SIZE=$(adb shell wm size | tr -d '\r' | awk '{print $NF}'); W=${SIZE%x*}; H=${SIZE#*x}
adb shell input tap $((W / 2)) $((H * 86 / 100)); sleep 4; shot 2_first_run
adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 1500; shot 3_after_hold
adb shell input keyevent BACK; sleep 2; shot 4_paused
adb shell am force-stop $P
adb shell am start -n $P/com.uruj.starripper.android.StartActivity --ez autoplay true
sleep 25; shot 5_playing
for d in 1 2; do
  adb shell am force-stop $P; adb shell am start -n $P/com.uruj.starripper.android.StartActivity --ez autoplay true --ei depth $d
  sleep 14; shot 5_galaxy_$d; sleep 14; shot 5_galaxy_${d}_later
done
adb shell input keyevent HOME; sleep 4
adb shell am start -n $P/com.uruj.starripper.android.StartActivity; sleep 3; shot 6_back_again
for r in 1 2 3; do adb shell input keyevent HOME; sleep 1; adb shell am start -n $P/com.uruj.starripper.android.StartActivity; sleep 2; done
adb shell input tap $((W / 2)) $((H * 45 / 100)); sleep 20; shot 7_resumed
adb shell dumpsys meminfo $P | grep -E "TOTAL|Graphics|Native Heap|Java Heap" | head -8 > shots/memory.txt
adb shell "ps -T -p \$(pidof $P) | grep -cE 'GLThread|starripper-audio'" > shots/threads.txt
adb logcat -d > shots/logcat.txt
grep -E "StarRipper|AndroidRuntime|FATAL|libEGL|GLSL" shots/logcat.txt > shots/game.txt || true
cat shots/game.txt | tail -60; cat shots/memory.txt shots/threads.txt
if grep -qE "FATAL EXCEPTION|Fatal signal" shots/logcat.txt && grep -A3 -E "FATAL EXCEPTION|Fatal signal" shots/logcat.txt | grep -q starripper; then echo "CRASHED"; exit 1; fi
grep -q "SR run started" shots/game.txt || { echo "NO RUN STARTED"; exit 1; }

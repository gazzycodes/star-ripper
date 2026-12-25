#!/usr/bin/env bash
# Runs inside the CI emulator with the debug build: visits every giant, gift, fork and galaxy, the tutorial and a result, and saves a picture of each.
# Then plays normally, leaves and comes back, and fails on any crash.
set -u
mkdir -p shots
P=com.uruj.starripper.debug
adb install -r out/StarRipper-debug.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell svc power stayon true          # the game lets the screen sleep while nobody plays; here the pictures need it awake
adb shell wm size 540x1200; adb shell wm density 210          # the emulator draws in software: a smaller screen lets it keep up
sleep 12          # the new size restarts half the system
adb logcat -G 4M; adb logcat -c
shot() { adb exec-out screencap -p > "shots/$1.png"; }
go() { adb shell am force-stop $P; adb shell am start -n $P/com.uruj.starripper.android.StartActivity "$@"; }
for t in 1 2 3; do          # a young emulator sometimes throws out whatever opens first
  go --ez scenes true; for i in $(seq 1 40); do adb logcat -d -s StarRipper:I | grep -q "SR scene title" && break 2; sleep 2; done
done
SEEN=0
for i in $(seq 1 900); do
  adb logcat -d -s StarRipper:I | grep -o "SR scene .*" | tr -d '\r' > scenes.txt
  N=$(wc -l < scenes.txt)
  if [ "$N" -gt "$SEEN" ]; then SEEN=$N; S=$(tail -1 scenes.txt | sed 's/SR scene //; s/ /_/g'); shot "s$(printf %02d $N)_$S"; echo "$S"; [ "$S" = all_done ] && break; fi
  adb logcat -d -b crash | grep -q $P && break
  sleep 0.6
done
cp scenes.txt shots/
adb shell run-as $P rm -rf files/flights          # the scenes reach into their runs, so those can't be flown again
go --ez autoplay true; sleep 14; shot p1_playing; sleep 110
adb shell input keyevent HOME; sleep 3; adb shell am start -n $P/com.uruj.starripper.android.StartActivity; sleep 3; shot p2_back_again
# the flight log: what this Android wrote down is flown again on a computer afterwards, and has to end the same
mkdir -p shots/flights; for f in $(adb shell run-as $P ls files/flights | tr -d '\r' | grep txt); do adb exec-out run-as $P cat files/flights/$f > shots/flights/$f; done; ls -la shots/flights; cat shots/flights/*.txt > shots/flights.txt
grep -q "^END" shots/flights.txt || { echo "NO FLIGHT WRITTEN DOWN"; NOLOG=1; }
adb shell dumpsys meminfo $P | grep -E "TOTAL|Graphics|Native Heap|Java Heap" | head -8 > shots/memory.txt
adb shell "ps -T -p \$(pidof $P) | grep -cE 'GLThread|starripper-audio'" > shots/threads.txt
adb logcat -d > shots/logcat.txt; adb logcat -d -b crash > shots/crash.txt
grep -E "StarRipper|AndroidRuntime|FATAL|libEGL|GLSL" shots/logcat.txt > shots/game.txt || true
tail -40 shots/game.txt; cat shots/memory.txt shots/threads.txt; head -40 shots/crash.txt
grep -q $P shots/crash.txt && { echo CRASHED; exit 1; }
for g in 1 2 3 4 5 6 7; do grep -q "ways_$g" scenes.txt || { echo "GALAXY $g NOT SEEN TO ITS END"; exit 1; }; done
for g in start finale hunter serpent missions rare_starfall rare_golden rare_eclipse rare_wormhole danger_9 map map_hard start_later hard map_behind behind_1 behind_2 behind_3 records practice meeting replay; do grep -q "scene $g\$" scenes.txt || { echo "$g NOT SEEN"; exit 1; }; done
grep -E "NO BUTTON|NO WAITING START|WRONG START|NO FINISH|WRONG PRACTICE|NO MEETING|NO REPLAY|NO SERPENT" scenes.txt && exit 1
grep -q "all done" scenes.txt || { echo "NOT EVERY SCENE CAME"; exit 1; }
[ -z "${NOLOG:-}" ] || exit 1
# the same game the way a store build is made: no flight log, no button to it, no file
if [ -f out/StarRipper-store-debug.apk ]; then
  adb install -r out/StarRipper-store-debug.apk; adb logcat -c; go --ez autoplay true
  for i in $(seq 1 90); do adb logcat -d -s StarRipper:I | grep -q "SR run started" && break; sleep 2; done; sleep 25; adb shell input keyevent HOME; sleep 3
  adb shell am start -n $P/com.uruj.starripper.android.StartActivity; sleep 4; shot store_paused
  adb logcat -d -s StarRipper:I > shots/store.txt
  grep -q "SR run started" shots/store.txt || { echo "STORE BUILD DID NOT PLAY"; exit 1; }
  grep -iE "Flight_log|Something_odd|Mark_an_odd|flights" shots/store.txt && { echo "STORE BUILD STILL HAS THE FLIGHT LOG"; exit 1; }
  adb shell run-as $P ls files | tr -d '\r' | grep -q flights && { echo "STORE BUILD WRITES FLIGHTS"; exit 1; }
  adb logcat -d -b crash | grep -q $P && { echo "STORE BUILD CRASHED"; exit 1; }
  echo "STORE BUILD CLEAN" | tee shots/store_clean.txt
fi
exit 0

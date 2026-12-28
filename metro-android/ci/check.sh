#!/bin/bash
# Drives the app on an emulator: finds the station, starts a trip, locks the screen, shakes the phone like a train.
A=com.mayalou.metro; mkdir -p out; X(){ echo "--- $*" >> out/log.txt; "$@" >> out/log.txt 2>&1; }
pic(){ adb exec-out screencap -p > out/$1.png; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > out/ui.xml
  python3 - "$1" <<'P'
import re,sys
s=open('out/ui.xml',encoding='utf-8',errors='replace').read()
m=[x for x in re.finditer(r'<node [^>]*>',s) if re.search(r'(text|content-desc)="%s"'%re.escape(sys.argv[1]),x.group())]
if m:
    a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m[-1].group()).groups()));print((a[0]+a[2])//2,(a[1]+a[3])//2)
P
}
press(){ tap "$1" >/dev/null; sleep 3; P=$(tap "$1"); [ -z "$P" ] && P="$2"; echo "press $1 at $P" >> out/log.txt; [ -n "$P" ] && adb shell input tap $P; }
shake(){ E=$((SECONDS+$1)); I=0; while [ $SECONDS -lt $E ]; do I=$((I+1)); if [ $((I%2)) = 0 ]; then S=0.7; else S=-0.7; fi; adb emu sensor set acceleration $S:9.81:$S >/dev/null; sleep .03; done; echo "shaken $1 s, $I times" >> out/log.txt; }
still(){ adb emu sensor set acceleration 0:9.81:0 >/dev/null; sleep $1; }
X adb install -g metro-bucuresti.apk
# listening to the train switched on, as if by the traveller
adb shell "run-as $A sh -c 'mkdir -p shared_prefs; echo \"<map><boolean name=\\\"ear\\\" value=\\\"true\\\"/></map>\" > shared_prefs/metro.xml; cat shared_prefs/metro.xml'" >> out/log.txt 2>&1
X adb shell dumpsys package com.google.android.webview \| grep versionName
adb logcat -c; adb shell settings put secure location_mode 3
# the emulator's own home screen sometimes hangs and its dialog covers the app
adb shell settings put global hide_error_dialogs 1; sleep 20; P=$(tap "Close app"); [ -n "$P" ] && { echo "closed a system dialog at $P" >> out/log.txt; adb shell input tap $P; sleep 3; }
adb emu geo fix 26.1138 44.4176 >/dev/null; still 1
X adb shell am start -W -n $A/.MainActivity
for i in 1 2 3 4; do adb emu geo fix 26.113$i 44.4176 >/dev/null; sleep 4; done; pic 1-station
X adb shell am start -n $A/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://www.google.com/maps/place/AFI+Cotroceni/@44.43,26.05,17z/data=!3d44.4304!4d26.0526"
sleep 4; pic 2-shared
X adb shell am start -n $A/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://www.google.com/maps/place/Parcul+Izvor/@44.43,26.08,17z/data=!3d44.4312!4d26.0893"; sleep 5; pic 3-route
press Start "880 2213"; sleep 5; pic 4-guide
still 8; adb shell input keyevent KEYCODE_SLEEP; sleep 2
shake 75; still 14; adb shell input keyevent KEYCODE_WAKEUP; sleep 1; pic 5-locked
X adb shell dumpsys notification --noredact \| grep -E "android.title=\|android.text="
adb shell input keyevent KEYCODE_SLEEP; shake 45; adb shell input keyevent KEYCODE_WAKEUP; sleep 1; pic 6-soon
X adb shell dumpsys notification --noredact \| grep -E "android.title=\|android.text="
X adb shell dumpsys activity services $A \| grep -E "isForeground\|types="
shake 32; still 12; pic 7-arrived-locked
X adb shell dumpsys notification --noredact \| grep -E "android.title=\|android.text="
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 2; X adb shell am start -n $A/.MainActivity; sleep 3; pic 8-arrived
adb emu geo fix 26.0899 44.4329 >/dev/null; sleep 15; pic 9-after
adb shell "run-as $A sh -c 'cat files/trips/*'" > out/trip.txt
X adb shell run-as $A ls -l files
adb shell "run-as $A cat shared_prefs/metro.xml" | head -c 3000 > out/prefs.txt
adb logcat -d -v time | grep -E "AndroidRuntime|FATAL|$A|chromium|ForegroundService" | tail -150 > out/logcat.txt
true

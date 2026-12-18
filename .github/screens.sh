#!/usr/bin/env bash
# Installs Lumen on the emulator, makes it the home app and captures screens.
set -x
mkdir -p screens
adb install -r LumenHome.apk
for p in READ_MEDIA_IMAGES ACCESS_COARSE_LOCATION READ_CALENDAR; do adb shell pm grant com.arnav.lumen android.permission.$p || true; done
adb shell appops set --uid com.arnav.lumen MANAGE_EXTERNAL_STORAGE allow || true
adb shell cmd package set-home-activity com.arnav.lumen/.MainActivity
adb logcat -c
adb shell input keyevent KEYCODE_HOME
sleep 12
SIZE=$(adb shell wm size | tail -1 | awk '{print $3}' | tr -d '\r')
W=${SIZE%x*}; H=${SIZE#*x}
shot() { adb exec-out screencap -p > "screens/$1.png"; }
shot 1-home
adb shell input swipe $((W*85/100)) $((H/2)) $((W*15/100)) $((H/2)) 250; sleep 4; shot 2-page2
adb shell input swipe $((W*85/100)) $((H/2)) $((W*15/100)) $((H/2)) 250; sleep 4; shot 3-page3
adb shell input swipe $((W/2)) $((H*70/100)) $((W/2)) $((H*20/100)) 600; sleep 4; shot 4-drawer
adb shell input keyevent KEYCODE_BACK; sleep 3
# Long-press near the top of page 3 to open Customize (usually empty space there).
adb shell input swipe $((W/2)) $((H*82/100)) $((W/2)) $((H*82/100)) 1200; sleep 4; shot 5-longpress
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 3; shot 6-home-again
adb logcat -d -b crash > screens/crash.txt || true
adb logcat -d -s AndroidRuntime:E > screens/errors.txt || true
adb logcat -d -s Lumen:D > screens/lumen.txt || true
exit 0

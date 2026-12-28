#!/bin/bash
#
# SPDX-FileCopyrightText: 2026 Mutlu
# SPDX-License-Identifier: Apache-2.0
#
# Walks through the app on an emulator (.github/workflows/aura.yml) and prints small pictures of
# the screens into the log. There is no Dolby engine there, the rest works.
#

APP=com.android.aura
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd locale set-app-locales $APP --locales tr-TR
adb shell cmd uimode night yes
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure show_ime_with_hard_keyboard 0
adb logcat -c
sleep 20

tap() {
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null; adb exec-out cat /sdcard/ui.xml > /tmp/ui.xml
    local at
    at=$(python3 - "$1" <<'P'
import re, sys
for node in re.findall(r'<node[^>]*>', open('/tmp/ui.xml', errors='replace').read()):
    if f'text="{sys.argv[1]}"' in node or f'content-desc="{sys.argv[1]}"' in node:
        x0, y0, x1, y1 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
        print((x0 + x1) // 2, (y0 + y1) // 2)
        break
P
)
    if [ -z "$at" ]; then echo "NOT FOUND: $1"; return; fi
    adb shell input tap $at
    sleep 2
}

shot() {
    sleep 1
    adb exec-out screencap -p > /tmp/shot.png
    convert /tmp/shot.png -resize 480x -quality 72 /tmp/shot.jpg
    echo "SHOT $1 $(base64 -w0 /tmp/shot.jpg)"
}

swipe() { adb shell input swipe 500 1500 500 500 600; sleep 1; }

adb shell am start -W -n $APP/.ui.MainActivity
sleep 6
shot home
tap "Oyun"
shot game
swipe
shot home2
swipe
shot home3
tap "Ekolayzer"
tap "Dolgun"
adb shell input swipe 300 1000 300 700 600
sleep 1
shot equalizer
adb shell input keyevent BACK; sleep 2
swipe; swipe
tap "Kulaklık düzeltmesi"
sleep 10
adb shell input tap 500 700; sleep 1
adb shell input text "redmi%sbuds"; sleep 2
shot headphones
adb shell input keyevent BACK; sleep 1
adb shell input keyevent BACK; sleep 2
tap "Uygulamaya göre mod"
sleep 3
shot apps
adb shell input keyevent BACK; sleep 2
adb shell input swipe 500 500 500 2000 200; adb shell input swipe 500 500 500 2000 200; sleep 1
tap "Ayarlar"
shot settings

adb logcat -d -s AndroidRuntime:E Aura:W | tail -60

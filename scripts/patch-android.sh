#!/usr/bin/env bash
# Adds the SMS reader plugin and the permissions DailyFlow needs to the generated Android project.
set -euo pipefail
APP=android/app/src/main
PKG="$APP/java/com/dailyflow/app"
mkdir -p "$PKG"
cp native/SmsReaderPlugin.java "$PKG/SmsReaderPlugin.java"
cp native/MainActivity.java "$PKG/MainActivity.java"
M="$APP/AndroidManifest.xml"
for P in READ_SMS POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED WAKE_LOCK; do
  grep -q "android.permission.$P\"" "$M" || sed -i "0,/<application/s##<uses-permission android:name=\"android.permission.$P\" />\n    <application#" "$M"
done
echo "Patched Android project:"; grep -n "uses-permission" "$M"

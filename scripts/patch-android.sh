#!/usr/bin/env bash
# Adds the SMS reader plugin and the permissions DailyFlow needs to the generated Android project.
set -euo pipefail
APP=android/app/src/main
PKG="$APP/java/com/dailyflow/app"
mkdir -p "$PKG"
cp native/SmsReaderPlugin.java "$PKG/SmsReaderPlugin.java"
cp native/MainActivity.java "$PKG/MainActivity.java"
cp native/WidgetBridgePlugin.java native/DailyFlowWidget.java native/StepCounterPlugin.java "$PKG/"
for d in layout xml drawable; do mkdir -p "$APP/res/$d"; cp native/res/$d/* "$APP/res/$d/"; done
M="$APP/AndroidManifest.xml"
for P in READ_SMS ACTIVITY_RECOGNITION POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED WAKE_LOCK; do
  grep -q "android.permission.$P\"" "$M" || sed -i "0,/<application/s##<uses-permission android:name=\"android.permission.$P\" />\n    <application#" "$M"
done
if ! grep -q "DailyFlowWidget" "$M"; then
  awk '/<\/application>/{system("cat native/widget-receiver.xml")}1' "$M" > "$M.tmp" && mv "$M.tmp" "$M"
fi
echo "Patched Android project:"; grep -n "uses-permission" "$M"

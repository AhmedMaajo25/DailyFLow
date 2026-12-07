#!/usr/bin/env bash
# Adds the SMS reader plugin and the permissions DailyFlow needs to the generated Android project.
set -euo pipefail
# PLAY_BUILD=1 makes a Google Play version: no SMS reading (Play only allows that for default SMS apps).
PLAY_BUILD="${PLAY_BUILD:-0}"
APP=android/app/src/main
PKG="$APP/java/com/dailyflow/app"
mkdir -p "$PKG"
cp native/MainActivity.java "$PKG/MainActivity.java"
PERMS="ACTIVITY_RECOGNITION POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED WAKE_LOCK"
if [ "$PLAY_BUILD" = "1" ]; then
  sed -i '/SmsReaderPlugin/d' "$PKG/MainActivity.java"
  grep -q "DF_FLAGS" www/index.html || sed -i '0,/<script>/s##<script>window.DF_FLAGS={noSms:true}</script>\n<script>#' www/index.html
  echo "Play build: SMS reading removed"
else
  cp native/SmsReaderPlugin.java "$PKG/SmsReaderPlugin.java"
  PERMS="READ_SMS $PERMS"
fi
cp native/WidgetBridgePlugin.java native/DailyFlowWidget.java native/StepCounterPlugin.java "$PKG/"
for d in layout xml drawable; do mkdir -p "$APP/res/$d"; cp native/res/$d/* "$APP/res/$d/"; done
M="$APP/AndroidManifest.xml"
for P in $PERMS; do
  grep -q "android.permission.$P\"" "$M" || sed -i "0,/<application/s##<uses-permission android:name=\"android.permission.$P\" />\n    <application#" "$M"
done
if ! grep -q "DailyFlowWidget" "$M"; then
  awk '/<\/application>/{system("cat native/widget-receiver.xml")}1' "$M" > "$M.tmp" && mv "$M.tmp" "$M"
fi
echo "Patched Android project:"; grep -n "uses-permission" "$M"

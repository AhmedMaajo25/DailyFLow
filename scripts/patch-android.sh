#!/usr/bin/env bash
# Adds the SMS reader plugin and the permissions DailyFlow needs to the generated Android project.
set -euo pipefail
# PLAY_BUILD=1 makes a Google Play version: no SMS reading (Play only allows that for default SMS apps).
PLAY_BUILD="${PLAY_BUILD:-0}"
APP=android/app/src/main
PKG="$APP/java/com/dailyflow/app"
mkdir -p "$PKG"
cp native/MainActivity.java "$PKG/MainActivity.java"
PERMS="health.READ_STEPS health.READ_HEALTH_DATA_IN_BACKGROUND ACTIVITY_RECOGNITION POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED WAKE_LOCK"
if [ "$PLAY_BUILD" = "1" ]; then
  sed -i '/SmsReaderPlugin/d' "$PKG/MainActivity.java"
  grep -q "DF_FLAGS" www/index.html || sed -i '0,/<script>/s##<script>window.DF_FLAGS={noSms:true}</script>\n<script>#' www/index.html
  echo "Play build: SMS reading removed"
else
  cp native/SmsReaderPlugin.java "$PKG/SmsReaderPlugin.java"
  PERMS="READ_SMS $PERMS"
fi
cp native/WidgetBridgePlugin.java native/DailyFlowWidget.java native/StepCounterPlugin.java native/HealthSteps.kt "$PKG/"
for d in layout xml drawable; do mkdir -p "$APP/res/$d"; cp native/res/$d/* "$APP/res/$d/"; done
M="$APP/AndroidManifest.xml"
for P in $PERMS; do
  grep -q "android.permission.$P\"" "$M" || sed -i "0,/<application/s##<uses-permission android:name=\"android.permission.$P\" />\n    <application#" "$M"
done
# Health Connect: let the app find it, and show why we ask for steps
grep -q "com.google.android.apps.healthdata" "$M" || sed -i "0,/<application/s##<queries><package android:name=\"com.google.android.apps.healthdata\" /></queries>\n    <application#" "$M"
if ! grep -q "HealthRationaleActivity" "$M"; then
  awk '/<\/application>/{system("cat native/health-aliases.xml")}1' "$M" > "$M.tmp" && mv "$M.tmp" "$M"
fi
# Libraries for Health Connect and background work
G=android/app/build.gradle
grep -q "connect-client" "$G" || cat >> "$G" <<'GRADLE'

dependencies {
    implementation "androidx.health.connect:connect-client:1.1.0"
    implementation "androidx.work:work-runtime:2.12.0"
    implementation "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2"
}
GRADLE
if ! grep -q "DailyFlowWidget" "$M"; then
  awk '/<\/application>/{system("cat native/widget-receiver.xml")}1' "$M" > "$M.tmp" && mv "$M.tmp" "$M"
fi
echo "Patched Android project:"; grep -n "uses-permission" "$M"

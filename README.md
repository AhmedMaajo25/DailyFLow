# DailyFlow (Android)

DailyFlow is a daily planner: schedule, habits, Salah times with ayah and hadith notifications, to-do list, progress graphs, focus timer, journal, goals, reading, finance with SMS reading, reminders, streaks and weekly review.

The whole app is `www/index.html`. It runs as a web page and, inside this Android shell, gets two extra powers:

- **Prayer notifications**: `@capacitor/local-notifications` schedules the five daily prayers for the next 7 days, each with an ayah or hadith. They refresh every time the app opens.
- **SMS reading**: `native/SmsReaderPlugin.java` reads the SMS inbox on the phone so mobile-money messages (EVC Plus, Zaad, Sahal, eDahab, M-Pesa, banks) become income and expenses. Messages never leave the phone.
- **Home screen widget**: `native/DailyFlowWidget.java` shows the next prayer and today's habits. The app sends fresh data through `native/WidgetBridgePlugin.java` every time something changes.
- **Steps**: `native/HealthSteps.kt` reads daily steps from Health Connect (phone, watch and fitness apps) when the user connects it, and from the phone's step sensor otherwise. A WorkManager job refreshes steps and the widget about every 15 minutes, even when the app is closed. `native/StepCounterPlugin.java` connects it to the app.
- **Google Play build**: run the build with `PLAY_BUILD=1` to leave out SMS reading.
- **Share**: `@capacitor/share` shares the Year in Review summary.

## Build

Pushing to `main` runs `.github/workflows/build-apk.yml`, which builds `DailyFlow.apk` and attaches it to a GitHub release.

Local build (needs Node 24, JDK 21, Android SDK):

```
npm install
npm run android:add
npm run android:build
```

The APK is at `android/app/build/outputs/apk/debug/app-debug.apk`.

## Install on the phone

Download `DailyFlow.apk` from the latest release, open it, and allow "Install unknown apps" when Android asks. On first open, allow notifications and SMS access.

Note: apps that read SMS are not allowed on Google Play unless they are the default SMS app, so this APK is for installing directly.

## Releases
- Every push to `main` builds `DailyFlow.apk` (sideload, with SMS reading) and publishes it as release `build-N`.
- When the signing secrets `DF_KEYSTORE_B64`, `DF_STORE_PASSWORD`, `DF_KEY_PASSWORD` and `DF_KEY_ALIAS` are set (Settings → Secrets and variables → Actions), the APK is signed with the release key and a Google Play bundle `DailyFlow-play.aab` (no SMS reading) is built as a workflow artifact.
- `www/` is deployed to GitHub Pages, including `privacy.html`.

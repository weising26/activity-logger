# Activity Logger

A small Android app for logging gym treadmill sessions (and ordinary walks and runs) to [Health Connect](https://developer.android.com/health-and-fitness/health-connect). You type in what the treadmill display shows, or tap a saved preset, and the app saves it on the phone. It can also list and delete the activities it saved.

Every activity is saved as you entered it:

- **Marked as a manual entry**, so other apps can tell it was typed in rather than measured by a sensor.
- **Ends when you finished**: "now" by default, or a date and time you pick. Never in the future.
- **One exercise session, one distance record and, if given, one active-calories record**, all covering the same time.

Activity types:

| In the app | Saved in Health Connect as |
| --- | --- |
| Treadmill run | Running (treadmill) |
| Treadmill walk | Walking, titled "Treadmill walk" (Health Connect has no treadmill-walk type) |
| Run | Running |
| Walk | Walking |

To see the entries in Google Fit, turn on **Google Fit → Profile → Settings → Sync Fit with Health Connect**.

The app has no account, no server, no ads and no analytics.

## What it shows you how to do

| Topic | Where |
| --- | --- |
| Checking whether Health Connect is installed | `MainActivity.refresh()` |
| Asking for Health Connect permissions | `MainActivity.requestPermissions`, `HealthRepository.permissions` |
| Writing an exercise session, distance and calories | `HealthRepository.logActivity()` |
| Picking a past finish time | `MainActivity.pickFinishTime()` |
| Reading back only this app's data | `HealthRepository.recentActivities()` |
| Deleting this app's data | `HealthRepository.delete()` |
| The privacy screen Health Connect links to | `PrivacyPolicyActivity`, `AndroidManifest.xml` |
| Saving small settings as JSON | `PresetStore` |

## Using it

1. Install the app and open it.
2. Tap **Grant access** and allow exercise, distance and active-calories access.
3. Choose the activity type and enter the distance (0.1–50 km) from the treadmill display. Optionally add the time in minutes and the calories. Leave the time empty to use a typical pace: 5 km/h walking, 10 km/h running.
4. If you're logging later, tap **Change** next to "Finished" and pick when you finished.
5. Tap **Save to Health Connect**, or **Save as preset** to keep it for later. After each save the finish time goes back to "now".

The app only works on phones with Health Connect: built into Android 14 and newer, or installed from Google Play on Android 9–13.

## Building

Needs JDK 17 or newer and the Android SDK.

1. Create `local.properties` in the project folder, pointing at your SDK:

   ```properties
   sdk.dir=C:/Users/<you>/Android/Sdk
   ```

2. Build:

   ```powershell
   .\gradlew.bat assembleDebug
   ```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Or open the folder in Android Studio and press Run.

## Versions

- Android Gradle Plugin 9.5.3, Gradle 9.9.3 (built-in Kotlin support)
- `androidx.health.connect:connect-client` 1.1.0
- compileSdk 37, targetSdk 36, minSdk 26

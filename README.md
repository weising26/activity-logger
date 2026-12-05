# Activity Logger

A small Android app for learning [Health Connect](https://developer.android.com/health-and-fitness/health-connect). You type in a walk or a run (or tap a saved preset), and the app saves it to Health Connect on the phone. It can also list and delete the activities it saved.

Every activity is saved honestly:

- **Marked as a manual entry**, so other apps can tell it was typed in rather than measured.
- **Ends at the moment you save it**, never in the future.
- **One exercise session plus one distance record** covering the same time.

The app has no account, no server, no ads and no analytics.

## What it shows you how to do

| Topic | Where |
| --- | --- |
| Checking whether Health Connect is installed | `MainActivity.refresh()` |
| Asking for Health Connect permissions | `MainActivity.requestPermissions`, `HealthRepository.permissions` |
| Writing an exercise session and distance | `HealthRepository.logActivity()` |
| Reading back only this app's data | `HealthRepository.recentActivities()` |
| Deleting this app's data | `HealthRepository.delete()` |
| The privacy screen Health Connect links to | `PrivacyPolicyActivity`, `AndroidManifest.xml` |
| Saving small settings as JSON | `PresetStore` |

## Using it

1. Install the app and open it.
2. Tap **Grant access** and allow exercise and distance access.
3. Choose **Walk** or **Run**, enter a distance (0.1–50 km) and, optionally, the time in minutes. Leave the time empty to use a typical pace: 5 km/h walking, 10 km/h running.
4. Tap **Save to Health Connect**, or **Save as preset** to keep it for later.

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

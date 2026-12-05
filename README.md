# Activity Logger

A small Android app for logging gym treadmill sessions (and ordinary walks and runs) to [Health Connect](https://developer.android.com/health-and-fitness/health-connect). You type in what the treadmill display shows, or tap a saved preset, and the app saves it on the phone. It can also list and delete the activities it saved.

Every activity is saved as you entered it:

- **Marked as a manual entry**, so other apps can tell it was typed in rather than measured by a sensor.
- **Ends when you finished**: "now" by default, or a date and time you pick. Never in the future.
- **One exercise session and one distance record** covering the same time, plus, only when you enter them:
  - **active calories** for the session;
  - **intervals**, saved as laps of the session (one lap per interval, in the order you added them);
  - **speed**: the speed you entered for each interval, or else the average speed you entered.

Activity types:

| In the app | Saved in Health Connect as |
| --- | --- |
| Treadmill run | Running (treadmill) |
| Treadmill walk | Walking, titled "Treadmill walk" (Health Connect has no treadmill-walk type) |
| Run | Running |
| Walk | Walking |

To see the entries in Google Fit, turn on **Google Fit → Profile → Settings → Sync Fit with Health Connect**.

The app has no account, no server, no ads and no analytics, and no internet permission.

## What it shows you how to do

| Topic | Where |
| --- | --- |
| Checking whether Health Connect is installed | `MainActivity.refresh()` |
| Asking for Health Connect permissions | `MainActivity.requestPermissions`, `HealthRepository.permissions` |
| Writing an exercise session with laps, distance, speed and calories | `HealthRepository.logActivity()` |
| Filling in distance, time and speed from each other | `MainActivity.readForm()` |
| Keeping content clear of the system bars (Android 15+) | `Insets.kt` |
| Taking commands from another app, protected by a key | `LogPresetReceiver`, `HomeAssistantSettings` |
| A Home Assistant integration with a config flow, buttons and an action | `custom_components/activity_logger` |
| Picking a past finish time | `MainActivity.pickFinishTime()` |
| Reading back only this app's data | `HealthRepository.recentActivities()` |
| Deleting this app's data | `HealthRepository.delete()` |
| The privacy screen Health Connect links to | `PrivacyPolicyActivity`, `AndroidManifest.xml` |
| Saving small settings as JSON | `PresetStore` |

## Using it

1. Install the app and open it.
2. Tap **Grant access** and allow exercise, distance, speed and active-calories access.
3. Choose the activity type and fill in what the treadmill display shows. Distance, time and average speed fill each other in, so any two are enough. With only a distance, the time comes from a typical pace: 5 km/h walking, 10 km/h running. Calories are optional.
4. Optionally add **intervals**: for each part of the workout, enter its minutes and the speed set on the treadmill, then tap **Add**. Leave the time and distance above empty to add them up from the intervals.
5. If you're logging later, tap **Change** next to "Finished" and pick when you finished.
6. Tap **Save to Health Connect**, or **Save as preset** to keep it, intervals included, for later. After each save the finish time goes back to "now".

The history shows each session's average speed (distance ÷ time) and how many intervals it had.

The app only works on phones with Health Connect: built into Android 14 and newer, or installed from Google Play on Android 9–13.

## Home Assistant (optional)

Home Assistant can log your presets on a phone: from a dashboard button, an automation, a script, a voice command or an NFC tag. The command goes through the Home Assistant app on that phone, so it works wherever the phone is. Nothing is sent from Activity Logger to Home Assistant.

The integration for Home Assistant is in [`custom_components/activity_logger`](custom_components/activity_logger).

### Installing the integration

Copy the `custom_components/activity_logger` folder to `/config/custom_components/` in Home Assistant, for example from Windows (it asks for your SSH password):

```powershell
scp -r .\custom_components\activity_logger root@<home assistant address>:/config/custom_components/
```

Or add this repository to HACS as a custom repository (category Integration), if HACS can reach it. Then restart Home Assistant.

### Adding a phone

1. The phone needs both the Home Assistant app and Activity Logger.
2. In Activity Logger, scroll to **Home Assistant** and copy the key (press and hold).
3. In Home Assistant, go to **Settings → Devices & services → Add integration → Activity Logger**:
   - pick the phone;
   - paste the key;
   - list the preset names in the same order as in the app, one per line. The first line is #1.

The phone becomes a device, **Activity Logger <phone name>**, with a **Log #1 …** button for each preset. There's also an action, `activity_logger.log_preset`:

```yaml
action: activity_logger.log_preset
data:
  device_id: <the Activity Logger device>
  preset: 1
```

Add the integration once per phone: each phone is its own device with its own key, and a command only ever reaches the phone you picked. When you add, remove or reorder presets in the app, or tap **New key**, update the integration with **Configure**.

The session ends when the command arrives, like tapping **Log** in the app. The phone shows a notification saying what was logged, or why it couldn't be (wrong key, no such preset, no Health Connect access).

Under the hood, the integration sends this through the phone's Home Assistant app:

```yaml
action: notify.mobile_app_my_phone
data:
  message: command_broadcast_intent
  data:
    intent_package_name: com.wspai.activitylogger
    intent_action: com.wspai.activitylogger.LOG_PRESET
    intent_extras: "key:<this phone's key>:String,preset:1"
```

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

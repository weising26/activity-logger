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

The app has no account, no ads and no analytics. It only connects to the internet if you set up Home Assistant, and then only to your Home Assistant.

## What it shows you how to do

| Topic | Where |
| --- | --- |
| Checking whether Health Connect is installed | `MainActivity.refresh()` |
| Asking for Health Connect permissions | `MainActivity.requestPermissions`, `HealthRepository.permissions` |
| Writing an exercise session with laps, distance, speed and calories | `HealthRepository.logActivity()` |
| Filling in distance, time and speed from each other | `MainActivity.readForm()` |
| Keeping content clear of the system bars (Android 15+) | `Insets.kt` |
| Sending to a webhook, with a queue that retries in the background | `HomeAssistantSync`, `HomeAssistantSettings` |
| Taking commands from another app, protected by a key | `LogPresetReceiver` |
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

### Sessions into Home Assistant

1. In Home Assistant, create an automation with a **Webhook** trigger (POST, local only is fine). Pick a long random webhook ID and keep it private.
2. In the app, under **Home Assistant**, enter Home Assistant's address (for example `http://192.168.1.10:8123`), the webhook ID and a name for this phone, then tap **Save**.

After each save, the app posts the session as JSON to `<address>/api/webhook/<webhook ID>`:

```json
{
  "event": "session", "phone_id": "abcdefgh", "phone_name": "My phone", "source": "app",
  "type": "treadmill_run", "type_label": "Treadmill run",
  "start": "2026-12-06T18:00+08:00", "end": "2026-12-06T18:30+08:00",
  "distance_km": 3.2, "duration_min": 30, "avg_speed_kmh": 6.4, "calories": 250,
  "interval_count": 2, "intervals": [{"minutes": 10, "speed_kmh": 6.0}, {"minutes": 20, "speed_kmh": 6.6}]
}
```

`source` is `home_assistant` when Home Assistant asked for the session (see below). Problems are sent as `{"event": "error", "phone_id": ..., "phone_name": ..., "message": ...}`.

If Home Assistant can't be reached, for example at the gym, sessions wait on the phone and are sent once it can: the app tries again in the background, and whenever you open it.

**Several phones:** every phone sends its own random `phone_id` and its name, so the automation can keep each phone apart. One automation, publishing MQTT discovery per `phone_id`, gives each phone its own device ("Activity Logger <phone name>") with last-session sensors.

### Logging a preset from Home Assistant

The Home Assistant app on the phone passes the command on to Activity Logger. You choose the phone by choosing its notify action, so a command only ever reaches that one phone. Each phone has its own key, shown in the app under **Home Assistant**. Presets are numbered #1, #2… as listed in the app.

```yaml
action: notify.mobile_app_my_phone
data:
  message: command_broadcast_intent
  data:
    intent_package_name: com.wspai.activitylogger
    intent_action: com.wspai.activitylogger.LOG_PRESET
    intent_extras: "key:<this phone's key>:String,preset:1"
```

The session ends when the command arrives, and is sent back to Home Assistant like any other. A wrong key is ignored. A missing preset or missing Health Connect access is reported back as an `error` event.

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

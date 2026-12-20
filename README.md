# Hand Gesture Control (Android)

Control your phone with hand gestures seen by the FRONT camera.
Made for Redmi Note 13 Pro+ (HyperOS / Android 14). Works on Android 8.0+.

## Get the APK

### Option A - Android Studio
1. Install Android Studio, choose File > Open, select this folder.
2. Wait for Gradle sync (needs internet the first time).
3. Build > Build Bundle(s) / APK(s) > Build APK(s).
4. APK is at `app/build/outputs/apk/debug/app-debug.apk`. Copy it to the phone and install.

### Option B - no installation (GitHub)
1. Create a new GitHub repository and upload all files of this folder (keep the `.github` folder).
2. Open the Actions tab > "Build APK" > Run workflow.
3. When it finishes, download the `hand-gesture-control-apk` artifact, unzip, install `app-debug.apk`.

## First-time setup on the phone
1. Install the APK (allow "Install unknown apps" for your file manager if asked).
2. Open the app, tap **1. Allow camera and notifications**.
3. Tap **2. Turn on accessibility service**, open "Hand Gesture Control" and switch it on.
   - If the switch is greyed out: Settings > Apps > Manage apps > Hand Gesture Control >
     three dots (top right) > **Allow restricted settings**, then try again.
4. Tap **3. START gesture control**. The first start downloads a small (~8 MB) hand model, so be online once.
5. Xiaomi / HyperOS settings so it keeps running:
   - Settings > Apps > Manage apps > Hand Gesture Control > Battery saver > **No restrictions**
   - Same page > **Autostart** ON
   - Same page > Other permissions > **Display pop-up windows while running in the background** ON
   - Open Recent apps and **lock** the app (long-press its card > lock icon).

## Gestures (hold hand upright, 30-50 cm from the front camera, good light)
| Gesture | Action |
|---|---|
| Open palm, swipe left / right / up / down | Swipes the screen (photos, pages, reels, scroll) |
| "L" shape (thumb + index out), spread / close | Zoom in / zoom out |
| 3 fingers up (index, middle, ring), move hand | Drag a zoomed picture |
| Point (index only), hold 1 s | Back |
| Fist, hold 1.2 s | Home |
| Peace sign, hold 1 s | Recent apps |
| Rock sign (index + pinky), hold 2 s | Lock screen |

The notification shows the pose the camera sees (palm, fist, zoom ...). If a gesture does not fire,
check that label first.

## Tuning
Edit `Cfg` in `app/src/main/java/com/handgesture/control/GestureEngine.kt`
(swipe distance, hold times, zoom step, pan step) and `PAN_GAIN` in `GestureAccessibilityService.kt`.

## Notes
- The camera is only used while gesture control is running (a notification is shown). Press Stop to end it.
- The accessibility service only performs swipes and buttons; it does not read your screen.
- Pose logic is the same as the Windows script `hand_gestures.py`.
- Optional: put `hand_landmarker.task` into `app/src/main/assets/`
  to bundle the model and skip the first-run download.

# Tarang Gesture Control (Android 9+)

Control your phone with one-hand gestures in front of the camera.

| Gesture | Action |
| --- | --- |
| 1 finger (index) | scroll |
| 2 fingers | brightness |
| 3 fingers | volume |
| open hand (5 fingers) | play / pause |
| pinch thumb+index, hold ~1s | lock screen |
| thumbs up | screenshot (Android 11+) |

**Scroll / brightness / volume work like a joystick.** When the pose is
recognised, the current fingertip height becomes the neutral point. Raise the
hand above it to go up, lower it to go down, hold it still to stop. Moving the
hand back to neutral does not reverse the action.

**Lock is deliberate.** Pinch your thumb and index tips together while keeping
your other fingers open (an "OK" sign) and hold it for about a second. Keeping
the other fingers open is what stops a half-closed hand from locking the screen,
and there is a few-second cooldown so it cannot re-lock immediately.

## App icon
`data/logo.png` is the app icon. The committed file is a plain placeholder.
Replace it with the real Tarang logo as a **square** PNG (e.g. 512x512), keeping
the name `data/logo.png`, then rebuild.

## Build the APK
1. Create a GitHub repository and upload everything in this folder, including `.github`.
2. Open **Actions > Build APK** and wait for it to finish.
3. Download **Tarang-android-apk**, unzip it and install the APK.

## First start
Tap **Start tracking** repeatedly, allowing each request in turn:
1. Camera (and notifications).
2. Modify system settings (for brightness).
3. Accessibility: in the list that opens, enable **Tarang** (this powers scroll,
   screenshot and lock).

Then tap Start tracking once more and the status shows "Tracking is on".

## Notes
- Scroll, screenshot and lock use the Accessibility service, so it must stay enabled.
- Pinch locks the screen. Unlock with your phone's own PIN or password.
- Set battery use to Unrestricted, or some phones will stop tracking.
- Tracking does not restart after a reboot.
- The camera runs constantly, so battery drain is high.

## iOS
There is no iOS version, and one is not possible for this kind of app. Apple's
sandbox does not let a third-party app run the camera in the background or
control system volume, brightness, screen lock, screenshots, or other apps.
The GitHub build produces an Android APK only.

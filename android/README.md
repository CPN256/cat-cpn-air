# CAT CPN AIR — Native Android prototype

This Android Studio project is the native companion to the existing browser demo.

## Current milestone: native hand tracking + floating cursor
- Explicit Start / Stop controls.
- Camera and notification permissions requested while the app is visible.
- Explicit Android "Display over other apps" permission for the floating cursor.
- A camera foreground service with an ongoing notification and STOP action.
- MediaPipe Hand Landmarker tracks one hand locally.
- The floating green cursor follows the index fingertip.
- Pinching thumb and index finger produces a visible selection pulse.
- Camera frames are processed on-device; they are not recorded or uploaded.

## Not implemented yet
The pinch is currently a visual gesture signal only. It does not tap screen controls or launch other apps yet. Cross-app interaction needs a separately enabled Android Accessibility Service and carefully scoped actions. That will be a later milestone with clear user controls.

## Build
Open the `android/` directory in Android Studio, allow Gradle sync, then run the `app` configuration on the Galaxy A07. The Gradle build downloads the official MediaPipe Hand Landmarker model into the build directory; it is not committed as a binary asset.

A GitHub Actions workflow also attempts a debug APK build on changes to `android/`.

## Android requirements
- Android 8.0+ (minSdk 26).
- Camera permission.
- Notification permission on Android 13+.
- "Display over other apps" permission for the cursor.
- On Android 14+, the camera foreground service must be started while CAT CPN AIR is visible, after camera permission is granted.

The service is intentionally visible and user-stoppable. Android's camera-use indicator remains active while the camera is running. The camera closes when Stop is pressed or the service is stopped.

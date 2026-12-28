# CAT CPN AIR — Native Android prototype

This Android Studio project is the native companion to the existing browser demo.

## Current milestone
- Explicit Start / Stop controls.
- Camera permission requested while the app is visible.
- A camera foreground service is started only after the user taps Start.
- A persistent notification includes a Stop action.
- The service opens the front camera and keeps it active while the user switches apps.

## Not implemented yet
Hand landmark inference, gesture cursor, floating overlay, and cross-app actions are later milestones. This starter does **not** claim to control other apps yet.

## Build
Open the `android/` directory in Android Studio, allow Gradle sync, then run the `app` configuration on the Galaxy A07.

Android 14+ requires the camera foreground-service permissions and the service must be started while the app is visible. The user must grant camera permission first. Android displays its camera-use indicator while the camera is active.

The service is intentionally visible and user-stoppable. It closes the camera on Stop. It does not record or upload camera frames.

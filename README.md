# CAT CPN AIR — Prototype 0.1

A browser-based proof of concept for camera hand tracking on Android, including Samsung Galaxy A07.

## Run
- Serve this folder from an HTTPS website (or localhost). Camera access normally requires a secure context.
- Open the page in Chrome on the Galaxy A07.
- Tap **ACTIVATE CAMERA** and grant camera permission.
- Keep the page open and in the foreground for tracking. Android may suspend camera use when the tab is backgrounded or the screen locks.
- Keep an internet connection for the MediaPipe library and hand-landmarker model on first load.

## Gestures in this prototype
- Point with index finger: moves the on-screen cursor.
- Bring thumb and index fingertip close: pinch/select.
- Move hand quickly sideways: shows a swipe-left/right status.

## Privacy and limitations
- Camera frames are processed in the browser using MediaPipe; this prototype does not record or upload video.
- It cannot create a real hologram in empty air. The visual dashboard is a floating-style screen UI.
- Browser prototype buttons only select demo panels. They do not launch or control other Android apps.
- Continuous camera use is limited to the open foreground page. A native Android app would be needed for deeper phone integration, with Android permissions and visible user controls.

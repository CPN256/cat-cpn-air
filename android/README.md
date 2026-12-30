# CAT CPN AIR — Native Android prototype

CAT CPN AIR is a user-controlled Android prototype for hand-gesture navigation and voice commands. The Galaxy A07 is the initial test device.

## Implemented features

- Camera-based hand tracking with a floating cursor.
- Optional air-navigation gestures: held open palm for Home, held fist for Back, and three raised fingers for Recent Apps.
- Optional gesture scrolling and pinch selection.
- CAT voice assistant with UK English text-to-speech and Android speech recognition.
- Voice commands for Home, Back, Recent Apps, notifications, Quick Settings, scrolling, focused-field typing, opening installed apps, and web search.
- Media commands: play, pause, next/previous track, and media volume up/down.
- Flashlight on/off/toggle and battery percentage/charging status.
- Alarm preparation: CAT opens the Android Clock app with the requested time; the user reviews and saves it.
- WhatsApp message preparation and phone dialer opening; the user chooses the recipient and confirms sending or calling.
- Persistent foreground notifications and explicit Stop controls.

## Important permissions and controls

- Camera permission is needed for hand tracking and flashlight access.
- Microphone permission is needed for voice commands.
- Display-over-other-apps permission is used for the floating cursor.
- Android Accessibility must be explicitly enabled by the user for cross-app navigation, scrolling, and typing.
- Start camera tracking and CAT listening from the app while it is visible. Android may restrict background starts.
- The camera and microphone have visible Android indicators while in use. Stop either service from CAT or its notification.
- Air-navigation gestures are opt-in and should be disabled when not needed to avoid accidental actions.

## Safety and platform limitations

CAT does not silently send WhatsApp messages or place calls. It opens the relevant app or dialer for user review and confirmation. Alarm requests open Clock for confirmation rather than silently creating an alarm. Android does not allow this app to power off the phone directly. Voice recognition availability and offline operation depend on the speech-recognition provider and device settings. Some media commands depend on the active media app.

Camera frames and hand landmarks are processed locally by this app and are not recorded or uploaded by the hand-tracking service. Speech recognition is provided by Android's configured recognition service; this app does not save audio or transcripts.

## Build

Open `android/` in Android Studio and run the `app` configuration on a supported Android device. GitHub Actions builds a debug APK when files under `android/` change. The debug APK is published as the workflow artifact `cat-cpn-air-debug-apk` for 14 days.

## Requirements

- Android 8.0+ (minSdk 26).
- A compatible front camera for hand tracking.
- Camera, microphone, notification, and overlay permissions as applicable.
- Android Accessibility service enabled only if the user wants cross-app controls.

## CAT voice troubleshooting

- Grant the microphone permission and tap **START CAT LISTENING** while CAT CPN AIR is open.
- Wait until the persistent **CAT is listening** notification appears before locking the phone.
- Make sure the phone's media volume is audible and an English text-to-speech voice is installed in Android's Text-to-speech settings.
- CAT first tries English (UK), then English (US) if the UK voice is unavailable.
- Voice replies are queued while the speech engine starts. CAT pauses speech recognition while speaking to reduce it hearing its own voice.
- Speech recognition may use the phone's installed recognition provider; offline recognition is not guaranteed.
- Use the notification's **STOP LISTENING** action to stop the microphone service.

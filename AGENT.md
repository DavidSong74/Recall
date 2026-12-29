# Working on Recall

Recall is a native Android app written in Java. Open the repository root in Android Studio. The app ID is `io.recall.voice`. Read [README.md](README.md) for the user flow and source map.

## Development

- Use the Gradle wrapper with JDK 17 or 21 and Android SDK 36. Keep Android 8 (API 26) compatibility.
- Build with `./gradlew assembleDebug assembleDebugAndroidTest`. On this Mac, add `--offline` to use cached dependencies. The debug APK is in `build/outputs/apk/debug/`.
- Keep machine-specific SDK paths, signing keys, build output and IDE state out of Git.
- Preview.command targets Recall_Dev on emulator-5582. Stop preview before running instrumentation so an automatic reinstall cannot interrupt the test.

## Behaviour to preserve

- Keep both sides editable after dictation. Check both “Question … Answer …” and “Front … Back …” as well as a missing separator.
- Keep stored cards readable across updates. Reviews.Card stores a JSON array of front, back, next due time in milliseconds and interval in days. The preference key is the card ID. Migrate existing data if changing the format.
- Show the earliest due question first. After grading, reset to the question side of the next due card. Close when no more cards are due. Never advance into future cards or dismiss the Android keyguard.
- Keep all four ratings on the centre card and the notification fallback available when overlay permission is off. Preview must leave real review intervals unchanged.
- Use a disposable emulator for tests. Never clear a personal deck to satisfy a test precondition.

## Tests

The instrumentation sources are in [src/androidTest](src/androidTest/java/io/recall/voice). Smoke exercises a simulated speech result, a real alarm and notification grading. LockSmoke expects a locked emulator and a manual Hard rating. QueueSmoke exercises four ratings, automatic advancement and exclusion of a future card.

To run QueueSmoke, use an empty disposable emulator with notifications and display-over-other-apps access granted to Recall. Build and install both APKs, lock the emulator with the display awake, then start instrumentation. Replace SERIAL with the emulator ID from adb devices.

    ./gradlew -Prunner=io.recall.voice.QueueSmoke assembleDebug assembleDebugAndroidTest
    adb -s SERIAL install -r -g build/outputs/apk/debug/Recall-debug.apk
    adb -s SERIAL install -r build/outputs/apk/androidTest/debug/Recall-debug-androidTest.apk
    adb -s SERIAL shell am instrument -w io.recall.voice.test/io.recall.voice.QueueSmoke

Use the same runner name at build and launch time. Check the instrumentation result for PASS. Verify real speech recognition and device-specific lock-screen behaviour separately on hardware.

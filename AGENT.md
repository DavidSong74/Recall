# Working on Recall

Recall is a native Android app written in Java. Open the repository root in Android Studio. The app ID is `io.recall.voice`. Read [README.md](README.md) for the user flow and source map.

## Development

- Use the Gradle wrapper with JDK 17 or 21 and Android SDK 36. Keep Android 8 (API 26) compatibility.
- Build with `./gradlew assembleDebug assembleDebugAndroidTest`. On this Mac, add `--offline` to use cached dependencies. The debug APK is in `build/outputs/apk/debug/`.
- Keep machine-specific SDK paths, signing keys, build output and IDE state out of Git.
- Preview.command targets Recall_Dev on emulator-5582. Stop preview before running instrumentation so an automatic reinstall cannot interrupt the test.

## Behaviour to preserve

- Keep both sides editable after dictation. Check both “Question … Answer …” and “Front … Back …” as well as a missing separator. Keep signs and decimals such as -5 and .5.
- Keep stored cards readable across updates. Card stores a JSON array of front, back, next due time in milliseconds, interval in days, folder name and archived. Cards saved before 1.3 have only the first four. The preference key is the card ID. Migrate existing data if changing the format. Skip unreadable entries without deleting them.
- Show the earliest due question first. After grading, reset to the question side of the next due card. Close when no more cards are due. Never advance into future cards or dismiss the Android keyguard.
- Keep all four ratings on the card and the notification fallback available when overlay permission is off. The test card must leave the deck unchanged.
- Archived cards must never be scheduled, notified or graded. Archiving, restoring and moving must not change the due time or interval.
- Undo restores the due time and interval from before the rating, unless the card has been reviewed again since.
- LockCard must stay open when it is stopped with the display off. A card that comes due while the phone sleeps is stopped immediately, and staying open is what shows it on the next wake.
- Watcher must be a foreground service, started by an exact alarm. Android freezes background apps, so a plain screen-on receiver misses cards that came due while the phone was in use. It runs only while a card is due, or for a minute during a lock-screen test.
- Keep the rating and Show answer buttons on screen for any text length. Only the text scrolls. Check 500 characters on both sides, an unbroken word, many short lines, landscape and font scale 2.0.
- Never turn the display on. Unlocking must return to whatever the user was doing, not open Recall.
- Use a disposable emulator for tests. Never clear a personal deck to satisfy a test precondition.

## Tests

- `./gradlew testDebugUnitTest` covers dictation parsing and intervals.
- `./gradlew lintDebug` should report no errors. It needs the network on first use.
- [Smoke](src/androidTest/java/io/recall/voice/Smoke.java) covers the whole app in about two minutes. It locks and wakes the device itself. Use an empty disposable emulator with the PIN 1234, and replace SERIAL with its ID from adb devices.

      ./gradlew assembleDebug assembleDebugAndroidTest
      adb -s SERIAL shell locksettings set-pin 1234
      adb -s SERIAL install -r -g build/outputs/apk/debug/Recall-debug.apk
      adb -s SERIAL install -r build/outputs/apk/androidTest/debug/Recall-debug-androidTest.apk
      adb -s SERIAL shell appops set io.recall.voice SYSTEM_ALERT_WINDOW allow
      adb -s SERIAL shell am instrument -w io.recall.voice.test/io.recall.voice.Smoke

Check the result for PASS. Verify real speech recognition and Xiaomi lock-screen behaviour separately on hardware.

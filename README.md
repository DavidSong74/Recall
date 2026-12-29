# Recall for Android

Recall 1.1 is a native Java app for Android 8 and newer. Dictate both sides of a flashcard in one go, then review due cards on the lock screen. No account is needed.

## Run the project

Open this folder in Android Studio, select an emulator or paired Android phone, and click **Run**. This is a single-module Gradle project. The Android sources live directly under [src/main](src/main).

On this Mac, double-click [Preview.command](Preview.command) to start the Recall_Dev emulator and rebuild when you save files in src/main. The script uses Python 3, Android Studio’s bundled JDK and cached Gradle dependencies. It targets emulator port 5582. Each rebuild restarts the app and discards unsaved drafts. Press Control+C in its Terminal window to stop watching.

## Make your first card

1. Tap **Dictate card**. Speak continuously in English, for example “Question, which planet has the shortest day? Answer, Jupiter.” You can also use “Front … Back …”. The first divider word splits the transcript, so avoid using “answer” within the question. Use the editable fields to correct mistakes before saving.
2. Save, enable review notifications and allow Android to show their content on the lock screen. Anyone near your phone may see the card or grade it. Keep sensitive information out of your deck.
3. Lock the phone. The first review is scheduled one minute after saving. Expand the notification to see **Reveal** and **Later**. Try **Reveal**, then rate yourself. If the phone hides the buttons, expand the notification shade or use **Review** inside Recall.
4. Review notifications are silent. Android can delay the alarm for battery saving, suppress content, or require an unlock. They do not wake the display. Check notification settings and reopen Recall if you force-stop it.

## Centre card

Tap Set up centre card, then Turn on. Allow Recall to display over other apps in Android settings. Keep review notifications enabled. Tap the large card to flip either way. Choose Again, Hard, Good or Easy to schedule a review. The next due question appears immediately after a rating. When the queue is empty, the card closes. The × closes the current view without grading. Remind me in 1 hour postpones this card. Preview uses an example without saving ratings.

The app requests a locked activity when a review becomes due while locked, and checks screen wake while the due-card receiver is alive. Android can restrict background starts or stop the process. If the card does not appear immediately, the regular notification is available. Anyone with access to the lock screen can view both sides and change ratings. Disable centre cards in Recall to revert to notifications only.

## Review rules

One due card appears at a time, earliest first. Grading brings up the next due card. Later or swiping away the notification postpones the question by an hour. Recall rechecks unanswered cards every 15 minutes in centre-card mode or daily in notification-only mode. Android may delay these checks. A card can also be reviewed early in the app.

| Rating | First interval | Subsequent interval |
| --- | --- | --- |
| Again | 10 minutes | resets to 10 minutes |
| Hard (app or centre card) | 1 day | previous days × 1.2 |
| Good | 2 days | previous days × 2.5 |
| Easy | 4 days | previous days × 4 |

Intervals are rounded to days and capped at 365 days. The scheduler uses a simple interval multiplier. Reviews use elapsed 24-hour days from grading.

## Data and scope

Recall stores cards and intervals locally in app preferences. Uninstalling or clearing storage erases them. No sync or export. The installed speech recognition service handles audio and may require internet or send speech to its provider. Recall itself does not store recordings. Intended for small decks with short prompts. Each side is limited to 500 characters and long notifications may be truncated.

## Build and test

Open the project in Android Studio with SDK 36 and JDK 17 or 21. Build with `./gradlew assembleDebug assembleDebugAndroidTest`. The debug APK is in build/outputs/apk/debug. Use an empty disposable emulator for Smoke, which creates a test card and expects notification permission. Install both generated APKs, granting notification permission to Recall, then run

    adb shell am instrument -w io.recall.voice.test/io.recall.voice.Smoke

The test injects a speech result, saves a card, waits for a real alarm, invokes notification actions and checks the new due time. It does not test speech recognition accuracy.


## Code map

| File | Responsibility |
| --- | --- |
| [Main.java](src/main/java/io/recall/voice/Main.java) | Dictation, editing, saved cards, manual reviews and settings |
| [Logic.java](src/main/java/io/recall/voice/Logic.java) | Spoken delimiters and interval calculations |
| [Reviews.java](src/main/java/io/recall/voice/Reviews.java) | Card storage, notification actions and alarms |
| [LockCard.java](src/main/java/io/recall/voice/LockCard.java) | Locked activity, flip animation, ratings and automatic advancement |
| [AGENT.md](AGENT.md) | Development conventions and test scenarios |

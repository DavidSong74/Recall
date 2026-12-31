# Recall for Android

Recall 1.5 is a native Java app for Android 8 and newer. Dictate both sides of a flashcard in one go, then review due cards on the lock screen. No account is needed.

## Run the project

Open this folder in Android Studio, select an emulator or paired phone, and click **Run**. This is a single-module Gradle project.

On this Mac, double-click [Preview.command](Preview.command) to start the Recall_Dev emulator and rebuild when you save files in src/main. It targets emulator port 5582. Press Control+C in its Terminal window to stop.

## Use it

1. Tap **Dictate card** and say, for example, “Question, which planet has the shortest day? Answer, Jupiter.” “Front … Back …” also works. The first divider word splits the transcript, so avoid saying “answer” within the question. Correct either side, then save. **Type instead** skips dictation, and **Save and add another** goes straight on to the next card.
2. Tap **Finish lock-screen setup** and allow each item. Anyone holding your phone can read and rate these cards, so keep sensitive information out of your deck.
3. Tap **Test on lock screen**, then turn the screen off and on again. Your newest card should be there straight away. Test ratings are not saved, and rating it moves on to any cards that are due. Setup then tells you whether the card really appeared.

The first review is due ten minutes after saving, so that you have to remember it. Tap a saved card to edit, archive or delete it. Editing keeps its review date.

## Organise your deck

- **Folders** are optional, and a card belongs to at most one. Choose or create one while making a card. New cards start in the folder you are viewing, or the last one you used. A folder disappears when its last card leaves.
- **Press and hold** a card on the home screen, tap any others, then choose **Move**, **Archive** or **Delete**. To handle a whole folder, open it and use **Select all**.
- **Archive** cards you have finished with. They keep their progress but never come up for review. Find them under **Archived**, where you can restore them. A card whose review date has passed is due again straight away.

Reviews mix cards from every folder.

## Lock-screen card

When a review comes due while the phone is locked, Recall opens a card above the lock screen without turning on the display. The card waits there until you next wake the phone. Tap it to flip, then choose Again, Hard, Good or Easy. The next due question follows, and the card closes when none remain. The phone stays locked. After each rating, **Undo** is available for a few seconds and returns to the answer. On **All caught up**, tap **Visit Recall** to open the app and unlock as usual if prompted. Otherwise the card closes automatically. The card shows how many are left, and long text scrolls above the buttons.

- **Not now** hides all cards for about 15 minutes without rating them. The notification remains.
- **Remind me in 1 hour** postpones only that question. The next due card follows.
- If a card comes due while you are using the phone, only the notification appears. The card follows when you next lock and wake it.

The silent notification works without the large card. Expand it for **Reveal** and **Later**, then Again, Good or Easy. Android allows three buttons, so Hard is only on the card. Tapping it opens the review. Swiping it away postpones the question by an hour.

## Xiaomi, Redmi and POCO

HyperOS and MIUI have extra permissions that block lock-screen cards. Recall detects these phones and lists the steps under **Lock screen**. Names vary between versions.

| Setting | Choose |
| --- | --- |
| App info → Other permissions | Allow **Show on Lock screen** and **Open new windows while running in the background** |
| Settings → Apps → Background autostart | Turn on for Recall |
| App info → Battery saver | **No restrictions** |
| Settings → Notifications & status bar → Lock screen | Show notification and content |

“Looks on” is a guess from undocumented system values. The lock-screen test is the real check. If a card still fails to appear, connect the phone and run `adb logcat -s Recall` to see why. Force-stopping Recall cancels reviews until you reopen it.

## Review rules

Recall uses [FSRS-6](https://github.com/open-spaced-repetition/fsrs4anki/wiki/The-Algorithm) with the default weights, a 90% target retention and a maximum interval of 365 days. This target is an estimate. Each card has its own stability and difficulty, updated using the rating and time since the previous review. Intervals are deterministic, with no random adjustment.

The four buttons preview the intervals that will be saved when tapped. For a new card, Again means 10 minutes, Hard 1 day, Good 2 days and Easy 8 days. Again always starts a 10-minute relearning step while keeping the updated memory estimate. Android may delay a reminder to save battery.

Open a saved card and tap **Review history** for its ratings, newest first, with the time and resulting interval. This includes ratings from notifications. Undo restores the prior schedule and memory state and removes the mistaken rating. Reminders and test ratings do not count.

Upgrading keeps existing due dates. For older cards without history, the first real rating uses the stored interval as estimated stability and a starting difficulty of 5 out of 10. A zero interval starts as a new card. History begins with the first rating in 1.5 and travels with the card in exports.

## Data

Cards stay on the phone in app preferences. Uninstalling or clearing storage erases them, so use **Export** to keep a copy. **Import** adds cards that are missing and never overwrites existing ones. Each side holds up to 500 characters. The installed speech service handles audio and may send it to its provider. Recall does not store recordings.

## Font

The lock-screen clock, date and buttons follow the device’s default font. The clock uses the device’s locale and 12/24-hour preference. Custom lock-screen clock themes can differ. Card text and the rest of the app use Manrope. The app bundles [Manrope](https://github.com/googlefonts/manrope) under the [SIL Open Font License](src/main/assets/Manrope-OFL.txt).

## Code map

All sources are in [src/main/java/io/recall/voice](src/main/java/io/recall/voice).

| File | Responsibility |
| --- | --- |
| Main | What is due, the deck, export and import |
| Editor | Dictation, typing, editing and deleting |
| Review | One card at a time: flip, rate, next |
| LockCard | The same review above the lock screen |
| Setup, Xiaomi | Permissions and the lock-screen test |
| Reviews | Alarms, notification, launching and grading |
| Watcher | Notices the phone being locked or woken, only while a card is due |
| Card, Backup, Logic, Fsrs | Storage, JSON files, spoken dividers and scheduling |
| Screen, Fit | Shared colours and view helpers, and the page that keeps buttons on screen |

[AGENT.md](AGENT.md) covers building, testing and behaviour to preserve.

# Recall for Android

Recall 1.7 is a native Java app for Android 8 and newer. Dictate both sides of a flashcard in one go, then review due cards on the lock screen. No account is needed.

## Run the project

Open this folder in Android Studio, select an emulator or paired phone, and click **Run**. This is a single-module Gradle project.

On this Mac, double-click [Preview.command](Preview.command) to start the Recall_Dev emulator and rebuild when you save files in src/main. It targets emulator port 5582. Press Control+C in its Terminal window to stop.

## Use it

1. Tap **Dictate card** and say, for example, “Question, which planet has the shortest day? Answer, Jupiter.” “Front … Back …” also works. The first divider word splits the transcript, so avoid saying “answer” within the question. Correct either side, then save. **Type** skips dictation, and **Save and add another** goes straight on to the next card.
2. Tap **Try now** after saving your first card. Reveal the answer and try a rating. This practice round leaves the schedule and history untouched.
3. Choose **Set up reminders** or open **Lock screen**. **Private reminders** shows only a count and opens a normal review after unlock. **In-app only** schedules no reminders. **Notifications only** allows anyone holding the phone to reveal and rate cards. **Cards on wake** also opens a large card above the lock screen.
4. For cards on wake, follow the permission prompts. If Android shows an app list, choose Recall, allow display over other apps and return. Tap **Test on lock screen**, turn the display off, then wake without unlocking within a minute. Avoid fingerprint or face unlock. The test uses your last created card if active, otherwise a sample. Its rating is discarded. Any due cards that follow are real reviews.

By default, the first review is due ten minutes after saving. Tap a saved card to edit, archive or delete it. Editing keeps its review date.

## Atlas navigation

- **Cards** shows your questions and answers in due order. Search both sides in the current deck. Tap the search heading to clear it. The illustrated banner shrinks as you scroll and expands when you return to the top. On short screens the compact banner scrolls away with the filters. When reviews are ready, tap the banner to review across all folders.
- **Folders** groups cards by subject. Tap a cover to open it, or use its menu to rename, move, archive or remove. Removing a folder leaves its cards unfiled and preserves their schedules and archive status.
- **Lock screen** has a sample you can flip, the real lock-screen test, a choice of system or Atlas typography for the clock and controls, and permission status.
- **Settings** includes export, import, first review delay, FSRS retention and maximum interval. Changing the delay affects new cards. Retention and interval changes apply on subsequent ratings without changing existing due dates.

## Organise your deck

- **Folders** are optional, and a card belongs to at most one. Choose or create one while making a card. New cards start in the folder you are viewing, or the last one you used. Folders created from the Folders tab or explicitly renamed remain available when empty. Other folders disappear when their last active card leaves.
- **Press and hold** a card on the home screen, tap any others, then choose **Move**, **Archive** or **Delete**. To handle a whole folder, open it and use **Select all**.
- **Archive** cards you have finished with. They keep their progress but never come up for review. Find them under **Archived**, where you can restore them. A card whose review date has passed is due again straight away.

Reviews mix cards from every folder.

## Lock-screen card

With **Cards on wake** enabled, when a review comes due while the phone is locked, Recall opens a card above the lock screen without turning on the display. The card waits there until you next wake the phone. Tap it to flip, then choose Again, Hard, Good or Easy. The next due question follows, and the card closes when none remain. The phone stays locked. After each rating, **Undo** is available for a few seconds and returns to the answer. On **All caught up**, tap **Visit Recall** to open the app and unlock as usual if prompted. Otherwise the card closes automatically. The card shows how many are left, and long text scrolls above the buttons.

- **Not now** hides all cards for about 15 minutes without rating them. The notification remains.
- **Remind me in 1 hour** postpones only that question. The next due card follows.
- If a card comes due while you are using the phone, only the notification appears. The card follows when you next lock and wake it.

In either public mode, the silent notification works without the large card. Expand it for **Reveal** and **Later**, then Again, Good or Easy. Android allows three buttons, so Hard is only on the card. Tapping it opens the review. Swiping it away postpones the question by an hour.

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

Recall uses [FSRS-6](https://github.com/open-spaced-repetition/fsrs4anki/wiki/The-Algorithm) with the default weights. The initial settings are 90% target retention and a maximum interval of 365 days. This target is an estimate. Each card has its own stability and difficulty, updated using the rating and time since the previous review. Intervals are deterministic, with no random adjustment.

The four buttons preview the intervals that will be saved when tapped. With default settings on a new card, Again means 10 minutes, Hard 1 day, Good 2 days and Easy 8 days. Again always starts a 10-minute relearning step while keeping the updated memory estimate. Android may delay a reminder to save battery.

Open a saved card and tap **Review history** for its ratings, newest first, with the time and resulting interval. This includes ratings from notifications. Undo restores the prior schedule and memory state and removes the mistaken rating. Reminders and test ratings do not count.

Upgrading keeps existing due dates. For older cards without history, the first real rating uses the stored interval as estimated stability and a starting difficulty of 5 out of 10. A zero interval starts as a new card. History begins with the first rating in 1.5 and travels with the card in exports.

## Data

Settings shows your last successful export. Recall suggests a backup at 20 cards. Keep the JSON file private. Exports contain the cards, their attached folder names, schedules and review history. Empty folders and local settings are not included. Cards stay on the phone in app preferences. Uninstalling or clearing storage erases them, so use **Export** to keep a copy. **Import** adds cards that are missing and never overwrites existing ones. Import reads the entire document before merging and reports added, duplicate and invalid entries. Both operations stream JSON without the previous 5 MB import cutoff. Each side holds up to 500 characters. The installed speech service handles audio and may send it to its provider. Recall does not store recordings.

## Font

The lock-screen clock, date and buttons follow the device’s default font. The clock uses the device’s locale and 12/24-hour preference. Custom lock-screen clock themes can differ. Atlas uses [Plus Jakarta Sans](src/main/assets/plus-jakarta-sans-OFL.txt) for headings, [Inter](src/main/assets/inter-OFL.txt) for body text and [Lucide icons](src/main/assets/Lucide-LICENSE.txt). Review text retains Manrope. The app bundles [Manrope](https://github.com/googlefonts/manrope) under the [SIL Open Font License](src/main/assets/Manrope-OFL.txt).

## Code map

All sources are in [src/main/java/io/recall/voice](src/main/java/io/recall/voice).

| File | Responsibility |
| --- | --- |
| Main, Atlas, Banner | Navigation, deck, illustrated covers, search, folders, settings, export and import |
| Editor | Dictation, typing, editing and deleting |
| Review | One card at a time: flip, rate, next |
| LockCard | The same review above the lock screen |
| Setup, Xiaomi | Permissions and the lock-screen test |
| Reviews | Alarms, notification, launching and grading |
| Watcher | Notices the phone being locked or woken, only while a card is due |
| Card, Backup, Logic, Fsrs | Storage, JSON files, spoken dividers and scheduling |
| Screen, Fit | Shared colours and view helpers, and the page that keeps buttons on screen |

[AGENT.md](AGENT.md) covers building, testing and behaviour to preserve.

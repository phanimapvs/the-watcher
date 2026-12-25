# The Watcher 0.10.0: check of the whole app, and what 0.10.1 fixes

**What this repo does:** The Watcher is an Android app that keeps track of the films and series you watch. It looks titles up at TMDB, and keeps your history, scores, notes and pictures on the phone. It can save and import copies, remind you of plans, and answer questions with your own AI key if you add one.

**Assumed load:** one person on one phone, with up to about 3,000 titles and 20,000 viewings.

"Seen" means I made the problem happen in 0.10.0. "Read" means I found it in the code and did not make it happen.

## Must fix (all fixed in 0.10.1)

1. **A damaged copy could lock you out of the app** (`data/Backup.kt`, `data/Rules.kt`). Seen.
   - **What this is:** Importing reads a file and adds what's in it to your library.
   - **Problem:** A plan on a day that doesn't exist was accepted. The app then crashed when setting reminders, again at every start. Only clearing all your data would have helped.
   - **Fix:** Impossible days, times and lengths, texts too long for Android's database, and broken universe names are left out. The rest of the file still comes in.
   - **If we skip it:** One bad file can cost you the whole library.

2. **An import that failed halfway crashed the app** (`ui/BackupScreen.kt`). Read.
   - **What this is:** The last step writes everything into the library at once.
   - **Problem:** With a full phone, that step failed and nothing caught it.
   - **Fix:** The app now says that nothing was added, and to check for room.
   - **If we skip it:** The app closes and you don't know whether the import worked.

3. **Choosing a very big file by mistake** (`ui/BackupScreen.kt`). Read; the fixed app was tried with a 300 MB file.
   - **What this is:** The file picker shows every file, also videos.
   - **Problem:** The app read up to 100 MB into memory before it said no. Many phones don't give an app that much.
   - **Fix:** It stops at 30 MB. A copy with 3,047 titles and 20,134 viewings is 5 MB. Pictures have their own limit of 2 GB.
   - **If we skip it:** The app can close when you tap the wrong file.

4. **A strange answer from TMDB crashed a series page** (`data/Tmdb.kt`). Seen in a test.
   - **What this is:** Seasons are loaded from TMDB.
   - **Problem:** A season with a missing number wasn't treated as a problem, but as a crash. This could also happen at the start of the app.
   - **Fix:** You now see the usual "try again" message.
   - **If we skip it:** One bad entry at TMDB can close the app.

5. **Unmarking a very long series on Android 8 to 11** (`data/Library.kt`). Read.
   - **What this is:** Undo and "not watched" remove many viewings together.
   - **Problem:** Older Android can't name more than 999 rows in one go. One Piece has more episodes than that.
   - **Fix:** They are removed in parts of 900, all or nothing.
   - **If we skip it:** The app closes on those phones.

6. **Your AI key could go to a different address** (`ui/AskScreen.kt`, `data/Ai.kt`). Read; the message was tried in the real app.
   - **What this is:** With "Other" you type the address of your own AI service.
   - **Problem:** If you changed the address, the saved key for the old one was sent to the new one.
   - **Fix:** A new address needs its key again. An address without https is refused, and the app says the key wasn't sent.
   - **If we skip it:** A typing mistake can hand your key to a stranger.

## Should fix (all fixed in 0.10.1)

7. **A tap on To watch could get lost** (`data/Library.kt`, `data/Repo.kt`). Read.
   - **What this is:** Opening a title refreshes its details.
   - **Problem:** They were saved in separate steps. A tap in between could be overwritten, and the library was read again after each step.
   - **Fix:** One step for all of it.
   - **If we skip it:** Now and then a title isn't on your list although you tapped it.

8. **A half-written memory was lost** (`ui/ScoreScreen.kt`). Read; the fix was tried in the app.
   - **What this is:** "What stood out?" and the picture on a viewing's page.
   - **Problem:** If Android closed the app in the background, or you turned the phone, they were gone. The score and note were kept.
   - **Fix:** They are kept too.
   - **If we skip it:** You type it again.

9. **Notes looked like formulas in a spreadsheet** (`data/Backup.kt`). Seen in a test.
   - **What this is:** Your history can be saved as a CSV file.
   - **Problem:** A note such as "- great acting" shows an error in Excel, and a title starting with "=" would be run as a formula.
   - **Fix:** Such cells get an apostrophe in front. Importing takes it away again.
   - **If we skip it:** Broken cells in the spreadsheet.

10. **Help with typing mistakes could stop working** (`data/Repo.kt`). Read.
    - **What this is:** Search corrects names using TMDB's list of popular titles.
    - **Problem:** If loading that list failed once, or you kept typing, an empty list was remembered until the next start.
    - **Fix:** Only a list that arrived is remembered.
    - **If we skip it:** Search finds less, for no visible reason.

11. **Smaller ones.** Read.
    - A copy with a year that isn't a number no longer crashes a spreadsheet import (seen in a test).
    - A widget no longer waits longer than 4 seconds for a picture; Android stops an app at 10.
    - A key that can't be stored is no longer treated as saved until the next start.
    - Changing a key while it is being checked no longer saves the wrong one.
    - Spreadsheets with thousands of rows look titles up faster, and the You page no longer waits for the Cinema DNA calculation.

## Not changed

12. **The app is signed with this PC's test key** (`app/build.gradle.kts:35`).
    - **What this is:** Android only accepts an update signed with the same key as before.
    - **Problem:** That key is one file on this PC: `.android/debug.keystore` in the user folder. Without it, updates no longer install over the app.
    - **Fix:** Keep a copy of that file somewhere safe and private. Never put it on GitHub. Changing the key now would force you to uninstall first, which deletes your library.
    - **If we skip it:** A broken PC means a new app next to a library you can only move with a saved copy.

Left out as too small: a picture that can't be read is skipped without a message, and a copy made on a phone with a wrong clock can delay refreshing those titles.

## Checked and fine

Your TMDB and AI keys are stored locked, left out of copies and never logged. Only the app's main screen can be opened from outside, and links into the app only accept known pages. Plain, unprotected connections are blocked. The AI only gets what you type and the earlier turns of that conversation. A file name in an imported copy can't write outside the app's picture folder. A score list with 3,010 titles opens and survives a restart.

None of the 161 libraries in the app has a flaw listed in the OSV database (25 December 2026). The public history holds no keys, passwords or signing files.

## Tests

- 91 unit tests and 23 tests on the test phone, none failed. Five are new.
- 0.10.0 and 0.10.1 have the same signing key, and the way your library is stored did not change.
- Start of the app on the test phone: 1.3 seconds with a normal library.

**Verdict:** healthy after these fixes. The import was the weak spot.

**Not checked:** your real phone and library, real TMDB and AI answers, a phone that is really full, Android 8 to 11, and battery use. I read the data, network, import, key, reminder and widget code closely, and searched the screens that only show things for risky calls instead of reading every line.

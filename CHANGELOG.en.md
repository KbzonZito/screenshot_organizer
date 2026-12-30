# Changes

English version of [CHANGELOG.md](CHANGELOG.md): keep both with the same versions.

## [Unreleased]

## [0.7.0] - 2026-12-29

- Collections: put together the screenshots of a trip, a purchase or a project. One screenshot can be in several.
- Join: screenshots taken while scrolling become one long image, without repeating what overlaps.
- Crop and cover before sharing: removes the phone's bars and covers cards, passwords, emails and phone numbers in a copy. The original doesn't change.
- Magnifier: hold a finger on an open screenshot to enlarge it, and lift it over a link or a code to copy it.
- Parcels and coupons: finds tracking numbers and discount codes, with their own filters and a reminder the day before a coupon expires.
- Saved searches as dividers of the box, recent searches, and suggested apps and categories while you type.
- Move screenshots to a Gallery album, and search the web for the page a screenshot came from.
- Obsidian: choose the format of your notes and get, if you want, a weekly summary by category.
- On a tablet, the grid stays beside the open screenshot.
- Connects to Shoebox AI, a separate, optional app that uses your own Claude key for titles, summaries, translation and questions. Shoebox still has no internet permission.
- The backup includes collections, saved searches, titles and your note format.
- Fixed: if the phone closed the app many times while it read old screenshots, each try waited twice as long as the one before.
- With large system text, the names of the actions are shown in full.

## [0.6.0] - 2026-12-29

- A look of its own, "the box": a colored box at the bottom with search and tabs, and your screenshots over a plain interior. Pick the color of the box, the interior, columns, density, and whether they sit joined or apart. The Settings tab is now Style.
- Review: new screenshots ten at a time, with your thumb. Right keeps, left goes to the trash, up is temporary.
- Reads QR and bar codes: connect to a Wi-Fi network, open a link or copy a code.
- Search by date: type "receipts december", "yesterday" or "last week", or pick a range.
- Long-press a screenshot and drag to select several.
- Expenses: adds up your receipts by month, with corrections by hand and CSV export.
- Links: a list inside the app, with no need for Obsidian. You can also share links or several images to Shoebox from another app.
- Remind me: tonight, tomorrow, Saturday, by the date in the screenshot, or whenever you want.
- Vault: screenshots only shown with your fingerprint, face or screen lock. It does not encrypt the files: they are still in your Gallery.
- Weekly backup in a folder you choose, keeping the last four. It now includes links, corrected expenses, reminders, the vault and your style.
- The models that read the text ship inside the APK again: it is about 38 MB, but nothing depends on Google Play Services or sends it metrics. Needs a 64-bit ARM phone.
- About: what's new, privacy, licenses and "Report a problem", which shows you the report before sending it.
- Ready for thousands of screenshots: Home, categories, temporary and search load in parts as you scroll, instead of keeping the whole list in memory.
- Search no longer stops at 2000 results, and "Best matches first" puts screenshots with the whole word on top.
- Duplicates are found as each screenshot is read: the screen opens right away and updates on its own.
- Fixed: if you marked a screenshot while the app was reading it, its category, note or state could be lost.
- Each tab remembers how far you had scrolled.

## [0.2.0] - 2026-12-16

- Much lighter APK (5.5 MB instead of 31 MB): Google Play services downloads the text and label models, and the app still has no internet permission. Until the model is there, screenshots stay pending.
- Better event detection: tickets, meetings and appointments with a date no longer land in Web when seen in a browser. Already sorted screenshots are re-sorted on their own after the update.
- Moving screenshots to the trash now shows "Undo", which brings them back with their text, category and state.
- Settings → Other folders: add folders like Pictures/Telegram or Download, on top of the screenshot folders.
- Groundwork for updating without losing data: index migrations tested against the released version, and the app is up to date with Android 17 (targetSdk 37).

## [0.1.0] - 2026-12-16

- The app is called Shoebox.
- App foundation: tabs at the bottom (Home, Categories, Temporary, Settings), search at the bottom, light, dark or system theme, wallpaper colors or an accent of your choice, English and Spanish, and vibration you can turn off.
- The app has no internet permission: nothing leaves your phone.
- Spots each new screenshot and reads it on your phone (text and labels), taking the source app from the file name.
- Search by the text in your screenshots, accents ignored, with filters for category, app, temporary, links, dates and addresses; matching words are highlighted on the image.
- Automatic sorting into receipts, code, chats, places, memes, web, events and documents; your own categories and rules, and fixing a category offers to make a rule.
- Temporary screenshots go to the system trash on their own after the days you pick (per category too), with a reminder the day before, plus detection of duplicates and near duplicates.
- Quick actions in the notification and the detail view: save links to an Obsidian note, send the screenshot to Obsidian with a note, add an event, open addresses, call or copy.
- Extras: a "next one is temporary" Quick Settings tile, a recent screenshots widget, statistics, backup export and import, "Share → Obsidian" from any app, and a dominant hand setting for the bottom buttons.

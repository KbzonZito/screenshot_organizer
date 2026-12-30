# Privacy policy

[Español](PRIVACY.es.md) · Last updated: 2026-12-29

Shoebox collects nothing. It has no internet permission, no account, no ads and no analytics.

## What it reads

The images in your screenshot folders, and in other folders only if you add them. From each one it takes the text, codes, a few labels ("food", "map") and the app it came from.

## Where that stays

In a database in the app's private storage on your phone. Uninstalling the app deletes it. Shoebox never uploads your images or changes what is in them. They stay where they are, unless you move them to an album.

## What it changes

- It moves images to the system trash when you ask, or when a temporary one expires.
- It moves images to another album when you ask.
- When you join, crop or cover screenshots, it makes a new image. The originals stay the same.
- If you pick an Obsidian vault, it writes your notes, images, links and, if you turn it on, a weekly summary in that folder and nowhere else.
- If you turn on the weekly backup or export one, it writes a file where you choose. It holds categories, rules, notes, titles, summaries, links, expenses, reminders, collections, saved searches, and which screenshots are in the vault. It is not encrypted and has no images.

If one of those folders syncs to the cloud, that is done by the app that owns the folder, under its own policy.

## Android's own backup

Only the app's settings are included in Android's backup to your Google account. The text of your screenshots is not.

## The vault

It hides screenshots inside Shoebox behind your fingerprint, face or screen lock. It does not move or encrypt the files: the Gallery and other apps with photo access can still see them.

## Google ML Kit

It reads the text, labels and codes, on the phone and with its models included in the app. ML Kit normally sends usage metrics to Google. Shoebox has no internet permission, so it can't.

## Shoebox AI, if you install it

[Shoebox AI](https://github.com/KbzonZito/shoebox_ai) is a separate, optional app that does have internet access. Shoebox gives it the text of a screenshot, and in some functions the image, only for the functions you turn on. It then goes to Anthropic with your own API key.

- Never given: screenshots in the vault, apps you exclude (banks and password managers are excluded from the start) and screenshots marked "Don't use AI".
- Card numbers, passwords and codes in the text are covered on the phone first. This can miss something, and it does not cover what is visible in an image.
- Only an app signed with the same key as Shoebox can ask for this.

See [its privacy policy](https://github.com/KbzonZito/shoebox_ai/blob/main/PRIVACY.md).

## Links that leave the app

Opening a link, a map, the releases page or the donation page opens another app, with its own policy. "Report a problem" shows you the whole report first, and nothing is posted unless you post it on GitHub.

## Contact

[Open an issue](https://github.com/KbzonZito/screenshot_organizer/issues). It is public: don't include private information.

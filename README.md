# Shoebox

[Español](README.es.md)

A place for your screenshots. Shoebox reads every new screenshot on your phone, sorts it, and finds it again by the words inside. It has no internet permission, so nothing it reads can leave the phone.

<p><img src="docs/img/home.png" width="19%"> <img src="docs/img/categories.png" width="19%"> <img src="docs/img/expenses.png" width="19%"> <img src="docs/img/review.png" width="19%"> <img src="docs/img/dark.png" width="19%"></p>

## What it does

- **Search** the text inside your screenshots, by app, by category, or by date ("receipts december", "last week").
- **Sorts on its own** into receipts, code, chats, places, memes, web, events and documents. Correct one and it can turn that into a rule.
- **Review** new screenshots ten at a time: right keeps, left goes to the trash, up makes it temporary.
- **Temporary screenshots** go to the system trash after the days you choose. You can restore them for 30 days.
- **QR and bar codes**, links, dates, addresses and phone numbers become buttons: connect to the Wi-Fi, create the event, open the map.
- **Expenses** adds up your receipts by month, with corrections by hand and CSV export.
- **Links**, **reminders**, and a **vault** that opens with your fingerprint. The vault hides screenshots inside Shoebox; it does not encrypt the files.
- **Collections** for a trip, a purchase or a project, and **saved searches** as extra dividers of the box.
- **Share safely**: crop the phone's bars and cover cards, passwords, emails and phone numbers. The app finds them, you check. It shares a copy.
- **Join** screenshots taken while scrolling into one long image.
- **Parcels and coupons**: copy the tracking number or the code, and get a reminder the day before a coupon expires.
- **Duplicates** and near duplicates, side by side.
- **Obsidian**: send a screenshot with its text and your note to your vault, in your own note format, plus a weekly summary if you want one.
- **Tablets**: the grid stays beside the open screenshot.
- **Your style**: the color of the box, light or dark interior, columns, density, left or right hand. English and Spanish.

## Optional: Shoebox AI

[Shoebox AI](https://github.com/KbzonZito/shoebox_ai) is a separate app that uses your own Claude API key to add titles, summaries, translation and answers about your screenshots. It is the only one of the two with internet access. Without it, Shoebox works the same and stays offline. If you install it, you choose what it may do, card numbers and passwords are covered before sending, and you can read everything that was sent.

## Install

Android 12 or newer, 64-bit ARM (almost any phone since 2017).

1. Download the APK from [the latest release](https://github.com/KbzonZito/screenshot_organizer/releases/latest).
2. Open it. Android asks you to allow installs from your browser or file manager the first time.
3. Give Shoebox access to all photos, so it can see your screenshots.

**Updates.** The app can't check for updates, because it can't go online. [Add it to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22dev.martinvergara.capturas%22%2C%22url%22%3A%22https%3A//github.com/KbzonZito/screenshot_organizer%22%2C%22author%22%3A%22KbzonZito%22%2C%22name%22%3A%22Shoebox%22%7D) to get them, or install the new APK over the old one. Your data stays.

## Check it yourself

**No internet.** Look at the app's permissions in Android's settings, or in [the manifest](app/src/main/AndroidManifest.xml). Every build fails if the APK asks for `INTERNET`. The models that read text ship inside the APK, which is why it is about 38 MB.

**The APK is the one built from this code.** Each release lists its SHA-256, and GitHub signs where it was built:

```bash
gh attestation verify shoebox-X.Y.Z.apk -R KbzonZito/screenshot_organizer
```

**The signature.** SHA-256 of the signing certificate, the same in every version:

```
D5:1E:79:75:E4:F6:4E:63:F9:59:25:EB:8D:1F:C2:D8:54:02:F0:DF:E0:17:E1:51:8F:03:40:07:94:91:CC:79
```

[Privacy policy](PRIVACY.md)

## Support

Free, with no ads and no tracking, and nothing is locked. If it helps you, you can [support it on Ko-fi](https://ko-fi.com/kbzonzito).

## Build

```bash
scripts/build-apk.sh
```

Needs JDK 21 and the Android SDK. See [CONTRIBUTING.md](CONTRIBUTING.md). The roadmap is in [PLAN.md](PLAN.md) (in Spanish) and what has shipped is in [CHANGELOG.en.md](CHANGELOG.en.md).

## License

[GPL-3.0](LICENSE). It includes Google ML Kit, which is not open source and has [its own terms](https://developers.google.com/ml-kit/terms), and the Familjen Grotesk typeface under the SIL Open Font License.

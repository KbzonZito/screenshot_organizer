# Shoebox

Screenshot organizer for Android. It reads every new screenshot on the device (OCR), sorts it into categories, and lets you search by the text inside it and by the app it came from. Temporary screenshots go to the system trash on their own. Everything runs on the phone: the app has no internet permission.

## Download

Get the latest signed APK from [Releases](https://github.com/KbzonZito/screenshot_organizer/releases/latest) and open it on your phone (Android 12 or newer, 64-bit). New versions install over the old one.

**Status:** early development. See [PLAN.md](PLAN.md) for the roadmap (in Spanish) and [CHANGELOG.en.md](CHANGELOG.en.md) for what has shipped.

## Build

```bash
scripts/build-apk.sh
```

Needs JDK 21 and the Android SDK. Releases are published from tags by GitHub Actions (`scripts/release.sh X.Y.Z`).

## License

GPL-3.0

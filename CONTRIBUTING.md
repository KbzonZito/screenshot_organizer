# Contributing

Bug reports and ideas are welcome in [issues](https://github.com/KbzonZito/screenshot_organizer/issues). Please don't attach screenshots with private information.

## Build and test

JDK 21 and the Android SDK.

```bash
./gradlew testDebugUnitTest lintRelease
```

`scripts/build-apk.sh` makes an installable APK. Without the signing key it uses a debug one, so it won't install over the released app.

## Rules that don't change

- No `INTERNET` permission, and no dependency that needs it.
- A released database schema never changes: add a migration and a case in `MigrationTest`.
- Every text in English and Spanish (`values/` and `values-es/`), and every change in both changelogs.
- Main actions at the bottom, within reach of the thumb.
- Every color combination passes 4.5:1 (`BoxStyleTest`).

By contributing you agree that your work is published under GPL-3.0.

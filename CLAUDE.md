# hit

Android habit tracker in Kotlin and Jetpack Compose. Local only: no internet permission, no account.
The website is `index.html`, `legal.html` and `assets/` in this folder. Cloudflare publishes it on every push to `main`.

## Build tools on this machine

| What | Where |
|---|---|
| Android SDK | `/opt/android-sdk` (platform `android-36`, build-tools `35.0.0`) |
| JDK 17 | `/mnt/data/devtools/jdk17` |
| Gradle 8.13 | `/mnt/data/devtools/gradle` |
| Gradle caches | `/mnt/data/devtools/gradle-home` |
| Debug signing key | `/mnt/data/devtools/android-user-home` |

`/mnt/data/devtools/env.sh` sets all of these. Load it, then test and build:

```bash
source /mnt/data/devtools/env.sh && gradle --console=plain testReleaseUnitTest assembleRelease
```

The APK is written to `/mnt/data/devtools/build/habitgrid/app/outputs/apk/release/app-release.apk`.

- Command line only, no Android Studio. Install any new tools under `/mnt/data/devtools`.
- Stop the emulator before building. Together they run out of memory.

## Releases

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then push a matching tag such as `v0.5.1`.
GitHub Actions builds, signs and publishes `hit.apk`. The signing key is in the repo's GitHub secrets. Never commit it.

## Keep as is

- The application ID is `xyz.a115.hit`. The Kotlin package is still `com.local.habitgrid`.
- `habitgrid.json` is where the app stores its data. Renaming it would lose people's habits.
- Sync files are labelled `hit-sync`. Keep reading the older `habitgrid-sync` too.

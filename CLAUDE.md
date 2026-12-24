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

`/mnt/data/devtools/env.sh` sets all of these.

## Build an APK

Run from this folder. It takes about 4 minutes, runs the tests, and leaves `hit.apk` here (git ignores it).

Test build, signed with the debug key:

```bash
source /mnt/data/devtools/env.sh
gradle --no-daemon --console=plain testReleaseUnitTest assembleRelease
cp /mnt/data/devtools/build/habitgrid/app/outputs/apk/release/app-release.apk hit.apk
```

Release build, which can update a copy installed from GitHub. Run this first, in the same terminal, with `KEYS` set to the folder that holds `hit-release.jks` and `password.txt`:

```bash
set -a; source "$KEYS/password.txt"; KEYSTORE_FILE="$KEYS/hit-release.jks"; set +a
```

Check who signed it:

```bash
/opt/android-sdk/build-tools/35.0.0/apksigner verify --print-certs hit.apk
```

The release key says `CN=hit` and its SHA-256 starts with `608e8657`.

Install on a phone connected by USB, with USB debugging on:

```bash
/opt/android-sdk/platform-tools/adb install -r hit.apk
```

- If it says the signatures don't match, the phone has a copy signed with the other key. Export the habits in Profile before uninstalling it, because uninstalling deletes them.
- Command line only, no Android Studio. Install any new tools under `/mnt/data/devtools`.
- Stop the emulator before building. Together they run out of memory.

## Releases

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then push a matching tag such as `v2.1`.
GitHub Actions builds, signs and publishes `hit.apk`. The signing key is in the repo's GitHub secrets. Never commit it.

## Keep as is

- The application ID is `xyz.a115.hit`. The Kotlin package is still `com.local.habitgrid`.
- `habitgrid.json` is where the app stores its data. Renaming it would lose people's habits.
- Sync files are labelled `hit-sync`. Keep reading the older `habitgrid-sync` too.

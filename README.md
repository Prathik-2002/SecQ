# SecQ

SecQ is an Android app locker. Pick the apps you want to protect, and SecQ shows a lock screen
whenever one of them opens. Unlock with a **PIN**, **pattern** or **password**, or with
**fingerprint / face unlock** on phones that support it.

## Features

- **Three lock types:** PIN (phone-style keypad with dots), 3x3 pattern, or password.
- **Fingerprint and face unlock** through the system biometric prompt, with your PIN, pattern or
  password as the backup.
- **Standard lock screen look:** full-screen dark lock screen with the locked app's icon and name.
- **Per-app locking:** searchable list of installed apps with a switch on each; locked apps are
  listed first.
- **SecQ locks itself:** opening SecQ asks for your unlock too.
- **Relocks automatically** when you leave the app or the screen turns off.
- **Brute-force protection:** 5 wrong tries lock input for 30 s, 10 for 5 minutes.
- **Nothing stored in plain text:** the secret is salted and hashed with PBKDF2-HMAC-SHA256
  (120,000 iterations). Backups are turned off so the lock can't be copied off the phone.
- **Uninstall protection (optional):** turn on in the menu and SecQ asks for your unlock before
  anyone can uninstall it, force stop it or turn off its service. See [SECURITY.md](SECURITY.md)
  for how it works and its limits.
- Change your lock type, or turn biometrics on and off, from the menu.

## How it works

SecQ uses an Android **accessibility service** (`AppLockAccessibilityService`) to learn which app
just came to the foreground. When it is a locked app that hasn't just been unlocked, it opens
`LockActivity` on top. Accessibility services get this event instantly and are allowed to start
an activity from the background, which a usage-stats poller is not on recent Android versions.
The service only listens for window changes and does not read screen content, with one
exception: when uninstall protection is on it reads the text of Settings and package installer
screens to spot SecQ's own pages (`TamperGuard`). It never reads other apps.

Android decides which biometric to offer (fingerprint, face or both) from what is enrolled on the
phone; apps can't choose. SecQ allows "class 2" biometrics so face unlock works on most phones.

## Getting started

1. Open the project in Android Studio (Ladybug or newer) or build from the command line:
   ```
   ./gradlew assembleDebug
   ```
   The APK is at `app/build/outputs/apk/debug/app-debug.apk`. Every CI run on GitHub also uploads
   it as the `secq-debug-apk` artifact.
2. Install it and open SecQ. Choose a PIN, pattern or password, then optionally turn on
   fingerprint / face unlock.
3. Tap **Turn on** and enable **SecQ App Lock** in Accessibility settings.
   On Android 13+, a sideloaded app may show "Restricted setting". Open
   *Settings → Apps → SecQ → ⋮ → Allow restricted settings*, then try again.
4. Switch on the apps you want to lock.

## Tests

- Unit tests (hashing, validation, lockout rules): `./gradlew testDebugUnitTest`
- UI tests on a device or emulator (setup for every lock type, unlock with right and wrong
  PIN / password / pattern, lockout, SecQ self-lock): `./gradlew connectedDebugAndroidTest`

GitHub Actions runs the build, unit tests, lint and the UI tests on API 30 and API 34 emulators
for every pull request.

## Project layout

```
app/src/main/java/com/secq/app/
  admin/      Device admin receiver for uninstall protection
  data/       SecurePrefs (credential, settings, locked apps), installed app list
  security/   PBKDF2 hashing, validation rules, biometric prompt helper
  service/    Accessibility service that detects locked apps, unlock session
  ui/         Main screen, setup, lock screen, PIN pad, pattern view
```

Requires Android 8.0 (API 26) or newer.

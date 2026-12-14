# SecQ security notes

This is what the December 2026 security and stability review checked, what it changed, and what
SecQ still can't protect against. No app lock is 100% secure; the aim is that someone who picks up
your unlocked phone can't get into your locked apps or change SecQ's settings.

## How the lock is stored

- Your PIN, pattern or password is never stored. SecQ stores a salted PBKDF2-HMAC-SHA256 hash
  (120,000 rounds) and compares it in constant time.
- Before hashing, the secret goes through an HMAC whose key lives in the Android Keystore (secure
  hardware on most phones) and can't be read out. A copy of SecQ's settings file is useless on a
  computer: even a 4 digit PIN can't be guessed from it.
- Locks saved by older builds still work and are upgraded to this format the next time you unlock.
- Nothing of SecQ's is included in cloud backups or copied to a new phone.

## Wrong guesses

- After 5 wrong tries input is blocked for 30 seconds, after 10 for 5 minutes, and from 15 on for
  1 hour each time. A correct unlock resets the count.
- The wait is timed on the phone's "time since boot" clock, so changing the date or time doesn't
  end it. Restarting the phone starts the wait over instead of ending it.
- The check itself refuses to run during a wait, not only the keypad.

## Fixed in this review

| Problem | Fix |
| --- | --- |
| Leaving SecQ on "Change lock" let anyone who opened it later set a new lock without the old one, and get into SecQ. | SecQ now remembers it is unlocked only while one of its own screens is open. "Change lock" closes and asks for the current lock if SecQ locked in the meantime. |
| Switching back to a locked app within 0.8 s of the lock screen appearing (for example from recent apps) could skip the lock. | The time window is gone; every time a locked app's window comes up, the lock screen is shown again. |
| Changing the phone's clock ended a brute-force wait. | Wait timed on the boot clock (see above). |
| Screenshots and screen recordings could capture the lock screen, and recent apps showed SecQ's app list. | All SecQ screens block screenshots and are blank in recent apps. |
| The stored hash could be guessed offline if the file was ever copied off the phone. | Keystore-backed key mixed into the hash (see above). |
| Android 12+ could still copy SecQ's data to a new phone despite backups being off. | Explicit rules exclude everything from cloud backup and phone-to-phone transfer. |
| A damaged settings file could crash the lock screen. | Bad values are treated as a wrong guess or as "not set", never a crash. |
| An unexpected error inside the background service could crash it, and Android then turns it off, leaving every app open. | The service catches errors so it keeps running. |
| The keyboard could learn the password as you typed it. | Personalised learning is turned off for the password field. |

All of these have tests: `CredentialHasherTest`, `LockoutTest`, `AppAuthTest` (run on every build)
and `SecurityTest` (runs on Android 11 and 14 emulators). Uninstall protection is covered by
`TamperGuardTest` (every build) and `UninstallProtectionTest`, which turns the real service and
device admin on in the emulator and checks that SecQ's App info page and uninstall dialog get
locked while another app's App info page doesn't.

## Uninstall protection

Optional, off by default. Turn it on from SecQ's menu (⋮ → Uninstall protection).

- SecQ becomes a **device admin app** with no admin powers (an empty policy list: it can't wipe,
  lock or watch the phone). Android won't uninstall an active device admin, so SecQ has to be
  deactivated first.
- SecQ's service then asks for your PIN, pattern, password or fingerprint/face before any of these
  can be used: SecQ's **App info** page (Uninstall, Force stop, Clear storage), SecQ's
  **accessibility** page and its "Stop SecQ App Lock?" dialog, SecQ's **device admin** deactivation
  page, and the **"uninstall SecQ?" dialog** from the home screen or app store.
- How it spots those screens: in Settings and the package installer only, it reads the text on
  screen and looks for SecQ's name as a heading or label. Lists that merely include SecQ in a row
  (all apps, battery, the accessibility list, Settings search) stay open, so you can still use
  them for other apps.
- After you unlock, you can move between Settings and the uninstall dialog without being asked
  again until you leave them or the screen turns off.
- To remove SecQ, turn uninstall protection off in SecQ first (or unlock the deactivation page in
  Settings), then uninstall as normal.
- Turning it on lets the service read screen text in Settings (the accessibility permission
  already allowed this; SecQ simply didn't use it before). It never reads other apps, and nothing
  leaves the phone.

What it can't stop (see also the limits below):

- **Safe mode.** Restarting into safe mode turns off all downloaded accessibility services, so
  SecQ's pages in Settings are open there. The device admin step still stands, so uninstalling
  takes deactivating first, but nothing asks for your PIN.
- **A computer with USB debugging,** which can remove the admin and uninstall SecQ.
- **Factory reset** from Settings or recovery mode always works; that is by design.
- **Phones with unusual Settings apps.** SecQ checks Android's own Settings and installer plus the
  Samsung and Xiaomi ones it knows. Other phones may use different packages or show SecQ's name
  differently. Tested on Android 11 and 14 emulators, not yet on real phones.
- **Accessibility shortcuts.** If you set up an accessibility shortcut (volume keys or the
  accessibility button) for SecQ yourself, it can switch SecQ's service off without opening
  Settings. SecQ doesn't set one up.
- **A brief flash,** as with locked apps: the page may show for a moment before the lock covers it.

## Known limitations

These come from how Android works and can't be fully fixed by an app lock:

- **Turning SecQ off.** Without uninstall protection (above), anyone who can open Android's
  Settings can turn off SecQ's accessibility service or uninstall SecQ. With it on, the gaps listed
  under it remain. Your phone's own screen lock is still the main protection.
- **A brief flash.** A locked app may be visible for a fraction of a second before the lock screen
  covers it, because Android tells SecQ only after the app has opened.
- **Recent apps previews.** SecQ can't hide the preview of another app in the recent apps screen.
  Some apps (banking, password managers) hide their own previews.
- **Notifications, widgets, split screen and picture-in-picture.** Content a locked app shows in
  notifications, home screen widgets, the other half of split screen or a floating video window is
  not covered.
- **Face unlock quality.** SecQ uses whatever fingerprint and face unlock the phone offers. On
  some phones face unlock is only camera-based and can be fooled by a photo. Turn off "Fingerprint
  / face unlock" in SecQ if that worries you.
- **Anyone added to the phone's fingerprints or faces** can unlock SecQ's apps too.
- **Rooted phones or a computer with debugging access** can get around any app lock.
- **Fingerprint and face unlock** have only been tested on emulators so far, not on a real phone.

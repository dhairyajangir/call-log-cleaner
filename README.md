# Call Log Cleaner

Small Android app that deletes each call from your call history as soon as it ends, **except** for the numbers you protect.

## Download

**[Download call-log-cleaner.apk](https://github.com/dhairyajangir/call-log-cleaner/releases/latest/download/call-log-cleaner.apk)** (Android 8.0 or newer)

## Install

1. Open the link above on your Android phone and download the file.
2. Tap the downloaded file. If asked, allow your browser to **install unknown apps**.
3. If Play Protect warns about an unknown developer, choose to install anyway (the app is not on the Play Store).
4. Open the app and allow the **Call logs** permission.

### If the permission is blocked

Newer Android versions can block this permission for apps installed from a file:

1. In the app, tap **Open app settings**.
2. Tap the **⋮** menu (top right) and choose **Allow restricted settings**.
3. Go to **Permissions → Call logs → Allow**.

## Use

1. **Add the numbers you want to keep first.**
2. Choose **Keep history of deleted calls**:
   - **On** (default): deleted calls are listed in the app and can be restored.
   - **Off**: calls are deleted permanently.
3. Turn on **Delete instantly after each call** (off by default). From then on, a call from an unprotected number is removed within a moment of ending. When Android asks, **allow** the app to always run in the background. **Clean now** deletes once, by hand. Both show how many calls will be deleted and ask first.
4. **Missed calls stay** in your call log by default. Turn on **Delete missed calls too** to remove them as well (protected numbers are still kept). Declined calls are not counted as missed, so they are deleted.
5. Tap **Restore** next to a call to put it back. A restored call is not deleted again by the app.

## Good to know

- Try it the first time with history **on**.
- Numbers with 10 or more digits are matched on the last 10, so `+91 98765 43210` and `09876543210` are the same. Shorter numbers must match exactly, so save those exactly as they appear in your call log.
- Hidden or unknown callers are always deleted.
- Your phone writes the call to the log first and the app removes it right after, so it can appear for a split second.
- While instant delete is on, the app runs in the background and Android lists it as active (older versions also show a notification). Do not remove it from there.
- **Keep the app allowed to run in the background** (the app asks, and shows a button if it is not allowed). On Xiaomi, Oppo, Vivo, Realme, Samsung and similar phones also allow **Autostart** or take it off the sleeping apps list. Otherwise the phone may stop it. A backup check every 15 minutes then cleans what was missed.
- Force-stopping the app pauses cleaning until you open it again.
- The app keeps up to 2000 deleted calls in its history.
- Android keeps a limited number of calls in the log, so restoring a very old call into a full log may not show it.
- Only the phone's call log is touched. WhatsApp and other apps, your carrier's records and cloud copies are not affected.

## Updating

Download the new APK and install it over the old one. Your settings and history stay.

Version 1.0.10 and older were signed with temporary keys: uninstall once before moving to a newer version. That one time, settings and history are erased.

## Privacy

The app has no internet permission, so it cannot send anything off your phone.

## Build

GitHub Actions runs unit tests, lint and emulator tests (Android 8, 11, 14 and 15), including real emulator calls and a reboot, then publishes the APK to Releases.

Releases are signed with a permanent key kept in the repository's encrypted secrets, set up once with `ci/setup-signing.ps1`. Builds without the key run all tests but publish nothing.

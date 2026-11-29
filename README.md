# Call Log Cleaner

Small Android app that deletes your call history automatically, **except** for the numbers you protect.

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
3. Tap **Clean now**, or turn on **Auto-clean every 15 minutes** (off by default). Both show how many calls will be deleted and ask before doing anything.
4. Tap **Restore** next to a call to put it back. A restored call is not deleted again by the app.

## Good to know

- Try it the first time with history **on**.
- Numbers with 10 or more digits are matched on the last 10, so `+91 98765 43210` and `09876543210` are the same. Shorter numbers must match exactly, so save those exactly as they appear in your call log.
- Hidden or unknown callers are always deleted.
- Auto-clean runs about every 15 minutes. Android may delay it. On Xiaomi, Oppo, Vivo, Realme and similar phones, set the app's battery usage to **Unrestricted** and allow **Autostart**.
- Force-stopping the app pauses auto-clean until you open it again.
- The app keeps up to 2000 deleted calls in its history.
- Android keeps a limited number of calls in the log, so restoring a very old call into a full log may not show it.
- Only the phone's call log is touched. WhatsApp and other apps, your carrier's records and cloud copies are not affected.

## Updating

Uninstall the old version before installing a new one (each build is signed with a new key). Uninstalling erases the saved history and your settings.

## Privacy

The app has no internet permission, so it cannot send anything off your phone.

## Build

GitHub Actions runs unit tests, lint and emulator tests (Android 8, 11, 14 and 15), then publishes the APK to Releases.

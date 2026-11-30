# Call Log Cleaner

Small Android app that deletes each call from your call history as soon as it ends, **except** for the numbers you protect.

**[Download call-log-cleaner.apk](https://github.com/dhairyajangir/call-log-cleaner/releases/latest/download/call-log-cleaner.apk)** (Android 8.0 or newer, about 2 MB)

## Features

- **Protected numbers:** calls with these are never deleted.
- **Instant delete:** other calls are removed right after they end.
- **Missed calls are your choice:** kept by default, deleted if you turn that on.
- **History is your choice:** keep a list of deleted calls and restore them, or delete permanently.
- **Clean now:** delete once, by hand.
- **Runs in the background** and comes back after a restart or an app update.
- Plain black screen. No internet permission, no ads, no account.

## Install

1. Open the download link on your Android phone and download the file.
2. Tap the downloaded file. If asked, allow your browser to **install unknown apps**.
3. If Play Protect warns about an unknown developer, choose to install anyway (the app is not on the Play Store).
4. Open the app and allow the **Call logs** permission.

### If the permission is blocked

Newer Android versions can block this permission for apps installed from a file:

1. In the app, tap **Open app settings**.
2. Tap the **⋮** menu (top right) and choose **Allow restricted settings**.
3. Go to **Permissions → Call logs → Allow**.

## Set up

Do these in order.

1. **Add the numbers you want to keep.** Do this first.
2. Leave **Keep history of deleted calls** on while you try the app.
3. Turn on **Delete instantly after each call** and confirm. The app shows how many calls will be deleted before doing anything.
4. When Android asks whether the app may always run in the background, tap **Allow**.
5. Turn on **Delete missed calls too** only if you want missed calls removed as well.

## Switches

| Switch | Default | On | Off |
|---|---|---|---|
| Delete instantly after each call | Off | Calls from unprotected numbers are removed when they end | Nothing is deleted unless you tap **Clean now** |
| Delete missed calls too | Off | Missed calls from unprotected numbers are removed | Missed calls stay in your call log |
| Keep history of deleted calls | On | Deleted calls are listed in the app and can be restored | Calls are deleted permanently |

**Restore** puts a call back into your call log, and the app does not delete it again. **Clear history** erases the saved list for good.

## Updating

Download the new APK and install it over the old one. Your settings and history stay.

**Coming from version 1.0.10 or older?** Those were signed with temporary keys. Uninstall once, then install the new version. That one time, settings and history are erased.

## If calls are not being deleted

- Check that **Delete instantly after each call** is on.
- If the app shows **Always run in background**, tap it and allow.
- On Xiaomi, Oppo, Vivo, Realme, Samsung and similar phones, also allow **Autostart**, or remove the app from the sleeping apps list.
- If the app was force-stopped, open it once. Cleaning stays paused until you do.
- A missed call that stays is expected while **Delete missed calls too** is off.

While instant delete is on, the app also checks every 15 minutes, to catch anything missed if the phone stopped it.

## Good to know

- Numbers with 10 or more digits are matched on the last 10, so `+91 98765 43210` and `09876543210` are the same. Shorter numbers must match exactly, so save those as they appear in your call log.
- Hidden or unknown callers cannot be protected. Their missed calls still follow the missed-call switch.
- Declined and blocked calls do not count as missed, so they are deleted.
- Your phone writes a call to the log first and the app removes it right after, so it can appear for a split second.
- A missed-call notification may still show. The app removes the call log entry only.
- While the app runs in the background, Android may list it as active or show a notification.
- The history holds about 2000 deleted calls; the oldest are dropped first.
- Android limits how many calls the log holds, so restoring a very old call into a full log may not show it.
- Only the phone's call log is touched. WhatsApp and other apps, your carrier's records and cloud copies are not affected.

## Privacy

The app has no internet permission, so it cannot send anything off your phone. History is stored inside the app and is erased if you uninstall it.

## Testing

Each release is published only after GitHub Actions passes all of these:

- Unit tests, lint and a release build.
- Tests on Android 8, 11, 14 and 15 emulators.
- Real emulator calls: answered, missed and protected calls, then again after the app is killed, after a reboot and after installing over it.

Emulators do not copy every phone maker's battery rules or phone app, so check the first few calls on your own phone.

## For the maintainer

- A push to `main` that changes more than documentation builds, tests and publishes a new release.
- Releases are signed with a permanent key stored in the repository's encrypted secrets. It was set up with [`ci/setup-signing.ps1`](ci/setup-signing.ps1).
- **Back up the `call-log-cleaner-signing` folder** the script created in your user folder, and keep it private. Without that key, new versions cannot update installed apps.
- Signing certificate SHA-256: `9c183e3be0796cf09af4f7ab1a5869e2e644142f1aa7a08ce797aa3a553438a2`
- Never commit the key or its password. Builds without the key run all tests but publish nothing.

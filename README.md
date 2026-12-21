# Corner Lock

Press one button and a small image appears in all four corners of your screen.
It stays for 24 hours, works fully offline, and can't be turned off from the app until the time is up.

The default is four round icons, one per corner (clockwise from top-left): the Holy Face, the Mother of God with the Child, the Calvary cross with its Greek inscriptions (transparent background), and St John the Baptist. Before locking you can pick your own: pick 1 to 4 images of your own:
1 image goes in every corner, 2 sit on opposite diagonals, 4 get one corner each (clockwise from top-left).
Animated images move: GIF works on both phone and PC, animated WebP on the phone only.

## Always on, with a daily break (linked to the Menologio)

Instead of "Lock for 24 hours" you can press **Always on**. The corners then stay for good, also after a restart.
The only way to turn them off is a **10-minute break, once per calendar day**, and only after the day's readings:

1. Open the Menologio (button in the app), go to **Letture** and read. After about 2 minutes the button "Ho letto le letture di oggi" turns on.
2. Press it: the page shows a 6-digit code (valid for that day only) and also ticks "Letture" in your Regola.
3. Type the code in Corner Lock (on Android you can also tap the link under the code) and press "Break for 10 minutes".
4. The corners disappear for 10 minutes, then come back by themselves. Images and size can be changed only during the break.
   The next break opens at midnight (local time).

The code is the first 4 bytes of SHA-256 of `menologio-cornerlock-8f3a1c|YYYY-MM-DD`, modulo 1,000,000 (the same on the page, on Android and on Windows).
The secret is in the page's source, so this is a speed bump for your own conscience, not security.
The reading is checked only by time spent on the Letture tab and your own confirmation. The Menologio page calendar is the Julian one.

Always on has no exit inside the apps. To remove it: Android: uninstall the app.

**Windows, anti-removal:** the folder `%LOCALAPPDATA%\CornerLock` is protected against deletion (Explorer says access denied).
If the folder, a file in it or the "CornerLock" scheduled task is removed anyway, the running overlay puts it back within seconds,
shows a banner and makes the corners twice as big for 10 minutes.
Windows can't pause a deletion, so this is the closest to a timer.
To really remove it: end the `powershell.exe` overlay process in Task Manager, delete the task, run
`icacls "%LOCALAPPDATA%\CornerLock" /remove:d %USERNAME%`, and delete the folder, all before the next minute's relaunch brings the overlay back.

---

## Pixel 8 (Android)

The `android` folder is the app's source. It has to be built into an `.apk` once.
Pick one way:

### Option A: build it on GitHub (no software to install)
1. Make a free account on github.com and create a new **private** repository.
2. Upload the *contents* of the `android` folder (including the hidden `.github` folder) to it.
   On a computer: "Add file" > "Upload files", then drag everything in.
3. Open the **Actions** tab. A build named "Build APK" starts by itself and takes about 3 minutes.
4. When it shows a green tick, open it and download **CornerLock-apk** at the bottom (a zip with `app-debug.apk` inside).

### Option B: Android Studio
1. Install Android Studio, then File > Open > the `android` folder.
2. Build > Build App Bundle(s) / APK(s) > Build APK(s).

### Install on the phone
1. Copy `app-debug.apk` to the Pixel and tap it. Allow "Install unknown apps" for the app you opened it with.
2. Open **Corner Lock**, allow notifications.
3. "Choose image" (optional), then "Lock for 24 hours" or "Always on".
4. The first time, it sends you to the **Display over other apps** setting. Turn it on for Corner Lock, go back, press Lock again.

Notes
- The corner images are 80% opaque. Android requires that so your taps still go through to whatever is underneath.
- A small "Corner Lock is on" notification stays while it runs. That's what keeps Android from killing it.
- After a restart it comes back by itself.

---

## Windows

1. Keep `CornerLock.bat`, `CornerLock.ps1` and the four `corner*.png` icons together in one folder. On the PC the corners are a bit bigger than on the phone.
2. Double-click `CornerLock.bat`.
3. "Choose image..." (optional), then "Lock for 24 hours" or "Always on".

The images sit in the four corners of every monitor, on top of everything, and clicks pass straight through them.
If the overlay is closed (Task Manager) or the PC restarts, it comes back within a minute.
After 24 hours it removes itself and cleans up.

If Windows SmartScreen or your antivirus asks about the `.bat`, choose "Run anyway". Nothing is installed; it uses PowerShell, which every Windows PC already has.

---

## How firm is the lock?

It's a commitment device, not a cage. Nothing on a phone or PC you own can be made truly impossible to remove without a managed-device setup.
Inside the apps there is no way to cancel. Outside them, you could still get rid of it by:

- **Android:** uninstalling, force-stopping it in Settings, turning off "Display over other apps", or changing the phone's clock.
- **Windows:** deleting the "CornerLock" scheduled task, or the folder `%LOCALAPPDATA%\CornerLock`, or changing the clock.

Each of those takes deliberate steps, which is the point.

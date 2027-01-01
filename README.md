# Corner Lock

Press one button and a small image appears in all four corners of your screen.
It stays for 24 hours, works fully offline, and can't be turned off from the app until the time is up.

The default is four round icons, one per corner (clockwise from top-left): the Holy Face, the Mother of God with the Child, the Calvary cross with its Greek inscriptions (transparent background), and St John the Baptist. Before locking you can pick your own: pick 1 to 4 images of your own:
1 image goes in every corner, 2 sit on opposite diagonals, 4 get one corner each (clockwise from top-left).
Animated images move: GIF works on both phone and PC, animated WebP on the phone only.

## Always on and the morning gate

**Always on** keeps the corners for good, also after a restart. There is no break and no off switch in the apps,
and the images and size can't be changed afterwards, so choose them before turning it on.

**Morning gate (PC and phone):** after 8 hours or more without using the device, the first use starts 5 minutes of full-screen prayer:
the Padre nostro and today's Apostolo and Vangelo (Julian calendar, as in the Menologio), and the Menologio opens by itself.
It can't be closed before the time is up. Only WhatsApp and the Menologio (and, on the phone, calls and the keyboard) stay usable.

- **Phone:** only an unlock counts as use (a lit screen does not). It needs the "Corner Lock morning gate" Accessibility permission so other apps are pushed back. The main screen has a test button.
- **PC:** the first keyboard or mouse input after 8 hours starts it. The gate window can be minimized, but while it is minimized any window that isn't WhatsApp or the Menologio is minimized again.
- **Android uninstall protection:** the main screen has a "Protect against uninstall" button (device administrator: Android then refuses to uninstall the app). With always on and the Accessibility permission, the system's uninstall confirmation and the screen that turns off the administrator are pushed back. Only window class names are read, never content. Removal is possible only between 08:00 and 09:00, after typing that day's code, which the main screen shows during that hour (then 10 minutes, never past 09:00). The date and time settings are guarded the same way.
- **Windows:** the state folder and the scheduled tasks are hidden and protected against deletion. If something is removed anyway, the running overlay puts it back within seconds, shows a banner and makes the corners twice as big for 10 minutes.

The readings come from `readings.json` (generated from the Menologio's calendar, until the end of 2029).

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

**Every account on the PC (Windows).** In the Always-on window, "Protect every account on this PC" asks Windows for administrator rights once. It moves the state to a shared folder and starts the corners at the log-on of any account, new ones included. A restart applies it fully.

**Prayers at fixed times (Android).** While Always on is set, five prayers a day (07:00, 12:00, 16:00, 19:00, 22:30) send a notification and, once the phone is unlocked within 30 minutes of the time, start the same 5-minute full-screen state as the morning gate, with that prayer's text.

**Rest mode and alarm (Android).** Rest pushes Chrome, YouTube, Instagram, TikTok, Facebook, X, Reddit and Snapchat back to the home screen until 07:00; it starts after the night prayer or with a button. The optional alarm rings until the Jesus prayer is typed or said. Keep the phone's own alarm as well.

**Fixed list (Android).** While Always on is set, Reddit, YouTube, TikTok, Facebook, X, Snapchat, other social apps and browsers other than Chrome are always sent back to the home screen, and mail apps open only 12:00-13:00 and 18:00-19:00, and Instagram for 15 minutes a day in total, only between 07:00 and 22:30, with a small "Restano m:ss" counter shown only on top of Instagram. It lifts only in the 08:00-09:00 window with the day's code. Once a private DNS is set, its settings screen is locked too.

**Focus mode (Android).** A button picks 1, 2, 4 or 8 hours. Until then every app except calls, WhatsApp, Kindle, Claude, ChatGPT, Gemini (Discord and Chrome optional) is sent back to the home screen. It can't be ended earlier. Needs the Accessibility service.

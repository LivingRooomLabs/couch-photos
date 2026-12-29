# Couch Photos

Turn your TV into a picture frame for your own photos and videos. Couch Photos is a screensaver for Google TV and
Android TV that picks at random from **Synology Photos**, a **shared folder** on any PC or NAS, or both.

**[Download the latest APK](https://github.com/LivingRooomLabs/couch-photos/releases/latest)** · Android 8 or newer ·
Free software under the [GNU AGPL-3.0](LICENSE) · No ads, accounts or tracking

![Six photos of different shapes in a collage, with the time and date in the corner](docs/collage-6.jpg)

## Highlights

- 🖼️ **Collages that never crop.** Up to 6 whole photos at once, changing one at a time.
- 👪 **Only the people you choose.** Pick from the people already named in Synology Photos.
- 🎲 **Truly random.** Picks from your whole library, old photos as readily as new ones.
- 🎬 **Videos between photos.** Silent unless you want sound. *New in 1.2*
- 📁 **Any shared folder.** Works with or without a Synology NAS. *New in 1.2*
- 📱 **Set up from your phone.** Scan a QR code instead of typing with the remote.
- 🔌 **Keeps going when the NAS is off.** 150 photos at a time are kept on the TV.

## New in 1.2

**Videos.** A video can play after every 5, 10 or 20 photos. It is shown whole, for up to 15 seconds, 30 seconds or a
minute, or to the end. Sound is off until you switch it on, and so are videos.

![Video settings: how often a video plays, the longest it plays, and sound](docs/videos.png)

**Shared folders.** Show photos and videos from a folder shared by a Windows PC or any NAS (SMB), including the folders
inside it. The app only ever reads the folder.

![Shared folder form with an address, username and password](docs/shared-folder.png)

**Mix the two.** With both Synology Photos and a shared folder set up, choose half from each, every photo equally likely,
or only one of them. If one is off, the other carries on.

![Choice of where photos come from: both, Synology Photos only, or the shared folder only](docs/sources.png)

## All features

**What it shows**

- All photos, or any number of named people, from your Personal Space, the Shared Space or both. Choosing people applies
  to Synology Photos; a plain folder has no names.
- Each photo is equally likely, unless you choose half from each source. A photo of two chosen people counts once.
- An optional earliest date, to leave out older photos.
- PNG files (usually screenshots) are left out.

**How it looks**

- One photo full screen, 1 to 3 framed, or a collage of 3, 4, 5 or 6. The number can also vary at random.
- Each photo stays from 10 seconds to 10 minutes.
- The time and date, optional weather, and optional dimming from 9 PM to 7 AM.

**How it fits in**

- It runs as the TV's own screensaver, alongside Projectivy Launcher, which stays the home screen. It can supply
  Projectivy's wallpaper too.
- A new random set is drawn when all 150 photos have been shown, or after 6 hours. Videos are streamed, so they need the
  NAS or PC to be on.

## More screenshots

**Three photos: two stacked, and one with the other half to itself**

![Two landscape photos stacked beside one tall photo](docs/collage-3.jpg)

**Choose people, or scan the code to use your phone**

![Settings screen with a QR code and a list of people to choose from](docs/settings.png)

**Choose how long each photo stays, and how many show at a time**

![Photos, videos and timing screen with durations from 10 seconds to 10 minutes](docs/photos-and-timing.png)

**The same choices on your phone**

<img src="docs/phone.png" width="320" alt="Phone page with the choice of all photos or chosen people">

The pictures are the app's AI-generated demo scenery, and the names, addresses and logins are made up.

## What you need

- A Google TV or Android TV device with Android 8 or newer.
- On the same network as the TV: a Synology NAS with Synology Photos, or a folder shared by a PC or NAS (SMB 2 or 3).
- To choose by person: people already named in Synology Photos.

It has been used on a Google TV Streamer with Android 14. Other devices should work but have not been tried.
Shared folders have so far been tested only on an emulator with a test server.

## Set up

1. Install the APK from [Releases](https://github.com/LivingRooomLabs/couch-photos/releases/latest) on the TV and open
   **Couch Photos**.
2. Scan the QR code with a phone on the same Wi-Fi, or use the remote. For Synology Photos, enter the NAS address, such as
   `http://192.168.1.20:5000` or `http://synology:5000`, and sign in with your Synology account.
3. Choose **All photos** or **Only people I choose**.
4. Choose the layout and how long photos stay under **Photos, videos and timing**.
5. For a shared folder, enter its address under **Shared folder**, such as `\\192.168.1.20\photos`, with a username and
   password if it needs them. JPEG, HEIC and WebP photos and common video types are used, from folders inside it too.
6. Choose Couch Photos under the TV's Screen saver settings.

Some Google TV devices list only their own screensavers. If Couch Photos is missing there, set it from a computer
connected with adb:

```
adb shell settings put secure screensaver_components com.couchqueue.photos/org.ambienttv.home.PhotoDreamService
```

The released APKs are debug-signed test builds. A copy you build yourself has a different signature, so uninstall one
before installing the other.

## Privacy

- The app talks only to your NAS or shared folder, and to Open-Meteo if weather is switched on. It has no accounts, ads or tracking.
- With **Stay signed in**, the username and password are kept on the TV, encrypted with the TV's own key store.
- The shared folder is only ever read. Its login is kept on the TV in the same encrypted way.
- The phone page works only on your network, only while the settings screen is open, and under a new code each time.
- The phone page and a local `http://` NAS address are not encrypted on your network, so use them only on a network you
  trust.

Synology's photo interface is not officially documented, so a NAS update could need a change here.

## Build

```
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Needs JDK 17 or newer and Android SDK 35. The APK is written to `app/build/outputs/apk/debug/`.

## License

Copyright 2026 LivingRooomLabs. Licensed under the [GNU Affero General Public License, version 3](LICENSE)
(AGPL-3.0-only). You may use, change, share and even sell this software, but if you distribute it, or let others use a
modified version over a network, you must offer them the full source code under the same license. It comes with no
warranty.

Couch Photos is based on [Ambient TV](https://github.com/TheLaughingGod1986/ambient-tv), with its home screen, Plex and
Continue Watching parts removed. The original parts stay under the [Apache License 2.0](LICENSE-APACHE); files changed
from it say so at the top. The fonts, Space Grotesk and IBM Plex Sans, are under the SIL Open Font License
(`app/src/main/assets/fonts`). See [NOTICE](NOTICE) for all credits.

This is an independent project, not endorsed by Synology, Google or Projectivy.

# Couch Photos

A screensaver for Google TV and Android TV that shows random photos from Synology Photos on your own NAS: everything,
or only the people you choose. It works alongside Projectivy Launcher, which stays the home screen.

**[Download the latest APK](https://github.com/LivingRooomLabs/couch-photos/releases/latest)** · Android 8 or newer ·
Free software under the [GNU AGPL-3.0](LICENSE)

![Six photos of different shapes in a collage, with the time and date in the corner](docs/collage-6.jpg)

## What it does

- **All photos, or only the people you choose.** Tick any number of the people named in Synology Photos, from your
  Personal Space, the Shared Space or both.
- **Truly random.** Each photo in the library is equally likely, old or new. A photo of two chosen people counts once.
- **One photo or several.** Show photos full screen, framed, or in a collage of 3 to 6. The number can also vary at
  random.
- **Collages never crop.** Every photo is shown whole, and they change one at a time.
- **You set the pace.** Each photo stays from 10 seconds to 10 minutes.
- **Videos too, if you like.** A video can play after every 5, 10 or 20 photos: whole, for as long as you allow, and
  silent unless you switch sound on. Off until you choose it.
- **A shared folder, with or without Synology Photos.** Photos and videos can also come from a folder shared by a PC or
  any NAS (SMB). With both set up, choose half from each, every photo equally likely, or only one of them.
- **Set it up from your phone.** Scan the QR code on the TV instead of typing with the remote.
- **Works while the NAS is off.** 150 photos at a time are kept on the TV. A new random set is drawn when they have all
  been shown, or after 6 hours. Videos are streamed, so they need the NAS.
- **Optional extras:** evening dimming, an earliest date, weather, and use as Projectivy's wallpaper.

PNG files (usually screenshots) are left out.

## Screenshots

**Three photos: two stacked, and one with the other half to itself**

![Two landscape photos stacked beside one tall photo](docs/collage-3.jpg)

**Choose people, or scan the code to use your phone**

![Settings screen with a QR code and a list of people to choose from](docs/settings.png)

**Choose how long each photo stays, and how many show at a time**

![Photos and timing screen with durations from 10 seconds to 10 minutes](docs/photos-and-timing.png)

**The same choices on your phone**

<img src="docs/phone.png" width="320" alt="Phone page with the choice of all photos or chosen people">

The pictures are the app's AI-generated demo scenery, and the names are made up.

## What you need

- A Google TV or Android TV device with Android 8 or newer.
- On the same network as the TV: a Synology NAS with Synology Photos, or a folder shared by a PC or NAS (SMB 2 or 3).
- To choose by person: people already named in Synology Photos.

It has been used on a Google TV Streamer with Android 14. Other devices should work but have not been tried.
Shared folders have so far been tested only on an emulator with a test server.

## Set up

1. Install the APK from [Releases](https://github.com/LivingRooomLabs/couch-photos/releases/latest) on the TV and open
   **Couch Photos**.
2. Scan the QR code with a phone on the same Wi-Fi, or use the remote. Enter the NAS address, such as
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

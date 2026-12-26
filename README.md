# Couch Photos

A screensaver for Google TV and Android TV that shows random photos from Synology Photos on your own NAS, in
Couch Queue's look. It works alongside Projectivy Launcher, which stays the home screen.

## What it does

- **All photos, or only the people you choose.** Tick any number of the people named in Synology Photos.
- **Random across everything chosen.** Each photo in the library is equally likely, old or new. A photo of two
  chosen people counts once.
- **Personal Space, Shared Space or both.**
- **150 photos at a time** are kept on the TV, so it also works while the NAS is off. A new random set is drawn when
  they have all been shown, or after 6 hours.
- **Full screen, collage or framed.** A collage shows 3 to 6 whole, uncropped photos and
  changes one at a time. The number can also vary at random.
- **You set the pace.** Each photo stays from 10 seconds to 10 minutes. Set this and the layout under **Number of
  photos and timing**.
- **Use your phone.** Scan the QR code on the settings screen to sign in, or to choose people, layout and timing.
  The phone page works on the same network, and only while that screen is open.
- Videos and PNG files (usually screenshots) are left out.
- Optional: evening dimming, an earliest date, weather, and use as Projectivy's wallpaper.

## Set up

1. Install the APK from [Releases](https://github.com/LivingRooomLabs/couch-photos/releases) on the TV and open **Couch Photos**.
2. Scan the QR code with a phone on the same Wi-Fi, or use the remote. Enter the NAS address, such as
   `http://192.168.1.20:5000` or `http://synology:5000`, and sign in.
3. Choose **All photos** or **Only people I choose**.
4. Choose Couch Photos under the TV's Screen saver settings. Some Google TV devices list only their own; then, from a
   computer connected with adb:

       adb shell settings put secure screensaver_components com.couchqueue.photos/org.ambienttv.home.PhotoDreamService

## Privacy

The app talks only to your NAS, and to Open-Meteo if weather is switched on. With "Stay signed in" the username and
password are kept on the TV, encrypted with the TV's own key store. A local `http://` address is not encrypted on
your network.

Synology's photo interface is not officially documented, so a NAS update could need a change here.

## Build

    ./gradlew :app:assembleDebug :app:testDebugUnitTest

Needs JDK 17 or newer and Android SDK 35.

## License

[GNU AGPL-3.0](LICENSE). You may use, change and share this software, but if you distribute it, or run a modified
version as a network service, you must publish your full source code under the same license.

It is based on [Ambient TV](https://github.com/TheLaughingGod1986/ambient-tv), with its home screen, Plex and Continue
Watching parts removed. The original parts stay under the [Apache License 2.0](LICENSE-APACHE); files changed from it
say so at the top. The fonts, Space Grotesk and IBM Plex Sans, are under the SIL Open Font License
(`app/src/main/assets/fonts`). See [NOTICE](NOTICE) for all credits. The app shows the same texts under **Licenses**.

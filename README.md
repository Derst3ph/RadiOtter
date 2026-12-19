# RadiOtter

A simple internet radio without ads or accounts, for Android (including Android Auto) and desktop browsers.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="design/RadiOtter-Logo-Dunkel.png">
  <img src="design/RadiOtter-Logo-Hell.png" alt="RadiOtter" width="420">
</picture>

## Features

- Search stations, filter them by genre and save favourites
- Play your own music files
- Light and dark theme

The desktop version is currently in German only. The Android app still has some German texts.

## Origin

The Android app is a modified version of [AMARadio](https://github.com/ounben/AMARadio)
(as of commit c529ee5d), which in turn builds on [RadioDroid](https://github.com/segler-alex/RadioDroid).
RadiOtter is not an official product of either project. The main changes are listed in [NOTICE.md](NOTICE.md).

Station data comes from [radio-browser.info](https://www.radio-browser.info/), a community-maintained directory.
Station names and logos belong to their respective broadcasters.

## Building the Android app

You need JDK 25 and the Android SDK.

```
cd android
./gradlew assembleFossDebug testFossDebugUnitTest
```

A release build of your own needs your own signing key:

```
keytool -genkeypair -v -keystore radiotter.jks -alias radiotter -keyalg RSA -keysize 4096 -validity 10000
```

Then create `android/keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`,
and run `./gradlew assembleFossRelease`. Never commit keys or passwords.

## Android Auto

Android Auto only shows apps you installed yourself after you allow them:

1. Open **Android Auto** in your phone's settings.
2. Tap **Version** at the bottom several times until developer settings are unlocked.
3. Open the menu (⋮) at the top right, choose **Developer settings** and enable **Unknown sources**.
4. Reconnect your phone to the car.

The exact labels may differ slightly between Android versions.

## Desktop

Windows: download `RadiOtter-PC-*.zip` from the [latest release](https://github.com/Derst3ph/RadiOtter/releases/latest), unpack it and double-click **RadiOtter starten**.

Otherwise: open `pc/index.html` in Edge or Chrome. There is nothing to install.

To also see the title of the song that is playing (Windows), start the app with `pc/RadiOtter.ps1` instead:

```powershell
powershell -ExecutionPolicy Bypass -File pc\RadiOtter.ps1
```

It opens the app in Chrome (or Edge) and runs a small helper on your computer that reads the title from the radio stream, which a web page is not allowed to do.

Started this way, the app also has a **Mini** button: the window shrinks into the bottom right corner and stays on top. **Groß** maximises it again.

## Notes

This is a hobby project: there is no guarantee of support, bug fixes or new features.

## License

[GPL-3.0](LICENSE). The software comes without any warranty.
The logo font is [Work Sans](design/schrift/WorkSans-OFL.txt) (SIL Open Font License).
[Privacy](PRIVACY.md)

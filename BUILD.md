# Building RadiOtter

## Android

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

## Desktop

There is nothing to build. Open `pc/index.html` in Edge or Chrome.

On Windows, `pc/RadiOtter starten.cmd` (or the command below) also starts a small helper that reads the
song title from the radio stream and provides the mini player:

```powershell
powershell -ExecutionPolicy Bypass -File pc\RadiOtter.ps1
```

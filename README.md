# RadiOtter

Ein schlichtes Internetradio ohne Werbung und ohne Konto, für Android (mit Android Auto) und für den PC.

*A simple internet radio without ads or accounts, for Android (incl. Android Auto) and desktop browsers.*

<img src="design/RadiOtter-Logo-Hell.png" alt="RadiOtter" width="420">

## Was es kann

- Sender suchen, nach Genre filtern und als Favoriten merken
- Eigene Musikdateien abspielen
- Helle und dunkle Oberfläche

## Herkunft

Die Android-App ist eine veränderte Version von [AMARadio](https://github.com/ounben/AMARadio)
(Stand: Commit c529ee5d), das selbst auf [RadioDroid](https://github.com/segler-alex/RadioDroid) aufbaut.
RadiOtter ist kein offizielles Angebot dieser Projekte. Die wichtigsten Änderungen stehen in [NOTICE.md](NOTICE.md).

Die Senderdaten kommen von [radio-browser.info](https://www.radio-browser.info/), einem von der Community gepflegten
Verzeichnis. Sendernamen und Senderlogos gehören den jeweiligen Anbietern.

## Android bauen

Benötigt: JDK 25 und das Android SDK.

```
cd android
./gradlew assembleFossDebug testFossDebugUnitTest
```

Für eine eigene Release-Version braucht es einen eigenen Schlüssel:

```
keytool -genkeypair -v -keystore radiotter.jks -alias radiotter -keyalg RSA -keysize 4096 -validity 10000
```

Danach `android/keystore.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` anlegen
und `./gradlew assembleFossRelease` ausführen. Schlüssel und Passwörter gehören nicht ins Repository.

## Android Auto

Selbst installierte Apps zeigt Android Auto erst an, wenn du sie freigibst:

1. In den Einstellungen deines Handys **Android Auto** öffnen.
2. Ganz unten mehrmals auf **Version** tippen, bis die Entwicklereinstellungen freigeschaltet sind.
3. Oben rechts im Menü (⋮) die **Entwicklereinstellungen** öffnen und **Unbekannte Quellen** einschalten.
4. Das Handy neu mit dem Auto verbinden.

Je nach Android-Version können die Bezeichnungen leicht abweichen.

## PC

`pc/index.html` in Edge oder Chrome öffnen. Es ist nichts zu installieren.

## Hinweise

Ein Freizeitprojekt: Es gibt keinen Anspruch auf Support, Fehlerbehebung oder neue Funktionen.

## Lizenz

[GPL-3.0](LICENSE). Die Software wird ohne jede Gewährleistung bereitgestellt.
Die Schrift im Logo ist [Work Sans](design/schrift/WorkSans-OFL.txt) (SIL Open Font License).
[Datenschutz](PRIVACY.md)

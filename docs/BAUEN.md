# FloraSpec Android bauen

Voraussetzungen: JDK 17+ (z. B. die JBR aus Android Studio), Android SDK mit Plattform 37.2 und Build-Tools 37.

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest      # Unit-Tests (Bildauswertung, Referenz, Wachstum, Speicher)
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk (App-ID …floraspec.debug)
./gradlew assembleRelease        # signiertes Release-APK
```

## Signierung

Release-APKs werden mit einem Schlüssel signiert, der **nicht** im Repo liegt:
`~/Android/schluessel/planty-release.properties` mit

```
storeFile=/pfad/zu/planty-release.jks
storePassword=…
keyAlias=floraspec
keyPassword=…
```

Ohne diese Datei entsteht ein unsigniertes Release-APK. Den Schlüssel unbedingt sichern: Updates lassen sich nur
mit demselben Schlüssel über eine installierte App installieren.

## Versionen

`versionName` folgt 0.0.x während der Beta; `versionCode` wird bei jedem Release um 1 erhöht.

## Pflanzenprofile

`app/src/main/assets/pflanzenprofile/*.json` sind Kopien aus der PC-Version
(`floraspec/pflanzenprofile_eingebaut`, gleiches Format `floraspec_profil` 2). Bei Änderungen dort hierher
kopieren; `cannabis.json` ist am PC im Code eingebaut und wurde daraus erzeugt. `ProfileTest` prüft alle Dateien.

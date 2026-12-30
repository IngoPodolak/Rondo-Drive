# Rondo Drive

Eigene Navigations-App für Android und Android Auto: eigene Karte, Zielführung mit
Spur- und Schilderführung, Zwischenstopps, Routen von Google oder TomTom im
Vergleich, Haus-Steuerung und Ladeplanung über Home Assistant, Musik und Podcasts.

Arbeitstitel; in Entwicklung.

## Bauen
GitHub Actions baut bei jedem Push nach `main` die App, prüft sie im Emulator und
legt APK, Play-Paket und `version.json` im Zweig `ablage` ab. Die App lädt neue
Versionen über diesen Zweig selbst nach.

## Signierung
Der feste Schlüssel unter `signing/rondo.jks` dient nur dazu, dass die
In-App-Updates zusammenpassen – er ist kein Geheimnis und nicht für den Play
Store gedacht. Für einen eigenen Schlüssel `RP_KEYSTORE` (Base64) und
`RP_KEYSTORE_PW` als Repository-Secrets setzen.

## Karten und Daten
Karte: OpenFreeMap (© OpenMapTiles, Daten © OpenStreetMap-Mitwirkende). Suche:
Photon. Routen: Google Maps, TomTom oder FOSSGIS. Verkehr: © TomTom.

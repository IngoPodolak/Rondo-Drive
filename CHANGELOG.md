## 0.3.18
- „Andere Routen“ während der Fahrt werden jetzt als Linien auf der Karte angezeigt; die Karte zoomt heraus, bis du eine auswählst oder schließt

## 0.3.17
- Ortskarte: eigener „Fotos“-Eintrag öffnet die Galerie als Raster zum Durchblättern (wie bei Google Maps)

## 0.3.16
- Google „Prüfen“ testet jetzt auch die Fotos/Infos (Places API New) und sagt genau, was fehlt (z. B. „Places API (New) nicht aktiviert“ oder „Zahlungskonto fehlt“)

## 0.3.15
- Ortsinfos/Fotos von Google auf die neue „Places API (New)“ umgestellt (die alte Places API funktioniert für neue Schlüssel nicht mehr). In den Einstellungen Link und Hinweis angepasst: in der Google Cloud Console die „Places API (New)“ aktivieren.

## 0.3.14
- TomTom-„Schlüssel holen“ zeigt jetzt auf MyTomTom (my.tomtom.com/keys); altes Entwicklerportal wurde abgelöst. TomTom bleibt optional.

## 0.3.13
- Home-Assistant-Login: lokale IP wird jetzt als http geöffnet (vorher https ohne Port → SSL-Fehler); Port so wie eingegeben (Standard 80, z. B. :8123 anhängen); Domain weiter als https

## 0.3.12
- „Zentrieren“-Button in der Startansicht saß auf der unteren Tab-Leiste – sitzt jetzt sauber darüber

## 0.3.11
- Einstellungen → Konten: „Schlüssel holen“ für TomTom (Entwicklerportal) und direkter Link zum Aktivieren der Places API bei Google, plus kurze Hinweise, wo man den Schlüssel bekommt

## 0.3.10
- Einstellungen: Tastatur blieb beim Tippen in die Schlüssel-/Login-Felder (Google, TomTom, Home Assistant) nicht offen – behoben (Seite baut sich beim Öffnen der Tastatur nicht mehr neu auf)

## 0.3.9
- Ortsansicht wie bei Google Maps: Fotos, Bewertung, Rezensionen, Öffnungszeiten, Website und Ausstattung über Google Places (eigener Schlüssel, mit Google-Hinweis); Lücken aus OpenStreetMap
- Eigene, private Bewertung mit Sternen und Notiz je Ort
- Freitext-Suche zeigt die Treffer als Pins auf der Karte mit Ergebnisliste; Ort erst anzeigen, Navigation optional
- Hinweis: beliebte Zeiten und strukturierte Speisekarte gibt die Google-Places-API nicht her; Speisekarte als Link auf die Website

## 0.3.8
- DKV-Anmeldung und Bezahl-/Rechnungsabruf über die ausgelesene DKV-App-Kennung aus dem Build genommen (Dateien liegen als Ablage in app/dkv-login-disabled/)
- DKV-Tankstellen weiter auf der Karte (OpenStreetMap), Filter für Kraftstoff, DKV und APP&GO, Sprung zum Bezahlen in die offizielle DKV App bleibt
- Android Auto: Kompatibilität auf Stufe 1 gesenkt, damit die App in mehr Autos im Launcher erscheint

## 0.3.7
- DKV-Anmeldung direkt in Rondo Drive (nur die Anmeldeseite von DKV), danach kommt die Tankstellensuche aus der DKV-Suche, mit APP&GO laut DKV; ohne Anmeldung oder bei Störung wie bisher aus OpenStreetMap
- Tank- und Ladevorgänge sowie Rechnungen öffnen sich als DKV-Seiten in Rondo Drive, angemeldet über das DKV-Konto

## 0.3.6
- DKV Mobility: Tankstellensuche auf der Karte mit Filtern für DKV, APP&GO, Kraftstoff (Diesel, Super, E10, AdBlue, LPG) und Ladesäulen
- Bezahlen mit DKV APP&GO startet die DKV App an der gewählten Tankstelle; danach fragt Rondo Drive, ob es geklappt hat
- Einstellungen > DKV Mobility: bei DKV anmelden, Rechnungen im DKV-Portal ansehen und als PDF laden, Filter voreinstellen, letzte Bezahlvorgänge

## 0.3.5
- Android Auto: App wird jetzt in jedem Auto angezeigt (alle Hosts zugelassen)

## 0.3.4
- Eingebaute Podcasts entfernt (läuft über YouTube Music); dadurch ist Rondo Drive in Android Auto eine reine Navi-App und zeigt die Karte

## 0.3.3
- Eigenes Repo rondo-drive; In-App-Updates laufen jetzt von hier

## 0.3.2
- Android-Auto-Ansicht nach den Entwürfen: Startkachel mit nächstem Ziel, Fortschrittsleiste mit Staus, Tempo, Schild, Stau- und Blitzerhinweis auf der Karte

## 0.3.1
- Google-Routen mit Verkehr, verglichen mit TomTom (eigener Google-Schlüssel nötig)
- Tanken: nur DKV oder nur DKV mit Handyzahlung anzeigen
- Komplett neue Oberfläche: Start, Suche, Orte, Routen, Navigation, Haus, Musik, Gemerkt und Einstellungen
- Orte in der Nähe und entlang der Route: Laden, Parken, Essen, Einkaufen, Tanken, Kaffee
- Taste „Zwischenstopp“ am Handy und im Auto: WC kostenlos oder kostenpflichtig, Essen nach Kette, Supermarkt, Tanken, Laden – jeweils die nächsten drei an der Strecke mit Fahrzeit, Entfernung und Umweg
- Maut, Autobahn oder Fähre meiden, Abbiegeliste, Ankunft teilen, Parkplatz merken
- Akkustand am Ziel
- Musik: läuft gerade steuern, YouTube-Music-Playlists starten, Podcasts abonnieren, hören und laden

## 0.2.0
- Updates kommen jetzt direkt in der App
- „Zentrieren“ statt „Mitte“, neue Ansichten: Fahrtrichtung, von oben, Norden oben, ganze Route
- Kompass auf der Karte; im Stand dreht sich der Pfeil mit dem Handy
- Kartenstile und helles, dunkles oder schwarzes Design
- Verkehrslage auf der Karte (mit TomTom-Schlüssel)

## 0.1.0
- Erste Testversion

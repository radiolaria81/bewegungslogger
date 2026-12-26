# Bewegungslogger

Zeichnet den ganzen Tag Bewegungsdaten auf und legt sie stundenweise als JSON-Lines in
einen Ordner, den die Nextcloud-App synchronisiert. **Die App wertet nichts aus** – ob
Gehen, Rad oder Auto, entscheidet später die lokale KI. Kein Google, keine Bibliotheken.

## Logik

| Quelle | Wann |
|---|---|
| Schrittzähler | immer |
| GPS (alle 5 s) + Beschleunigungssensor (25 Hz) | nur wenn **kein ortsfestes WLAN** verbunden **und** Bewegung erkannt |

- Bewegung = Significant-Motion-Sensor löst aus **oder** ≥ 15 Schritte im laufenden Intervall.
- GPS geht aus, sobald ein ortsfestes WLAN verbunden ist **oder** 1 min lang keine Bewegung
  (Bewegung dabei: GPS-Geschwindigkeit ≥ 1 m/s, ≥ 100 m Ortswechsel, oder ≥ 30 Schritte/Intervall).
- Ortsfeste WLANs werden am Namen (SSID) erkannt, alle Zugangspunkte (2,4/5 GHz, Repeater, Mesh) zählen mit.
  Verschwindet das ortsfeste WLAN, gilt das erst nach 60 s ohne Rückkehr (Zugangspunktwechsel, kurze Aussetzer).
  Ausnahme (ab 1.0.4): Meldet der Significant-Motion-Sensor Bewegung und ist kein WLAN mehr verbunden, gilt sofort
  „unterwegs“ – die 60-s-Wartezeit läuft im Tiefschlaf nicht weiter, sonst startet GPS erst am Ziel.
- Ab 1.0.5: Verschwindet das ortsfeste WLAN, hält die App das Gerät die 60 s wach und startet danach sofort GPS
  (endet nach 1 min ohne Bewegung von selbst). Weckender Schrittzähler wird genutzt, wenn vorhanden; Schritte bei
  „ortsfest“ lösen eine WLAN-Prüfung aus. Solange ortsfest, weckt zusätzlich ein Alarm etwa alle 10 min (Rückfall).
  Der Significant-Motion-Sensor wird bei jedem Takt neu angemeldet, falls die Anmeldung verloren ging.

Alle Schwellen stehen als Konstanten oben in `LoggerService.kt`. Sie sind gewählte Startwerte,
nicht kalibriert.

## Aufräumen auf dem Handy (ab 1.0.6)

Einmal täglich löscht die App im Zielordner eigene Dateien (`bewegung_….jsonl`, `baro_roh_….csv`), deren Datum im
Namen mehr als 14 Tage zurückliegt. Andere Dateien bleiben unberührt. Voraussetzung: Die Dateien werden per
„Automatisch hochladen“ zum Server kopiert. Bei einem synchronisierten Ordner würden sie auch dort gelöscht.

## Datenformat

Datei pro Stunde, z. B. `bewegung_2026-10-17_14+0200.jsonl` (Versatz zu UTC im Namen, damit die
doppelte Stunde bei der Zeitumstellung eindeutig ist). Eine abgeschlossene Datei wird nie mehr
verändert. Die laufende Stunde bleibt intern, bis sie vorbei ist.

Eine Zeile pro Intervall (Takt 1 min; schläft das Gerät, kann ein Intervall länger sein –
deshalb Start und Ende):

```json
{"v":1,"start":"2026-10-17T14:03:00+02:00","end":"2026-10-17T14:04:00+02:00",
 "start_ms":1792245780000,"end_ms":1792245840000,
 "steps":112,"stationary_wifi":false,"gps_on":true,"sig_motion":0,"batt":81,
 "gps":[{"t":1792245785000,"lat":54.0887,"lon":12.1405,"acc":6.0,"spd":1.42,"alt":21.3}],
 "acc":{"n":1500,"hz":25.0,"mean":10.12,"sd":2.31,"f_dom":1.86,"peak_ratio":0.41}}
```

| Feld | Bedeutung |
|---|---|
| `steps` | Schritte im Intervall; `null` = kein Schrittzähler/keine Berechtigung |
| `stationary_wifi` | ortsfestes WLAN verbunden |
| `gps_on` | GPS war im Intervall (zeitweise) an |
| `sig_motion` | Auslösungen des Significant-Motion-Sensors |
| `gps[]` | Rohpunkte: Zeit (ms), Lage, Genauigkeit (m), Geschwindigkeit (m/s, Doppler), Höhe |
| `hpa` | Luftdruck-Mittel des Intervalls (hPa), nur wenn das Handy ein Barometer hat; außerhalb ortsfester WLANs und noch 3 min nach dem Verbinden (Treppenhaus) |
| `hpa_end` | letzter Luftdruckwert des Intervalls (hPa) |
| `sig_aktiv` | ab 1.0.5: Significant-Motion-Sensor ist angemeldet (false = ausgefallen) |
| `schritt_weckend` | ab 1.0.5: Schrittzähler weckt das Gerät |
| `wlan_weg` | ab 1.0.5: Zeitpunkt, zu dem die App das Verschwinden des ortsfesten WLANs bemerkt hat (nur wenn im Intervall) |
| `steig_max` | schnellster Anstieg im Intervall (m/s, über 10 s). Fehlt, wenn keine 10 s Messwerte vorlagen. Achtung: Treppe und Radfahren lieferten 0,7–1,0 m/s (21.10.2026) – als Fahrstuhl-Merkmal noch nicht brauchbar, siehe Kalibrierung |
| `acc` | nur bei GPS an: Betrag der Beschleunigung, Mittel/Std.-Abw. (m/s²), vorherrschende Frequenz 0,5–5 Hz und ihr Leistungsanteil |

Fehlende Zeilen = App lief nicht.

## Einrichtung am Handy

1. APK aus den GitHub-Releases installieren.
2. Beim ersten Start erscheint die Einrichtung: Berechtigungen, Standort „Immer zulassen“,
   Zielordner (den Ordner, den die Nextcloud-App hochlädt), Akku-Optimierung aus → „Fertig“.
   Beim Xperia zusätzlich STAMINA-Modus für die App ausnehmen, falls aktiv.
   Wird später etwas entzogen, zeigt die Hauptansicht einen Hinweis; ⚙ öffnet die Einrichtung jederzeit.
3. „Aufzeichnung starten“.
4. Zu Hause „Aktuelles WLAN als ortsfest eintragen“. Entfernen geht in der Einrichtung.

„Logdatei jetzt erstellen“ schließt die laufende Stunde sofort als Teildatei ab
(`bewegung_2026-10-17_14+0200_teil-143205.jsonl`) und exportiert sie mit allen abgeschlossenen
Stunden. Was danach in derselben Stunde aufgezeichnet wird, kommt zum Stundenende in die normale
Stundendatei – keine Doppelungen, keine nachträglich geänderten Dateien.

Nach Neustart oder App-Update startet die Aufzeichnung von selbst wieder, wenn sie an war.

## Bauen

GitHub Actions baut bei jedem Push auf `main`. Ein Release (`v0.2.0` usw.) mit der APK entsteht nur,
wenn sich die Versionsnummer in der Datei `VERSION` ändert (Major.Minor.Patch); sonst liegt die APK
nur als Artefakt am Workflow-Lauf.
Signiert wird mit `app/signing.jks` aus dem Repo, damit Updates sich über die alte Version
installieren lassen. Das ist nur in einem **privaten** Repo vertretbar.

Lokal: `./gradlew assembleRelease` (Android SDK nötig).

## Kalibrierung Luftdruck (ab 1.0.3)

Karte „Kalibrierung Luftdruck“ in der App. Solange sie läuft, ist das Barometer immer an (auch im ortsfesten WLAN),
mit höchster Rate und ohne Pufferung; ein Wake-Lock hält das Gerät wach. Spätestens nach 2 h endet sie von selbst.
Beim Beginn einer Tätigkeit den passenden Knopf antippen (Treppe, Fahrstuhl, Rad, Stand), danach „Ende“.

Beim Stoppen wird `baro_roh_YYYY-MM-DD_HHMM.csv` in den Zielordner exportiert:

```
t_ms,typ,wert
1792650000123,p,1007.8312     Luftdruck (hPa)
1792650000456,s,123456        Schrittzähler-Gesamtstand
1792650001000,m,Treppe        Markierung (auch Start/Stopp)
```

Die normale Aufzeichnung läuft unverändert weiter.

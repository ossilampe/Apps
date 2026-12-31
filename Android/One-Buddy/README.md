<p align="right"><b>Deutsch</b> · <a href="README.en.md">English</a></p>

<p align="center"><img src="symbol.svg" width="96" alt="Logo von One-Buddy"></p>

# One-Buddy für Android

Die App zu **[One-Buddy](https://github.com/ossilampe/Docker/tree/main/One-Copilot)**: Links, Listen, Aufgaben, Termine, Notizen und Kalender von deinem eigenen Server auf dem Handy. **Alles bleibt auch ohne Verbindung lesbar**, und im Laden hakst du den Einkauf offline ab. Kostenlos und ohne Werbung.

Version 0.4.4 · Entwickelt von [ossilampe](https://github.com/ossilampe) · Freie Software unter der [AGPL-3.0](#lizenz)

*Bis Dezember 2026 hieß die App „One Copilot“.*

**[APK herunterladen](versionen/One-Buddy-0.4.4.apk)** · [alle Versionen](versionen)

> [!IMPORTANT]
> Die App braucht einen eigenen Server mit **[One-Buddy für Docker](https://github.com/ossilampe/Docker/tree/main/One-Copilot)**. Richte den zuerst ein.

| Übersicht | Einkaufsliste | Ohne Verbindung | Kalender |
|:---:|:---:|:---:|:---:|
| ![Übersicht](bilder/uebersicht.png) | ![Einkaufsliste](bilder/einkauf.png) | ![Ohne Verbindung](bilder/offline.png) | ![Kalender](bilder/kalender.png) |

*Alle Bilder zeigen erfundene Beispieldaten.*

## Inhalt

- [Was die App kann](#was-die-app-kann)
- [Installieren](#installieren)
- [Anmelden](#anmelden)
- [Einkaufsliste Schritt für Schritt](#einkaufsliste-schritt-für-schritt)
- [Ohne Verbindung](#ohne-verbindung)
- [Weitere Bilder](#weitere-bilder)
- [Gut zu wissen](#gut-zu-wissen)
- [Hilfe bei Problemen](#hilfe-bei-problemen)
- [Selbst bauen](#selbst-bauen)
- [Lizenz](#lizenz)

## Was die App kann

- **Alles auf einen Blick:** Übersicht mit Links, Listen, ToDo, Terminen, Notizen und Kalender, in deiner Reihenfolge und deinen Farben
- **Offline lesen:** Die App speichert alles auf dem Handy und zeigt Datum und Uhrzeit der letzten Synchronisierung
- **Einkaufen:** Kacheln antippen, auch ohne Netz. Schon einmal gekaufte Artikel setzt du mit einem Tipp wieder auf die Liste
- **Anlegen und ändern:** Notizen, Listen, Aufgaben, Termine und Links, dazu Archiv mit Wiederherstellen
- **Suchen** in allem, auch offline
- **Termine** täglich, wöchentlich oder alle, **Kalender** als Monat oder Liste
- **Keine verlorenen Änderungen:** Wurde ein Eintrag inzwischen woanders geändert, fragt die App, welche Fassung gelten soll
- **Sprachen:** Deutsch, Englisch, Französisch, Italienisch, Niederländisch, Schwedisch
- **Design:** hell, dunkel oder wie das Gerät

## Installieren

**Voraussetzungen:** Android 8 oder neuer und ein Server mit One-Buddy ab Version 1.6.0. Für Einkaufslisten ist 1.12.0 nötig, am besten nimmst du die neueste.

1. Die Datei [One-Buddy-0.4.4.apk](versionen/One-Buddy-0.4.4.apk) auf dem Handy öffnen und herunterladen.
2. Die geladene Datei antippen.
3. Fragt Android nach „Unbekannte Apps installieren“, erlaubst du das für den Browser oder die Dateien-App. Danach kannst du es wieder ausschalten.

Neuere Versionen installierst du einfach darüber. Anmeldung und Daten bleiben erhalten.

## Anmelden

<img src="bilder/anmelden.png" width="260" align="right" alt="Anmeldung">

1. Das Handy mit dem WLAN zu Hause verbinden, unterwegs mit deinem VPN.
2. **Serveradresse** eintragen, dieselbe wie im Browser, zum Beispiel `192.168.1.10:8098`.
3. **Benutzername** und **Passwort** wie im Browser eingeben und auf **Anmelden** tippen.

Dein Passwort wird nicht gespeichert. Die App merkt sich nur einen verschlüsselten Zugang, der 90 Tage gilt. Danach meldest du dich neu an, die gespeicherten Daten bleiben so lange sichtbar.

`http://` ohne Verschlüsselung erlaubt die App nur bei Adressen im Heimnetz oder VPN. Für Adressen im Internet verlangt sie `https://`.

Handy verloren? Im Browser unter **Einstellungen → API-Zugang** sperrst du den Zugang der App.

<br clear="right">

## Einkaufsliste Schritt für Schritt

| 1. Antippen | 2. Schon einmal gekauft | 3. Bearbeiten |
|:---:|:---:|:---:|
| ![Einkaufsliste](bilder/einkauf.png) | ![Schon einmal gekauft](bilder/gekauft.png) | ![Bearbeiten](bilder/bearbeiten.png) |

1. **Artikel eintragen:** Oben hineinschreiben, auch mehrere auf einmal: `2 l Milch, Brot`.
2. **Im Laden antippen:** Der Artikel wandert ausgegraut in „Im Einkaufswagen“. Noch einmal antippen holt ihn zurück.
3. **Einkauf abschließen** räumt den Wagen leer. Was noch offen ist, bleibt stehen.
4. **Schon einmal gekauft:** Der Bereich öffnet sich, wenn du oben ins Feld tippst, Häufiges zuerst. Antippen setzt den Artikel wieder auf die Liste, „Fertig“ schließt den Bereich.
5. **Löschen:** „Bearbeiten“ ganz unten in diesem Bereich gibt jeder Kachel ein Löschen-Symbol.
6. **Menge oder Abteilung ändern:** lange auf eine Kachel drücken.

Umbenennen, Anheften und Archiv stehen oben rechts unter den drei Punkten.

## Ohne Verbindung

| Geht offline | Braucht die Verbindung |
|---|---|
| alles ansehen, auch lange Notizen | anlegen, ändern, löschen |
| suchen | Artikel hinzufügen, „Einkauf abschließen“ |
| Artikel in Einkaufslisten antippen, wird später übertragen | Archiv leeren und wiederherstellen |

- Oben steht rot „Keine Verbindung“ mit Datum und Uhrzeit der letzten Synchronisierung.
- Bricht die Verbindung beim Schreiben weg, bleibt dein Text als Entwurf erhalten.
- Ist der Server wieder da, gleicht die geöffnete App innerhalb von etwa 30 Sekunden von selbst ab. Schneller geht es mit **Erneut** oder durch Herunterziehen.

## Weitere Bilder

| Links | ToDo | Termine | Notizen |
|:---:|:---:|:---:|:---:|
| ![Links](bilder/links.png) | ![ToDo](bilder/todo.png) | ![Termine](bilder/termine.png) | ![Notizen](bilder/notizen.png) |

| Notiz lesen | Menü | Übersicht hell | Einkauf hell |
|:---:|:---:|:---:|:---:|
| ![Notiz](bilder/notiz.png) | ![Menü](bilder/menue.png) | ![Helles Design](bilder/hell.png) | ![Einkaufsliste hell](bilder/einkauf-hell.png) |

## Gut zu wissen

- Kategorien, Kalender, Farben und Reihenfolge stellst du im Browser ein, die App übernimmt sie.
- Entfernst du einen Artikel aus „Schon einmal gekauft“, verschwindet er dort nur auf diesem Handy.
- Es gibt keine Erinnerungen, und bei geschlossener App läuft kein Abgleich.
- **Datenschutz:** Die App spricht nur mit deinem Server. Es gibt keine Werbung und keine Auswertung.

## Hilfe bei Problemen

| Problem | Lösung |
|---|---|
| Server nicht gefunden | Handy ins Heimnetz oder VPN, Adresse mit Port eintragen, im Handy-Browser dieselbe Adresse probieren |
| Die App verlangt `https://` | die Adresse liegt nicht im Heimnetz, dann ist Verschlüsselung Pflicht |
| Die App meldet eine zu alte Version | [One-Buddy auf dem Server aktualisieren](https://github.com/ossilampe/Docker/tree/main/One-Copilot#aktualisieren-und-sichern) |
| „App nicht installiert“ | eine Fassung mit anderer Signatur ist schon da, zum Beispiel selbst gebaut. Erst deinstallieren, die Daten liegen auf dem Server |

Fehler gefunden oder eine Idee? Schreib ein [Issue](https://github.com/ossilampe/Apps/issues) oder an [copilot.ossilampe@gmail.com](mailto:copilot.ossilampe@gmail.com?subject=One-Buddy).

## Selbst bauen

Kotlin mit Jetpack Compose. Den Ordner mit Android Studio öffnen oder:

```bash
./gradlew testDebugUnitTest assembleDebug
```

- Der Schlüssel zum Signieren liegt außerhalb des Projekts. Ohne ihn bleibt die Release-APK unsigniert.
- Die Texte stehen fertig in `app/src/main/res`. `werkzeuge/texte.py` erzeugt sie aus den Texten des Containers und braucht dafür weitere Projektordner.
- Zum Ausprobieren im Emulator startet `tests/demo.py` aus dem [Docker-Projekt](https://github.com/ossilampe/Docker/tree/main/One-Copilot#für-entwickler) einen Server mit Beispieldaten. Die Adresse im Emulator ist dann `10.0.2.2:8098`.

## Lizenz

Copyright © 2026 ossilampe

Die App steht unter der **[GNU Affero General Public License 3.0](LICENSE)** (AGPL-3.0). Sie gilt für diesen Ordner. Du darfst die App nutzen, ändern, an dich anpassen und weitergeben. Gibst du eine geänderte Fassung weiter, musst du deinen Quellcode unter derselben Lizenz offenlegen und den Urheberhinweis erhalten. Es gibt keine Garantie. Verbindlich ist der Text in [LICENSE](LICENSE).

Verwendete freie Software: AndroidX, Jetpack Compose, Kotlin und OkHttp (Apache License 2.0).

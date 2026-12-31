![PartMate for Part-DB](store/grafik/titelgrafik-1024x500.png)

# PartMate for Part-DB

Entwickelt von [ossilampe](https://github.com/ossilampe).

Bis Version 1.5.4 hieß die App „Copilot for PartDB“. Ältere Versionen tragen noch diesen Namen.

Deine elektronischen Bauteile direkt am Handy: Die App verbindet sich mit deiner eigenen [Part-DB](https://github.com/Part-DB/Part-DB-server) und lässt sich mit dem Daumen bedienen. Kostenlos und ohne Werbung.

| Suchen | Bauteil | Bestand ändern | Datenblätter |
|:---:|:---:|:---:|:---:|
| ![Suche](store/bildschirmfotos/de-1.png) | ![Bauteil](store/bildschirmfotos/de-2.png) | ![Bestand ändern](store/bildschirmfotos/de-3.png) | ![Datenblätter und Werte](store/bildschirmfotos/de-4.png) |

Alle Bilder zeigen erfundene Demo-Bauteile.

## Was die App kann

- **Suchen** nach Name, Nummer, Beschreibung und Schlagwort
- **Scannen** von Part-DB-Etiketten (QR-Code und Barcode) und vielen Händleretiketten
- **Stöbern** in Kategorien, Lagerorten, Herstellern und Bauformen: alle Ebenen in einer Liste, mit Filter und antippbarem Pfad
- **Bestand ändern:** entnehmen und einlagern, jede Änderung steht im Verlauf von Part-DB
- **Datenblätter** öffnen oder im Internet suchen
- **Übersicht** der Bauteile, die zur Neige gehen
- **Demo** mit erfundenen Bauteilen, ganz ohne Server
- **Sprachen:** Deutsch, Englisch, Französisch, Italienisch, Niederländisch, Schwedisch
- **Design:** hell, dunkel oder wie das Gerät

Neue Bauteile werden bisher in Part-DB selbst angelegt.

## Herunterladen

Die neueste Version ist [1.5.5](versionen/PartMate-for-Part-DB-1.5.5.apk). Alle Versionen stehen unter [Versionen](versionen).

## Voraussetzungen

- Android 8 oder neuer
- eine eigene Part-DB mit API und ein API-Token (Stufe „Bearbeiten“, zum Nachschauen genügt „Nur Lesen“)
- eine Adresse mit `https://`; `http://` erlaubt die App nur im Heimnetz

## Bauen

Mit Android Studio öffnen oder:

```
./gradlew testDebugUnitTest assembleDebug
```

- Wer möchte, trägt in `local.properties` mit `partdb.server=https://…` seine Adresse ein. Sie wird nur in der Testversion vorbelegt.
- Der Schlüssel zum Signieren liegt außerhalb des Projekts. Ohne ihn bleibt die Store-Datei unsigniert.
- `testserver/server.py` stellt eine Part-DB mit erfundenen Daten für den Emulator nach.

## Danke

Danke an Jan Böhmer, der Part-DB entwickelt und pflegt, an Christoph Lechner und K. Jacobs, auf deren ursprünglichem Part-DB es aufbaut, und an alle, die zum Projekt beitragen.

Dies ist eine inoffizielle App. Sie stammt nicht vom Part-DB-Projekt und steht in keiner Verbindung dazu.

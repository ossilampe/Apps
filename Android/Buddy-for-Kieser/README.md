<img src="symbol-512.png" width="96" alt="Buddy for Kieser">

# Buddy for Kieser

Entwickelt von [ossilampe](https://github.com/ossilampe). · [English](README.en.md)

Bis Ende 2026 hieß die App „Copilot for Kieser“. Ältere Versionen tragen noch diesen Namen.

Dein Trainingsbegleiter fürs Krafttraining an Kieser-Geräten, auf dem **Android-Handy** und auf der **Samsung-Uhr**. Die App führt dich von Gerät zu Gerät, zählt die Zeit, sagt sie an und hält fest, was du geschafft hast. Kostenlos und ohne Werbung.

> **Bald werden Tester gesucht.** Danach soll die App im Google Play Store erscheinen und eventuell auch im Galaxy Store von Samsung. Wer mitmachen möchte, schreibt an [copilot.ossilampe@gmail.com](mailto:copilot.ossilampe@gmail.com?subject=Buddy%20for%20Kieser%20testen).

| Am Handy | An der Uhr |
|:---:|:---:|
| ![Training am Handy](videos/handy-training.gif) | ![Training an der Uhr](videos/uhr-training.gif) |
| [Video ansehen](videos/handy-training.mp4) | [Video ansehen](videos/uhr-training.mp4) |

Alle Bilder und Videos zeigen erfundene Beispieldaten.

## Am Handy

| Start | Training | Auswertung | Geschafft |
|:---:|:---:|:---:|:---:|
| ![Start](bilder/handy-start.png) | ![Training](bilder/handy-training.png) | ![Auswertung](bilder/handy-ergebnis.png) | ![Pokal](bilder/handy-pokal.png) |

| Geräte | Gerätekatalog | Verlauf | Details |
|:---:|:---:|:---:|:---:|
| ![Geräte](bilder/handy-geraete.png) | ![Katalog](bilder/handy-katalog.png) | ![Verlauf](bilder/handy-verlauf.png) | ![Details](bilder/handy-details.png) |

| Menü | Messwerte wählen | Einstellungen Training | Dunkel |
|:---:|:---:|:---:|:---:|
| ![Menü](bilder/handy-menue.png) | ![Biometrische Einstellungen](bilder/handy-bio.png) | ![Einstellungen Training](bilder/handy-einstellungen.png) | ![Dunkles Design](bilder/handy-dunkel.png) |

**Das kann die Handy-App**

- **Geräte einrichten:** Katalog mit 50 Geräten und eigenen Symbolen, dazu eigene Geräte. Gewicht, Sitz, Lehne und Hinweise stehen dabei
- **Training mit Ring:** Der Ring leert sich mit der Zeit. Ein zweiter Ring zeigt den Takt 4-2-4-2 und die Bewegung, zum Beispiel „Drücken“
- **Ansagen und Töne:** alle 20 Sekunden eine Ansage, in den letzten Sekunden ein Piepsen, das lauter wird. Stimme, Tonhöhe und Tempo sind wählbar
- **Gerät besetzt?** Du ziehst einfach ein anderes vor
- **Vorschlag fürs nächste Mal:** mehr oder weniger Gewicht, je nach geschaffter Zeit
- **Verlauf** nach Tag und nach Gerät, mit Zeit, Puls und Pulskurve
- **PDF-Export** der ausgewählten Trainings, zum Beispiel für den Trainer
- **Import** früherer Trainings von der Papierkarte über eine Tabelle
- **Einstellungen** getrennt für App, Uhr und Training
- **Hell, dunkel** oder wie das Gerät, vier Farben
- **Sechs Sprachen:** Deutsch, Englisch, Französisch, Italienisch, Niederländisch, Schwedisch

## An der Uhr

| Start | Training | Auswertung | Gerät wählen | Geschafft |
|:---:|:---:|:---:|:---:|:---:|
| ![Start](bilder/uhr-start.png) | ![Training](bilder/uhr-training.png) | ![Auswertung](bilder/uhr-ergebnis.png) | ![Gerät wählen](bilder/uhr-waehlen.png) | ![Pokal](bilder/uhr-pokal.png) |

**Das kann die Uhr-App**

- **Training ohne Handy:** Der Plan liegt auf der Uhr, das Handy kann im Spind bleiben
- **Puls und Kalorien** werden beim Training gemessen. Du wählst, was gemessen und was angezeigt wird
- **Gleiche Ringe** für Zeit und Takt wie am Handy, dazu Vibration
- **Ansagen** mit der Stimme, die du am Handy ausgesucht hast
- **Das Display bleibt an**, solange du trainierst
- **Nach jedem Gerät** siehst du die Auswertung und wählst das nächste Gerät
- **Automatischer Abgleich:** Jedes fertige Gerät landet im Verlauf am Handy
- **Pokal und Konfetti**, wenn alle Geräte geschafft sind

Hauttemperatur ist in Vorbereitung. Sie braucht zuerst eine Freigabe von Samsung und ist deshalb in den Downloads nicht enthalten.

## Herunterladen

Die neueste Version ist **1.6.9**:

- [App fürs Handy](versionen/Copilot-for-Kieser-1.6.9-Handy.apk)
- [App für die Uhr](versionen/Copilot-for-Kieser-1.6.9-Uhr.apk)

Alle Versionen ab 1.5.1 und was sich jeweils geändert hat, stehen unter [Versionen](versionen).

**Handy:** APK öffnen und die Installation aus dieser Quelle erlauben.

**Uhr:** Eine APK lässt sich dort nur mit einem Computer aufspielen: in den Entwickleroptionen der Uhr „Debugging über WLAN“ einschalten, die Uhr mit `adb pair` koppeln und dann `adb install Copilot-for-Kieser-1.6.9-Uhr.apk` ausführen. Mit der Veröffentlichung im Store fällt das weg.

Handy und Uhr brauchen beide die App von hier, sonst tauschen sie keine Daten aus.

## Voraussetzungen

- Handy mit Android 8 oder neuer
- für die Uhr-App: Uhr mit Wear OS 3 oder neuer, zum Beispiel ab Galaxy Watch 4. Getestet auf einer Galaxy Watch Ultra
- Die Handy-App läuft auch ganz ohne Uhr, dann ohne Puls

## Daten und Gesundheit

- Pläne, Trainings und Messwerte bleiben auf deinem Handy und deiner Uhr. Es gibt kein Konto und keinen eigenen Server.
- Puls und Kalorien sind Anhaltspunkte. Die App ist kein Medizinprodukt und ersetzt weder Trainer noch Arzt.

## Hinweis

Dies ist ein privates, inoffizielles Projekt. Es stammt nicht von Kieser und steht in keiner Verbindung dazu. „Kieser“ ist eine Marke ihres Inhabers. Namen und Einstellungen der Geräte sind eigene Angaben, alle Symbole sind selbst gezeichnet.

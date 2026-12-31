<p align="right"><a href="README.md">Deutsch</a> · <b>English</b></p>

<p align="center"><img src="symbol.svg" width="96" alt="One-Buddy logo"></p>

# One-Buddy for Android

The app for **[One-Buddy](https://github.com/ossilampe/Docker/blob/main/One-Copilot/README.en.md)**: links, lists, tasks, appointments, notes and calendars from your own server on your phone. **Everything stays readable without a connection**, and in the store you tick off your shopping offline. Free of charge and without advertising.

Version 0.4.4 · Developed by [ossilampe](https://github.com/ossilampe) · Free software under the [AGPL-3.0](#license)

*Until December 2026 the app was called “One Copilot”.*

**[Download the APK](versionen/One-Buddy-0.4.4.apk)** · [all versions](versionen)

> [!IMPORTANT]
> The app needs your own server with **[One-Buddy for Docker](https://github.com/ossilampe/Docker/blob/main/One-Copilot/README.en.md)**. Set that up first.

| Overview | Shopping list | No connection | Calendar |
|:---:|:---:|:---:|:---:|
| ![Overview](bilder/uebersicht.png) | ![Shopping list](bilder/einkauf.png) | ![No connection](bilder/offline.png) | ![Calendar](bilder/kalender.png) |

*All pictures show invented sample data and the German interface. The app is also available in English, French, Italian, Dutch and Swedish.*

## Contents

- [What the app does](#what-the-app-does)
- [Install](#install)
- [Sign in](#sign-in)
- [Shopping list step by step](#shopping-list-step-by-step)
- [Without a connection](#without-a-connection)
- [More pictures](#more-pictures)
- [Good to know](#good-to-know)
- [Troubleshooting](#troubleshooting)
- [Build it yourself](#build-it-yourself)
- [License](#license)

## What the app does

- **Everything at a glance:** overview with links, lists, tasks, appointments, notes and calendar, in your order and your colours
- **Read offline:** the app stores everything on the phone and shows date and time of the last sync
- **Shopping:** tap tiles, even without a network. Items you bought before go back on the list with one tap
- **Create and change:** notes, lists, tasks, appointments and links, plus an archive to restore from
- **Search** everything, offline too
- **Appointments** daily, weekly or all, **calendar** as month or list
- **No lost changes:** if an entry was changed elsewhere in the meantime, the app asks which version to keep
- **Languages:** German, English, French, Italian, Dutch, Swedish
- **Design:** light, dark or like the device

## Install

**Requirements:** Android 8 or newer and a server with One-Buddy 1.6.0 or newer. Shopping lists need 1.12.0; the newest version is best.

1. Open the file [One-Buddy-0.4.4.apk](versionen/One-Buddy-0.4.4.apk) on the phone and download it.
2. Tap the downloaded file.
3. If Android asks about installing unknown apps, allow it for the browser or the files app. You can switch it off again afterwards.

Newer versions are simply installed over the old one. Your sign-in and data are kept.

## Sign in

<img src="bilder/anmelden.png" width="260" align="right" alt="Sign-in page">

1. Connect the phone to your home Wi-Fi, or to your VPN when you are out.
2. Enter the **server address**, the same as in the browser, for example `192.168.1.10:8098`.
3. Enter **user name** and **password** as in the browser and sign in.

Your password is not stored. The app only keeps an encrypted access key that is valid for 90 days. After that you sign in again; the stored data stays visible until then.

The app allows unencrypted `http://` only for addresses in the home network or VPN. For addresses on the internet it requires `https://`.

Lost your phone? You can block the app's access in the browser, in the settings under API access.

<br clear="right">

## Shopping list step by step

| 1. Tap | 2. Bought before | 3. Edit |
|:---:|:---:|:---:|
| ![Shopping list](bilder/einkauf.png) | ![Bought before](bilder/gekauft.png) | ![Edit](bilder/bearbeiten.png) |

1. **Add items:** type at the top, several at once if you like: `2 l milk, bread`.
2. **Tap in the store:** the item turns grey and moves into the cart. Tap again to bring it back.
3. **Finish shopping** (the large button) empties the cart. Open items stay on the list.
4. **Bought before:** this section opens when you tap the field at the top, frequent items first. Tap an item to put it back on the list.
5. **Delete:** the edit button at the bottom of that section gives every tile a delete symbol.
6. **Change quantity or department:** press and hold a tile.

Rename, pin and archive are behind the three dots at the top right.

## Without a connection

| Works offline | Needs the connection |
|---|---|
| reading everything, long notes too | creating, changing, deleting |
| searching | adding items, finishing the shopping |
| tapping items in shopping lists, sent later | emptying and restoring the archive |

- A red bar at the top shows date and time of the last sync.
- If the connection drops while you are writing, your text is kept as a draft.
- When the server is back, the open app syncs by itself within about 30 seconds. Pulling down is faster.

## More pictures

| Links | ToDo | Appointments | Notes |
|:---:|:---:|:---:|:---:|
| ![Links](bilder/links.png) | ![ToDo](bilder/todo.png) | ![Appointments](bilder/termine.png) | ![Notes](bilder/notizen.png) |

| Reading a note | Menu | Light overview | Light shopping list |
|:---:|:---:|:---:|:---:|
| ![Note](bilder/notiz.png) | ![Menu](bilder/menue.png) | ![Light design](bilder/hell.png) | ![Light shopping list](bilder/einkauf-hell.png) |

## Good to know

- Categories, calendars, colours and order are set in the browser; the app takes them over.
- If you remove an item from "bought before", it only disappears there on this phone.
- There are no reminders, and nothing syncs while the app is closed.
- **Privacy:** the app only talks to your server. There is no advertising and no tracking.

## Troubleshooting

| Problem | Solution |
|---|---|
| Server not found | connect the phone to the home network or VPN, enter the address with the port, try the same address in the phone browser |
| The app requires `https://` | the address is not in the home network, so encryption is mandatory |
| The app says the server version is too old | [update One-Buddy on the server](https://github.com/ossilampe/Docker/blob/main/One-Copilot/README.en.md#update-and-back-up) |
| "App not installed" | a version with a different signature is already there, for example one you built yourself. Uninstall it first; your data is on the server |

Found a bug or have an idea? Open an [issue](https://github.com/ossilampe/Apps/issues) or write to [copilot.ossilampe@gmail.com](mailto:copilot.ossilampe@gmail.com?subject=One-Buddy).

## Build it yourself

Kotlin with Jetpack Compose. Open the folder in Android Studio or run:

```bash
./gradlew testDebugUnitTest assembleDebug
```

- The signing key is kept outside the project. Without it the release APK stays unsigned.
- The texts are ready in `app/src/main/res`. `werkzeuge/texte.py` generates them from the texts of the container and needs other project folders for that.
- To try it in the emulator, `tests/demo.py` from the [Docker project](https://github.com/ossilampe/Docker/blob/main/One-Copilot/README.en.md#for-developers) starts a server with sample data. In the emulator its address is `10.0.2.2:8098`.

## License

Copyright © 2026 ossilampe

The app is released under the **[GNU Affero General Public License 3.0](LICENSE)** (AGPL-3.0). It applies to this folder. You may use, change, adapt and pass on the app. If you pass on a changed version, you must publish your source code under the same license and keep the copyright notice. There is no warranty. The text in [LICENSE](LICENSE) is what counts.

Free software used: AndroidX, Jetpack Compose, Kotlin and OkHttp (Apache License 2.0).

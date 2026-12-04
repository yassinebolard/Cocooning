<h1 align="center">Cocooning</h1>

<p align="center">
  <img src="docs/images/icone.png" alt="Cocooning icon" width="120"><br>
  <b>The Android app for couples: talk, get organised and look out for each other, on your own server.</b>
</p>

<p align="center"><a href="README.md">Lire en français</a></p>

---

## In a nutshell

Cocooning brings together everything a couple says, shares and organises, in one app. Messages are **end-to-end encrypted**, health data **never leaves the phone**, and the server is **yours**: at home or rented from a hosting provider. No ads, no Google account to create, no e-mail or password.

The app is free and open source. You only pay for your server, if you rent one (a few euros a month).

> **Every couple is welcome.** Version 1.0.0 still refers to "a woman" and "a man" in a few places, especially for cycle tracking. Same-sex couples are planned for: work is under way to make these roles neutral.

## Features

| | Feature | What it does |
|---|---|---|
| 💬 | **Encrypted messaging** | Text, voice notes (transcribed on the phone), photos, videos, GIFs, reactions. |
| 🌙 | **Cycle tracking** | Daily questions, phases, next period. Everything stays on the tracked person's phone; the partner only gets what she chooses to share. |
| 🔔 | **Fine-grained notifications** | One by one, with content hidden on the lock screen. |
| 🆘 | **SOS button** | Hold for 3 seconds: full-screen alarm with your location on the other phone, backup SMS when there is no network. |
| 📝 | **Shared notes** | Lists, drawings, pictures, voice notes, folders, bin, locked notes. |
| 📅 | **Shared calendar** | In the phone's calendar, `.ics` import and export. |
| 🔐 | **Lock and backup** | PIN or fingerprint to open the app, encrypted backup protected by a passphrase only you know. |

## Requirements

| | Minimum |
|---|---|
| 📱 Phones | **Android 11 or newer**, 64-bit (almost every phone sold since 2019). One phone each. |
| 🖥️ Server | A small Linux server (Debian 12 or 13) with 1 GB of RAM: a mini PC at home, or a rented VPS (OVHcloud or any other provider). |
| 🌐 Domain name | An address such as `cocooning.your-name.com` (around €10 a year). |
| ⏱️ Time | About an hour the first time. |

Tested on Samsung Galaxy S25+ (One UI) and OPPO Reno 8 Lite 5G (Android 13, ColorOS). Works with or without Google services: without them, notifications go through ntfy.

## Getting started

The step-by-step guides are in French for now, written for complete beginners: [docs/guides](docs/guides/README.md). In short:

1. **Install the server** on a Debian VPS or mini PC: download `cocooning-deploiement.tar` from the [Releases](../../releases), fill in `debian/debian.conf` with your domain names, run `sudo bash debian/installer.sh`. HTTPS (Caddy), firewall, ntfy and encrypted backups are set up for you.
2. **Pick notifications**: Firebase Cloud Messaging, ntfy (no Google), or both.
3. **Build your own app**: the server address is built into the app. Create a **private** copy with **Use this template**, run the **Create my signing key** workflow (*Créer ma clé de signature*), add your settings as repository secrets, then run **Build my app** (*Fabriquer mon appli*) and download your signed APK.
4. **Install the APK** on both phones (allow installs from unknown sources).
5. **Create your space** on one phone and scan the QR code with the other.

English translations of the guides are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## How it works

```mermaid
flowchart LR
    A[📱 Phone A] -->|HTTPS, encrypted content| S[🖥️ Your Cocooning server]
    B[📱 Phone B] -->|HTTPS, encrypted content| S
    S -->|empty wake-up| N[🔔 Firebase or ntfy]
    N --> A
    N --> B
```

Messages are encrypted on the phone with the Signal protocol ([libsignal](https://github.com/signalapp/libsignal)). The server carries and stores data it cannot read. There is no e-mail or password: each phone has its own key, kept in its secure hardware.

## Contributing and security

Ideas, feedback and code are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md) and the [code of conduct](CODE_OF_CONDUCT.md). Please report security issues privately: see [SECURITY.md](SECURITY.md).

## Licence

Cocooning is free software under the **GNU AGPL-3.0** ([LICENSE](LICENSE)); messaging relies on libsignal, also AGPL-3.0. The Baloo 2 and Montserrat fonts are under the SIL Open Font License 1.1. Third-party components and their licences are listed in [NOTICE](NOTICE).

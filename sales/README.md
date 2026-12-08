# Собран — builds for the stores

**How to publish, step by step: [PUBLISHING.md](PUBLISHING.md).** The overall plan is in the doc «Sobran — launch and sales plan».

| File | What it is | Where it goes |
| --- | --- | --- |
| `google-play/Sobran-play-1.0.0.aab` | Free «Собран» only: no Ultra, no PC version, no internet permission | Google Play Console |
| `rustore/Sobran-1.0.0.apk` | Free «Собран» + **Собран Ultra** unlocked by a key | RuStore Console; your website |
| `marketing/Sobran-PC-tour.mp4` | 62-second tour of the Windows app (an Ultra feature) | RuStore page, website, posts (not Google Play) |
| `marketing/screen-pc-*.jpg` | Windows app screenshots, 1280×720 | RuStore page, website (not Google Play) |
| `store-texts.md` | Names and descriptions: RuStore (with Ultra) and Google Play (free only), RU and EN | Store listings |
| `privacy-policy.md` | Privacy policy (RU) | Publish on a web page; link it in both stores |

Both phone files: package `app.sobran`, version 1.0.0 (code 1), built without personal data (the app starts
empty, in Russian), signed with the release key (certificate SHA-256 `DA:32:2E:04:…:DA:BD:CA`).

SHA-256 of the files:
- `Sobran-play-1.0.0.aab`: `bd1015a3a22171eef1f3cde89ce73d1806cced61686a4c895c0b7ffa7c9ec73d`
- `Sobran-1.0.0.apk`: `7a897c2bffb814815fb7624d7ecbbe8fa0f4063fb313206ccf4ec8e85468801a`

## Free vs Собран Ultra (290 ₽ a year · 690 ₽ forever)

| | Free «Собран» | Собран Ultra |
| --- | :---: | :---: |
| Journal, habits, weekly missions, rules, green/blue/red days | ✓ | ✓ |
| Task timers that tick the task and log focus minutes | ✓ | ✓ |
| Archive and places: items, photos and scans, rooms → drawers, search by name, payments | ✓ | ✓ |
| Stats: day and week totals, streaks, habits | ✓ | ✓ |
| **Windows app** (`Sobran-Setup.exe`): works offline, syncs with the phone over Wi-Fi in 3 s; link graph and trajectory forecast | — | ✓ |
| **Smart offline scanner**: reads RU/EN text, search inside scans, date/amount/number in one tap | — | ✓ |
| **QR stickers** for shelves, drawers, boxes; **«Кому отдал»**; expiry reminders 1–10 years ahead | — | ✓ |
| **Lock** (fingerprint, face, PIN) for private records; multi-page scan **as one PDF** | — | ✓ |
| Weekly review, payment charts, widget, focus tile, trajectory on the phone | — | ✓ |

The Google Play build is the free column only, and never mentions Ultra (Play rules on outside payments).

## Keys

Made on your computer with `node tools/license/make-key.js buyer@mail.ru` (forever) or `… --year` (one year),
using `sobran-license-private.pem` from the private zip. The buyer enters it in **Ещё → Собран Ultra**; the same
key restores Ultra on a new phone. Removing the key turns the PC connection off.

## Signing

The release key (`sobran-release.jks`) and its password are **not** in this repository. Keep two offline copies:
both stores accept updates only when they are signed with the same key. Builds from GitHub are unsigned; they
are signed afterwards with that key (`apksigner` for the APK, `jarsigner` for the bundle). Optionally, add the
repository secrets `SOBRAN_KEYSTORE_B64` and `SOBRAN_STORE_PASS` (Settings → Secrets and variables → Actions)
and every build will come out signed.

## Before the RuStore upload

Set the ЮKassa link and support e-mail in `gradle.properties` (`sobran.buyUrl=…`, `sobran.supportEmail=…`) and
rebuild, so the Ultra screen gets a «Купить Ultra» button. Raise `versionCode` for every later upload.

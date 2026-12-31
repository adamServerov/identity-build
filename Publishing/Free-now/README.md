# Sobran: publish the free version now

This edition is free and never mentions Ultra, prices or the computer program. It has the journal, missions, timers, archive and statistics.

**Privacy link, the same in every store:** https://adamserverov.github.io/zapis-master/Publishing/Website/sobran/privacy.html
**Website, if a store asks:** https://adamserverov.github.io/zapis-master/Publishing/Website/sobran/

These two pages live in the public `zapis-master` repository, so this one does not need GitHub Pages. They work after you turn on Pages there.

## 1. Make the free APK (once, about 15 minutes)
This folder has only the Google file, because the APK must be signed with `sobran-release.jks`, and only you have it.

1. In PowerShell, in the folder with the key:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\sobran-release.jks")) | Set-Clipboard
```
2. This repository → **Settings → Secrets and variables → Actions → New repository secret**. Name `SOBRAN_KEYSTORE_B64`, paste, save. Add a second one, `SOBRAN_STORE_PASS`, with the password.
3. **Actions → Store release → Run workflow**. Fill in: developer `Adam`; e-mail `adamsinov85@gmail.com`; privacy link from above; version code `3`. **Leave both payment links empty.**
4. Open the finished run and download **Sobran-stores**. Use only these two:

| File | For |
|---|---|
| `Sobran-free-1.0.1.apk` | RuStore, Uptodown, APKPure, NashStore, Huawei |
| `Sobran-play-1.0.1.aab` | Google Play |

Do not upload `Sobran-1.0.1.apk`: that one sells Ultra. Nothing from the `download` folder belongs in a store either. If a name contains `UNSIGNED`, step 2 is missing.

## 2. RuStore
Version 1.0.0 was already sent, and it contains the locked Ultra part. Open https://console.rustore.ru and look at its state:
- **Published or rejected:** add a new version with `Sobran-free-1.0.1.apk`.
- **On review:** withdraw it if the console lets you, or wait, then add the free version.

Take the texts from `listing-ru.txt` here, replacing the old ones, and use the pictures from `screenshots/ru`. Payments: none. Paste `review-notes.txt`.

## 3. Uptodown, APKPure, Google Play, Huawei
Follow the steps in [Uptodown](../Uptodown/), [APKPure](../APKPure/), [Google-Play](../Google-Play/) and [Huawei-AppGallery](../Huawei-AppGallery/), with three changes: the free file from the table, the texts from this folder, and no purchases.

## Not yet
- **Microsoft Store and the Windows program:** they only do something useful with Ultra, so they wait for Premium.
- **NashStore** needs self-employed, ИП or company status. **Samsung** needs a registered company.

## When YooKassa is ready
1. Create two links: **290 ₽** (1 year) and **690 ₽** (forever), with the buyer's e-mail field turned on.
2. Run **Store release** again with both links and version code `4`.
3. Upload `Sobran-1.0.1.apk` as an update in RuStore, Uptodown and APKPure, with the texts from those folders, and declare the external payment in RuStore. Google Play stays free. People keep all their entries.

# Publishing Sobran: START HERE

> **Publishing now, before YooKassa is ready? Follow only [Free-now](Free-now/).** The RuStore, NashStore, Uptodown and APKPure files below contain the paid Ultra part and are signed with a **lost key**: do not upload any `1.0.0` file.

One folder per platform. Each has the app file, icon, screenshots (Russian and English), texts, a privacy policy and its own step-by-step guide.

| Order | Platform | App file here | Can you do it now? |
|---|---|---|---|
| 1 | [Website](Website/) | Windows installer, landing page, privacy policy | Yes, and every store needs its privacy link |
| 2 | [RuStore](RuStore/) | 1.0.0 (signed) | Yes, after Gosuslugi verification. Best place to earn |
| 3 | [NashStore](NashStore/) | 1.0.0 (signed) | Needs self-employed, ИП or company status |
| 4 | [Uptodown](Uptodown/) | 1.0.0 (signed) | Yes |
| 5 | [APKPure](APKPure/) | 1.0.0 (signed) | Yes |
| 6 | [Google Play](Google-Play/) | 1.0.0 (signed) | Slow: $25, identity check, 12 testers for 14 days. No payouts to Russian banks |
| 7 | [Microsoft Store](Microsoft-Store/) | Built after you reserve the name | Yes if registration accepts your country |
| 8 | [Huawei AppGallery](Huawei-AppGallery/) | 1.0.0 (signed) | Only once your developer account is approved |
| 9 | [Samsung Galaxy Store](Samsung-Galaxy-Store/) | 1.0.0 (signed) | Not as a private person: needs a D-U-N-S number |

Rules were checked on 29 December 2026. If a store's screen says something different, trust the screen.

## Do these four things once

**1. Put your signing key into GitHub.** Use the new `sobran-release.jks` from `sobran-private-keys.zip` (made 31 December 2026). In PowerShell, in the folder with the key:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\sobran-release.jks")) | Set-Clipboard
```
On GitHub open **Settings → Secrets and variables → Actions → New repository secret**. Name it `SOBRAN_KEYSTORE_B64` and paste. Add a second secret, `SOBRAN_STORE_PASS`, with the password. Never put the key itself into the repository.

**2. Publish the website.** Follow [Website](Website/). You get the privacy policy link that every store asks for.

**3. Create two payment links** in YooKassa: 290 ₽ for a year and 690 ₽ forever. Without them the app cannot sell anything.

**4. Build version 1.0.1.** On GitHub open **Actions → Store release → Run workflow** and fill in the form. After about 15 minutes open the finished run and download **Sobran-stores**:

| File | For |
|---|---|
| `Sobran-1.0.1.apk` | RuStore, NashStore, Uptodown, APKPure |
| `Sobran-play-1.0.1.aab` | Google Play, Samsung, Huawei |
| `Sobran-free-1.0.1.apk` | Huawei, if it asks for an APK |

If a file name contains `UNSIGNED`, step 1 is missing and stores will reject the file.

## Replace the words in square brackets
`[DEVELOPER]`, `[SUPPORT_EMAIL]`, `[DATE]`, `[RUSTORE_URL]`, `[YEAR_URL]`, `[LIFETIME_URL]` and `[TEST_KEY]` appear in the privacy pages, website and review notes. Never publish a page that still has them.

## Selling a key
1. In YooKassa check that the payment has succeeded, and check the amount. A screenshot from the buyer proves nothing.
2. On your computer, with `sobran-license-private.pem` outside the repository, run `node tools/license/make-key.js buyer@mail.ru --year` (290 ₽) or without `--year` (690 ₽).
3. E-mail the key, the link to `Sobran-Setup.exe` and the path **Ещё → Собран Ultra**.
4. Issue a receipt («Мой налог» if you are self-employed). Check the tax and refund rules for your status; this guide is not legal advice.

## Every update
Raise the version code, run **Store release**, upload to each store. Always the same signing key: with a different key nobody can update. Keep two offline copies of it.

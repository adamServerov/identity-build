# Собран — sales builds

Everything needed to publish and sell Sobran. The full plan is in the doc «Sobran — launch and sales plan».

| File | What it is | Where it goes |
| --- | --- | --- |
| `Sobran-1.0.0.aab` | The app for sale, version 1.0.0, signed with the release key | RuStore Console; later Google Play |
| `marketing/Sobran-PC-tour.mp4` | 62-second tour of the Windows version | Store page, website, posts |
| `marketing/screen-pc-*.jpg` | PC screenshots, 1280×720 | Store page, website |
| `store-texts.md` | Store name, short and full descriptions (RU, EN) | RuStore / Google Play listing |
| `privacy-policy.md` | Privacy policy draft (RU) | Publish on the website; link it in every store |

SHA-256 of `Sobran-1.0.0.aab`: `a10d968b1d9c0c54474950a6b5311e3b0c9b2f731c0348cb27e69cf3767e221b`

## The app for sale

One app, «Собран» (`app.sobran`): the free version plus **Pro**, unlocked by a licence key
(**Ещё → Собран Pro**). Pro = everything that Sobran Ultra has. Keys are made with `tools/license/make-key.js`.

The sale app shares the package name with the regular Sobran build but is signed with the release key, so on a phone
that has the test build, uninstall it first.

## Signing

- The release key (`sobran-release.jks`) and its password are **not** in this repository. Keep two offline copies:
  stores accept updates only when they are signed with the same key.
- To get signed APKs (for the download page) automatically from every build, add two repository secrets on GitHub
  (Settings → Secrets and variables → Actions → New repository secret):
  - `SOBRAN_KEYSTORE_B64` — the content of `github-secret-SOBRAN_KEYSTORE_B64.txt`
  - `SOBRAN_STORE_PASS` — the password from `signing-passwords.txt`

  After that the «Build APK» workflow prints «signing with the release key» and the release includes a signed APK.

## Before uploading

1. Set the purchase link and support e-mail in `gradle.properties`:
   `sobran.buyUrl=https://…` (ЮKassa payment link) and `sobran.supportEmail=…`, then build again —
   until then the Pro screen has no «Купить» button (keys can still be entered).
2. Raise `versionCode` in `sobran/build.gradle.kts` for every upload after the first.

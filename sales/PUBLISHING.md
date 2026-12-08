# How to publish Собран

| Where | File to upload | What it is |
| --- | --- | --- |
| **Google Play** | `google-play/Sobran-play-1.0.0.aab` | Free app only: no Ultra, no PC version, no internet permission |
| **RuStore** | `rustore/Sobran-1.0.0.apk` | Free app + Собран Ultra (unlocked by a key, 290 ₽/year or 690 ₽ forever) |
| **Your website / buyers** | `rustore/Sobran-1.0.0.apk` and `Sobran-Setup.exe` (GitHub release) | The same RuStore APK, plus the Windows app for Ultra buyers |

All three are built from the clean branch: **no personal data, no history**. The app starts empty, in Russian.
Both phone files have the package name `app.sobran` and are signed with **your** release key
(`sobran-release.jks`, in the private zip; never in GitHub).

---

## Google Play (free, for reach)

Why only the free app: Google Play requires its own billing for anything that unlocks features. A key bought
through ЮKassa would break that rule, and Google pays nothing out to Russian bank accounts anyway. So the Play
build simply has no Ultra in it, and its listing never mentions Ultra, prices, RuStore or the website.

### 1. Developer account (one time, about 1–3 days)
1. Go to play.google.com/console and sign in with the Google account that will own the app.
2. Choose **Personal account** (for yourself, not a company).
3. Pay the one-time **$25** fee. Russian bank cards are declined: use a card issued abroad
   (for example Kazakhstan or Armenia) or ask someone with such a card.
4. Pass identity verification: passport photo and, usually, a phone check through the Play Console app.

### 2. Create the app
1. **Create app** → name «Собран: документы и дни», default language **Russian**, **App**, **Free**.
2. Tick the declarations (developer policies, US export laws).

### 3. Signing (do this before the first upload)
So that people can later move between the Play and RuStore versions without losing data, both stores must ship
the app signed with the same key.

1. In **Test and release → App integrity → App signing**, pick **Use a different key** →
   **Export and upload a key from Java keystore**.
2. Download Google's `pepk.jar` from that page and run the command it shows, with
   `--keystore=sobran-release.jks --alias=sobran` and the password from `signing-passwords.txt`.
3. Upload the encrypted `.zip` it produces. Google will then sign the app with your key.

If you skip this, Google makes its own key. The Play app will still work, but a user can't switch to the RuStore
version (for Ultra) without uninstalling, so they'd need to make a backup first.

### 4. The listing (Grow users → Store presence → Main store listing)
- Texts: `store-texts.md`, section **Google Play** (Russian, plus English as a translation).
- App icon 512×512 PNG; feature graphic 1024×500; at least 2 phone screenshots (take them on your phone from a
  clean install with example data; the PC screenshots must **not** be used here).
- Privacy policy URL: publish `privacy-policy.md` on any web page (for example GitHub Pages or a VK article)
  and paste the link.

### 5. App content (Policy → App content)
- **Privacy policy**: the link above.
- **Ads**: no ads. **App access**: all features available without login.
- **Content rating**: fill in the IARC form, everything «No» → 3+.
- **Target audience**: 18+ (not designed for children).
- **Data safety**: no data collected, no data shared (see `store-texts.md`).
- **Government apps / Financial features / Health**: No.

### 6. Closed test: 12 testers for 14 days (required for new personal accounts)
1. **Test and release → Testing → Closed testing** → create a track, upload `Sobran-play-1.0.0.aab`.
2. Add at least **12 testers** by e-mail (friends, family; their Google accounts) and send them the opt-in link.
3. They install it and keep it for **14 days in a row**. Ask them to open it a few times.
4. After 14 days: **Dashboard → Apply for production**, answer the short questionnaire.

### 7. Production
Production → **Create new release** → reuse the same bundle → **Review release** → **Start rollout**.
Review usually takes from a few hours to a few days.

---

## RuStore (free + Ultra)

RuStore takes APK files directly and lets the app link to its own payment page (ЮKassa). You do **not** need to
register as an individual entrepreneur (ИП) as long as you don't use RuStore's own payments.

### 1. Developer account
1. Open rustore.ru/developer → **Войти с VK ID** (a VK ID can be made from a phone number, e-mail, Яндекс or
   Госуслуги; a separate VK ID just for development is a good idea).
2. **Создать аккаунт** → type **физическое лицо**. You'll confirm your identity with your passport and a short face
   check on camera; give your ИНН if asked. The developer name is shown in the store and can't be changed later
   without writing to support@rustore.ru.
3. Registration and publishing are free.

### 2. Before building the final file (one time)
1. Make the ЮKassa payment page (two products: 290 ₽ «Ultra на год», 690 ₽ «Ultra навсегда»).
2. Put the link and your support e-mail into `gradle.properties`:
   ```
   sobran.buyUrl=https://yookassa.ru/my/i/...
   sobran.supportEmail=you@example.ru
   ```
   and rebuild (ask Claude to rebuild and re-sign). Until then the Ultra screen has no «Купить» button,
   but keys can still be entered.

### 3. Create the app
1. **Приложения → Создать** → upload `rustore/Sobran-1.0.0.apk`. The package `app.sobran` is reserved for you.
2. Name, short and full description: `store-texts.md`, section **RuStore**.
3. Icon 512×512; at least **3 phone screenshots**; you may add `marketing/Sobran-PC-tour.mp4` as the video
   and the PC screenshots (they belong to Ultra).
4. Category **Инструменты** (or Продуктивность), age **0+**.
5. **Политика конфиденциальности**: the same link as for Google Play.
6. **Монетизация**: free app, no RuStore payments. In the moderator comment write:
   «Дополнительные функции (Собран Ultra) продаются на сайте через ЮKassa, ключ вводится в приложении».
7. **Отправить на модерацию**. Usually 1–3 working days.

---

## Selling a key after a payment

1. ЮKassa sends you the buyer's e-mail.
2. On your computer (in the folder where `sobran-license-private.pem` lives):
   - forever: `node tools/license/make-key.js buyer@mail.ru`
   - one year: `node tools/license/make-key.js buyer@mail.ru --year`
3. Send the buyer the key and the link to `Sobran-Setup.exe` (Windows app). They paste the key in
   **Ещё → Собран Ultra**.

## Every update

1. Raise `versionCode` (and `versionName`) for the `store` and `play` builds in `sobran/build.gradle.kts`.
2. Rebuild, sign with the same key, upload: `.aab` to Google Play, `.apk` to RuStore.

## Coming in 2027: Android developer verification

From 2027 Google plans to block installs of apps whose developer isn't verified, on any certified Android phone,
including apps from RuStore. A Google Play account covers this automatically. Register the RuStore package name
in the same account (Android Developer Console → **Add key** if asked) once Google opens it for your region.

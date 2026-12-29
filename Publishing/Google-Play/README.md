# Google Play

> Files marked **1.0.0** are signed and can be uploaded today. **1.0.1** adds the Buy button and the privacy page inside the app; it needs your name, e-mail and signing key first. See [START HERE](../README.md).

**What to expect:** good for reach, not for money. Google does not pay out to Russian bank accounts, so this build is free and never mentions Ultra. Do not add prices, RuStore or your website's shop to this listing.

## Steps
1. Register at https://play.google.com/console as a personal account. One-time $25; Russian cards are declined.
2. Pass the identity check with your real documents.
3. **Create app** → «Собран: документы и дни», Russian, App, Free.
4. **Test and release → App integrity → App signing:** before the first upload choose your own key and follow Google's `pepk` instructions with `sobran-release.jks`. Skip this and Google makes a different key, so nobody can move between the Play and RuStore versions without reinstalling.
5. **Store listing:** texts from `listing-ru.txt` and `listing-en.txt`, `icon-512.png`, `feature-ru.png` / `feature-en.png`, and all five screenshots per language.
6. **App content:** privacy policy = link to `privacy-free.html`; no ads; all features without login; audience 18+; content rating form, all answers "No".
7. **Data safety:** nothing is collected or shared by you. Check Google's note on its ML Kit document scanner before you confirm.
8. **Closed testing:** upload the AAB and invite at least **12 testers**. They must stay opted in for **14 days in a row**. Leaving and rejoining restarts the count.
9. **Dashboard → Apply for production**, answer the three sections. The review usually takes up to 7 days.
10. **Production → Create release → Start rollout.**

**Asset limits:** icon 512×512 up to 1 MB, feature graphic 1024×500, 2 to 8 screenshots.

Sources: [testing rule](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en-GB), [graphics](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en-GB), [Russian bank accounts](https://support.google.com/googleplay/android-developer/answer/15685001?hl=en)

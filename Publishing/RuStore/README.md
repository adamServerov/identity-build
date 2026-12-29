# RuStore

> Files marked **1.0.0** are signed and can be uploaded today. **1.0.1** adds the Buy button and the privacy page inside the app; it needs your name, e-mail and signing key first. See [START HERE](../README.md).

**Your status:** 1.0.0 was already submitted, according to your notes. Check its state before sending anything new.

## Before you start
- **Verify through Gosuslugi.** Since 23 December 2026 private developers without it cannot upload apps or updates. Console → «Разработчик» → VK Business ID → «Подтвердить профиль» → Госуслуги.
- **RuStore's own payments are closed to you unless you are an ИП or company** (since 1 February 2026). Selling a key on your own page is allowed and RuStore takes no fee, but you **must declare it** in the console.
- **Expect questions about 1.0.0.** RuStore wants the privacy policy inside the app too. Version 1.0.0 has no such page and no Buy button; 1.0.1 has both.

## Steps
1. Open https://console.rustore.ru and sign in with VK ID.
2. If 1.0.0 is **on review**, wait. If it was **rejected**, read the reason and upload 1.0.1 instead. If it is **published**, add 1.0.1 as a new version.
3. New app: «Приложения» → «Добавить приложение» → name from `listing-ru.txt`.
4. «Загрузить версию» → upload the APK. The version code must be higher than any uploaded before (1.0.0 has code 1; if you ever sent the 1.0.1 beta, it has code 2).
5. Copy the short description, full description and «Что нового» from `listing-ru.txt`.
6. Icon: `icon-512.png`. Screenshots: the five files in `screenshots/ru`, in order. Choose 9:16.
7. Category «Инструменты» or «Продуктивность», age 0+.
8. Contacts: your support e-mail. Privacy policy: the link to `privacy.html` on your website.
9. Data safety: no data is sent to you. Declare notifications and the special-use foreground service («связь с компьютером по домашней сети, включается пользователем»).
10. Payments: declare the external payment through YooKassa and both prices.
11. Comment for the moderator: paste `review-notes.txt` with a real one-year test key in place of `[TEST_KEY]`.
12. «Отправить на модерацию». Usually up to 7 days, sometimes 2 weeks.

## Limits
Name 30 characters, short description 80, full 4,000. Screenshots 3 to 10, up to 3 MB each.

Sources: [publication](https://www.rustore.ru/help/developers/publishing-and-verifying-apps/app-publication), [rules](https://rustore.ru/help/developers/publishing-and-verifying-apps/requirement-apps), [self-employed changes](https://www.rustore.ru/developer/blog/self-employed), [Gosuslugi verification](https://trashbox.ru/link/2026-12-21-rustore-vvodit-verifikaciyu-cherez-gosuslugi)

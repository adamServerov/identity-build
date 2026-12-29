# Sobran Pro licence keys

A key unlocks Pro in the sale app (`Publishing/`). It is checked offline with a public key built into the app; only the
matching private key (`sobran-license-private.pem`, kept **outside** this repository) can make keys.

```
node tools/license/make-key.js buyer@mail.ru            # forever
node tools/license/make-key.js buyer@mail.ru --year     # one year
```

The buyer enters the key in the app: **Ещё → Собран Pro → Ввести ключ**. On a new phone the same key restores Pro.

Keep two offline backups of the private key. If it leaks, anyone can make keys; if it is lost, no new keys can be made
(existing ones keep working) until a new key pair is built into a new app version.

# Sobran PC 2.1

Sobran for Windows. It works on its own; the phone is only needed for syncing. Electron, plain JavaScript, CodeMirror 6 (editor), d3-force (graph).

- `page/` is what the app shows. `page/brain.js` is built from `src/` with `npm run build:page`.
- `src/core.js` holds the link index, renames, unlinked mentions, the scorecard and the win forecast. No DOM.
- `page/engine.js` holds the phone's rules (day colours, streak, missions, reminders, timer, payments) in JavaScript. When the Kotlin rules change, change it too; `test-engine.json` has answers of the phone's own code.
- `datastore.js` keeps the data in `%APPDATA%/Sobran/data`: `sobran.json`, the copy before it, 14 daily copies and attached files.
- Changes made without the phone wait in a queue. The first sync joins both sides field by field; an empty phone never wipes the computer.
- `vault.js` reads and writes the notes: ordinary `.md` files in `Documents/Sobran Vault`, with 14 daily copies in the app's data folder.
- A note with `sobran: m:<id>` in its properties is the page of that operation, day (`d:`), place (`p:`), record (`r:`) or habit (`h:`).
- The phone's own page (`sobran/src/main/assets/pc`) is separate and is not changed by this folder.

`npm test` runs the logic tests. `node e2e.js` drives the real app against `fakephone.js`; set `SOBRAN_VAULT` to an empty folder to include the second brain. `node e2e-alone.js` tests the app without a phone (`EDITION=public` for the public edition).
`npm run dist` builds `dist/Sobran-PC.exe` (runs without installing) and, on Windows, `dist/Sobran-PC-Setup.exe`.

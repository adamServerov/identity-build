# Sobran PC 2.0

The Windows companion of Sobran Ultra · мой. Electron, plain JavaScript, CodeMirror 6 (editor), d3-force (graph).

- `page/` is what the app shows. `page/brain.js` is built from `src/` with `npm run build:page`.
- `src/core.js` holds the link index, renames, unlinked mentions, the scorecard and the win forecast. No DOM.
- `vault.js` reads and writes the notes: ordinary `.md` files in `Documents/Sobran Vault`, with 14 daily copies in the app's data folder.
- A note with `sobran: m:<id>` in its properties is the page of that operation, day (`d:`), place (`p:`), record (`r:`) or habit (`h:`).
- The phone's own page (`sobran/src/main/assets/pc`) is separate and is not changed by this folder.

`npm test` runs the logic tests. `node e2e.js` drives the real app against `fakephone.js`; set `SOBRAN_VAULT` to an empty folder to include the second brain.
`npm run dist` builds `dist/Sobran-PC.exe` (runs without installing) and, on Windows, `dist/Sobran-PC-Setup.exe`.

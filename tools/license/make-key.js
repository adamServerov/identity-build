#!/usr/bin/env node
'use strict';
// Makes a Sobran Pro licence key for one buyer.
//   node tools/license/make-key.js buyer@mail.ru            -> Pro forever
//   node tools/license/make-key.js buyer@mail.ru --year     -> Pro for one year from today
//   node tools/license/make-key.js buyer@mail.ru --until 2027-12-31
// Needs the private key: ./sobran-license-private.pem, or the path in SOBRAN_LICENSE_KEY.
// Never commit the private key and never send it to anyone: whoever has it can make keys.
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

const args = process.argv.slice(2);
const email = args.find(a => a.includes('@'));
if (!email) { console.error('Usage: node make-key.js buyer@mail.ru [--year | --until YYYY-MM-DD]'); process.exit(1); }
let until = '';
if (args.includes('--year')) { const d = new Date(); d.setFullYear(d.getFullYear() + 1); until = d.toISOString().slice(0, 10); }
const ui = args.indexOf('--until'); if (ui >= 0) until = args[ui + 1];
if (until && !/^\d{4}-\d{2}-\d{2}$/.test(until)) { console.error('Date must be YYYY-MM-DD'); process.exit(1); }

const keyPath = process.env.SOBRAN_LICENSE_KEY || path.resolve('sobran-license-private.pem');
if (!fs.existsSync(keyPath)) { console.error('Private key not found: ' + keyPath); process.exit(1); }
const priv = crypto.createPrivateKey(fs.readFileSync(keyPath));

const payload = Buffer.from(JSON.stringify({ e: email.trim().toLowerCase(), p: 'pro', x: until, i: new Date().toISOString().slice(0, 10) }), 'utf8');
const sig = crypto.sign('sha256', payload, priv); // ECDSA P-256, DER — what the app checks
const key = 'SOBRAN-PRO-' + payload.toString('base64url') + '.' + sig.toString('base64url');

// check it with the public half before printing
const ok = crypto.verify('sha256', payload, crypto.createPublicKey(priv), sig);
if (!ok) { console.error('Self-check failed'); process.exit(1); }
console.log(key);
console.error(`\nKey for ${email}${until ? ', valid until ' + until : ', forever'}. Send it to the buyer.`);

'use strict';
// The app's own data on this computer, in ordinary files:
//   sobran.json       the current copy (written to a side file first, then swapped in)
//   sobran.prev.json  the copy before it
//   daily/            one copy per day, the last 14 days, plus copies kept before a risky change
//   files/            attached documents and photos
const fs = require('fs'), path = require('path');
const fsp = fs.promises;
const KEEP_DAYS = 14, KEEP_MARKED = 10;
const dayName = (d = new Date()) => new Date(d - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);

function read(file) {
  try { const text = fs.readFileSync(file, 'utf8'), j = JSON.parse(text); return j && j.S && Array.isArray(j.S.days) && Array.isArray(j.S.records) ? { text, at: Number(j.at) || 0, file } : null; } catch (e) { return null; }
}

class DataStore {
  constructor(dir) {
    this.dir = dir; this.main = path.join(dir, 'sobran.json'); this.prev = path.join(dir, 'sobran.prev.json'); this.tmp = path.join(dir, 'sobran.tmp.json');
    this.daily = path.join(dir, 'daily'); this.files = path.join(dir, 'files'); this.queue = Promise.resolve();
  }
  /** The newest copy that can be read; an unreadable one is set aside, never deleted. */
  load() {
    const good = [this.main, this.tmp, this.prev].map(read).filter(Boolean).sort((a, b) => b.at - a.at)[0];
    if (!read(this.main) && fs.existsSync(this.main)) try { fs.renameSync(this.main, path.join(this.dir, 'sobran.damaged-' + Date.now() + '.json')); } catch (e) {}
    if (good) return good.text;
    let names = []; try { names = fs.readdirSync(this.daily); } catch (e) {}
    const old = names.map(n => read(path.join(this.daily, n))).filter(Boolean).sort((a, b) => b.at - a.at)[0];
    return old ? old.text : null;
  }
  /** One save at a time, in order. Rejects when the disk refuses, so the page can tell the user. */
  save(text) { const p = this.queue.then(() => this.write(text)); this.queue = p.catch(() => {}); return p; }
  async write(text) {
    const j = JSON.parse(text); if (!j || !j.S) throw new Error('nothing to save');
    await fsp.mkdir(this.daily, { recursive: true });
    const h = await fsp.open(this.tmp, 'w');
    try { await h.writeFile(text, 'utf8'); await h.sync(); } finally { await h.close(); }
    if (fs.existsSync(this.main)) {
      await this.dayCopy();
      await swap(this.main, this.prev);
    }
    await swap(this.tmp, this.main);
    return true;
  }
  async dayCopy() {
    const f = path.join(this.daily, 'sobran-' + dayName() + '.json');
    if (fs.existsSync(f)) return;
    await fsp.copyFile(this.main, f).catch(() => {});
    await this.trim(/^sobran-\d/, KEEP_DAYS);
  }
  async trim(re, keep) {
    const names = (await fsp.readdir(this.daily).catch(() => [])).filter(n => re.test(n)).sort();
    for (const n of names.slice(0, Math.max(0, names.length - keep))) await fsp.unlink(path.join(this.daily, n)).catch(() => {});
  }
  /** Sets the given copy aside before something replaces it. */
  async keep(text) {
    JSON.parse(text);
    await fsp.mkdir(this.daily, { recursive: true });
    await fsp.writeFile(path.join(this.daily, 'before-' + Date.now() + '.json'), text, 'utf8');
    await this.trim(/^before-/, KEEP_MARKED);
    return true;
  }
  fileOf(kind, key) {
    if (kind !== 'blobs' && kind !== 'files') throw new Error('kind');
    const hex = Buffer.from(String(key), 'utf8').toString('hex'); if (!hex || hex.length > 200) throw new Error('name');
    return path.join(this.files, kind, hex);
  }
  async put(kind, key, bytes) {
    const f = this.fileOf(kind, key), t = f + '.tmp'; await fsp.mkdir(path.dirname(f), { recursive: true });
    await fsp.writeFile(t, Buffer.from(bytes)); await swap(t, f); return true;
  }
  async get(kind, key) { try { return await fsp.readFile(this.fileOf(kind, key)); } catch (e) { return null; } }
  async drop(kind, key) { await fsp.unlink(this.fileOf(kind, key)).catch(() => {}); return true; }
  async keys(kind) {
    this.fileOf(kind, 'x');
    return (await fsp.readdir(path.join(this.files, kind)).catch(() => [])).filter(n => /^[0-9a-f]+$/.test(n)).map(n => Buffer.from(n, 'hex').toString('utf8'));
  }
}
/** rename, with a few tries: on Windows an antivirus can hold a fresh file for a moment. */
async function swap(a, b) {
  for (let i = 0; ; i++) {
    try { return await fsp.rename(a, b); }
    catch (e) { if (i >= 8 || !['EPERM', 'EACCES', 'EBUSY'].includes(e.code)) throw e; await new Promise(r => setTimeout(r, 40 * (i + 1))); }
  }
}
module.exports = { DataStore, dayName };

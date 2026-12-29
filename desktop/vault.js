'use strict';
// The notes vault: a folder of ordinary Markdown files. Every path is relative, with forward slashes, and stays inside the folder.
const fs = require('fs');
const fsp = fs.promises;
const path = require('path');

const MAX_NOTE = 5e6;
const isNote = f => /\.md$/i.test(f);
const fail = code => Object.assign(new Error(code), { code });
// Windows can't store these, so a vault made on another system must not produce them either
const BAD = /[<>:"\\|?*\u0000-\u001f]/;
const RESERVED = /^(con|prn|aux|nul|com\d|lpt\d)(\.|$)/i;

class Vault {
  constructor(dir, { backups = null, trash = null, onChange = null } = {}) {
    this.dir = path.resolve(dir);
    this.backups = backups; this.trash = trash; this.onChange = onChange;
    this.watcher = null; this.timer = null; this.own = new Map(); this.chain = Promise.resolve(); this.tmp = 0;
    fs.mkdirSync(this.dir, { recursive: true });
    this.watch();
  }

  resolve(rel) {
    if (typeof rel !== 'string' || !rel || rel.length > 400) throw fail('BAD_PATH');
    const parts = rel.split('/');
    if (parts.some(p => !p || p === '.' || p === '..' || p.startsWith('.') || BAD.test(p) || RESERVED.test(p) || /[. ]$/.test(p))) throw fail('BAD_PATH');
    const full = path.join(this.dir, ...parts);
    const back = path.relative(this.dir, full);
    if (!back || back.startsWith('..') || path.isAbsolute(back)) throw fail('BAD_PATH');
    // a link inside the vault must not lead outside it
    let probe = full;
    while (!fs.existsSync(probe)) probe = path.dirname(probe);
    const real = fs.realpathSync(probe), root = fs.realpathSync(this.dir);
    if (real !== root && !real.startsWith(root + path.sep)) throw fail('BAD_PATH');
    return full;
  }

  /** Changes run one after another, so a rename can never overtake a save. */
  queue(fn) { const r = this.chain.then(fn, fn); this.chain = r.catch(() => {}); return r; }

  watch() {
    try {
      this.watcher = fs.watch(this.dir, { recursive: true }, (_t, name) => {
        const rel = String(name || '').split(path.sep).join('/');
        if (rel.split('/').some(p => p.startsWith('.'))) return;
        const at = this.own.get(rel);
        if (at && Date.now() - at < 1500) return;
        clearTimeout(this.timer);
        this.timer = setTimeout(() => this.onChange && this.onChange(), 400);
      });
      this.watcher.on('error', () => {});
    } catch (e) { this.watcher = null; }
  }
  close() { if (this.watcher) this.watcher.close(); this.watcher = null; clearTimeout(this.timer); }
  touch(...rels) {
    const now = Date.now();
    for (const [k, t] of this.own) if (now - t > 5000) this.own.delete(k);
    for (const r of rels) { let p = r; while (p && p !== '.') { this.own.set(p, now); p = path.posix.dirname(p); } }
  }

  load() { return this.queue(() => this._load()); }
  async _load() {
    const files = [], folders = [], attachments = [];
    const walk = async rel => {
      for (const e of await fsp.readdir(path.join(this.dir, rel), { withFileTypes: true })) {
        if (e.name.startsWith('.')) continue;
        const r = rel ? rel + '/' + e.name : e.name;
        if (e.isDirectory()) { folders.push(r); await walk(r); }
        else if (e.isFile()) {
          const st = await fsp.stat(path.join(this.dir, r));
          if (!isNote(e.name)) attachments.push({ path: r, size: st.size, mtime: st.mtimeMs });
          else if (st.size <= MAX_NOTE) files.push({ path: r, text: await fsp.readFile(path.join(this.dir, r), 'utf8'), mtime: st.mtimeMs, ctime: Math.min(st.birthtimeMs || st.mtimeMs, st.mtimeMs) });
        }
      }
    };
    await walk('');
    await this.backup(files);
    return { dir: this.dir, files, folders, attachments };
  }

  /** One safety copy of all notes per day; the last 14 are kept. */
  async backup(files) {
    if (!this.backups || !files.length) return;
    try {
      await fsp.mkdir(this.backups, { recursive: true });
      const d = new Date(), day = [d.getFullYear(), d.getMonth() + 1, d.getDate()].map(x => String(x).padStart(2, '0')).join('-');
      const f = path.join(this.backups, day + '.json');
      if (fs.existsSync(f)) return;
      await fsp.writeFile(f + '.tmp', JSON.stringify({ dir: this.dir, files: files.map(({ path: p, text }) => ({ path: p, text })) }));
      await fsp.rename(f + '.tmp', f);
      const old = (await fsp.readdir(this.backups)).filter(x => /^\d{4}-\d\d-\d\d\.json$/.test(x)).sort().slice(0, -14);
      for (const x of old) await fsp.unlink(path.join(this.backups, x));
    } catch (e) { /* a backup problem must not block the notes */ }
  }

  async _write(rel, text) {
    if (!isNote(rel) || typeof text !== 'string') throw fail('BAD_NOTE');
    if (Buffer.byteLength(text) > MAX_NOTE) throw fail('TOO_BIG');
    const full = this.resolve(rel);
    await fsp.mkdir(path.dirname(full), { recursive: true });
    const tmp = path.join(path.dirname(full), '.sobran-' + process.pid + '-' + (++this.tmp) + '.tmp');
    this.touch(rel);
    try { await fsp.writeFile(tmp, text, 'utf8'); await fsp.rename(tmp, full); }
    catch (e) { await fsp.unlink(tmp).catch(() => {}); throw e; }
    this.touch(rel);
    return (await fsp.stat(full)).mtimeMs;
  }
  write(rel, text) { return this.queue(() => this._write(rel, text)); }
  writeMany(list) { return this.queue(async () => { for (const { path: p } of list) this.resolve(p); for (const { path: p, text } of list) await this._write(p, text); return list.length; }); }

  rename(from, to) {
    return this.queue(async () => {
      const a = this.resolve(from), b = this.resolve(to);
      const same = from.toLowerCase() === to.toLowerCase();
      if (!same && fs.existsSync(b)) throw fail('EXISTS');
      if (to.startsWith(from + '/')) throw fail('BAD_PATH');
      await fsp.mkdir(path.dirname(b), { recursive: true });
      this.touch(from, to);
      await fsp.rename(a, b);
      this.touch(from, to);
    });
  }
  /** To the Recycle Bin; where there is none, into the hidden .trash folder of the vault. Never erased. */
  remove(rel) {
    return this.queue(async () => {
      const full = this.resolve(rel);
      this.touch(rel);
      if (this.trash) { try { await this.trash(full); return; } catch (e) { /* no Recycle Bin here */ } }
      const bin = path.join(this.dir, '.trash');
      await fsp.mkdir(bin, { recursive: true });
      await fsp.rename(full, path.join(bin, Date.now() + '-' + path.basename(full)));
    });
  }
  mkdir(rel) { return this.queue(async () => { const f = this.resolve(rel); this.touch(rel); await fsp.mkdir(f, { recursive: true }); }); }
  attach(name, bytes) {
    return this.queue(async () => {
      const clean = String(name || 'file').replace(/[<>:"/\\|?*\u0000-\u001f#^[\]]+/g, '-').replace(/^\.+/, '').slice(-120) || 'file';
      const ext = path.extname(clean), base = clean.slice(0, clean.length - ext.length) || 'file';
      if (isNote(clean)) throw fail('BAD_NOTE');
      let rel = 'Attachments/' + clean, i = 1;
      while (fs.existsSync(this.resolve(rel))) rel = 'Attachments/' + base + ' ' + (++i) + ext;
      await fsp.mkdir(path.join(this.dir, 'Attachments'), { recursive: true });
      this.touch(rel);
      await fsp.writeFile(this.resolve(rel), bytes);
      return rel;
    });
  }
  async bytes(rel) {
    const f = this.resolve(rel);
    if ((await fsp.stat(f)).size > 40e6) throw fail('TOO_BIG');
    return fsp.readFile(f);
  }
}
module.exports = { Vault };

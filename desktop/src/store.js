import { baseName } from './core.js';
/** Where the notes live: a real folder in the Windows app, this browser's storage when the page runs without it. */
export function makeStore() {
  const v = window.desk?.vault;
  if (v) return { disk: true, ...v, onChange: cb => window.desk.onVault(cb) };
  const KEY = 'sobran.vault', read = () => { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch { return {}; } }, put = d => localStorage.setItem(KEY, JSON.stringify(d));
  const edit = f => { const d = { files: {}, folders: [], ...read() }; const r = f(d); put(d); return r; };
  return {
    disk: false, onChange() {},
    async load() { const d = { files: {}, folders: [], ...read() }; return { dir: '', folders: d.folders, attachments: [], files: Object.entries(d.files).map(([path, f]) => ({ path, ...f })) }; },
    async write(p, text) { return edit(d => { const now = Date.now(); d.files[p] = { text, mtime: now, ctime: d.files[p]?.ctime || now }; return now; }); },
    async writeMany(l) { for (const f of l) await this.write(f.path, f.text); },
    async rename(a, b) { edit(d => { if (d.files[b] && a.toLowerCase() !== b.toLowerCase()) throw new Error('EXISTS'); for (const p of Object.keys(d.files)) if (p === a || p.startsWith(a + '/')) { const f = d.files[p]; delete d.files[p]; d.files[b + p.slice(a.length)] = f; } d.folders = d.folders.map(x => x === a || x.startsWith(a + '/') ? b + x.slice(a.length) : x); }); },
    async remove(a) { edit(d => { for (const p of Object.keys(d.files)) if (p === a || p.startsWith(a + '/')) delete d.files[p]; d.folders = d.folders.filter(x => x !== a && !x.startsWith(a + '/')); }); },
    async mkdir(p) { edit(d => { if (!d.folders.includes(p)) d.folders.push(p); }); },
    async attach() { throw new Error('NO_DISK'); }, async bytes() { throw new Error('NO_DISK'); }, async reveal() {}, async choose() { return null; },
  };
}
export { baseName };

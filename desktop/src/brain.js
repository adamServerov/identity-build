import { marked } from 'marked';
import DOMPurify from 'dompurify';
import { buildIndex, backlinks, unlinked, linkMention, retarget, fuzzy, baseName, folderOf, cleanTitle, frontmatter, parseNote, convertOldPages, human, scorecard, addDays } from './core.js';
import { pick, DEFAULTS, LAYERS } from './graph-model.js';
import { GraphView, colourOf, palette } from './graph-view.js';
import { createEditor, wrap, linkSelection, linePrefix } from './editor.js';
import { makeStore } from './store.js';
import * as Cards from './cards.js';

const w = window.word = (en, ru) => EN ? en : ru;
const LS = { get(k, d) { try { const v = JSON.parse(localStorage.getItem('sobran.brain.' + k)); return v ?? d; } catch { return d; } }, set(k, v) { try { localStorage.setItem('sobran.brain.' + k, JSON.stringify(v)); } catch { /* full storage only loses the layout */ } } };
const store = makeStore();
const ui = {
  root: null, files: new Map(), folders: new Set(), attachments: [], dir: '', ix: null, loaded: false,
  tabs: LS.get('tabs', []), id: LS.get('active', null), mode: 'edit', back: [], fwd: [], map: LS.get('map', true), wide: false,
  open: new Set(LS.get('open', ['@ops', '@notes'])), q: '', dirty: new Map(), editor: null, prefix: '', stamp: 0, local: null, global: null, depth: LS.get('depth', 1),
  set: { ...DEFAULTS, ...LS.get('graph', {}), show: { ...DEFAULTS.show, ...LS.get('graph', {}).show }, q: '' }, drawer: LS.get('drawer', false), folded: new Set(LS.get('folded', [])), cols: LS.get('cols', [250, 300]),
};
const el = s => ui.root.querySelector(s), all = s => [...ui.root.querySelectorAll(s)];
const node = id => ui.ix?.nodes.get(id);
const err = e => toast(({ EXISTS: w('That name is already taken', 'Такое название уже есть'), BAD_PATH: w('This name cannot be used for a file', 'Такое имя нельзя дать файлу'), NO_DISK: w('Files can be attached in the Windows app', 'Файлы можно прикреплять в приложении для Windows') })[e.message] || w('Could not save: ', 'Не удалось сохранить: ') + e.message);

// ---------- loading, saving ----------
async function load() {
  const d = await store.load(), conflicts = [];
  const next = new Map(d.files.map(f => [f.path, f]));
  for (const [path, text] of ui.dirty) { // typed here, not on disk yet
    const disk = next.get(path), before = ui.files.get(path)?.saved;
    if (disk && before != null && disk.text !== before && disk.text !== text) conflicts.push([path, disk.text]);
    next.set(path, { ...(disk || { path, ctime: Date.now(), mtime: Date.now() }), text });
  }
  for (const f of next.values()) f.saved = ui.dirty.has(f.path) ? ui.files.get(f.path)?.saved ?? '' : f.text;
  ui.files = next; ui.folders = new Set(d.folders); ui.attachments = d.attachments; ui.dir = d.dir;
  for (const [path, text] of conflicts) { const p = freePath(folderOf(path), baseName(path) + w(' (other copy)', ' (другая копия)')); await write(p, text); toast(w('This note was also changed in another program. Both versions are kept.', 'Заметку изменили и в другой программе. Сохранены обе версии.')); }
}
async function migrate() {
  const words = { untitled: w('Untitled', 'Без названия'), checklist: w('Checklist', 'Подзадачи'), links: w('Links', 'Связи') }, out = [], done = LS.get('imported', []);
  const titles = id => { const i = id.indexOf(':'), k = id.slice(i + 1), t = id[0]; return t === 'm' ? S.missions.find(m => m.id === k)?.name : t === 'd' ? k : t === 'h' ? S.habits.find(h => h.id === k)?.name : t === 'r' ? S.records.find(r => r.id === k)?.title : t === 'p' ? S.places.find(p => p.id === k)?.name : t === 'o' ? S.missions.flatMap(m => m.objectives || []).find(o => k.endsWith(':' + o.id))?.text : t === 's' ? S.habits.flatMap(h => h.subtasks || []).find(x => x.id === k)?.name : ''; };
  for (const key of Object.keys(localStorage)) if (/^sobran\.pages\.1\.(?!.*\.(last|at)$)/.test(key) && !done.includes(key)) { // notebook of version 1.3
    if (window.snapshotMode !== (key === 'sobran.pages.1.snapshot') && window.snapshotMode) continue;
    try { out.push(...convertOldPages(JSON.parse(localStorage.getItem(key)), titles, words)); } catch { /* unreadable old data stays where it is */ }
    done.push(key);
  }
  // done before, but that build's database could not be opened then (it had version 3): read it once more
  const again = window.desk && !done.includes('idb-notes-3') && await IDB().then(d => d.version > 2, () => false);
  if ((again || !done.includes('idb-notes')) && window.desk) { // notes of the 25 December build
    try { const j = await idbGet('state', 'main'); for (const n of j?.notes || []) if ((n.title || n.content) && !n.builtin) out.push({ path: (n.folder ? n.folder.split('/').map(cleanTitle).join('/') + '/' : '') + cleanTitle(n.title || words.untitled) + '.md', text: String(n.content || '') }); } catch { /* none */ }
    if (!done.includes('idb-notes')) done.push('idb-notes');
    if (again) done.push('idb-notes-3');
  }
  let n = 0;
  for (const f of out) { const same = ui.files.get(f.path); if (same?.text === f.text) continue; await write(same ? freePath(folderOf(f.path), baseName(f.path)) : f.path, f.text); n++; }
  LS.set('imported', done);
  if (n) toast(w('Notes moved from the previous version: ', 'Заметок перенесено из прошлой версии: ') + n);
}
async function write(path, text) {
  const old = ui.files.get(path); ui.files.set(path, { ctime: Date.now(), ...old, path, text, mtime: Date.now() });
  for (let f = folderOf(path); f; f = folderOf(f)) ui.folders.add(f);
  const mtime = await store.write(path, text); const f = ui.files.get(path); if (f) { f.saved = text; f.mtime = mtime; } return path;
}
let saveT = 0;
function typed(path, text) {
  const f = ui.files.get(path); if (f) f.text = text; else ui.files.set(path, { path, text, ctime: Date.now(), mtime: Date.now(), saved: null });
  ui.dirty.set(path, text); state(w('Saving…', 'Сохраняю…')); clearTimeout(saveT); saveT = setTimeout(flush, 350); soon();
}
let flushing = null;
function flush() {
  clearTimeout(saveT);
  if (flushing) return flushing.then(() => ui.dirty.size ? flush() : 0);
  flushing = (async () => { for (const [path, text] of [...ui.dirty]) { try { await write(path, ui.files.get(path)?.text ?? text); if (ui.dirty.get(path) === text) ui.dirty.delete(path); } catch (e) { state(w('Not saved', 'Не сохранено')); err(e); return; } } state(store.disk ? w('Saved', 'Сохранено') : w('Saved in this browser', 'Сохранено в браузере')); })().finally(() => { flushing = null; });
  return flushing;
}
const state = t => { const s = ui.root && el('#bstate'); if (s) s.textContent = t; };
let ixT = 0; const soon = () => { clearTimeout(ixT); ixT = setTimeout(() => { index(); left(); right(); graph(); ui.editor?.refresh(); }, 260); };
function index() {
  ui.stamp++;
  ui.ix = buildIndex({ S, C, files: [...ui.files.values()], attachments: ui.attachments, labels: { places: Object.fromEntries(Object.entries(PKIND).map(([k, v]) => [k, tr(v)])), untitled: w('Untitled', 'Без названия') } });
}
function freePath(folder, name) { const at = n => (folder ? folder + '/' : '') + n + '.md', low = new Set([...ui.files.keys()].map(p => baseName(p).toLowerCase())); let n = name, i = 1; while (low.has(n.toLowerCase())) n = name + ' ' + (++i); return at(n); }

// ---------- actions ----------
async function create(name = '', text = '', folder = ui.cwd || '') {
  name = cleanTitle(name || w('Untitled', 'Без названия')); const path = freePath(folder, name);
  try { await write(path, text); } catch (e) { return err(e); }
  index(); ui.open.add('@notes'); for (let f = folder; f; f = folderOf(f)) ui.open.add('/' + f);
  open('n:' + path); return path;
}
async function follow(target, newTab = false) {
  let [t] = target.split('#'), h = target.slice(t.length + 1);
  const id = ui.ix.resolve(t), file = !id && ui.ix.attachment(t);
  if (file) return store.reveal(file);
  if (id) { open(id, { newTab }); if (h) { const p = parseNote(ui.files.get(node(id)?.path)?.text || ''), x = p.headings.find(q => q.text.toLowerCase() === h.toLowerCase()); if (x) ui.editor.reveal(Math.max(0, x.start - ui.prefix.length)); } return; }
  const parts = t.split('/'), name = parts.pop(); await create(name, '', parts.map(cleanTitle).join('/') || (node(ui.id)?.type === 'note' ? folderOf(node(ui.id).path) : ''));
}
/** Changes every [[old]] into [[new]] in all files and in the texts that live on the phone. */
async function relink(is, to, skip = null) {
  await flush(); const files = []; let phone = 0;
  for (const t of ui.ix.texts) {
    const text = t.path ? ui.files.get(t.path)?.text : t.text; if (!text || t.id === skip && !t.path) continue; const next = retarget(text, is, to); if (next === text) continue;
    if (t.path) { files.push({ path: t.path, text: next }); ui.files.get(t.path).text = next; } else if (!Cards.ro()) { setPhoneText(t, next); phone++; }
  }
  if (files.length) { await store.writeMany(files); for (const f of files) ui.files.get(f.path).saved = f.text; }
  return files.length + phone;
}
function setPhoneText(t, text) {
  const k = t.id.slice(2);
  if (t.id[0] === 'm') saveMission(k, { [t.field]: text }); else if (t.id[0] === 'd') saveDay(k, { note: text }); else if (t.id[0] === 'p') savePlace(k, { notes: text }); else if (t.id[0] === 'r') saveRec(k, { notes: text });
  else if (t.id[0] === 'o') { const [m, o] = k.split(/:(?=[^:]*$)/); setObj(m, o, { text }); }
}
async function rename(id, title) {
  const n = node(id), clean = cleanTitle(title); if (!n || n.type !== 'note' || clean === baseName(n.path)) return left();
  const clash = [...ui.files.keys()].some(p => p !== n.path && baseName(p).toLowerCase() === clean.toLowerCase());
  if (clash) { toast(w('That name is already taken', 'Такое название уже есть')); const t = el('#btitle'); if (t) t.value = baseName(n.path); return; }
  await moveTo(n.path, (folderOf(n.path) ? folderOf(n.path) + '/' : '') + clean + '.md');
}
async function moveTo(from, to) {
  const old = 'n:' + from, owner = ui.ix.byPath.get(from), nameChanged = baseName(from) !== baseName(to), resolve = ui.ix.resolve, noExt = from.replace(/\.md$/i, '').toLowerCase(); let count = 0;
  try {
    await flush(); await store.rename(from, to);
    const f = ui.files.get(from); ui.files.delete(from); ui.files.set(to, { ...f, path: to }); for (const t of ui.ix.texts) if (t.path === from) t.path = to;
    const viaAlias = new Set(ui.ix.parsed.get(from)?.aliases.map(a => a.toLowerCase()));
    count = await relink(t => resolve(t) === owner && !viaAlias.has(t.toLowerCase()) && (nameChanged || t.toLowerCase() === noExt) && !/^[a-z]:/.test(t), baseName(to));
  } catch (e) { err(e); }
  const id = 'n:' + to, sw = x => x === old ? id : x; ui.tabs = ui.tabs.map(sw); ui.id = sw(ui.id); ui.back = ui.back.map(sw); ui.fwd = ui.fwd.map(sw);
  index(); reopen(); if (nameChanged && count) toast(w('Links updated in notes: ', 'Ссылки обновлены в заметках: ') + count);
}
async function moveFolder(from, to) {
  try { await flush(); await store.rename(from, to); } catch (e) { return err(e); }
  const sw = x => x?.startsWith('n:' + from + '/') ? 'n:' + to + x.slice(from.length + 2) : x; ui.tabs = ui.tabs.map(sw); ui.id = sw(ui.id); ui.back = ui.back.map(sw); ui.fwd = ui.fwd.map(sw);
  const pre = from.toLowerCase() + '/'; for (const t of ui.ix.texts) if (t.path?.startsWith(from + '/')) t.path = to + t.path.slice(from.length);
  const files = new Map(); for (const [p, f] of ui.files) { const q = p.startsWith(from + '/') ? to + p.slice(from.length) : p; files.set(q, { ...f, path: q }); } ui.files = files;
  const changed = []; for (const f of ui.files.values()) { let text = f.text; for (const l of parseNote(text).links) if (l.target.toLowerCase().startsWith(pre)) text = retarget(text, t => t === l.target, to + l.target.slice(from.length)); if (text !== f.text) { f.text = f.saved = text; changed.push({ path: f.path, text }); } }
  if (changed.length) await store.writeMany(changed);
  await load(); index(); ui.open.add('/' + to); reopen();
}
async function remove(path, folder = false) {
  const n = folder ? [...ui.files.keys()].filter(p => p.startsWith(path + '/')).length : 0;
  if (!confirm(folder ? w(`Delete the folder “${path}” and its ${n} notes? They go to the Recycle Bin.`, `Удалить папку «${path}» и заметок в ней: ${n}? Они попадут в Корзину.`) : w(`Delete “${baseName(path)}”? It goes to the Recycle Bin. Links to it stay as uncreated notes.`, `Удалить «${baseName(path)}»? Файл попадёт в Корзину. Ссылки на него останутся как несозданные заметки.`))) return;
  try { await flush(); await store.remove(path); } catch (e) { return err(e); }
  await load(); index(); ui.tabs = ui.tabs.filter(node); if (!node(ui.id)) ui.id = ui.tabs.at(-1) || null; reopen();
}
function daily() { ui.map = false; open('d:' + C.today); if (!node('d:' + C.today)?.path && !ui.editor?.text()) ui.editor?.view.focus(); }

function open(id, { newTab = false, history = true, keepMap = false } = {}) {
  if (!node(id)) return;
  if (history && ui.id && ui.id !== id) { ui.back.push(ui.id); if (ui.back.length > 60) ui.back.shift(); ui.fwd = []; }
  if (!ui.tabs.includes(id)) { const i = ui.tabs.indexOf(ui.id); if (newTab || i < 0) ui.tabs.push(id); else ui.tabs[i] = id; }
  ui.id = id; if (!keepMap) { ui.map = false; ui.wide = false; } LS.set('tabs', ui.tabs); LS.set('active', id); LS.set('map', ui.map); reopen();
}
function reopen() { layout(); left(); centre(); right(); graph(); }
function source(id) {
  const k = id.slice(2);
  if (id[0] === 'm' || id[0] === 'o') { sel.mission = id[0] === 'm' ? k : k.split(':')[0]; go(window.snapshotMode ? 'journal' : 'missions'); } else if (id[0] === 'r') { sel.rec = k; Object.assign(filt, { q: '', cat: '', kind: '' }); go('archive'); }
  else if (id[0] === 'p') { sel.place = k; go('places'); } else if (id[0] === 'd') { filt.month = k.slice(0, 7); filt.mission = ''; go('journal'); } else go('settings');
}

// ---------- page skeleton ----------
const IC = { note: '<path d="M4 2h5l3 3v9H4z M9 2v3h3"/>', folder: '<path d="M2 4h4l1.5 1.5H14V13H2z"/>', day: '<path d="M3 4h10v9H3z M3 7h10 M6 2v3 M10 2v3"/>', map: '<circle cx="4" cy="11" r="2"/><circle cx="12" cy="4" r="2"/><circle cx="12" cy="12" r="1.5"/><path d="M5.5 9.7 10.5 5.4 M6 11.3l4.5.5"/>', wide: '<path d="M2 6V2h4 M10 2h4v4 M14 10v4h-4 M6 14H2v-4"/>', gear: '<path d="M2 5h7 M12 5h2 M2 11h2 M7 11h7"/><circle cx="10.5" cy="5" r="1.5"/><circle cx="5.5" cy="11" r="1.5"/>', dots: '<circle cx="3.5" cy="8" r=".8"/><circle cx="8" cy="8" r=".8"/><circle cx="12.5" cy="8" r=".8"/>', x: '<path d="M4 4l8 8 M12 4l-8 8"/>', l: '<path d="M10 3 5 8l5 5"/>', r: '<path d="M6 3l5 5-5 5"/>', plus: '<path d="M8 3v10 M3 8h10"/>', eye: '<path d="M1.5 8s2.5-4.5 6.5-4.5S14.5 8 14.5 8 12 12.5 8 12.5 1.5 8 1.5 8z"/><circle cx="8" cy="8" r="2"/>', pen: '<path d="M3 13l.7-3L11 2.7l2.3 2.3L6 12.3z"/>', fit: '<circle cx="8" cy="8" r="2"/><path d="M8 1.5v2.5 M8 12v2.5 M1.5 8H4 M12 8h2.5"/>', play: '<path d="M5 3l8 5-8 5z"/>', link: '<path d="M6.5 9.5l3-3 M7 4.5 8.5 3a2.8 2.8 0 0 1 4 4L11 8.5 M9 11.5 7.5 13a2.8 2.8 0 0 1-4-4L5 7.5"/>' };
const icon = k => `<svg viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${IC[k]}</svg>`;
const ib = (act, ic, label, on = false) => `<button class="ib ${on ? 'on' : ''}" data-act="${act}" title="${esc(label)}" aria-label="${esc(label)}">${icon(ic)}</button>`;
function skeleton() {
  const r = document.createElement('div'); r.className = 'brain'; ui.root = r; r.lang = EN ? 'en' : 'ru';
  r.innerHTML = `<aside class="bl-left"><div class="bhead"><input id="bq" type="search" placeholder="${w('Search', 'Поиск')}" autocomplete="off">${ib('new', 'plus', w('New note (Ctrl+N)', 'Новая заметка (Ctrl+N)'))}${ib('newmenu', 'dots', w('More: folder, templates, vault', 'Ещё: папка, шаблоны, хранилище'))}</div><div class="btree" id="btree" role="tree"></div><div class="bfoot"><button class="bl" data-act="daily">${icon('day')} ${w('Today', 'Сегодня')}</button><button class="bl" data-act="map">${icon('map')} ${w('Map', 'Карта')}</button></div></aside>
  <div class="grip" data-grip="0"></div>
  <section class="bl-mid"><div class="btabs" id="btabs"></div><div class="bpage" id="bpage"></div>
   <div class="bmap" id="bmap"><div class="gvhost" id="gvhost"></div><div class="gtop"><input id="gq" type="search" placeholder="${w('Find on the map', 'Найти на карте')}">${ib('fit', 'fit', w('Show everything', 'Показать всё'))}${ib('play', 'play', w('Play how it grew', 'Показать, как росла карта'))}${ib('wide', 'wide', w('Full canvas', 'На весь экран'))}${ib('drawer', 'gear', w('Filters and forces', 'Фильтры и силы'))}</div><div class="gdrawer" id="gdrawer"></div><div class="glegend" id="glegend"></div><div class="gtipb" id="gtipb" hidden></div></div></section>
  <div class="grip" data-grip="1"></div>
  <aside class="bl-right" id="bright"></aside><div class="bmenu" id="bmenu" hidden></div>`;
  r.addEventListener('click', click); r.addEventListener('change', change); r.addEventListener('submit', submit); r.addEventListener('contextmenu', context); r.addEventListener('auxclick', e => { const t = e.target.closest('[data-tab]'); if (t && e.button === 1) closeTab(t.dataset.tab); });
  r.querySelector('#bq').oninput = e => { ui.q = e.target.value; left(); };
  r.querySelector('#bq').onkeydown = e => { if (e.key === 'Enter') { const f = el('#btree [data-open]'); if (f) open(f.dataset.open); else if (ui.q.trim()) create(ui.q.trim()); } else if (e.key === 'Escape') { e.target.value = ui.q = ''; left(); } };
  const gq = r.querySelector('#gq'); gq.oninput = () => { ui.set.q = gq.value; graph(); }; gq.onkeydown = e => { if (e.key === 'Enter') { const best = best1(gq.value); if (best) ui.global.goTo(best); } else if (e.key === 'Escape') { gq.value = ui.set.q = ''; graph(); ui.global.hover = null; } };
  for (const g of r.querySelectorAll('.grip')) g.onpointerdown = e => { const i = +g.dataset.grip, x = e.clientX, v = ui.cols[i]; g.setPointerCapture(e.pointerId); g.onpointermove = m => { ui.cols[i] = Math.max(190, Math.min(520, v + (i ? x - m.clientX : m.clientX - x))); layout(); }; g.onpointerup = () => { g.onpointermove = null; LS.set('cols', ui.cols); }; };
  drag(r);
}
const best1 = q => [...ui.global.at.values()].map(i => [fuzzy(q, i.n.label), i.id]).filter(x => x[0]).sort((a, b) => b[0] - a[0])[0]?.[1];
function layout() {
  const r = ui.root; r.style.setProperty('--bl', ui.cols[0] + 'px'); r.style.setProperty('--br', ui.cols[1] + 'px'); r.classList.toggle('mapon', ui.map); r.classList.toggle('wide', ui.map && ui.wide);
}

// ---------- left: explorer ----------
const dotOf = n => `<i class="tdot t-${n.type}" style="--c:${colourOf(n, ui.pal ||= palette())}"></i>`;
function row(id, label, depth, extra = '', kind = '') { const n = node(id); return `<button class="tr ${id === ui.id ? 'on' : ''}" role="treeitem" data-open="${esc(id)}" ${n?.path && n.type === 'note' ? 'draggable="true"' : ''} style="--d:${depth}">${n ? dotOf(n) : ''}<span>${esc(label)}</span>${extra ? `<em>${extra}</em>` : ''}</button>`; }
function branch(key, label, depth, inner, extra = '', path = null) { const on = ui.open.has(key); return `<button class="tr fold ${on ? 'open' : ''}" role="treeitem" aria-expanded="${on}" data-fold="${esc(key)}" ${path != null ? `data-folder="${esc(path)}" ${path ? 'draggable="true"' : ''}` : ''} style="--d:${depth}">${icon('r')}<span>${esc(label)}</span>${extra !== '' ? `<em>${extra}</em>` : ''}</button>${on ? inner() : ''}`; }
function left() {
  const t = el('#btree'), keep = t.scrollTop; ui.pal = palette();
  if (ui.q.trim()) {
    const q = ui.q.trim(), hits = [];
    for (const n of ui.ix.nodes.values()) { const f = fuzzy(q, n.label); if (f) hits.push([f + (n.type === 'note' ? 60 : 0), n, null]); }
    const seen = new Set(hits.filter(h => h[0] > 400).map(h => h[1].id)), lq = q.toLowerCase();
    if (q.length > 1) for (const x of ui.ix.texts) { const i = x.text.toLowerCase().indexOf(lq); if (i >= 0 && !seen.has(x.id)) { seen.add(x.id); hits.push([300, node(x.id), x.text.slice(Math.max(0, i - 28), i + q.length + 50).replace(/\s+/g, ' ')]); } }
    const uniq = new Map(); for (const h of hits.sort((a, b) => b[0] - a[0])) if (!uniq.has(h[1].id)) uniq.set(h[1].id, h);
    t.innerHTML = [...uniq.values()].slice(0, 80).map(([, n, sn]) => row(n.id, n.label, 0, esc(typeWord(n.type))) + (sn ? `<div class="sn">${esc(sn)}</div>` : '')).join('') || `<p class="mut pad">${w('Nothing found. Press Enter to create this note.', 'Ничего не найдено. Нажмите Enter, чтобы создать заметку.')}</p>`;
    return;
  }
  const ops = [...S.missions].sort((a, b) => b.start.localeCompare(a.start));
  const days = [...ui.ix.nodes.values()].filter(n => n.type === 'day').sort((a, b) => b.id.localeCompare(a.id));
  const months = new Map(); for (const d of days) { const k = d.id.slice(2, 9); if (!months.has(k)) months.set(k, []); months.get(k).push(d); }
  const lang = EN ? 'en' : 'ru', monthName = k => { const s = new Date(k + '-15').toLocaleDateString(lang, { month: 'long', year: 'numeric' }); return s[0].toUpperCase() + s.slice(1); };
  const dayRow = (d, depth) => row(d.id, new Date(d.id.slice(2) + 'T12:00').toLocaleDateString(lang, { day: 'numeric', month: 'short', weekday: 'short' }), depth, d.ref.focusMin ? d.ref.focusMin + w(' min', ' мин') : '');
  const placeTree = (pid, depth) => S.places.filter(p => (p.parentId || null) === pid).map(p => { const n = node('p:' + p.id), kids = () => placeTree(p.id, depth + 1) + S.records.filter(r => r.placeId === p.id && !r.archived).map(r => row('r:' + r.id, title(r), depth + 1)).join(''); return `<div class="pair">${branch('p:' + p.id, n.label, depth, kids, S.records.filter(r => r.placeId === p.id && !r.archived).length || '')}<button class="ib go" data-open="p:${esc(p.id)}" title="${w('Open', 'Открыть')}">${icon('note')}</button></div>`; }).join('');
  const loose = S.records.filter(r => !r.archived && !S.places.some(p => p.id === r.placeId));
  const inFolder = f => [...ui.files.values()].filter(x => folderOf(x.path) === f && !ui.ix.pageOf.has(ui.ix.byPath.get(x.path))).sort((a, b) => baseName(a.path).localeCompare(baseName(b.path), lang, { numeric: true }));
  const subs = f => [...ui.folders].filter(x => folderOf(x) === f && (x !== 'Attachments')).sort((a, b) => a.localeCompare(b, lang, { numeric: true }));
  const pagesOnly = f => f === 'Sobran' && !inFolder(f).length && !subs(f).length;
  const folder = (f, depth) => subs(f).filter(x => !pagesOnly(x)).map(x => branch('/' + x, x.split('/').pop(), depth, () => folder(x, depth + 1), '', x)).join('') + inFolder(f).map(x => row('n:' + x.path, baseName(x.path), depth)).join('');
  const notes = [...ui.files.keys()].length - ui.ix.pageOf.size;
  t.innerHTML = branch('@ops', w('Operations', 'Операции'), 0, () => ops.map(m => { const s = node('m:' + m.id).st; return `<div class="pair">${row('m:' + m.id, m.name, 1, `<b class="${s.key === 'WON' ? 'good' : s.key === 'RUNNING' ? 'act' : ''}">${s.total ? Math.round(s.pct * 100) + '%' : esc(Cards.resultWord(s.key))}</b>`)}<span class="mini">${s.days.slice(0, 14).map(d => `<i class="${Cards.TONE[d.colour]}"></i>`).join('')}</span></div>`; }).join('') || none(w('Create one in the Operations tab.', 'Создайте во вкладке «Миссии».')), ops.length)
    + branch('@days', w('Daily logs', 'Дневник по дням'), 0, () => [...months].map(([k, ds], i) => branch('@m' + k, monthName(k), 1, () => ds.map(d => dayRow(d, 2)).join(''), ds.length)).join(''), days.length)
    + branch('@arch', w('Archive and places', 'Архив и места'), 0, () => placeTree(null, 1) + (loose.length ? branch('@loose', w('Not placed anywhere', 'Место не указано'), 1, () => loose.map(r => row('r:' + r.id, title(r), 2)).join(''), loose.length) : '') || none(w('Synced from your phone when it is connected.', 'Появится после синхронизации с телефоном.')), S.records.filter(r => !r.archived).length + S.places.length)
    + branch('@habits', w('Habits', 'Привычки'), 0, () => S.habits.filter(h => !h.archived).map(h => row('h:' + h.id, h.name, 1)).join(''), S.habits.filter(h => !h.archived).length)
    + `<div class="sep"></div>` + branch('@notes', w('Notes', 'Заметки'), 0, () => folder('', 1) || none(w('No notes yet. Press + to write the first one.', 'Заметок пока нет. Нажмите +, чтобы написать первую.')), notes, '');
  t.scrollTop = keep;
}
const none = s => `<p class="mut pad">${s}</p>`;
const typeWord = t => ({ op: w('Operation', 'Операция'), day: w('Day', 'День'), goal: w('Objective', 'Цель'), habit: w('Habit', 'Привычка'), item: w('Archive', 'Архив'), pay: w('Payment', 'Платёж'), place: w('Place', 'Место'), note: w('Note', 'Заметка'), ghost: w('Not created', 'Не создана'), tag: w('Tag', 'Тег'), file: w('File', 'Файл') })[t];
const typeMany = t => ({ op: w('Operations', 'Операции'), day: w('Daily logs', 'Дни'), goal: w('Objectives', 'Цели'), habit: w('Habits', 'Привычки'), item: w('Archive items', 'Архив'), pay: w('Payments', 'Платежи'), place: w('Places', 'Места'), note: w('Notes', 'Заметки'), ghost: w('Not created yet', 'Несозданные'), tag: w('Tags', 'Теги'), file: w('Attachments', 'Вложения') })[t];
function drag(r) {
  let from = null;
  r.addEventListener('dragstart', e => { const t = e.target.closest?.('.tr[draggable]'); if (!t) return; from = t.dataset.open ? { note: node(t.dataset.open).path } : { folder: t.dataset.folder }; e.dataTransfer.setData('text/plain', t.textContent); });
  const target = e => { const t = e.target.closest?.('.btree .tr'); if (!t || !from) return null; return t.dataset.folder != null ? t.dataset.folder : t.dataset.open?.startsWith('n:') ? folderOf(node(t.dataset.open).path) : null; };
  r.addEventListener('dragover', e => { for (const x of all('.tr.dropin')) x.classList.remove('dropin'); if (target(e) != null) { e.preventDefault(); e.target.closest('.tr').classList.add('dropin'); } });
  r.addEventListener('drop', e => { const to = target(e), f = from; from = null; for (const x of all('.tr.dropin')) x.classList.remove('dropin'); if (to == null || !f) return; e.preventDefault(); const src = f.note || f.folder, dest = (to ? to + '/' : '') + src.split('/').pop(); if (dest === src || (f.folder && (to + '/').startsWith(f.folder + '/'))) return; f.note ? moveTo(src, dest) : moveFolder(src, dest); });
  r.addEventListener('dragend', () => { from = null; });
}

// ---------- centre: tabs, page, editor ----------
function tabs() {
  ui.tabs = ui.tabs.filter(node);
  el('#btabs').innerHTML = `${ib('back', 'l', w('Back (Alt+←)', 'Назад (Alt+←)'))}${ib('fwd', 'r', w('Forward (Alt+→)', 'Вперёд (Alt+→)'))}<div class="tabrow" role="tablist"><button class="btab ${ui.map ? 'on' : ''}" role="tab" data-act="map">${icon('map')}<span>${w('Map', 'Карта')}</span></button>${ui.tabs.map(id => `<div class="btab ${!ui.map && id === ui.id ? 'on' : ''}" role="tab" data-tab="${esc(id)}" title="${esc(node(id).label)}">${dotOf(node(id))}<span>${esc(node(id).label)}</span><button data-close="${esc(id)}" aria-label="${w('Close', 'Закрыть')}">${icon('x')}</button></div>`).join('')}</div><span id="bstate" class="mut" role="status"></span>`;
  el('[data-act=back]').disabled = !ui.back.length; el('[data-act=fwd]').disabled = !ui.fwd.length;
}
function closeTab(id) { const i = ui.tabs.indexOf(id); if (i < 0) return; ui.tabs.splice(i, 1); if (id === ui.id) { ui.id = ui.tabs[Math.min(i, ui.tabs.length - 1)] || null; if (!ui.id) ui.map = true; } LS.set('tabs', ui.tabs); LS.set('active', ui.id); reopen(); }
function card(n) {
  if (n.type === 'op') return Cards.opCard(n.ref); if (n.type === 'day') return Cards.dayCard(n.ref); if (n.type === 'habit') return Cards.habitCard(n.ref); if (n.type === 'goal') return Cards.goalCard(n.ref, n.op);
  if (n.type === 'item' || n.type === 'pay') return Cards.recCard(n.ref); if (n.type === 'place') return Cards.placeCard(n.ref);
  if (n.type === 'ghost') return `<section class="ent"><p>${w('Something links here, but the note does not exist yet.', 'На эту страницу есть ссылки, но её ещё нет.')}</p><button class="btn" data-act="makeghost">${w('Create this note', 'Создать заметку')}</button></section>`;
  if (n.type === 'file') return `<section class="ent"><button class="btn ghost sm" data-act="reveal">${w('Open the file', 'Открыть файл')}</button><div id="bfile"></div></section>`;
  return '';
}
const canWrite = n => !['ghost', 'tag', 'file'].includes(n.type);
let shownFor = null;
function centre() {
  tabs(); const box = el('#bpage'), n = node(ui.id);
  if (!n) { ui.editor?.destroy(); ui.editor = null; shownFor = null; box.innerHTML = `<div class="bempty"><h2>${w('Your second brain', 'Ваш второй мозг')}</h2><p>${w('Open an operation or a day on the left, or start a note. Link anything by typing [[.', 'Откройте операцию или день слева или начните заметку. Чтобы связать что угодно, введите [[.')}</p><div class="erow"><button class="btn" data-act="new">${w('New note', 'Новая заметка')}</button><button class="btn ghost" data-act="daily">${w('Open today', 'Открыть сегодня')}</button></div></div>`; return; }
  ui.editor?.destroy(); ui.editor = null; shownFor = n.id;
  const own = n.type === 'note', crumbs = own && folderOf(n.path) ? folderOf(n.path).split('/').join(' / ') : typeWord(n.type);
  box.innerHTML = `<div class="pbar"><span class="mut crumb">${esc(crumbs)}</span>${canWrite(n) ? `<span class="fmt">${[['b', '<b>B</b>', w('Bold (Ctrl+B)', 'Жирный (Ctrl+B)')], ['i', '<i>I</i>', w('Italic (Ctrl+I)', 'Курсив (Ctrl+I)')], ['h', 'H', w('Heading', 'Заголовок')], ['task', '☑', w('Task', 'Задача')], ['list', '•', w('List', 'Список')]].map(([k, v, t]) => `<button class="ib" data-fmt="${k}" title="${t}" aria-label="${t}">${v}</button>`).join('')}<button class="ib txt" data-fmt="link" title="${w('Link the selected text (Ctrl+L)', 'Сделать выделенное ссылкой (Ctrl+L)')}">${icon('link')} [[ ]]</button></span>${ib('mode', ui.mode === 'edit' ? 'eye' : 'pen', ui.mode === 'edit' ? w('Reading view (Ctrl+E)', 'Чтение (Ctrl+E)') : w('Edit (Ctrl+E)', 'Правка (Ctrl+E)'))}` : ''}${ib('pagemenu', 'dots', w('More', 'Ещё'))}</div>
   <div class="pscroll"><div class="pcol">${own ? `<input id="btitle" maxlength="120" value="${esc(baseName(n.path))}" aria-label="${w('Title', 'Название')}" spellcheck="false">` : `<h1 class="ptitle">${esc(n.label)}</h1>`}<div id="bcard">${card(n)}</div><div id="bedit"></div><div id="bread" class="md"></div></div></div>`;
  if (own) { const t = el('#btitle'); t.onkeydown = e => { if (e.key === 'Enter') { e.preventDefault(); t.blur(); ui.editor?.view.focus(); } }; t.onblur = () => rename(ui.id, t.value); }
  if (n.type === 'file') preview(n.path, el('#bfile'));
  if (!canWrite(n)) return;
  const text = n.path ? ui.files.get(n.path)?.text || '' : '', fm = frontmatter(text); ui.prefix = !own && fm.data.sobran ? text.slice(0, fm.end) : '';
  if (ui.mode === 'read') return reading(text.slice(ui.prefix.length));
  ui.editor = createEditor(el('#bedit'), api); ui.editor.open(text.slice(ui.prefix.length), false);
}
const api = {
  exists: t => !!(ui.ix.resolve(t.split('#')[0]) || ui.ix.attachment(t)), stamp: () => ui.stamp, follow, url: u => window.desk ? desk.open(u) : window.open(u, '_blank', 'noopener'),
  tag: t => { const id = 't:' + t.toLowerCase(); index(); open(id); }, tags: () => [...ui.ix.nodes.values()].filter(n => n.type === 'tag').map(n => n.label.slice(1)),
  placeholder: () => w('Write here. Type [[ to link anything, # for a tag.', 'Пишите здесь. [[ — связать что угодно, # — тег.'),
  block: (src, d) => { d.innerHTML = Cards.blockHtml(src, ui.ix.resolve); }, image: (name, d) => preview(ui.ix.attachment(name.split('|')[0]), d),
  suggest(q) {
    const out = [];
    for (const n of ui.ix.nodes.values()) { if (n.type === 'tag' || n.id === ui.id) continue; let s = fuzzy(q, n.label); if (n.type === 'day') s = Math.max(s, q ? fuzzy(q, n.id.slice(2)) : 0); if (!s) continue; out.push([s * (n.type === 'note' ? 1.15 : n.type === 'op' ? 1.1 : n.type === 'ghost' ? .7 : 1) + (q ? 0 : n.type === 'day' ? (n.born / 1e13) : n.type === 'note' ? 3 : n.type === 'op' ? 2 : .5), n]); }
    out.sort((a, b) => b[0] - a[0]);
    const list = out.slice(0, 50).map(([, n]) => ({ label: n.label, text: ui.ix.linkText(n.id), type: n.type, detail: n.type === 'note' && folderOf(n.path) ? folderOf(n.path) : n.type === 'op' ? Cards.resultWord(n.st.key) : n.type === 'day' ? Cards.dayWord(n.colour) : n.type === 'item' || n.type === 'pay' ? C.paths?.[n.ref.placeId] || typeWord(n.type) : typeWord(n.type) }));
    const c = q.trim() && cleanTitle(q); if (c && !ui.ix.resolve(c)) list.push({ label: w('New note: ', 'Новая заметка: ') + c, text: c, type: 'ghost', detail: '' });
    return list;
  },
  changed(text) {
    const n = node(ui.id); if (!n || shownFor !== ui.id) return; let path = n.path;
    if (!path) { if (!text.trim()) return; path = freePath('Sobran', cleanTitle(n.type === 'day' ? n.id.slice(2) : n.label)); ui.prefix = `---\nsobran: ${n.id}\n---\n`; n.path = path; ui.folders.add('Sobran'); } // the page of an entity appears with its first words
    typed(path, ui.prefix + text);
  },
  async attach(f) { try { const p = await store.attach(f.name && f.name !== 'image.png' ? f.name : `${w('Image', 'Изображение')} ${C.today} ${Date.now() % 1e5}.png`, await f.arrayBuffer()); ui.attachments.push({ path: p }); index(); return p.split('/').pop(); } catch (e) { err(e); return null; } },
};
const urls = new Map();
async function preview(path, host) {
  if (!path || !/\.(png|jpe?g|gif|webp|svg|bmp)$/i.test(path)) return;
  try { if (!urls.has(path)) { const ext = path.split('.').pop().toLowerCase(); urls.set(path, URL.createObjectURL(new Blob([await store.bytes(path)], { type: ext === 'svg' ? 'image/svg+xml' : 'image/' + (ext === 'jpg' ? 'jpeg' : ext) }))); } const i = new Image(); i.alt = path.split('/').pop(); await new Promise(r => { i.onload = i.onerror = r; i.src = urls.get(path); host.replaceChildren(i); }); } catch { host.textContent = w('The image could not be opened.', 'Изображение не открылось.'); }
}

marked.use({ gfm: true, breaks: true, extensions: [
  { name: 'wiki', level: 'inline', start: s => s.match(/!?\[\[/)?.index, tokenizer(s) { const m = /^(!?)\[\[([^\[\]\n|]+)(?:\|([^\[\]\n]*))?\]\]/.exec(s); if (m) return { type: 'wiki', raw: m[0], embed: !!m[1], target: m[2].trim(), label: m[3] || m[2].replace(/^[a-z]:/, '') }; }, renderer: t => t.embed && /\.(png|jpe?g|gif|webp|svg|bmp)$/i.test(t.target) ? `<span class="embed" data-embed="${esc(t.target)}"></span>` : `<a class="cm-wiki ${api.exists(t.target) ? '' : 'cm-ghost'}" data-follow="${esc(t.target)}" href="#">${esc(t.label)}</a>` },
  { name: 'tag', level: 'inline', start: s => s.match(/(^|\s)#[\p{L}\p{N}_]/u)?.index, tokenizer(s) { const m = /^(\s?)#([\p{L}\p{N}_][\p{L}\p{N}_\/-]*)/u.exec(s); if (m && !/^\d+$/.test(m[2])) return { type: 'tag', raw: m[0], sp: m[1], tag: m[2] }; }, renderer: t => `${t.sp}<a class="cm-tag" data-tagged="${esc(t.tag)}" href="#">#${esc(t.tag)}</a>` },
  { name: 'mark', level: 'inline', start: s => s.indexOf('=='), tokenizer(s) { const m = /^==([^=\n]+)==/.exec(s); if (m) return { type: 'mark', raw: m[0], tokens: this.lexer.inlineTokens(m[1]) }; }, renderer(t) { return `<mark>${this.parser.parseInline(t.tokens)}</mark>`; } },
] });
function reading(text) {
  const fm = frontmatter(text), box = el('#bread'), props = Object.entries(fm.data).filter(([k]) => k !== 'sobran');
  const live = []; const src = text.slice(fm.end).replace(/^```sobran[^\n]*\n([\s\S]*?)^```[ \t]*$/gm, (_, b) => `\n<div data-live="${live.push(b) - 1}"></div>\n`);
  box.innerHTML = (props.length ? `<div class="props">${props.map(([k, v]) => `<div class="kv"><span>${esc(k)}</span><b>${esc([].concat(v).join(', '))}</b></div>`).join('')}</div>` : '') + DOMPurify.sanitize(marked.parse(src), { ADD_ATTR: ['data-follow', 'data-tagged', 'data-live', 'data-embed'], FORBID_TAGS: ['style', 'form', 'iframe', 'object', 'embed'], FORBID_ATTR: ['style', 'onclick'] }) || none(w('This page is empty.', 'Страница пустая.'));
  box.querySelectorAll('[data-live]').forEach(d => { d.innerHTML = Cards.blockHtml(live[+d.dataset.live] || '', ui.ix.resolve); }); box.querySelectorAll('[data-embed]').forEach(d => preview(ui.ix.attachment(d.dataset.embed), d));
  box.querySelectorAll('li > input[type=checkbox], li > p > input[type=checkbox]').forEach((c, i) => { c.disabled = false; c.onclick = () => toggleTask(i); });
}
function toggleTask(i) {
  const n = node(ui.id), text = ui.files.get(n.path).text; let k = 0, fence = false;
  const next = text.split('\n').map(l => { if (/^\s*(```|~~~)/.test(l)) fence = !fence; const m = !fence && /^(\s*(?:[-*+]|\d+[.)])\s+\[)([ xX])(\].*)$/.exec(l); return m && k++ === i ? m[1] + (m[2] === ' ' ? 'x' : ' ') + m[3] : l; }).join('\n');
  typed(n.path, next); reading(next.slice(ui.prefix.length));
}

// ---------- right: what is connected ----------
function section(key, name, count, inner) { const on = !ui.folded.has(key); return `<section class="rs"><button class="rh ${on ? 'open' : ''}" data-rfold="${key}" aria-expanded="${on}">${icon('r')}<span>${name}</span>${count != null ? `<em>${count}</em>` : ''}</button>${on ? inner() : ''}</section>`; }
function right() {
  const box = el('#bright'), n = node(ui.id), keep = box.scrollTop; ui.local?.host.remove();
  if (!n) { ui.local?.destroy(); ui.local = null; box.innerHTML = `<div class="pad">${Cards.scoreHtml(true)}</div>`; return; }
  const back = backlinks(ui.ix, n.id), plain = unlinked(ui.ix, n.id), text = n.path ? ui.files.get(n.path)?.text || '' : '', p = n.path && ui.ix.parsed.get(n.path), outs = ui.ix.edges.filter(e => e.a === n.id && e.b[0] !== 't' && e.kind !== 'cause' || e.b === n.id && ['place', 'goal', 'day', 'rec', 'cause'].includes(e.kind) && n.type !== 'op' && n.type !== 'habit').map(e => e.a === n.id ? e.b : e.a), tags = [...n.out].filter(x => x[0] === 't');
  const hit = (b, act) => h => `<div class="hit" data-open="${esc(b.id)}" ${b.path ? `data-at="${h.start}"` : ''}>${esc(h.parts[0])}<mark>${esc(h.parts[1])}</mark>${esc(h.parts[2])}${act ? `<button class="btn ghost sm" data-link="${esc(b.id)}|${esc(b.path || '')}|${esc(b.field || '')}|${h.start}|${h.end}">${w('Link', 'Связать')}</button>` : ''}</div>`;
  const group = (list, act) => list.map(b => `<div class="hg"><button class="bl" data-open="${esc(b.id)}">${dotOf(node(b.id))} ${esc(node(b.id).label)}</button>${b.hits.slice(0, 6).map(hit(b, act)).join('')}</div>`).join('');
  const sum = l => l.reduce((a, b) => a + b.hits.length, 0), chips = ids => `<div class="chips">${[...new Set(ids)].map(x => node(x) && `<button class="bl" data-open="${esc(x)}">${dotOf(node(x))} ${esc(node(x).label)}</button>`).filter(Boolean).join('')}</div>`;
  box.innerHTML = section('local', w('Local graph', 'Локальный граф'), null, () => `<div class="lg" id="lghost"></div><div class="lgbar"><span class="mut">${w('Depth', 'Глубина')}</span>${[1, 2, 3].map(d => `<button class="ib ${ui.depth === d ? 'on' : ''}" data-depth="${d}">${d}</button>`).join('')}<button class="bl end" data-act="onmap">${w('On the map', 'На карте')}</button></div>`)
    + section('back', n.type === 'tag' ? w('Pages with this tag', 'Страницы с этим тегом') : w('Linked mentions', 'Ссылаются сюда'), n.type === 'tag' ? n.in.size : sum(back), () => n.type === 'tag' ? chips(n.in) : group(back, false) || none(w('Nothing links here yet.', 'Сюда пока никто не ссылается.')))
    + (['tag', 'file'].includes(n.type) ? '' : section('plain', w('Unlinked mentions', 'Упоминания без ссылки'), sum(plain), () => group(plain, true) || none(w('No plain-text mentions.', 'Упоминаний без ссылки нет.'))))
    + (['tag', 'file', 'ghost'].includes(n.type) ? '' : section('out', w('Links from here', 'Ссылки отсюда'), new Set(outs).size, () => outs.length ? chips(outs) : none(w('Type [[ in the text to add one.', 'Введите [[ в тексте, чтобы добавить.'))))
    + (tags.length ? section('tags', w('Tags', 'Теги'), tags.length, () => chips(tags)) : '')
    + (p?.headings.length ? section('outline', w('Outline', 'Содержание'), null, () => p.headings.map(h => `<button class="bl oh" style="--d:${h.level - 1}" data-head="${h.start}">${esc(h.text.replace(/\[\[(?:[^\]|]*\|)?([^\]]*)\]\]/g, '$1'))}</button>`).join('')) : '');
  box.scrollTop = keep; const host = el('#lghost');
  if (host) { if (!ui.local) { ui.localHost = document.createElement('div'); ui.localHost.className = 'gvhost'; host.append(ui.localHost); ui.local = new GraphView(ui.localHost, { local: true, onOpen: id => open(id) }); } else host.append(ui.localHost); ui.local.host = ui.localHost; ui.local.resize(); }
}

// ---------- graphs ----------
const opts = () => ({ repel: ui.set.repel, dist: ui.set.dist, center: ui.set.center, size: ui.set.size, labels: ui.set.labels, arrows: ui.set.arrows });
function graph(refit = false) {
  GraphView.words = Object.fromEntries(['WON', 'LOST', 'RUNNING', 'SOON', 'UNFINISHED', 'NO_GOALS'].map(k => [k, Cards.resultWord(k)]));
  if (ui.local && node(ui.id) && el('#lghost')) { const d = pick(ui.ix, { ...DEFAULTS, show: { ...DEFAULTS.show, ...(node(ui.id).type === 'habit' ? { goal: false } : {}) } }, ui.id, ui.depth); ui.local.setData(d, { focus: ui.id, options: { repel: 190, dist: 46, center: 30, size: .95, labels: 1.5, arrows: ui.set.arrows } }); }
  if (!ui.map) return;
  if (!ui.global) { ui.global = new GraphView(el('#gvhost'), { onOpen: (id, e) => e.shiftKey ? peek(id) : open(id, { newTab: e.ctrlKey || e.metaKey }), onHover: tip }); }
  const d = pick(ui.ix, ui.set); ui.global.setData(d, { focus: ui.id, options: opts(), refit }); drawer(); legend(d);
}
function peek(id) { ui.id = id; if (!ui.tabs.includes(id)) ui.tabs.push(id); reopen(); }
function tip(n, e) {
  const t = el('#gtipb'); if (!n) { t.hidden = true; return; }
  const d = n.ref || {}, more = n.type === 'op' ? `${Cards.resultWord(n.st.key)} · ${w('objectives', 'цели')} ${n.st.done}/${n.st.total} · ${w('non-red', 'без красного')} ${n.st.good}/${n.st.len - n.st.neutral}` : n.type === 'day' ? [Cards.dayWord(n.colour), d.focusMin ? d.focusMin + w(' min', ' мин') : '', n.why].filter(Boolean).join(' · ') : n.type === 'goal' ? (d.done ? w('Done', 'Выполнена') : w('Not done', 'Не выполнена')) + ' · ' + n.op.name : n.type === 'item' || n.type === 'pay' ? C.paths?.[d.placeId] || typeWord(n.type) : typeWord(n.type);
  t.innerHTML = `<b>${esc(n.label)}</b><span>${esc(more)}</span><span>${w('Links', 'Связей')}: ${n.deg}</span>`; t.hidden = false; const b = el('#bmap').getBoundingClientRect(); t.style.left = Math.max(8, Math.min(e.clientX - b.left + 16, b.width - t.offsetWidth - 12)) + 'px'; t.style.top = Math.max(8, Math.min(e.clientY - b.top + 16, b.height - t.offsetHeight - 12)) + 'px';
}
function legend(d) { const n = new Map(); for (const x of d.nodes) n.set(x.n.type, (n.get(x.n.type) || 0) + 1); el('#glegend').innerHTML = `<span>${d.nodes.length} ${w('nodes', 'узлов')} · ${d.edges.length} ${w('links', 'связей')}</span>`; }
function drawer() {
  const box = el('#gdrawer'); box.hidden = !ui.drawer; el('[data-act=drawer]').classList.toggle('on', ui.drawer); if (!ui.drawer || box.contains(document.activeElement) && document.activeElement.type === 'range') return;
  const P = ui.pal ||= palette(), count = {}; for (const n of ui.ix.nodes.values()) count[n.type] = (count[n.type] || 0) + 1;
  const col = { op: P.violet, day: P.blue, goal: P.pink, habit: P.lime, item: P.sky, pay: P.teal, place: P.orange, note: P.note, ghost: P.muted, tag: P.tag, file: P.grey };
  const tg = (k, t, on) => `<label class="sw"><input type="checkbox" data-set="${k}" ${on ? 'checked' : ''}><span>${t}</span></label>`, sl = (k, t, a, b, st) => `<label class="sl"><span>${t}</span><input type="range" data-slide="${k}" min="${a}" max="${b}" step="${st}" value="${ui.set[k]}"></label>`;
  box.innerHTML = `<h4>${w('Show', 'Показывать')}</h4>${LAYERS.filter(k => count[k]).map(k => `<label class="sw"><input type="checkbox" data-layer="${k}" ${ui.set.show[k] ? 'checked' : ''}><i class="tdot t-${k}" style="--c:${col[k]}"></i><span>${typeMany(k)}</span><em>${count[k]}</em></label>`).join('')}
   <h4>${w('Links', 'Связи')}</h4>${tg('orphans', w('Pages without links', 'Страницы без связей'), ui.set.orphans)}${tg('cause', w('Red days to the missed anchor', 'Красные дни → пропущенный якорь'), ui.set.cause)}${tg('chain', w('Order of days and operations', 'Порядок дней и операций'), ui.set.chain)}${tg('arrows', w('Arrows', 'Стрелки'), ui.set.arrows)}
   <h4>${w('Forces', 'Силы')}</h4>${sl('repel', w('Repel', 'Отталкивание'), 20, 700, 10)}${sl('dist', w('Link distance', 'Длина связи'), 20, 200, 5)}${sl('center', w('Pull to centre', 'Притяжение к центру'), 0, 80, 1)}${sl('size', w('Node size', 'Размер узлов'), .5, 2, .05)}${sl('labels', w('Labels', 'Подписи'), .3, 3, .1)}<button class="btn ghost sm" data-act="greset">${w('Reset', 'Сбросить')}</button> <button class="btn ghost sm" data-act="png">PNG</button>`;
}
let playing = 0;
function play() {
  const g = ui.global, born = [...g.at.values()].map(i => i.n.born).filter(x => x > 1e6).sort((a, b) => a - b); if (!born.length) return; cancelAnimationFrame(playing);
  const t0 = performance.now(), a = born[0] - 1, b = Date.now(), span = 7000; const step = t => { const k = Math.min(1, (t - t0) / span), i = Math.floor(k * (born.length - 1)); g.until = k >= 1 ? Infinity : Math.max(a, born[i]); const L = el('#glegend'); if (!L || !ui.map) { g.until = Infinity; return; } g.wake(); if (k < 1) { L.innerHTML = `<span>${new Date(g.until).toLocaleDateString(EN ? 'en' : 'ru', { day: 'numeric', month: 'long', year: 'numeric' })}</span>`; playing = requestAnimationFrame(step); } else graph(); }; playing = requestAnimationFrame(step);
}

// ---------- events ----------
function menu(items, x, y) { const m = el('#bmenu'), b = ui.root.getBoundingClientRect(); m.innerHTML = items.filter(Boolean).map((it, i) => it === '-' ? '<hr>' : `<button data-m="${i}">${esc(it[0])}</button>`).join(''); m.hidden = false; const list = items.filter(Boolean); m.onclick = e => { const k = e.target.dataset.m; if (k != null) { m.hidden = true; list[+k][1](); } }; m.style.left = Math.min(x - b.left, b.width - m.offsetWidth - 8) + 'px'; m.style.top = Math.min(y - b.top, b.height - m.offsetHeight - 8) + 'px'; }
/** A small in-app prompt: the Windows shell has no window.prompt. */
function ask1(label, value, done) { openModal('ask'); $('modalBox').innerHTML = `<form id="ask1"><label class="field"><span>${esc(label)}</span><input id="ask1i" maxlength="120" value="${esc(value)}"></label><div class="bar" style="margin-top:12px"><button class="btn">${w('OK', 'Готово')}</button><button type="button" class="btn ghost" onclick="closeModal()">${w('Cancel', 'Отмена')}</button></div></form>`; const i = $('ask1i'); i.focus(); i.select(); $('ask1').onsubmit = e => { e.preventDefault(); const v = i.value.trim(); closeModal(); if (v) done(v); }; }
const newFolder = (parent = '') => ask1(w('Folder name', 'Название папки'), '', async v => { const p = (parent ? parent + '/' : '') + cleanTitle(v); try { await store.mkdir(p); } catch (e) { return err(e); } ui.folders.add(p); ui.open.add('@notes'); if (parent) ui.open.add('/' + parent); ui.open.add('/' + p); left(); });
const folderMenu = f => [[w('New note here', 'Новая заметка здесь'), () => create('', '', f)], [w('New folder here', 'Новая папка здесь'), () => newFolder(f)], f && '-', f && [w('Rename', 'Переименовать'), () => ask1(w('Folder name', 'Название папки'), f.split('/').pop(), v => { const to = (folderOf(f) ? folderOf(f) + '/' : '') + cleanTitle(v); if (to !== f) moveFolder(f, to); })], f && [w('Delete', 'Удалить'), () => remove(f, true)]];
function pageMenu(id) {
  const n = node(id), own = n.type === 'note';
  return [own && [w('Rename', 'Переименовать'), () => ask1(w('Title', 'Название'), baseName(n.path), v => rename(id, v))], own && [w('Move to folder', 'Переместить в папку'), () => ask1(w('Folder path, for example Projects/Marketplace', 'Путь папки, например Проекты/Маркетплейс'), folderOf(n.path), v => { const f = v.split('/').map(x => x.trim()).filter(Boolean).map(cleanTitle).join('/'); moveTo(n.path, f + '/' + baseName(n.path) + '.md'); })],
    n.type === 'op' && [w('Write the review', 'Написать разбор'), () => { if (ui.id !== id) open(id); insert(Cards.reviewText(n.ref)); }], canWrite(n) && [w('Insert: scorecard', 'Вставить: привычки'), () => { if (ui.id !== id) open(id); insert('```sobran\n' + w('scorecard', 'привычки') + '\n```\n'); }], canWrite(n) && [w('Insert: running operation', 'Вставить: текущая операция'), () => { if (ui.id !== id) open(id); insert('```sobran\n' + w('active', 'текущая') + '\n```\n'); }],
    [w('Copy link', 'Копировать ссылку'), () => navigator.clipboard.writeText(`[[${ui.ix.linkText(id)}]]`).then(() => toast(w('Link copied', 'Ссылка скопирована')))], store.disk && n.path && [w('Show in folder', 'Показать в папке'), () => flush().then(() => store.reveal(folderOf(n.path) || null))], own && '-', own && [w('Delete', 'Удалить'), () => remove(n.path)]];
}
function insert(text) { if (ui.mode === 'read') { ui.mode = 'edit'; centre(); } const v = ui.editor.view, at = v.state.doc.length, lead = at && !/\n\n$/.test(v.state.doc.toString()) ? '\n\n' : ''; v.dispatch({ changes: { from: at, insert: lead + text }, selection: { anchor: at + lead.length + text.length }, scrollIntoView: true }); v.focus(); }
function mainMenu(x, y) {
  const t = [...ui.files.values()].filter(f => /^(Templates|Шаблоны)\//i.test(f.path));
  menu([[w('New folder', 'Новая папка'), () => newFolder()], [w('New project note', 'Новая заметка проекта'), () => create(w('Project', 'Проект'), Cards.projectText())],
    ...t.map(f => [w('From template: ', 'По шаблону: ') + baseName(f.path), () => create(baseName(f.path), f.text.replace(/\{\{(date|title|operation)\}\}/g, (_, k) => k === 'date' ? C.today : k === 'title' ? baseName(f.path) : S.missions.find(m => m.start <= C.today && C.today < m.end)?.name || ''))]),
    '-', [w('Import .md files', 'Импорт файлов .md'), importMd], store.disk && [w('Open the notes folder', 'Открыть папку с заметками'), () => store.reveal()], store.disk && [w('Use another folder', 'Выбрать другую папку'), async () => { await flush(); const d = await store.choose().catch(err); if (d) { ui.files.clear(); await load(); index(); ui.tabs = ui.tabs.filter(node); if (!node(ui.id)) ui.id = null; reopen(); toast(d); } }]], x, y);
}
function importMd() { const i = document.createElement('input'); i.type = 'file'; i.multiple = true; i.accept = '.md,.json'; i.onchange = async () => { let n = 0; for (const f of i.files) { const t = await f.text(); try { if (/\.json$/i.test(f.name)) { const j = JSON.parse(t); if (j.format !== 'sobran-1') throw 0; for (const x of convertOldPages(j.pages, id => node(id)?.label, { untitled: w('Untitled', 'Без названия'), checklist: w('Checklist', 'Подзадачи'), links: w('Links', 'Связи') })) { await write(freePath(folderOf(x.path), baseName(x.path)), x.text); n++; } } else { await write(freePath(ui.cwd || '', cleanTitle(baseName(f.name))), t); n++; } } catch { toast(w('Not a notes file: ', 'Это не файл заметок: ') + f.name); } } index(); ui.open.add('@notes'); reopen(); if (n) toast(w('Imported: ', 'Импортировано: ') + n); }; i.click(); }

const acts = {
  new: () => create(), newmenu: (e, b) => { const r = b.getBoundingClientRect(); mainMenu(r.left, r.bottom + 4); }, daily, map: () => { ui.map = !ui.map || !node(ui.id); if (!ui.map) ui.wide = false; LS.set('map', ui.map); reopen(); if (ui.map) graph(true); },
  wide: () => { ui.wide = !ui.wide; layout(); }, drawer: () => { ui.drawer = !ui.drawer; LS.set('drawer', ui.drawer); drawer(); }, fit: () => ui.global.fit(), play, png: () => { const a = document.createElement('a'); a.download = 'Sobran-map.png'; a.href = ui.global.png(); a.click(); },
  greset: () => { ui.set = { ...DEFAULTS, show: { ...DEFAULTS.show }, q: ui.set.q }; saveSet(); graph(true); }, back: () => { const id = ui.back.pop(); if (id) { ui.fwd.push(ui.id); open(id, { history: false }); } }, fwd: () => { const id = ui.fwd.pop(); if (id) { ui.back.push(ui.id); open(id, { history: false }); } },
  mode: async () => { ui.mode = ui.mode === 'edit' ? 'read' : 'edit'; index(); centre(); if (ui.mode === 'edit') ui.editor?.view.focus(); }, pagemenu: (e, b) => { const r = b.getBoundingClientRect(); menu(pageMenu(ui.id), r.right - 220, r.bottom + 4); }, source: () => source(ui.id), review: () => insert(Cards.reviewText(node(ui.id).ref)), makeghost: () => follow(node(ui.id).label), reveal: () => store.reveal(node(ui.id).path),
  onmap: () => { const id = ui.id; ui.map = true; LS.set('map', true); reopen(); setTimeout(() => ui.global.goTo(id), 60); },
};
const saveSet = () => LS.set('graph', { ...ui.set, q: '' });
async function click(e) {
  const m = el('#bmenu'); if (!m.hidden && !m.contains(e.target)) m.hidden = true;
  const t = e.target.closest('[data-close],[data-link],[data-act],[data-fmt],[data-depth],[data-rfold],[data-head],[data-file],[data-follow],[data-tagged],[data-open],[data-fold],[data-tab]'); if (!t || t.disabled) return; const d = t.dataset;
  if (d.close) return closeTab(d.close);
  if (d.link) { const [id, path, field, a, b] = d.link.split('|'), n = node(ui.id), to = ui.ix.linkText(ui.id).split('|')[0]; await flush(); if (path) { const f = ui.files.get(path), hit = f.text.slice(+a, +b), next = to === n.label || !hit ? linkMention(f.text, +a, +b, to) : f.text.slice(0, +a) + `[[${to}|${hit}]]` + f.text.slice(+b); await write(path, next).catch(err); } else { const x = ui.ix.texts.find(q => q.id === id && q.field === field); setPhoneText(x, linkMention(x.text, +a, +b, to)); } index(); right(); left(); graph(); return; }
  if (d.act) return acts[d.act]?.(e, t);
  if (d.fmt) { if (ui.mode === 'read') { ui.mode = 'edit'; centre(); } const v = ui.editor?.view; if (v) ({ b: () => wrap(v, '**'), i: () => wrap(v, '*'), h: () => linePrefix(v, '## '), task: () => linePrefix(v, '- [ ] '), list: () => linePrefix(v, '- '), link: () => linkSelection(v) })[d.fmt](); return; }
  if (d.depth) { ui.depth = +d.depth; LS.set('depth', ui.depth); right(); graph(); return; }
  if (d.rfold) { ui.folded.has(d.rfold) ? ui.folded.delete(d.rfold) : ui.folded.add(d.rfold); LS.set('folded', [...ui.folded]); right(); graph(); return; }
  if (d.head) { if (ui.mode === 'read') { ui.mode = 'edit'; centre(); } return ui.editor.reveal(Math.max(0, +d.head - ui.prefix.length)); }
  if (d.file) { e.preventDefault(); return openFile(d.file); } if (d.follow) { e.preventDefault(); return follow(d.follow, e.ctrlKey); } if (d.tagged) { e.preventDefault(); return api.tag(d.tagged); }
  if (d.open) { e.preventDefault(); const id = d.open; if (!node(id)) { if (id.startsWith('d:')) toast(w('No entry for this day', 'За этот день нет записи')); return; } open(id, { newTab: e.ctrlKey || e.metaKey }); if (d.at != null && ui.editor) ui.editor.reveal(Math.max(0, +d.at - ui.prefix.length)); return; }
  if (d.fold) { ui.cwd = d.folder ?? ui.cwd; ui.open.has(d.fold) ? ui.open.delete(d.fold) : ui.open.add(d.fold); LS.set('open', [...ui.open]); return left(); }
  if (d.tab) open(d.tab);
}
function change(e) {
  const d = e.target.dataset, on = e.target.checked;
  if (d.layer) { ui.set.show[d.layer] = on; saveSet(); graph(); } else if (d.set) { ui.set[d.set] = on; saveSet(); graph(); }
  else if (d.goal) { const [m, o] = d.goal.split('|'); setObj(m, o, { done: on, doneDate: on ? C.today : null }); } else if (d.mark) { const [day, h] = d.mark.split('|'); setMark(day, h, e.target.tagName === 'SELECT' ? e.target.value : on ? 'DONE' : ''); }
  else if (d.day) { const [day, k] = d.day.split('|'); saveDay(day, { [k]: k === 'note' ? e.target.value : Math.max(0, Math.min(1440, +e.target.value || 0)) }); }
}
function submit(e) { const m = e.target.dataset.addgoal; if (!m) return; e.preventDefault(); const i = e.target.querySelector('input'), text = i.value.trim(); if (!text) return; const x = S.missions.find(q => q.id === m); ui.focusGoal = true; saveMission(m, { objectives: [...(x.objectives || []), { id: uid(), text, done: false, doneDate: null }] }); }
function context(e) { const t = e.target.closest('.btree .tr,[data-tab]'); if (!t) return; e.preventDefault(); const id = t.dataset.open || t.dataset.tab; if (id && node(id)) menu([[w('Open in a new tab', 'Открыть в новой вкладке'), () => open(id, { newTab: true })], ...pageMenu(id)], e.clientX, e.clientY); else if (t.dataset.folder != null) menu(folderMenu(t.dataset.folder), e.clientX, e.clientY); }
document.addEventListener('click', e => { const t = e.target.closest?.('.score [data-open]'); if (t && !ui.root?.contains(t)) openNote(t.dataset.open); });
document.addEventListener('input', e => { const k = e.target.dataset?.slide; if (!k || !ui.root?.contains(e.target)) return; ui.set[k] = +e.target.value; saveSet(); graph(); });
document.addEventListener('keydown', e => {
  if (!ui.root?.isConnected || modalKind) return; const mod = e.ctrlKey || e.metaKey, k = e.code, hit = f => { e.preventDefault(); e.stopImmediatePropagation(); f(); };
  if (mod && !e.shiftKey && k === 'KeyN') hit(() => create()); else if (mod && k === 'KeyE') hit(() => { if (!ui.map) acts.mode(); }); else if (mod && k === 'KeyG') hit(acts.map); else if (mod && k === 'KeyW') hit(() => ui.map ? 0 : closeTab(ui.id)); else if (mod && (k === 'KeyO' || k === 'KeyK')) hit(switcher); else if (mod && e.shiftKey && k === 'KeyF') hit(() => el('#bq').focus());
  else if (e.altKey && k === 'ArrowLeft') hit(acts.back); else if (e.altKey && k === 'ArrowRight') hit(acts.fwd); else if (mod && k === 'KeyS') hit(flush); else if (k === 'Escape' && ui.wide) hit(acts.wide);
}, true);
function switcher() {
  let pickAt = 0, list = []; openModal('switch');
  $('modalBox').innerHTML = `<input id="swq" placeholder="${w('Jump to a note, day, operation, place…', 'Перейти к заметке, дню, операции, месту…')}" style="width:100%;font-size:16px;border:1px solid var(--line);padding:10px 12px"><div class="res" id="swr" style="margin-top:8px"></div>`;
  const q = $('swq'), draw = () => { $('swr').innerHTML = list.map((o, i) => `<div class="${i === pickAt ? 'on' : ''}" data-i="${i}">${esc(o.label)}<small>${esc(o.detail)}</small></div>`).join(''); $('swr').querySelector('.on')?.scrollIntoView({ block: 'nearest' }); };
  const go1 = i => { const o = list[i]; closeModal(); if (o) follow(o.text.split('|')[0]); }, find = () => { list = api.suggest(q.value).slice(0, 14); pickAt = 0; draw(); };
  q.oninput = find; $('swr').onclick = e => { const d = e.target.closest('[data-i]'); if (d) go1(+d.dataset.i); }; q.onkeydown = e => { if (e.key === 'ArrowDown') { pickAt = Math.min(pickAt + 1, list.length - 1); draw(); e.preventDefault(); } else if (e.key === 'ArrowUp') { pickAt = Math.max(0, pickAt - 1); draw(); e.preventDefault(); } else if (e.key === 'Enter') go1(pickAt); }; q.focus(); find();
}

// ---------- the page calls these ----------
let sig = '', lang = null, theme = null, loading = null;
const dataSig = () => JSON.stringify([S.missions, S.days, S.habits, S.places, S.records, C.today, C.days?.length, C.days?.map(d => d.colour).join('')]);
async function first() { await load(); index(); await migrate(); index(); ui.loaded = true; }
export async function mount(main) {
  if (lang !== null && lang !== EN && ui.root) { ui.editor?.destroy(); ui.local?.destroy(); ui.global?.destroy(); ui.editor = ui.local = ui.global = null; ui.root.remove(); ui.root = null; }
  lang = EN; if (!ui.root) skeleton();
  const fresh = ui.root.parentNode !== main; if (fresh) main.replaceChildren(ui.root);
  if (!ui.loaded) { loading ||= first(); try { await loading; } catch (e) { loading = null; el('#bpage').innerHTML = `<div class="bempty"><h2>${w('The notes folder could not be opened', 'Папку с заметками открыть не удалось')}</h2><p>${esc(e.message)}</p>${store.disk ? `<button class="btn" data-act="newmenu">${w('Choose another folder', 'Выбрать другую папку')}</button>` : ''}</div>`; return; } if (!ui.root.isConnected) return; }
  const now = dataSig(); if (!fresh && now === sig && theme === document.documentElement.dataset.theme && ui.shown) return;
  const same = ui.shown && !fresh, retheme = theme !== document.documentElement.dataset.theme; sig = now; theme = document.documentElement.dataset.theme; index();
  if (!ui.shown || fresh) { ui.shown = true; if (!node(ui.id)) { ui.id = null; const m = S.missions.filter(x => x.start <= C.today).sort((a, b) => a.start.localeCompare(b.start)).at(-1); if (m && !ui.tabs.length) { ui.id = 'm:' + m.id; ui.tabs = [ui.id]; } else ui.map = true; } return reopen(); }
  if (same) { // data came from the phone while the page is open: refresh around the text being typed
    left(); tabs(); const n = node(ui.id), c = el('#bcard'), a = document.activeElement; if (!n) { ui.id = null; return reopen(); }
    if (c && !(c.contains(a) && a.tagName === 'INPUT' && a.type !== 'checkbox' && a.value !== a.defaultValue)) { c.innerHTML = card(n); if (ui.focusGoal) { ui.focusGoal = false; c.querySelector('.addgoal input')?.focus(); } }
    ui.editor?.refresh(); if (ui.mode === 'read' && canWrite(n)) reading((ui.files.get(n.path)?.text || '').slice(ui.prefix.length)); right(); graph(); if (retheme) { ui.global?.wake(); ui.local?.wake(); }
  }
}
store.onChange(async () => { if (!ui.loaded) return; const before = ui.files.get(node(ui.id)?.path)?.text; await load(); index(); if (!ui.root?.isConnected) return; const n = node(ui.id); if (!n) { ui.tabs = ui.tabs.filter(node); ui.id = ui.tabs.at(-1) || null; return reopen(); } const text = ui.files.get(n.path)?.text; left(); if (n.path && text !== before) { if (ui.editor) ui.editor.replace(text.slice(ui.prefix.length)); else reading(text.slice(ui.prefix.length)); } right(); graph(); });
/** An entity was renamed elsewhere in the app or on the phone's queue: links written with the old name follow it. */
export async function renamed(id, before, after) { if (!ui.loaded) { try { await (loading ||= first()); } catch { return; } } const a = cleanTitle(before).toLowerCase(), b = before.trim().toLowerCase(), to = cleanTitle(after); if (!before.trim() || !after.trim() || a === to.toLowerCase()) return; index(); const r = ui.ix.resolve, clash = r(a) && r(a) !== id; if (clash) return; await relink(t => [a, b].includes(t.trim().toLowerCase()), to, null); index(); if (ui.root?.isConnected) reopen(); }
const openNote = id => { if (modalKind) closeModal(); if (id?.startsWith('s:')) id = 'h:' + S.habits.find(h => (h.subtasks || []).some(t => 's:' + t.id === id))?.id; pending = id; go('graph'); }; let pending = null;
export const afterMount = () => { if (pending && ui.loaded) { const id = pending; pending = null; index(); open(id); } };
Object.assign(window, { openNote, taskPage: openNote, sourcePage: source, noteButton: (id, label) => `<button class="btn ghost sm" data-id="${esc(id)}" onclick="openNote(this.dataset.id)">↗ ${esc(label || w('Notes', 'Заметки'))}</button>`, Brain: { mount: async m => { await mount(m); afterMount(); }, renamed, flush, score: () => Cards.scoreHtml(), ui, open } });

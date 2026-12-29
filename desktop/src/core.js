// Pure logic of the second brain: no DOM, so node can test it.

// ---------- Markdown parsing ----------
const blank = s => s.replace(/[^\n]/g, ' ');
/** The same text with code blanked out, so offsets stay true. */
export function maskCode(t) {
  return t.replace(/^(```|~~~)[^\n]*\n[\s\S]*?(?:^\1[^\n]*$|$(?![\s\S]))/gm, blank).replace(/`[^`\n]+`/g, blank);
}
export function frontmatter(t) {
  const m = /^---\r?\n([\s\S]*?)\r?\n?---[ \t]*(?:\r?\n|$)/.exec(t);
  if (!m) return { data: {}, end: 0 };
  const data = {}; let key = null;
  const un = v => v.trim().replace(/^(["'])(.*)\1$/, '$2');
  for (const line of m[1].split(/\r?\n/)) {
    const kv = /^([\p{L}\p{N}_ -]+):\s*(.*)$/u.exec(line), li = /^\s*-\s+(.*)$/.exec(line);
    if (kv) {
      key = kv[1].trim(); const v = kv[2].trim();
      data[key] = /^\[.*\]$/.test(v) && !v.startsWith('[[') ? v.slice(1, -1).split(',').map(un).filter(Boolean) : un(v);
    } else if (li && key) { if (!Array.isArray(data[key])) data[key] = data[key] ? [data[key]] : []; data[key].push(un(li[1])); }
  }
  return { data, end: m[0].length };
}
const list = v => Array.isArray(v) ? v : v ? String(v).split(',').map(x => x.trim()).filter(Boolean) : [];

export function parseNote(text) {
  const fm = frontmatter(text), src = maskCode(text);
  const links = [], tags = [], headings = [];
  for (const m of src.matchAll(/(!?)\[\[([^\[\]\n|]+)(?:\|([^\[\]\n]*))?\]\]/g)) {
    const [target, ...h] = m[2].split('#');
    links.push({ target: target.trim(), heading: h.join('#').trim(), alias: (m[3] || '').trim(), embed: !!m[1], start: m.index, end: m.index + m[0].length });
  }
  const body = blank(src.slice(0, fm.end)) + src.slice(fm.end);
  const noLinks = body.replace(/\[\[[^\]\n]*\]\]/g, blank).replace(/https?:\/\/\S+/g, blank);
  for (const m of noLinks.matchAll(/(^|[\s(,;])#([\p{L}\p{N}_][\p{L}\p{N}_\/-]*)/gu)) if (!/^[\d/_-]+$/.test(m[2])) tags.push(m[2].replace(/\/+$/, ''));
  for (const t of list(fm.data.tags)) tags.push(t.replace(/^#/, ''));
  for (const m of body.matchAll(/^(#{1,6})[ \t]+(.+)$/gm)) headings.push({ level: m[1].length, text: m[2].replace(/\s#+$/, '').trim(), start: m.index });
  return { links, tags: [...new Set(tags)], headings, fm: fm.data, bodyStart: fm.end, aliases: list(fm.data.aliases) };
}
export const baseName = p => p.split('/').pop().replace(/\.md$/i, '');
export const folderOf = p => p.includes('/') ? p.slice(0, p.lastIndexOf('/')) : '';
/** A title that is safe both as a Windows file name and inside [[ ]]. */
export const cleanTitle = s => String(s).replace(/[<>:"/\\|?*#^[\]\u0000-\u001f]+/g, ' ').replace(/\s+/g, ' ').replace(/^[. ]+|[. ]+$/g, '').slice(0, 120) || 'Untitled';
const low = s => String(s).trim().toLowerCase();

/** The paragraph around a position, shortened, as [before, hit, after]. */
export function snippet(text, start, end, span = 90) {
  let a = text.lastIndexOf('\n', start - 1) + 1, b = text.indexOf('\n', end); if (b < 0) b = text.length;
  const cutA = start - a > span, cutB = b - end > span;
  if (cutA) a = start - span; if (cutB) b = end + span;
  return [(cutA ? '…' : '') + text.slice(a, start), text.slice(start, end), text.slice(end, b) + (cutB ? '…' : '')];
}

/** Plain-text occurrences of a title that are not links yet. */
export function findMentions(text, title) {
  const t = title.trim(); if (t.length < 3) return [];
  const fm = frontmatter(text).end;
  const src = blank(text.slice(0, fm)) + maskCode(text).slice(fm)
    .replace(/!?\[\[[^\]\n]*\]\]/g, blank).replace(/\[[^\]\n]*\]\([^)\n]*\)/g, blank).replace(/https?:\/\/\S+/g, blank);
  const re = new RegExp('(?<![\\p{L}\\p{N}_#/])' + t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '(?![\\p{L}\\p{N}_])', 'giu');
  return [...src.matchAll(re)].map(m => ({ start: m.index, end: m.index + m[0].length }));
}
export function linkMention(text, start, end, title) {
  const hit = text.slice(start, end);
  return text.slice(0, start) + (hit === title ? `[[${title}]]` : `[[${title}|${hit}]]`) + text.slice(end);
}
/** Rewrites every [[link]] for which [is] says yes. Headings and aliases stay. */
export function retarget(text, is, to) {
  let out = '', at = 0;
  for (const l of parseNote(text).links) {
    if (!is(l.target)) continue;
    out += text.slice(at, l.start) + (l.embed ? '!' : '') + '[[' + to + (l.heading ? '#' + l.heading : '') + (l.alias ? '|' + l.alias : '') + ']]';
    at = l.end;
  }
  return out + text.slice(at);
}

// ---------- Sobran data ----------
export const addDays = (iso, n) => { const d = new Date(iso + 'T00:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
const span = (a, b) => Math.round((Date.parse(b) - Date.parse(a)) / 864e5);
const GOOD = new Set(['GREEN', 'GREEN_R', 'BLUE']);
export const tone = c => c === 'GREEN_R' ? 'GREEN' : c || 'OPEN';

/** The habits as they were on that day: earlier rules stay with earlier days. */
export function habitsOn(S, date) {
  const h = S.habitHistory || {}, k = Object.keys(h).sort().find(x => x > date);
  return ((k && h[k]) || S.habits || []).filter(x => !x.archived);
}
export function habitState(h, d) {
  const marks = d.marks || {};
  if (h.subtasks) { const due = h.subtasks.filter(t => !t.date || t.date === d.date); return !due.length ? null : due.every(t => marks[t.id] === 'DONE') ? 'DONE' : 'MISSED'; }
  return marks[h.id] || null;
}
export function dayIndex(S, C) {
  const calc = new Map((C.days || []).map(d => [d.date, d])), log = new Map((S.days || []).map(d => [d.date, d]));
  return { calc, log, colour: k => calc.get(k)?.colour || log.get(k)?.importedColour || 'OPEN' };
}

/** Live state of an operation, with what is still needed to win it. */
export function opState(S, C, m, ix = dayIndex(S, C)) {
  const len = Math.max(0, span(m.start, m.end)), st = (C.missions || []).find(x => x.id === m.id);
  const days = []; let green = 0, blue = 0, red = 0, neutral = 0, open = 0, missing = 0, focus = 0;
  for (let i = 0; i < len; i++) {
    const date = addDays(m.start, i); let c = ix.colour(date);
    if (c === 'OPEN' && date < C.today) c = 'MISSING'; // a past day without an entry is not a red day, but it can no longer help
    days.push({ date, colour: c }); focus += ix.log.get(date)?.focusMin || 0;
    if (tone(c) === 'GREEN') green++; else if (c === 'BLUE') blue++; else if (c === 'RED') red++; else if (c === 'MISSING') missing++; else if (c === 'NEUTRAL') neutral++;
    else open++;
  }
  const obj = m.objectives || [], done = obj.filter(o => o.done).length, total = obj.length;
  const dt = S.tracker?.daysThreshold ?? 5 / 7, ot = S.tracker?.objectivesThreshold ?? .7;
  const scored = Math.max(1, len - neutral), good = green + blue;
  const needDays = Math.max(0, Math.ceil(dt * scored - 1e-9) - good), needGoals = Math.max(0, Math.ceil(ot * total - 1e-9) - done);
  let key = st?.resultKey;
  if (!key) key = C.today < m.start ? 'SOON' : open ? 'RUNNING' : !total ? 'NO_GOALS' : needDays || needGoals ? 'LOST' : 'WON';
  const running = key === 'RUNNING' || key === 'SOON';
  return { id: m.id, len, days, green, blue, red, neutral, open, missing, focus, done, total, good, scored, needDays, needGoals, key,
    pct: total ? done / total : 0, dayPct: len ? (len - open) / len : 0,
    chance: !running ? null : needDays > open ? 'lost' : !total ? 'nogoals' : !needDays && !needGoals ? 'won' : needDays === open && needDays ? 'tight' : 'open' };
}

/** The Scorecard sheet: last 7 days up to the latest logged day, the 7 before, and everything. */
export function scorecard(S, C) {
  const ix = dayIndex(S, C);
  const logged = (S.days || []).filter(d => { const c = ix.colour(d.date); return d.date <= C.today && !['OPEN', 'MISSING'].includes(c); }).sort((a, b) => a.date < b.date ? -1 : 1);
  if (!logged.length) return null;
  const last = logged.at(-1).date, scored = logged.filter(d => d.type !== 'NEUTRAL' && ix.colour(d.date) !== 'NEUTRAL');
  const from7 = addDays(last, -7), from14 = addDays(last, -14);
  const w1 = scored.filter(d => d.date > from7), w2 = scored.filter(d => d.date > from14 && d.date <= from7);
  const rate = (ds, id, want = 'DONE') => {
    let n = 0, k = 0;
    for (const d of ds) { const h = habitsOn(S, d.date).find(x => x.id === id); if (!h) continue; const st = habitState(h, d); if (h.subtasks && st === null) continue; n++; if (st === want) k++; }
    return n ? k / n : null;
  };
  const read = r => r == null ? null : r >= .8 ? 'holding' : r >= .5 ? 'slipping' : 'absent';
  const rows = habitsOn(S, last).map(h => {
    const a = rate(w1, h.id), b = rate(w2, h.id), all = rate(scored, h.id);
    return { id: h.id, name: h.name, type: h.type, last7: a, prev7: b, all, state: read(a), trend: a == null || b == null ? null : a - b > 1e-9 ? 'up' : b - a > 1e-9 ? 'down' : 'same' };
  });
  const cap = S.tracker?.restCap ?? 3;
  const rest = habitsOn(S, last).filter(h => h.allowRest).map(h => ({ id: h.id, name: h.name, n: w1.filter(d => d.marks?.[h.id] === 'REST').length, cap }));
  const reds = scored.filter(d => ix.colour(d.date) === 'RED'), floor = 20;
  // which missed anchor cost the most red days
  const cost = new Map();
  for (const d of reds) for (const h of missedAnchors(S, d)) cost.set(h.id, (cost.get(h.id) || 0) + 1);
  const measured = rows.filter(r => r.last7 != null);
  return { last, n7: w1.length, nPrev: w2.length, nAll: scored.length, rows, rest,
    weakest: measured.length ? measured.reduce((a, b) => b.last7 < a.last7 ? b : a) : null,
    sinceRed: reds.length ? span(reds.at(-1).date, last) : null,
    blueUnderFloor: scored.filter(d => ix.colour(d.date) === 'BLUE' && (d.focusMin || 0) < floor).length,
    cost: [...cost].sort((a, b) => b[1] - a[1]).map(([id, n]) => ({ id, name: (S.habits || []).find(h => h.id === id)?.name || id, n })), reds: reds.length };
}
export function missedAnchors(S, d) {
  return habitsOn(S, d.date).filter(h => h.type === 'ANCHOR').filter(h => { const s = habitState(h, d); return !(s === 'DONE' || s === 'SICK' || (s === 'REST' && h.allowRest)); });
}

// ---------- the index: every note and every Sobran entity as one linked set ----------
const placeLabel = (p, kinds) => (p.name || kinds[p.kind] || p.kind || 'Place') + (p.code && !String(p.name || '').includes(p.code) ? ' №' + p.code : '');
export const human = iso => iso.slice(8, 10) + '.' + iso.slice(5, 7) + '.' + iso.slice(0, 4);

export function buildIndex({ S, C, files = [], attachments = [], labels = {} }) {
  const kinds = labels.places || {}, recName = r => r.title || labels.untitled || 'Untitled';
  const nodes = new Map(), names = new Map(), edges = new Map(), texts = [], ix = dayIndex(S, C);
  const add = (id, type, label, extra = {}) => { const n = { id, type, label: String(label || '—'), out: new Set(), in: new Set(), born: 0, ...extra }; nodes.set(id, n); return n; };
  const name = (s, id) => { const k = low(s); if (k && !names.has(k)) names.set(k, id); };
  const edge = (a, b, kind) => {
    if (a === b || !nodes.has(a) || !nodes.has(b)) return;
    const k = a + '\n' + b, old = edges.get(k); if (old && (old.kind === 'link' || kind !== 'link')) return;
    edges.set(k, { a, b, kind }); nodes.get(a).out.add(b); nodes.get(b).in.add(a);
  };
  const born = iso => Date.parse(iso) || 0;

  for (const m of S.missions || []) {
    const st = opState(S, C, m, ix);
    add('m:' + m.id, 'op', m.name, { ref: m, st, born: born(m.start) });
    texts.push({ id: 'm:' + m.id, field: 'notes', text: m.notes || '' }, { id: 'm:' + m.id, field: 'motto', text: m.motto || '' });
    for (const o of m.objectives || []) { add('o:' + m.id + ':' + o.id, 'goal', o.text, { ref: o, op: m, born: born(m.start) }); texts.push({ id: 'o:' + m.id + ':' + o.id, field: 'text', text: o.text || '' }); }
  }
  const log = [...(S.days || [])]; // today is always there, so it can be opened and written about
  if (C.today && !log.some(d => d.date === C.today)) log.push({ date: C.today, type: 'NORMAL', marks: {}, focusMin: 0, note: '' });
  for (const d of log.sort((a, b) => a.date < b.date ? -1 : 1)) {
    if (d.date > C.today) continue;
    add('d:' + d.date, 'day', human(d.date), { ref: d, colour: ix.colour(d.date), why: ix.calc.get(d.date)?.why || '', born: born(d.date) });
    texts.push({ id: 'd:' + d.date, field: 'note', text: d.note || '' });
  }
  for (const h of S.habits || []) if (!h.archived) add('h:' + h.id, 'habit', h.name, { ref: h });
  for (const p of S.places || []) { add('p:' + p.id, 'place', placeLabel(p, kinds), { ref: p }); texts.push({ id: 'p:' + p.id, field: 'notes', text: p.notes || '' }); }
  for (const r of S.records || []) if (!r.archived) {
    add('r:' + r.id, r.kind === 'PAYMENT' ? 'pay' : 'item', recName(r), { ref: r, born: born(r.created || r.date) });
    texts.push({ id: 'r:' + r.id, field: 'notes', text: r.notes || '' });
  }

  // notes; a file with "sobran: <id>" in its properties is the page of that entity
  const parsed = new Map(), pageOf = new Map(), byPath = new Map();
  for (const f of files) {
    const p = parseNote(f.text), owner = typeof p.fm.sobran === 'string' && nodes.has(p.fm.sobran) && !pageOf.has(p.fm.sobran) ? p.fm.sobran : null;
    const id = owner || 'n:' + f.path;
    if (owner) { pageOf.set(owner, f.path); nodes.get(owner).path = f.path; }
    else add(id, 'note', baseName(f.path), { path: f.path, born: f.ctime || 0 });
    parsed.set(f.path, p); byPath.set(f.path, id); texts.push({ id, path: f.path, text: f.text, p });
  }
  // names, most specific meaning first; the stable id always works
  for (const [path, id] of byPath) { name(baseName(path), id); }
  for (const [path, id] of byPath) { name(path.replace(/\.md$/i, ''), id); for (const a of parsed.get(path).aliases) name(a, id); }
  for (const t of ['op', 'place', 'item', 'pay', 'goal', 'habit']) for (const n of nodes.values()) if (n.type === t) name(cleanTitle(n.label), n.id);
  for (const n of nodes.values()) { if (n.type === 'day') { name(n.id.slice(2), n.id); name(n.label, n.id); } if (n.type !== 'note') name(n.id, n.id); if (n.type === 'place') name(n.ref.name || '', n.id); if (['op', 'place', 'item', 'pay', 'goal', 'habit'].includes(n.type)) name(n.label, n.id); }
  const files2 = new Map();
  for (const a of attachments) { files2.set(low(a.path), a.path); const b = low(a.path.split('/').pop()); if (!files2.has(b)) files2.set(b, a.path); }
  const attachment = t => files2.get(low(t)) || null;
  const resolve = t => names.get(low(t)) || names.get(low(t).replace(/\.md$/, '')) || null;

  // relations that exist in Sobran by themselves
  const ops = [...(S.missions || [])].sort((a, b) => a.start < b.start ? -1 : 1);
  ops.forEach((m, i) => { if (i) edge('m:' + ops[i - 1].id, 'm:' + m.id, 'chain'); for (const o of m.objectives || []) edge('o:' + m.id + ':' + o.id, 'm:' + m.id, 'goal'); });
  let prev = null;
  for (const n of nodes.values()) if (n.type === 'day') {
    const date = n.id.slice(2), m = ops.filter(x => x.start <= date && date < x.end).at(-1);
    if (m) edge(n.id, 'm:' + m.id, 'day');
    if (prev && span(prev, date) === 1) edge('d:' + prev, n.id, 'chain');
    prev = date;
    if (n.colour === 'RED') for (const h of missedAnchors(S, n.ref)) edge(n.id, 'h:' + h.id, 'cause');
  }
  for (const p of S.places || []) if (p.parentId) edge('p:' + p.id, 'p:' + p.parentId, 'place');
  for (const r of S.records || []) { if (r.placeId) edge('r:' + r.id, 'p:' + r.placeId, 'place'); for (const x of r.links || []) if (!edges.has('r:' + x + '\nr:' + r.id)) edge('r:' + r.id, 'r:' + x, 'rec'); }

  // relations written in text
  for (const t of texts) {
    const p = t.p || parseNote(t.text); t.p = p;
    for (const l of p.links) {
      if (!l.target) continue;
      let to = resolve(l.target);
      if (!to) {
        const file = attachment(l.target);
        if (file) { to = 'a:' + file; if (!nodes.has(to)) add(to, 'file', file.split('/').pop(), { path: file }); }
        else if (/\.(png|jpe?g|gif|webp|svg|bmp|pdf|mp3|mp4|docx?|xlsx?|pptx?)$/i.test(l.target)) continue;
        else { to = 'g:' + low(l.target); if (!nodes.has(to)) add(to, 'ghost', l.target, { born: nodes.get(t.id).born }); }
      }
      edge(t.id, to, 'link');
    }
    for (const tag of p.tags) { const id = 't:' + low(tag); if (!nodes.has(id)) add(id, 'tag', '#' + tag, { born: nodes.get(t.id).born }); edge(t.id, id, 'tag'); }
  }
  for (const n of nodes.values()) n.deg = new Set([...n.out, ...n.in]).size;

  /** What to write inside [[ ]] so that it leads exactly to this node. */
  const linkText = id => {
    const n = nodes.get(id); if (!n) return '';
    if (n.type === 'note') { const b = baseName(n.path); return resolve(b) === id ? b : n.path.replace(/\.md$/i, ''); }
    if (n.type === 'day') return id.slice(2);
    if (n.type === 'ghost') return n.label;
    if (n.type === 'file') return n.label;
    const t = cleanTitle(n.label);
    return resolve(t) === id ? t : id + '|' + t;
  };
  return { nodes, names, edges: [...edges.values()], texts, resolve, attachment, linkText, pageOf, byPath, parsed, ix };
}

/** Explicit links to a node, with the paragraph around each. */
export function backlinks(ix, id) {
  const out = [];
  for (const t of ix.texts) {
    if (t.id === id) continue;
    const hits = t.p.links.filter(l => { const r = ix.resolve(l.target); return r ? r === id : id === 'g:' + low(l.target) || id === 'a:' + ix.attachment(l.target); });
    if (hits.length) out.push({ id: t.id, path: t.path, field: t.field, hits: hits.map(l => ({ start: l.start, end: l.end, parts: snippet(t.text, l.start, l.end) })) });
  }
  return out;
}
export function unlinked(ix, id) {
  const n = ix.nodes.get(id); if (!n || ['tag', 'file'].includes(n.type)) return [];
  const names = n.type === 'day' ? [n.id.slice(2), n.label] : [...new Set([n.label, ...(n.path && ix.parsed.get(n.path)?.aliases || [])])];
  const out = [];
  for (const t of ix.texts) {
    if (t.id === id || (t.field && t.id.startsWith('o:'))) continue;
    const seen = new Set(), hits = [];
    for (const s of names) for (const h of findMentions(t.text, s)) if (!seen.has(h.start)) { seen.add(h.start); hits.push({ ...h, parts: snippet(t.text, h.start, h.end) }); }
    if (hits.length) out.push({ id: t.id, path: t.path, field: t.field, hits });
  }
  return out;
}

/** Quick matching for the switcher and the [[ list: prefix, word start, substring, then letters in order. */
export function fuzzy(q, s) {
  q = low(q); const t = low(s); if (!q) return 1;
  const i = t.indexOf(q);
  if (i === 0) return 1000 - t.length; if (i > 0) return (/[\s№#./-]/.test(t[i - 1]) ? 700 : 500) - t.length - i;
  let k = 0, gap = 0, lastAt = -1;
  for (let j = 0; j < t.length && k < q.length; j++) if (t[j] === q[k]) { if (lastAt >= 0) gap += j - lastAt - 1; lastAt = j; k++; }
  return k === q.length ? Math.max(1, 200 - gap * 4 - t.length) : 0;
}

/** Nodes within [depth] steps of the centre. Days and tags don't pull in each other's whole crowd. */
export function neighbourhood(ix, id, depth) {
  const seen = new Map([[id, 0]]); let ring = [id];
  for (let i = 1; i <= depth; i++) {
    const next = [];
    for (const a of ring) { const n = ix.nodes.get(a); if (!n) continue; for (const b of [...n.out, ...n.in]) if (!seen.has(b)) { seen.set(b, i); next.push(b); } }
    ring = next;
  }
  return seen;
}

// ---------- notes made in the earlier versions ----------
export function convertOldPages(pages, titleOf, words) {
  const files = [], used = new Set();
  const unique = p => { let x = p + '.md', i = 1; while (used.has(low(x))) x = p + ' ' + (++i) + '.md'; used.add(low(x)); return x; };
  const own = new Map();
  for (const [id, p] of Object.entries(pages)) if (/^[nu]:/.test(id)) own.set(id, cleanTitle(p.name || words.untitled));
  const nameOf = id => own.get(id) || cleanTitle(titleOf(id) || '');
  const kids = new Map(); for (const [id, p] of Object.entries(pages)) if (p.parent) kids.set(p.parent, [...(kids.get(p.parent) || []), id]);
  for (const id of new Set([...Object.keys(pages), ...kids.keys()])) {
    const p = pages[id] || {}; let body = p.body || '';
    const mine = kids.get(id) || [];
    if (mine.length) body += (body ? '\n\n' : '') + '## ' + words.checklist + '\n' + mine.map(k => `- [${pages[k].done ? 'x' : ' '}] [[${nameOf(k)}]]`).join('\n');
    const links = (p.links || []).map(nameOf).filter(Boolean);
    if (links.length) body += (body ? '\n\n' : '') + words.links + ': ' + links.map(x => `[[${x}]]`).join(' ');
    const isOwn = own.has(id), leaf = id.startsWith('u:') && !body.trim();
    if (!isOwn && !body.trim() || leaf) continue;
    const folder = (p.folder || '').split('/').map(cleanTitle).filter(x => x && x !== 'Untitled').join('/');
    if (isOwn) files.push({ path: unique((folder ? folder + '/' : '') + own.get(id)), text: body });
    else files.push({ path: unique('Sobran/' + (nameOf(id) || id.replace(/:/g, ' '))), text: `---\nsobran: ${id}\n---\n${body}` });
  }
  return files;
}

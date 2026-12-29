import { forceSimulation, forceManyBody, forceLink, forceX, forceY, forceCollide } from 'd3-force';

const DAY = { GREEN: 'green', GREEN_R: 'green', BLUE: 'blue', RED: 'red', NEUTRAL: 'grey', MISSING: 'orange', PROGRESS: 'violet', OPEN: 'line' };
const RESULT = { WON: 'green', LOST: 'red', UNFINISHED: 'red', RUNNING: 'violet', SOON: 'grey', NO_GOALS: 'grey' };
const TYPE = { goal: 'pink', habit: 'lime', item: 'sky', pay: 'teal', place: 'orange', note: 'note', ghost: 'muted', tag: 'tag', file: 'grey' };

export function palette() {
  const cs = getComputedStyle(document.documentElement), v = n => cs.getPropertyValue('--' + n).trim();
  const light = document.documentElement.dataset.theme === 'light';
  return { light, bg: v('bg'), panel: v('panel'), line: v('line'), text: v('text'), muted: v('muted'), violet: v('violet'), pink: v('pink'), green: v('green'), blue: v('blue'), red: v('red'),
    orange: v('orange'), grey: v('grey'), lime: light ? '#6f9e12' : '#b8f34a', sky: light ? '#2b8fc4' : '#6cc5f2', teal: light ? '#0f9d8a' : '#45d3bf', note: light ? '#4a4f60' : '#d3d7e4', tag: light ? '#8a6fd8' : '#b7a4f5' };
}
export const colourOf = (n, P) => n.type === 'op' ? P[RESULT[n.st.key] || 'grey'] : n.type === 'day' ? P[DAY[n.colour] || 'line'] : P[TYPE[n.type]] || P.note;

export class GraphView {
  constructor(host, { onOpen, onHover = null, local = false }) {
    this.host = host; this.onOpen = onOpen; this.onHover = onHover; this.local = local;
    this.cv = document.createElement('canvas'); this.cv.tabIndex = 0; this.cv.className = 'gv'; host.append(this.cv);
    this.items = []; this.links = []; this.at = new Map(); this.memory = new Map(); this.near = new Map();
    this.k = 1; this.x = 0; this.y = 0; this.fade = 0; this.hover = null; this.focus = null; this.hits = null; this.until = Infinity;
    this.opt = { size: 1, labels: 1, arrows: false, repel: 220, dist: 60, center: 12 };
    this.sim = forceSimulation([]).stop().alphaDecay(.028).velocityDecay(.38);
    this.auto = true; this.raf = 0; this.dead = false;
    this.ro = new ResizeObserver(() => this.resize()); this.ro.observe(host);
    this.bind(); this.resize();
  }
  destroy() { this.dead = true; cancelAnimationFrame(this.raf); this.ro.disconnect(); this.sim.stop(); this.cv.remove(); }

  radius(it) { const b = { op: 16, day: 5.4, ghost: 4.4, tag: 4.6, file: 4.4 }[it.n.type] || 5.6; return (b + Math.min(it.n.type === 'op' ? 6 : 13, Math.sqrt(it.deg) * 1.7)) * this.opt.size; }

  setData({ nodes, edges, hits }, { focus = null, options = {}, refit = false } = {}) {
    Object.assign(this.opt, options);
    const old = this.at, sig = nodes.map(x => x.n.id).join('|') + '#' + edges.map(e => e.a + e.b).join('|');
    const forces = JSON.stringify([this.opt.repel, this.opt.dist, this.opt.center, this.opt.size]);
    const same = sig === this.sig, sameForces = forces === this.forces, moved = focus !== this.focus; this.sig = sig; this.forces = forces;
    this.focus = focus; this.hits = hits;
    for (const [id, it] of old) this.memory.set(id, { x: it.x, y: it.y });
    this.items = nodes.map(({ n, deg }) => { const it = old.get(n.id) || { ...(this.memory.get(n.id) || {}) }; it.n = n; it.id = n.id; it.deg = deg; it.r = this.radius({ n, deg }); return it; });
    this.at = new Map(this.items.map(i => [i.id, i]));
    this.links = edges.map(e => ({ source: this.at.get(e.a), target: this.at.get(e.b), kind: e.kind }));
    this.near = new Map(this.items.map(i => [i.id, new Set()]));
    for (const l of this.links) { this.near.get(l.source.id).add(l.target.id); this.near.get(l.target.id).add(l.source.id); }
    this.place();
    this.items.sort((a, b) => a.r - b.r); // hubs on top
    const { repel, dist, center } = this.opt, len = { day: .75, goal: .85, chain: 1.5, place: .8, cause: 2.6, tag: 1.3 };
    this.sim.nodes(this.items)
      .force('charge', forceManyBody().strength(i => -repel * (i.n.type === 'op' ? 3.4 : i.n.type === 'day' ? .55 : 1)).distanceMax(900).theta(.9))
      .force('link', forceLink(this.links).distance(l => dist * (len[l.kind] || 1) + (l.source.r + l.target.r) * .5).strength(l => l.kind === 'cause' ? .02 : l.kind === 'chain' ? (l.source.n.type === 'day' ? .12 : .06) : 1 / Math.min(4, Math.max(1, Math.min(l.source.deg, l.target.deg)))))
      .force('x', forceX(0).strength(i => center / 1000 * (this.local ? 3 : i.deg ? 1 : 5))).force('y', forceY(0).strength(i => center / 1000 * (this.local ? 3 : i.deg ? 2 : 7)))
      .force('hit', forceCollide(i => i.r + 3).iterations(1));
    if (this.local) { for (const i of this.items) i.fx = i.fy = null; const c = this.at.get(focus); if (c) { c.fx = 0; c.fy = 0; } }
    if (refit || (this.local && moved)) this.auto = true;
    if (!same || !sameForces || refit) { this.sim.alpha(same ? .5 : old.size ? .45 : 1); if (!old.size) this.sim.tick(this.items.length > 900 ? 60 : 160); }
    if (this.auto) this.fit(false);
    this.wake();
  }
  /** Starting places: operations in a row by date, everything new beside something it is linked to. */
  place() {
    const ops = this.items.filter(i => i.n.type === 'op').sort((a, b) => a.n.ref.start < b.n.ref.start ? -1 : 1);
    ops.forEach((o, i) => { if (o.x == null) { o.x = (i - (ops.length - 1) / 2) * 190; o.y = (i % 2 ? 60 : -60); } });
    let left = this.items.filter(i => i.x == null);
    for (let pass = 0; pass < 4 && left.length; pass++) {
      const next = [];
      for (const i of left) {
        const near = [...this.near.get(i.id)].map(id => this.at.get(id)).find(q => q.x != null);
        if (near) { const a = this.hash(i.id) * 6.283, d = 40 + 30 * this.hash(i.id + 'd'); i.x = near.x + Math.cos(a) * d; i.y = near.y + Math.sin(a) * d; } else next.push(i);
      }
      left = next;
    }
    for (const i of left) { const a = this.hash(i.id) * 6.283, d = 120 + 260 * this.hash(i.id + 'd'); i.x = Math.cos(a) * d; i.y = Math.sin(a) * d; }
  }
  hash(s) { let h = 2166136261; for (let i = 0; i < s.length; i++) h = Math.imul(h ^ s.charCodeAt(i), 16777619); return (h >>> 0) / 4294967296; }

  resize() {
    const w = this.host.clientWidth, h = this.host.clientHeight; if (!w || !h) return;
    this.dpr = Math.min(2, window.devicePixelRatio || 1); this.w = w; this.h = h;
    this.cv.width = w * this.dpr; this.cv.height = h * this.dpr; this.cv.style.width = w + 'px'; this.cv.style.height = h + 'px';
    if (this.auto) this.fit(false); this.draw(); this.wake();
  }
  fit(manual = true) {
    if (manual) this.auto = true;
    if (!this.items.length || !this.w) return;
    let x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
    for (const i of this.items) { x0 = Math.min(x0, i.x - i.r); x1 = Math.max(x1, i.x + i.r); y0 = Math.min(y0, i.y - i.r); y1 = Math.max(y1, i.y + i.r); }
    const pad = this.local ? 34 : 60;
    this.k = Math.max(.04, Math.min(this.local ? 1.5 : 1.7, (this.w - pad * 2) / Math.max(40, x1 - x0), (this.h - pad * 2) / Math.max(40, y1 - y0)));
    this.x = -(x0 + x1) / 2 * this.k; this.y = -(y0 + y1) / 2 * this.k;
    if (manual) this.wake();
  }
  goTo(id) { const i = this.at.get(id); if (!i) return; this.auto = false; this.k = Math.max(this.k, 1.1); this.x = -i.x * this.k; this.y = -i.y * this.k; this.hover = i; this.wake(); }
  zoom(f, px = this.w / 2, py = this.h / 2) {
    const k = Math.max(.04, Math.min(5, this.k * f)), wx = (px - this.w / 2 - this.x) / this.k, wy = (py - this.h / 2 - this.y) / this.k;
    this.k = k; this.x = px - this.w / 2 - wx * k; this.y = py - this.h / 2 - wy * k; this.auto = false; this.wake();
  }
  wake() { if (!this.raf && !this.dead) this.raf = requestAnimationFrame(() => this.frame()); }
  frame() {
    this.raf = 0; if (this.dead || !this.cv.isConnected) return;
    const a = this.sim.alpha(), live = a > .004 || this.drag;
    if (live) { this.sim.tick(); if (this.auto) this.fit(false); }
    const want = this.hover ? 1 : 0; this.fade += (want - this.fade) * .22; const settle = Math.abs(want - this.fade) > .01; if (!settle) this.fade = want;
    this.draw();
    if (live || settle) this.wake();
  }
  hit(e) {
    const b = this.cv.getBoundingClientRect(), x = (e.clientX - b.left - this.w / 2 - this.x) / this.k, y = (e.clientY - b.top - this.h / 2 - this.y) / this.k;
    let best = null, bd = 1e9;
    for (const i of this.items) { if (i.n.born > this.until) continue; const d = Math.hypot(i.x - x, i.y - y); if (d < i.r + 5 / this.k && d < bd) { bd = d; best = i; } }
    return [best, x, y];
  }
  bind() {
    const cv = this.cv; let down = null;
    cv.addEventListener('pointerdown', e => {
      if (e.button) return; const [n, x, y] = this.hit(e); cv.setPointerCapture(e.pointerId);
      down = { n, sx: e.clientX, sy: e.clientY, ox: this.x, oy: this.y, dx: n ? n.x - x : 0, dy: n ? n.y - y : 0, moved: false, fixed: n && n.fx != null };
      cv.style.cursor = 'grabbing';
    });
    cv.addEventListener('pointermove', e => {
      const [n, x, y] = this.hit(e);
      if (down) {
        if (Math.hypot(e.clientX - down.sx, e.clientY - down.sy) > 4) down.moved = true;
        if (!down.moved) return;
        this.auto = false;
        if (down.n) { this.drag = down.n; down.n.fx = x + down.dx; down.n.fy = y + down.dy; this.sim.alpha(Math.max(this.sim.alpha(), .22)); }
        else { this.x = down.ox + e.clientX - down.sx; this.y = down.oy + e.clientY - down.sy; }
        return this.wake();
      }
      if (n !== this.hover) { if (n || !this.hover) this.last = n; this.hover = n; cv.style.cursor = n ? 'pointer' : 'grab'; if (this.onHover) this.onHover(n && n.n, e); this.wake(); }
    });
    const up = e => {
      if (!down) return; const d = down; down = null; this.drag = null; cv.style.cursor = d.n ? 'pointer' : 'grab';
      if (d.n && d.moved && !d.fixed) { d.n.fx = d.n.fy = null; }
      if (d.n && !d.moved && e.type === 'pointerup') this.onOpen(d.n.id, e);
      this.wake();
    };
    cv.addEventListener('pointerup', up); cv.addEventListener('pointercancel', up);
    cv.addEventListener('pointerleave', () => { if (!down && this.hover) { this.hover = null; if (this.onHover) this.onHover(null); this.wake(); } });
    cv.addEventListener('dblclick', e => { if (!this.hit(e)[0]) this.fit(); });
    cv.addEventListener('wheel', e => { e.preventDefault(); const b = cv.getBoundingClientRect(); this.zoom(Math.exp(-e.deltaY * (e.ctrlKey ? .01 : .0016)), e.clientX - b.left, e.clientY - b.top); }, { passive: false });
    cv.addEventListener('keydown', e => {
      const m = { ArrowLeft: [60, 0], ArrowRight: [-60, 0], ArrowUp: [0, 60], ArrowDown: [0, -60] }[e.key];
      if (m) { this.x += m[0]; this.y += m[1]; this.auto = false; this.wake(); e.preventDefault(); }
      else if (e.key === '+' || e.key === '=') this.zoom(1.2); else if (e.key === '-') this.zoom(1 / 1.2); else if (e.key === '0') this.fit();
    });
  }

  draw() {
    if (!this.w) return;
    const c = this.cv.getContext('2d'), P = palette(), { k, w, h } = this, X = i => i.x * k + this.x + w / 2, Y = i => i.y * k + this.y + h / 2;
    const hot = this.hover || (this.fade > .02 ? this.last : null), near = hot && this.near.get(hot.id), dimTo = 1 - .86 * this.fade;
    const lit = i => !hot || i === hot || near?.has(i.id), shown = i => i.n.born <= this.until;
    c.setTransform(this.dpr, 0, 0, this.dpr, 0, 0); c.clearRect(0, 0, w, h);

    const style = { link: [P.muted, .62, 1.25], chain: [P.violet, .34, 1], day: [P.muted, .3, .9], goal: [P.pink, .42, 1], place: [P.orange, .5, 1.1], rec: [P.sky, .55, 1.2], cause: [P.red, .2, .9], tag: [P.tag, .36, .9] };
    const groups = {};
    for (const l of this.links) if (shown(l.source) && shown(l.target)) { const on = hot && (l.source === hot || l.target === hot); ((groups[l.kind] ||= [[], []])[on ? 1 : 0]).push(l); }
    for (const pass of [0, 1]) for (const kind in groups) {
      const ls = groups[kind][pass]; if (!ls.length) continue;
      const [col, al, wd] = style[kind] || style.link;
      c.globalAlpha = pass ? al + (1 - al) * this.fade : al * (hot ? Math.max(.12, dimTo) : 1); c.strokeStyle = c.fillStyle = col; c.lineWidth = wd * (pass ? 1 + this.fade * .7 : 1) * Math.min(1.3, Math.max(.6, k));
      c.beginPath();
      for (const { source: a, target: b } of ls) { c.moveTo(X(a), Y(a)); c.lineTo(X(b), Y(b)); }
      c.stroke();
      if (this.opt.arrows && k > .45) for (const { source: a, target: b } of ls) {
        const g = Math.atan2(b.y - a.y, b.x - a.x), r = b.r * k + 2, px = X(b) - Math.cos(g) * r, py = Y(b) - Math.sin(g) * r, s = 5.5;
        c.beginPath(); c.moveTo(px, py); c.lineTo(px - Math.cos(g - .42) * s, py - Math.sin(g - .42) * s); c.lineTo(px - Math.cos(g + .42) * s, py - Math.sin(g + .42) * s); c.fill();
      }
    }
    const labels = [];
    for (const i of this.items) {
      if (!shown(i)) continue;
      const x = X(i), y = Y(i), r = Math.max(1.4, i.r * k), n = i.n; if (x < -60 || y < -60 || x > w + 60 || y > h + 60) continue;
      const on = lit(i), miss = this.hits && !this.hits.has(i.id), col = colourOf(n, P);
      c.globalAlpha = (on ? 1 : dimTo) * (miss ? .13 : 1);
      if (n.type === 'op') this.drawOp(c, n, x, y, r, col, P);
      else {
        c.beginPath();
        if (n.type === 'place') c.roundRect(x - r * .9, y - r * .9, r * 1.8, r * 1.8, r * .35);
        else if (n.type === 'item' || n.type === 'pay') c.roundRect(x - r * .72, y - r, r * 1.44, r * 2, r * .3);
        else if (n.type === 'goal') { c.moveTo(x, y - r * 1.15); c.lineTo(x + r * 1.15, y); c.lineTo(x, y + r * 1.15); c.lineTo(x - r * 1.15, y); c.closePath(); }
        else c.arc(x, y, r, 0, 6.2832);
        if (n.type === 'ghost') { c.setLineDash([2.5, 2.5]); c.strokeStyle = col; c.lineWidth = 1.3; c.fillStyle = P.panel; c.fill(); c.stroke(); c.setLineDash([]); }
        else if (n.type === 'goal' && !n.ref.done) { c.strokeStyle = col; c.lineWidth = 1.5; c.fillStyle = P.panel; c.fill(); c.stroke(); }
        else if (n.type === 'day' && n.colour === 'OPEN') { c.strokeStyle = P.muted; c.lineWidth = 1.3; c.fillStyle = P.panel; c.fill(); c.stroke(); }
        else { c.fillStyle = col; c.fill(); if (n.path && n.type !== 'note' && n.type !== 'file' && r > 3) { c.strokeStyle = P.text; c.lineWidth = 1.2; c.stroke(); } }
      }
      if (i.id === this.focus || (this.hits && !miss)) { c.beginPath(); c.arc(x, y, r + 4.5, 0, 6.2832); c.strokeStyle = P.violet; c.lineWidth = 2; c.stroke(); }
      const major = n.type === 'op' ? 3 : i.id === this.focus ? 4 : 0, weight = i === hot ? 9 : near?.has(i.id) ? 5 : this.hits && !miss ? 6 : major || (i.deg >= 5 && n.type !== 'day' ? 2 : 1);
      const small = weight === 1 ? (this.local ? 1 : Math.min(1, Math.max(0, (k * this.opt.labels - (n.type === 'day' ? 1.35 : .85)) * 3))) : weight === 2 ? Math.min(1, Math.max(0, (k * this.opt.labels - .4) * 4)) : 1;
      if (small > .05 && !miss) labels.push({ i, x, y, r, weight, a: small * (on ? 1 : dimTo) });
    }
    // labels: important ones first, none on top of another
    const taken = []; let room = 160;
    for (const l of labels.sort((a, b) => b.weight - a.weight || b.i.deg - a.i.deg)) {
      if (!room) break;
      const big = l.i.n.type === 'op', fs = big ? 12.5 : 11.5; c.font = `${big || l.weight >= 9 ? 650 : 450} ${fs}px "Segoe UI Variable Text","Segoe UI",system-ui,sans-serif`;
      let s = l.i.n.label; if (s.length > 34 && l.weight < 9) s = s.slice(0, 32) + '…';
      const sub = big && k > .55 ? this.sub(l.i.n) : '', tw = Math.max(c.measureText(s).width, 0), top = l.y + l.r + 5, ht = sub ? 29 : 15, x0 = l.x - tw / 2 - 3, x1 = l.x + tw / 2 + 3;
      if (l.weight < 9 && taken.some(t => x0 < t[2] && x1 > t[0] && top < t[3] && top + ht > t[1])) continue;
      taken.push([x0, top, x1, top + ht]); room--;
      c.globalAlpha = l.a; c.textAlign = 'center'; c.textBaseline = 'top'; c.lineWidth = 3.5; c.lineJoin = 'round'; c.strokeStyle = P.bg; c.strokeText(s, l.x, top);
      c.fillStyle = l.weight >= 3 || l.i.n.type === 'note' ? P.text : P.muted; c.fillText(s, l.x, top);
      if (sub) { c.font = '500 11px "Segoe UI",system-ui,sans-serif'; c.strokeText(sub, l.x, top + 15); c.fillStyle = P.muted; c.fillText(sub, l.x, top + 15); }
    }
    c.globalAlpha = 1;
  }
  sub(n) { const s = n.st, r = GraphView.words?.[s.key] || s.key; return r + (s.total ? ` · ${s.done}/${s.total}` : ''); }
  /** An operation: outer ring = its days by colour, inner disc = objectives done. */
  drawOp(c, n, x, y, r, col, P) {
    const s = n.st, gap = s.len > 1 ? Math.min(.13, 1.2 / s.len) : 0, step = 6.2832 / Math.max(1, s.len), lw = Math.max(1.5, r * .27);
    c.beginPath(); c.arc(x, y, r, 0, 6.2832); c.fillStyle = P.panel; c.fill();
    c.lineWidth = lw;
    if (s.len <= 40) s.days.forEach((d, i) => { c.beginPath(); c.arc(x, y, r - lw / 2, -1.5708 + i * step + gap / 2, -1.5708 + (i + 1) * step - gap / 2); c.strokeStyle = P[DAY[d.colour] || 'line']; c.stroke(); });
    else { let a = -1.5708; for (const [q, z] of [[s.green, 'green'], [s.blue, 'blue'], [s.red, 'red'], [s.neutral, 'grey'], [s.open, 'line']]) if (q) { const b = a + 6.2832 * q / s.len; c.beginPath(); c.arc(x, y, r - lw / 2, a, b); c.strokeStyle = P[z]; c.stroke(); a = b; } }
    const ri = r - lw * 1.55; if (ri < 1) return;
    c.beginPath(); c.arc(x, y, ri, 0, 6.2832); c.fillStyle = P.light ? '#0000000f' : '#ffffff14'; c.fill();
    if (s.pct > 0) { c.beginPath(); c.moveTo(x, y); c.arc(x, y, ri, -1.5708, -1.5708 + 6.2832 * s.pct); c.closePath(); c.fillStyle = col; c.fill(); }
    if (r > 15) { c.font = `700 ${Math.round(ri * .72)}px "Segoe UI",system-ui,sans-serif`; c.textAlign = 'center'; c.textBaseline = 'middle'; c.lineWidth = 2.5; c.strokeStyle = P.panel; const t = s.total ? Math.round(s.pct * 100) + '%' : '–'; c.strokeText(t, x, y + .5); c.fillStyle = P.text; c.fillText(t, x, y + .5); }
  }
  png() { const o = document.createElement('canvas'); o.width = this.cv.width; o.height = this.cv.height; const c = o.getContext('2d'); c.fillStyle = palette().bg; c.fillRect(0, 0, o.width, o.height); c.drawImage(this.cv, 0, 0); return o.toDataURL('image/png'); }
}

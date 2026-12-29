import { EditorState, StateField, StateEffect, EditorSelection, Prec, Compartment } from '@codemirror/state';
import { EditorView, ViewPlugin, Decoration, WidgetType, keymap, placeholder, drawSelection, dropCursor } from '@codemirror/view';
import { history, historyKeymap, defaultKeymap, indentWithTab } from '@codemirror/commands';
import { syntaxTree, ensureSyntaxTree } from '@codemirror/language';
import { markdown, markdownLanguage, markdownKeymap } from '@codemirror/lang-markdown';
import { autocompletion, closeBrackets, closeBracketsKeymap, completionKeymap, startCompletion } from '@codemirror/autocomplete';
import { search, searchKeymap, highlightSelectionMatches } from '@codemirror/search';
import { frontmatter } from './core.js';

const refresh = StateEffect.define(); // links may have become real, or stopped being so
const hide = Decoration.replace({});
const cls = (c, attributes) => Decoration.mark({ class: c, attributes });

class Check extends WidgetType {
  constructor(on, pos) { super(); this.on = on; this.pos = pos; }
  eq(o) { return o.on === this.on && o.pos === this.pos; }
  toDOM(view) {
    const i = document.createElement('input'); i.type = 'checkbox'; i.checked = this.on; i.className = 'cm-check';
    i.onmousedown = e => e.preventDefault();
    i.onclick = e => { e.preventDefault(); view.dispatch({ changes: { from: this.pos + 1, to: this.pos + 2, insert: this.on ? ' ' : 'x' } }); };
    return i;
  }
  ignoreEvent() { return true; }
}
class Bullet extends WidgetType { eq() { return true; } toDOM() { const s = document.createElement('span'); s.className = 'cm-bullet'; s.textContent = '•'; return s; } }
class Rule extends WidgetType { eq() { return true; } toDOM() { const s = document.createElement('span'); s.className = 'cm-hr'; return s; } }
class Block extends WidgetType {
  constructor(kind, src, stamp, api) { super(); this.kind = kind; this.src = src; this.stamp = stamp; this.api = api; }
  eq(o) { return o.kind === this.kind && o.src === this.src && o.stamp === this.stamp; }
  toDOM(view) { const d = document.createElement('div'); d.className = 'cm-block'; if (this.kind === 'image') this.api.image(this.src, d).then(() => view.requestMeasure()); else this.api.block(this.src, d); return d; }
  ignoreEvent() { return true; }
}

/** Images and ```sobran blocks take whole lines, so they come from a field, not from the visible part only. */
const blocks = api => {
  const build = state => {
    const text = state.doc.toString(), out = [], touches = (a, b) => state.selection.ranges.some(r => r.from <= b && r.to >= a), stamp = api.stamp();
    for (const m of text.matchAll(/^```sobran[^\n]*\n([\s\S]*?)^```[ \t]*$/gm)) {
      const a = m.index, b = a + m[0].length;
      out.push(touches(a, b) ? Decoration.widget({ widget: new Block('sobran', m[1], stamp, api), block: true, side: 1 }).range(b) : Decoration.replace({ widget: new Block('sobran', m[1], stamp, api), block: true }).range(a, b));
    }
    for (const m of text.matchAll(/^[ \t]*!\[\[([^\]\n|]+\.(?:png|jpe?g|gif|webp|svg|bmp))(?:\|[^\]\n]*)?\]\][ \t]*$/gim)) out.push(Decoration.widget({ widget: new Block('image', m[1].trim(), 0, api), block: true, side: 1 }).range(m.index + m[0].length));
    return Decoration.set(out, true);
  };
  return StateField.define({ create: build, update: (v, tr) => tr.docChanged || tr.selection || tr.effects.some(e => e.is(refresh)) ? build(tr.state) : v, provide: f => EditorView.decorations.from(f) });
};

const preview = api => ViewPlugin.fromClass(class {
  constructor(v) { this.decorations = this.build(v); }
  update(u) { if (u.docChanged || u.selectionSet || u.viewportChanged || u.focusChanged || u.transactions.some(t => t.effects.some(e => e.is(refresh))) || syntaxTree(u.startState) !== syntaxTree(u.state)) this.decorations = this.build(u.view); }
  build(view) {
    const { state } = view, out = [], doc = state.doc, sel = view.hasFocus ? state.selection.ranges : [];
    const near = (a, b) => sel.some(r => r.from <= b && r.to >= a), lineNear = p => { const l = doc.lineAt(p); return near(l.from, l.to); };
    const fmEnd = frontmatter(doc.sliceString(0, Math.min(doc.length, 6000))).end, code = [];
    const line = (p, c) => out.push(Decoration.line({ class: c }).range(doc.lineAt(p).from));
    const mark = (a, b, d) => { if (b > a) out.push(d.range(a, b)); };
    for (let p = 0; p < fmEnd;) { const l = doc.lineAt(p); line(p, 'cm-fm'); p = l.to + 1; }
    for (const { from, to } of view.visibleRanges) {
      (ensureSyntaxTree(state, to, 50) || syntaxTree(state)).iterate({ from, to, enter: n => {
        const { name, from: a, to: b } = n; if (a < fmEnd && name !== 'Document') return false;
        const h = /^ATXHeading(\d)$/.exec(name);
        if (h) line(a, 'cm-h cm-h' + h[1]);
        else if (name === 'HeaderMark' && n.node.parent.name.startsWith('ATX')) { if (lineNear(a)) mark(a, b, cls('cm-dim')); else mark(a, Math.min(doc.lineAt(a).to, b + 1), hide); }
        else if (name === 'StrongEmphasis') mark(a, b, cls('cm-b')); else if (name === 'Emphasis') mark(a, b, cls('cm-i')); else if (name === 'Strikethrough') mark(a, b, cls('cm-s'));
        else if (name === 'InlineCode') { mark(a, b, cls('cm-code')); code.push([a, b]); }
        else if (name === 'EmphasisMark' || name === 'StrikethroughMark' || (name === 'CodeMark' && n.node.parent.name === 'InlineCode')) { const q = n.node.parent; mark(a, b, near(q.from, q.to) ? cls('cm-dim') : hide); }
        else if (name === 'FencedCode' || name === 'CodeBlock') { code.push([a, b]); for (let p = a; p <= b;) { const l = doc.lineAt(p); line(p, 'cm-pre'); p = l.to + 1; } }
        else if (name === 'Blockquote') { for (let p = a; p <= b;) { const l = doc.lineAt(p); line(p, 'cm-quote'); p = l.to + 1; } }
        else if (name === 'QuoteMark') mark(a, b, lineNear(a) ? cls('cm-dim') : hide);
        else if (name === 'HorizontalRule') { if (!lineNear(a)) mark(a, b, Decoration.replace({ widget: new Rule() })); }
        else if (name === 'ListMark') { const task = /^\s*\[[ xX]\]/.test(doc.sliceString(b, b + 5)); if (/[-*+]/.test(doc.sliceString(a, b))) { if (!lineNear(a)) mark(a, task ? b + 1 : b, task ? hide : Decoration.replace({ widget: new Bullet() })); } else mark(a, b, cls('cm-num')); }
        else if (name === 'TaskMarker') { const on = /x/i.test(doc.sliceString(a, b)); if (!near(a, b)) mark(a, b, Decoration.replace({ widget: new Check(on, a) })); if (on) mark(b, doc.lineAt(b).to, cls('cm-done')); }
        else if (name === 'Link' && doc.sliceString(a, a + 2) !== '[[') { const t = doc.sliceString(a, b), m = /^\[([^\]]*)\]\((\S+?)(?:\s+"[^"]*")?\)$/.exec(t); if (m && doc.sliceString(a - 1, a) !== '[') { mark(a + 1, a + 1 + m[1].length, cls('cm-url', { 'data-url': m[2] })); if (!near(a, b)) { mark(a, a + 1, hide); mark(a + 1 + m[1].length, b, hide); } } }
        else if (name === 'URL' && n.node.parent.name !== 'Link' && n.node.parent.name !== 'Image') mark(a, b, cls('cm-url', { 'data-url': doc.sliceString(a, b) }));
      } });
      const base = doc.lineAt(from).from, text = doc.sliceString(base, to), inCode = p => p < fmEnd || code.some(([a, b]) => p >= a && p < b), linked = [];
      for (const m of text.matchAll(/(!?)\[\[([^\[\]\n|]+)(\|[^\[\]\n]*)?\]\]/g)) {
        const a = base + m.index, b = a + m[0].length; if (inCode(a)) continue; linked.push([a, b]);
        const open = a + m[1].length + 2, target = m[2].trim(), live = near(a, b), nameAt = m[3] && m[3].length > 1 ? open + m[2].length + 1 : open;
        mark(nameAt, b - 2, cls('cm-wiki' + (api.exists(target) ? '' : ' cm-ghost'), { 'data-target': target }));
        if (live) { mark(a, open, cls('cm-dim')); mark(b - 2, b, cls('cm-dim')); if (nameAt > open) mark(open, nameAt, cls('cm-dim')); }
        else { mark(a, nameAt, hide); mark(b - 2, b, hide); }
      }
      for (const m of text.matchAll(/(^|[\s(,;])#([\p{L}\p{N}_][\p{L}\p{N}_\/-]*)/gu)) { const a = base + m.index + m[1].length; if (!inCode(a) && !/^[\d/_-]+$/.test(m[2]) && !linked.some(([x, y]) => a >= x && a < y)) mark(a, a + 1 + m[2].length, cls('cm-tag', { 'data-tag': m[2] })); }
      for (const m of text.matchAll(/==([^=\n]+)==/g)) { const a = base + m.index, b = a + m[0].length; if (inCode(a)) continue; mark(a + 2, b - 2, cls('cm-hl')); const d = near(a, b) ? cls('cm-dim') : hide; mark(a, a + 2, d); mark(b - 2, b, d); }
    }
    return Decoration.set(out, true);
  }
}, { decorations: v => v.decorations });

const completions = api => ctx => {
  const link = ctx.matchBefore(/\[\[[^\[\]\n|]*$/);
  if (link) {
    const from = link.from + 2, q = ctx.state.sliceDoc(from, ctx.pos);
    const put = text => (view, _c, a, b) => {
      const after = view.state.sliceDoc(b, b + 2), end = after === ']]' ? b + 2 : after[0] === ']' ? b + 1 : b, ins = text + ']]';
      view.dispatch({ changes: { from: a, to: end, insert: ins }, selection: { anchor: a + ins.length }, userEvent: 'input.complete' });
    };
    return { from, filter: false, options: api.suggest(q).map((o, i) => ({ label: o.label, detail: o.detail, type: o.type, boost: 99 - i, apply: put(o.text) })) };
  }
  const tag = ctx.matchBefore(/(?:^|\s)#[\p{L}\p{N}_\/-]+$/u);
  if (tag) { const at = tag.text.indexOf('#') + 1, q = tag.text.slice(at).toLowerCase(), o = api.tags().filter(t => t.toLowerCase().startsWith(q) && t.toLowerCase() !== q); return o.length ? { from: tag.from + at, options: o.slice(0, 20).map(t => ({ label: t, type: 'tag' })) } : null; }
  return null;
};

export function wrap(view, a, b = a) {
  view.dispatch(view.state.changeByRange(r => {
    const t = view.state.sliceDoc(r.from, r.to), on = view.state.sliceDoc(r.from - a.length, r.from) === a && view.state.sliceDoc(r.to, r.to + b.length) === b;
    if (on) return { changes: [{ from: r.from - a.length, to: r.from }, { from: r.to, to: r.to + b.length }], range: EditorSelection.range(r.from - a.length, r.to - a.length) };
    return { changes: { from: r.from, to: r.to, insert: a + t + b }, range: EditorSelection.range(r.from + a.length, r.to + a.length) };
  }));
  view.focus();
}
export function linkSelection(view) { const empty = view.state.selection.main.empty; wrap(view, '[[', ']]'); if (empty) startCompletion(view); }
export function linePrefix(view, p) {
  const { state } = view, l = state.doc.lineAt(state.selection.main.head), bare = l.text.replace(/^(#{1,6} |- \[.\] |- |> )/, ''), same = l.text.startsWith(p);
  view.dispatch({ changes: { from: l.from, to: l.to, insert: (same ? '' : p) + bare }, selection: { anchor: l.from + (same ? 0 : p.length) + bare.length } }); view.focus();
}

export function createEditor(parent, api) {
  const ro = new Compartment();
  const make = (doc, readOnly) => EditorState.create({ doc, extensions: [
    ro.of([EditorState.readOnly.of(readOnly), EditorView.editable.of(!readOnly)]), history(), drawSelection(), dropCursor(), EditorView.lineWrapping, EditorState.allowMultipleSelections.of(true),
    markdown({ base: markdownLanguage, addKeymap: false }), closeBrackets(), search({ top: true }), highlightSelectionMatches({ minSelectionLength: 3 }),
    markdownLanguage.data.of({ closeBrackets: { brackets: ['(', '[', '"', '`'] } }),
    autocompletion({ override: [completions(api)], icons: false, optionClass: o => 'cmp cmp-' + o.type, maxRenderedOptions: 60 }),
    Prec.high(keymap.of([{ key: 'Mod-l', run: v => (linkSelection(v), true) }, { key: 'Mod-b', run: v => (wrap(v, '**'), true) }, { key: 'Mod-i', run: v => (wrap(v, '*'), true) }, { key: 'Mod-Enter', run: v => { const m = linkAt(v); if (m) api.follow(m, true); return !!m; } }])),
    keymap.of([...closeBracketsKeymap, ...completionKeymap, ...markdownKeymap, ...searchKeymap.filter(k => k.key !== 'Mod-l'), ...historyKeymap, ...defaultKeymap, indentWithTab]),
    placeholder(api.placeholder()), blocks(api), preview(api),
    EditorView.updateListener.of(u => { if (u.docChanged) api.changed(u.state.doc.toString()); }),
    EditorView.domEventHandlers({
      mousedown(e, view) {
        const t = e.target.closest?.('.cm-wiki,.cm-tag,.cm-url'); if (!t || e.button > 1) return false;
        const p = view.posAtDOM(t), editing = view.hasFocus && view.state.selection.main.from >= p - 4 && view.state.selection.main.from <= p + t.textContent.length + 2;
        if (editing && !(e.ctrlKey || e.metaKey)) return false;
        e.preventDefault();
        if (t.dataset.target) api.follow(t.dataset.target, e.ctrlKey || e.metaKey || e.button === 1); else if (t.dataset.tag) api.tag(t.dataset.tag); else api.url(t.dataset.url);
        return true;
      },
      paste(e, view) { const f = [...(e.clipboardData?.files || [])]; if (!f.length) return false; e.preventDefault(); drop(view, f, view.state.selection.main.from); return true; },
      drop(e, view) { const f = [...(e.dataTransfer?.files || [])]; if (!f.length) return false; e.preventDefault(); e.stopPropagation(); drop(view, f, view.posAtCoords({ x: e.clientX, y: e.clientY }) ?? view.state.doc.length); return true; },
    }),
  ] });
  const drop = async (view, files, at) => { const names = []; for (const f of files) { const n = await api.attach(f); if (n) names.push(n); } const p = Math.min(at, view.state.doc.length); if (names.length) view.dispatch({ changes: { from: p, insert: names.map(n => `![[${n}]]`).join('\n') + '\n' } }); };
  const linkAt = v => { const p = v.state.selection.main.head, l = v.state.doc.lineAt(p); for (const m of l.text.matchAll(/\[\[([^\[\]|]+)(?:\|[^\]]*)?\]\]/g)) if (l.from + m.index <= p && p <= l.from + m.index + m[0].length) return m[1].trim(); return null; };
  const view = new EditorView({ state: make('', false), parent });
  return {
    view,
    open(doc, readOnly) { view.setState(make(doc, readOnly)); },
    /** New text from outside, keeping the caret where it was as far as possible. */
    replace(doc) { const old = view.state.doc.toString(); if (old === doc) return; let a = 0; while (a < old.length && a < doc.length && old[a] === doc[a]) a++; let x = old.length, y = doc.length; while (x > a && y > a && old[x - 1] === doc[y - 1]) { x--; y--; } view.dispatch({ changes: { from: a, to: x, insert: doc.slice(a, y) } }); },
    refresh() { view.dispatch({ effects: refresh.of(null) }); },
    text: () => view.state.doc.toString(),
    reveal(a, b = a) { const n = view.state.doc.length; a = Math.min(a, n); b = Math.min(b, n); view.dispatch({ selection: { anchor: a, head: b }, effects: EditorView.scrollIntoView(a, { y: 'center' }) }); view.focus(); },
    destroy: () => view.destroy(),
  };
}

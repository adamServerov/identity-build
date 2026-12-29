import { neighbourhood } from './core.js';
export const LAYERS = ['op', 'day', 'goal', 'habit', 'item', 'pay', 'place', 'note', 'ghost', 'tag', 'file'];
export const DEFAULTS = {
  show: { op: true, day: true, goal: true, habit: true, item: true, pay: true, place: true, note: true, ghost: true, tag: true, file: true },
  orphans: true, chain: true, cause: true, arrows: false, q: '', repel: 200, dist: 56, center: 20, size: 1, labels: 1,
};
/** The visible part of the index for the chosen filters. */
export function pick(ix, set, center = null, depth = 0) {
  const around = center ? neighbourhood(ix, center, depth) : null;
  const q = set.q.trim().toLowerCase();
  let ids = new Set();
  for (const n of ix.nodes.values()) if ((set.show[n.type] || n.id === center) && (!around || around.has(n.id))) ids.add(n.id);
  const edges = ix.edges.filter(e => ids.has(e.a) && ids.has(e.b) && (set.chain || e.kind !== 'chain') && (set.cause || e.kind !== 'cause'));
  const deg = new Map(); for (const e of edges) { deg.set(e.a, (deg.get(e.a) || 0) + 1); deg.set(e.b, (deg.get(e.b) || 0) + 1); }
  if (!set.orphans) ids = new Set([...ids].filter(i => deg.get(i) || i === center));
  const nodes = [...ids].map(i => ({ n: ix.nodes.get(i), deg: deg.get(i) || 0 }));
  const hits = q ? new Set(nodes.filter(({ n }) => (n.label + ' ' + (n.path || '')).toLowerCase().includes(q)).map(x => x.n.id)) : null;
  return { nodes, edges, hits };
}

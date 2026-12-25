import {
  forceCenter,
  forceCollide,
  forceLink,
  forceManyBody,
  forceSimulation,
  type Simulation,
  type SimulationNodeDatum,
  type SimulationLinkDatum,
} from 'd3-force';

type NoteRecord = {
  id?: string;
  title?: string;
  content?: string;
  folder?: string;
  path?: string;
  aliases?: string[];
  created?: number | string;
  updated?: number | string;
};

type GraphSource = { notes?: NoteRecord[]; activeId?: string | null };
type NodeKind = 'note' | 'ghost' | 'tag' | 'attachment';
type GraphNode = SimulationNodeDatum & {
  id: string;
  title: string;
  kind: NodeKind;
  path: string;
  degree: number;
  radius: number;
  created: number;
  x: number;
  y: number;
  fx?: number | null;
  fy?: number | null;
};
type GraphLink = SimulationLinkDatum<GraphNode> & {
  id: string;
  source: string | GraphNode;
  target: string | GraphNode;
  directed: boolean;
};
type ColorRule = { query: string; color: string };
type GraphSettings = {
  search: string;
  showTags: boolean;
  showAttachments: boolean;
  existingOnly: boolean;
  showOrphans: boolean;
  mode: 'global' | 'local';
  depth: number;
  incoming: boolean;
  outgoing: boolean;
  neighbor: boolean;
  arrows: boolean;
  textFadeThreshold: number;
  nodeSizeMultiplier: number;
  linkThickness: number;
  centerForce: number;
  repelForce: number;
  linkForce: number;
  linkDistance: number;
  rules: ColorRule[];
  drawerOpen: boolean;
  sections: Record<string, boolean>;
};

type D3Simulation = Simulation<GraphNode, GraphLink>;

const COLORS: Record<NodeKind, string> = {
  note: '#bababa',
  ghost: '#6e6e6e',
  tag: '#4ade80',
  attachment: '#fbbf24',
};
const STORAGE_KEY = 'sobran-obsidian-graph-settings-v1';

const DEFAULT_SETTINGS: GraphSettings = {
  search: '', showTags: true, showAttachments: true, existingOnly: false,
  showOrphans: true, mode: 'global', depth: 2, incoming: true, outgoing: true,
  neighbor: true, arrows: false, textFadeThreshold: 0.65, nodeSizeMultiplier: 1,
  linkThickness: 1.2, centerForce: 0.15, repelForce: 300, linkForce: 0.3,
  linkDistance: 80, rules: [], drawerOpen: true,
  sections: { filters: true, groups: false, display: true, forces: true },
};

const escapeHtml = (value: string): string => value.replace(/[&<>"']/g, (char) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
}[char] || char));
const numericDate = (value: number | string | undefined): number => {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  const parsed = value ? Date.parse(String(value)) : NaN;
  return Number.isFinite(parsed) ? parsed : Date.now();
};
const notePath = (note: NoteRecord): string => String(note.path || note.folder || '');
const noteTitle = (note: NoteRecord): string => String(note.title || note.id || 'Untitled');

function loadSettings(): GraphSettings {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || 'null') as Partial<GraphSettings> | null;
    return {
      ...DEFAULT_SETTINGS,
      ...(saved || {}),
      rules: Array.isArray(saved?.rules) ? saved!.rules : DEFAULT_SETTINGS.rules,
      sections: { ...DEFAULT_SETTINGS.sections, ...(saved?.sections || {}) },
    };
  } catch {
    return { ...DEFAULT_SETTINGS, rules: [], sections: { ...DEFAULT_SETTINGS.sections } };
  }
}

function parseSource(source: GraphSource): { nodes: GraphNode[]; links: GraphLink[] } {
  const notes = (source.notes || []).filter((note) => note && noteTitle(note).trim());
  const nodeMap = new Map<string, GraphNode>();
  const links: GraphLink[] = [];
  const titleMap = new Map<string, GraphNode>();
  const makeNode = (id: string, title: string, kind: NodeKind, path = '', created = Date.now()): GraphNode => {
    const existing = nodeMap.get(id);
    if (existing) return existing;
    const node: GraphNode = { id, title, kind, path, degree: 0, radius: 4, created, x: 0, y: 0 };
    nodeMap.set(id, node);
    return node;
  };
  for (const note of notes) {
    const node = makeNode(`note:${note.id || noteTitle(note)}`, noteTitle(note), 'note', notePath(note), numericDate(note.created));
    titleMap.set(node.title.toLowerCase(), node);
    for (const alias of note.aliases || []) titleMap.set(String(alias).toLowerCase(), node);
  }
  const addLink = (source: GraphNode, target: GraphNode, directed = true): void => {
    const id = `${source.id}->${target.id}`;
    if (links.some((link) => link.id === id)) return;
    links.push({ id, source: source.id, target: target.id, directed });
    source.degree += 1;
    target.degree += 1;
  };
  const wikiPattern = /!?(?:\[\[)([^\]|]+)(?:\|[^\]]+)?\]\]/g;
  const tagPattern = /(^|\s)#([\p{L}\p{N}_/-]+)/gu;
  const attachmentPattern = /!\[\[([^\]]+)\]\]|!\[[^\]]*\]\(([^)]+)\)/g;
  for (const note of notes) {
    const sourceNode = titleMap.get(noteTitle(note).toLowerCase());
    if (!sourceNode) continue;
    const content = String(note.content || '');
    let match: RegExpExecArray | null;
    wikiPattern.lastIndex = 0;
    while ((match = wikiPattern.exec(content))) {
      if (match[0].startsWith('!')) continue;
      const targetTitle = match[1].trim();
      const target = titleMap.get(targetTitle.toLowerCase()) || makeNode(`ghost:${targetTitle.toLowerCase()}`, targetTitle, 'ghost');
      addLink(sourceNode, target);
    }
    tagPattern.lastIndex = 0;
    if (DEFAULT_SETTINGS.showTags) {
      while ((match = tagPattern.exec(content))) {
        const tag = `#${match[2]}`;
        addLink(sourceNode, makeNode(`tag:${tag.toLowerCase()}`, tag, 'tag'));
      }
    }
    attachmentPattern.lastIndex = 0;
    while ((match = attachmentPattern.exec(content))) {
      const attachment = String(match[1] || match[2] || '').split('/').pop() || 'attachment';
      addLink(sourceNode, makeNode(`attachment:${sourceNode.id}:${attachment}`, attachment, 'attachment', notePath(note), numericDate(note.created)));
    }
  }
  for (const node of nodeMap.values()) {
    node.radius = Math.min(18, Math.max(4, 4 + Math.sqrt(node.degree) * 2));
  }
  return { nodes: [...nodeMap.values()], links };
}

export class ObsidianGraphView {
  private root: HTMLElement;
  private source: GraphSource;
  private canvas: HTMLCanvasElement;
  private context: CanvasRenderingContext2D;
  private simulation: D3Simulation;
  private settings: GraphSettings;
  private nodes: GraphNode[] = [];
  private links: GraphLink[] = [];
  private visibleNodes: GraphNode[] = [];
  private visibleLinks: GraphLink[] = [];
  private transform = { x: 0, y: 0, k: 1 };
  private hovered: GraphNode | null = null;
  private dragged: GraphNode | null = null;
  private pointerOrigin: { x: number; y: number; tx: number; ty: number } | null = null;
  private pointerMoved = false;
  private dragStart: { x: number; y: number } | null = null;
  private raf = 0;
  private resizeObserver: ResizeObserver;
  private timeLapseTimer: number | null = null;
  private destroyed = false;

  constructor(root: HTMLElement, source: GraphSource) {
    this.root = root;
    this.source = source;
    this.settings = loadSettings();
    this.root.innerHTML = '';
    this.root.style.cssText = 'position:relative;width:100%;height:100%;min-height:640px;background:#1e1e1e;color:#dcddde;overflow:hidden;font:13px -apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;';
    this.canvas = document.createElement('canvas');
    this.canvas.style.cssText = 'display:block;width:100%;height:100%;background:#1e1e1e;cursor:grab;';
    this.root.appendChild(this.canvas);
    const context = this.canvas.getContext('2d');
    if (!context) throw new Error('Canvas 2D context is unavailable');
    this.context = context;
    const parsed = parseSource(source);
    this.nodes = parsed.nodes;
    this.links = parsed.links;
    this.resizeObserver = new ResizeObserver(() => this.resize());
    this.resizeObserver.observe(this.root);
    this.renderDrawer();
    this.bindCanvas();
    this.resize();
    this.rebuildSimulation();
    this.raf = requestAnimationFrame(() => this.frame());
  }

  destroy(): void {
    this.destroyed = true;
    cancelAnimationFrame(this.raf);
    if (this.timeLapseTimer !== null) window.clearInterval(this.timeLapseTimer);
    this.resizeObserver.disconnect();
    this.simulation.stop();
    this.root.innerHTML = '';
  }

  private persist(): void {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(this.settings));
  }

  private resize(): void {
    const rect = this.root.getBoundingClientRect();
    const dpr = window.devicePixelRatio || 1;
    this.canvas.width = Math.max(1, Math.floor(rect.width * dpr));
    this.canvas.height = Math.max(1, Math.floor(rect.height * dpr));
    this.canvas.style.width = `${rect.width}px`;
    this.canvas.style.height = `${rect.height}px`;
    this.context.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (this.simulation) {
      this.simulation.force('center', forceCenter(rect.width / 2, rect.height / 2).strength(this.settings.centerForce));
      this.simulation.alpha(0.35).restart();
    }
  }

  private buildVisibleGraph(): void {
    const query = this.settings.search.trim();
    const groups = query ? query.split(/\s+OR\s+/i).map((group) => group.split(/\s+/).filter(Boolean)) : [[]];
    const exclude = groups.flat().filter((term) => term.startsWith('-')).map((term) => term.slice(1).toLowerCase());
    const termMatches = (node: GraphNode, term: string): boolean => {
      const lower = term.toLowerCase();
      const haystack = `${node.title} ${node.path}`.toLowerCase();
      if (lower.startsWith('tag:')) {
        const wanted = lower.slice(4);
        if (node.kind === 'tag') return haystack.includes(wanted);
        return this.links.some((link) => {
          const source = typeof link.source === 'string' ? link.source : link.source.id;
          const target = typeof link.target === 'string' ? link.target : link.target.id;
          const otherId = source === node.id ? target : target === node.id ? source : '';
          const other = this.nodes.find((candidate) => candidate.id === otherId);
          return other?.kind === 'tag' && other.title.toLowerCase().includes(wanted);
        });
      }
      if (lower.startsWith('path:')) return node.path.toLowerCase().includes(lower.slice(5));
      return haystack.includes(lower);
    };
    const matches = (node: GraphNode): boolean => {
      if (!this.settings.showTags && node.kind === 'tag') return false;
      if (!this.settings.showAttachments && node.kind === 'attachment') return false;
      if (this.settings.existingOnly && node.kind === 'ghost') return false;
      if (!this.settings.showOrphans && node.degree === 0) return false;
      const haystack = `${node.title} ${node.path}`.toLowerCase();
      if (exclude.some((term) => haystack.includes(term))) return false;
      return groups.some((group) => group.filter((term) => !term.startsWith('-')).every((term) => termMatches(node, term)));
    };
    let nodes = this.nodes.filter(matches);
    if (this.settings.mode === 'local' && this.source.activeId) {
      const rootId = this.source.activeId.startsWith('note:') ? this.source.activeId : `note:${this.source.activeId}`;
      const allowed = new Set<string>([rootId]);
      for (let depth = 0; depth < this.settings.depth; depth += 1) {
        for (const link of this.links) {
          const source = typeof link.source === 'string' ? link.source : link.source.id;
          const target = typeof link.target === 'string' ? link.target : link.target.id;
          const outgoing = this.settings.outgoing && allowed.has(source);
          const incoming = this.settings.incoming && allowed.has(target);
          if (outgoing) allowed.add(target);
          if (incoming) allowed.add(source);
          if (this.settings.neighbor && (allowed.has(source) || allowed.has(target))) {
            allowed.add(source); allowed.add(target);
          }
        }
      }
      nodes = nodes.filter((node) => allowed.has(node.id));
    }
    const ids = new Set(nodes.map((node) => node.id));
    this.visibleNodes = nodes;
    this.visibleLinks = this.links.filter((link) => {
      const source = typeof link.source === 'string' ? link.source : link.source.id;
      const target = typeof link.target === 'string' ? link.target : link.target.id;
      return ids.has(source) && ids.has(target);
    });
  }

  private rebuildSimulation(): void {
    const positions = new Map(this.nodes.map((node) => [node.id, { x: node.x, y: node.y }]));
    this.buildVisibleGraph();
    const rect = this.root.getBoundingClientRect();
    const nodes = this.visibleNodes;
    for (const node of nodes) {
      const old = positions.get(node.id);
      node.x = old?.x || rect.width / 2 + (Math.random() - 0.5) * 500;
      node.y = old?.y || rect.height / 2 + (Math.random() - 0.5) * 500;
      node.fx = null; node.fy = null;
    }
    this.simulation?.stop();
    this.simulation = forceSimulation(nodes)
      .force('link', forceLink(this.visibleLinks).id((node: GraphNode) => node.id).distance(this.settings.linkDistance).strength(this.settings.linkForce))
      .force('charge', forceManyBody<GraphNode>().strength(-this.settings.repelForce))
      .force('center', forceCenter(rect.width / 2, rect.height / 2).strength(this.settings.centerForce))
      .force('collide', forceCollide<GraphNode>().radius((node: GraphNode) => node.radius * this.settings.nodeSizeMultiplier + 14))
      .alpha(1)
      .alphaTarget(0);
    this.simulation.restart();
  }

  private refresh(): void {
    this.persist();
    this.rebuildSimulation();
    this.renderDrawer();
  }

  private frame(): void {
    if (this.destroyed) return;
    this.draw();
    this.raf = requestAnimationFrame(() => this.frame());
  }

  private worldPoint(event: MouseEvent | WheelEvent): { x: number; y: number } {
    const rect = this.canvas.getBoundingClientRect();
    return { x: (event.clientX - rect.left - this.transform.x) / this.transform.k, y: (event.clientY - rect.top - this.transform.y) / this.transform.k };
  }

  private hitTest(event: MouseEvent): GraphNode | null {
    const point = this.worldPoint(event);
    for (let i = this.visibleNodes.length - 1; i >= 0; i -= 1) {
      const node = this.visibleNodes[i];
      if (Math.hypot((node.x || 0) - point.x, (node.y || 0) - point.y) <= node.radius * this.settings.nodeSizeMultiplier + 8) return node;
    }
    return null;
  }

  private bindCanvas(): void {
    this.canvas.addEventListener('mousemove', (event) => {
      if (this.dragged) {
        if (this.dragStart && Math.hypot(event.clientX - this.dragStart.x, event.clientY - this.dragStart.y) > 3) this.pointerMoved = true;
        const point = this.worldPoint(event);
        this.dragged.fx = point.x; this.dragged.fy = point.y;
        return;
      }
      if (this.pointerOrigin) {
        this.transform.x = this.pointerOrigin.tx + event.clientX - this.pointerOrigin.x;
        this.transform.y = this.pointerOrigin.ty + event.clientY - this.pointerOrigin.y;
        return;
      }
      const hit = this.hitTest(event);
      this.hovered = hit;
      this.canvas.style.cursor = hit ? 'pointer' : 'grab';
    });
    this.canvas.addEventListener('mousedown', (event) => {
      const hit = this.hitTest(event);
      if (hit) {
        this.dragged = hit;
        this.pointerMoved = false;
        this.dragStart = { x: event.clientX, y: event.clientY };
        hit.fx = hit.x; hit.fy = hit.y;
        this.simulation.alphaTarget(0.3).restart();
        this.hovered = hit;
      } else {
        this.pointerOrigin = { x: event.clientX, y: event.clientY, tx: this.transform.x, ty: this.transform.y };
        this.canvas.style.cursor = 'grabbing';
      }
    });
    window.addEventListener('mouseup', () => {
      const released = this.dragged;
      const activate = Boolean(released && !this.pointerMoved);
      if (released) { released.fx = null; released.fy = null; this.dragged = null; this.simulation.alphaTarget(0); }
      this.dragStart = null;
      this.pointerOrigin = null;
      if (!this.hovered) this.canvas.style.cursor = 'grab';
      if (activate && released) this.activateNode(released);
    });
    this.canvas.addEventListener('wheel', (event) => {
      event.preventDefault();
      const before = this.worldPoint(event);
      const scale = event.deltaY < 0 ? 1.1 : 0.9;
      this.transform.k = Math.max(0.1, Math.min(5, this.transform.k * scale));
      const rect = this.canvas.getBoundingClientRect();
      this.transform.x = event.clientX - rect.left - before.x * this.transform.k;
      this.transform.y = event.clientY - rect.top - before.y * this.transform.k;
    }, { passive: false });
    this.canvas.addEventListener('dblclick', (event) => {
      const node = this.hitTest(event);
      if (node) this.activateNode(node);
    });
  }

  private activateNode(node: GraphNode): void {
    const opener = (window as Window & { openSobranNote?: (id: string) => void }).openSobranNote;
    if (opener) opener(node.kind === 'note' ? node.id.replace(/^note:/, '') : node.title);
  }

  private draw(): void {
    const width = this.canvas.clientWidth;
    const height = this.canvas.clientHeight;
    const ctx = this.context;
    ctx.save();
    ctx.setTransform(window.devicePixelRatio || 1, 0, 0, window.devicePixelRatio || 1, 0, 0);
    ctx.clearRect(0, 0, width, height);
    ctx.fillStyle = '#1e1e1e'; ctx.fillRect(0, 0, width, height);
    ctx.translate(this.transform.x, this.transform.y); ctx.scale(this.transform.k, this.transform.k);
    const neighborIds = new Set<string>();
    if (this.hovered) {
      neighborIds.add(this.hovered.id);
      for (const link of this.visibleLinks) {
        const source = typeof link.source === 'string' ? link.source : link.source.id;
        const target = typeof link.target === 'string' ? link.target : link.target.id;
        if (source === this.hovered.id) neighborIds.add(target);
        if (target === this.hovered.id) neighborIds.add(source);
      }
    }
    for (const link of this.visibleLinks) {
      const source = typeof link.source === 'string' ? this.visibleNodes.find((node) => node.id === link.source) : link.source;
      const target = typeof link.target === 'string' ? this.visibleNodes.find((node) => node.id === link.target) : link.target;
      if (!source || !target) continue;
      const connected = !this.hovered || neighborIds.has(source.id) && neighborIds.has(target.id);
      ctx.globalAlpha = connected ? 0.85 : 0.12;
      ctx.strokeStyle = connected && this.hovered ? 'rgba(168,130,255,0.85)' : '#6b6b6b';
      ctx.lineWidth = this.settings.linkThickness;
      ctx.beginPath(); ctx.moveTo(source.x || 0, source.y || 0); ctx.lineTo(target.x || 0, target.y || 0); ctx.stroke();
      if (this.settings.arrows) {
        const angle = Math.atan2((target.y || 0) - (source.y || 0), (target.x || 0) - (source.x || 0));
        const radius = target.radius * this.settings.nodeSizeMultiplier + 3;
        const x = (target.x || 0) - Math.cos(angle) * radius; const y = (target.y || 0) - Math.sin(angle) * radius;
        ctx.fillStyle = '#a882ff'; ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x - Math.cos(angle - 0.45) * 7, y - Math.sin(angle - 0.45) * 7); ctx.lineTo(x - Math.cos(angle + 0.45) * 7, y - Math.sin(angle + 0.45) * 7); ctx.fill();
      }
    }
    for (const node of this.visibleNodes) {
      const connected = !this.hovered || neighborIds.has(node.id);
      const radius = node.radius * this.settings.nodeSizeMultiplier;
      ctx.globalAlpha = connected ? (node.kind === 'ghost' ? 0.45 : 1) : 0.12;
      ctx.fillStyle = this.colorFor(node); ctx.beginPath(); ctx.arc(node.x || 0, node.y || 0, radius, 0, Math.PI * 2); ctx.fill();
      if (this.hovered?.id === node.id) { ctx.globalAlpha = 1; ctx.strokeStyle = '#c4b5fd'; ctx.lineWidth = 2; ctx.beginPath(); ctx.arc(node.x || 0, node.y || 0, radius + 4, 0, Math.PI * 2); ctx.stroke(); }
      const labelOpacity = node.id === this.hovered?.id || neighborIds.has(node.id) ? 1 : Math.max(0, Math.min(1, this.transform.k / this.settings.textFadeThreshold));
      ctx.globalAlpha = connected ? labelOpacity : 0.12;
      if (labelOpacity > 0) { ctx.fillStyle = '#dcddde'; ctx.font = '12px -apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif'; ctx.textAlign = 'center'; ctx.fillText(node.title.slice(0, 42), node.x || 0, (node.y || 0) + radius + 16); }
    }
    ctx.restore();
  }

  private colorFor(node: GraphNode): string {
    const haystack = `${node.title} ${node.path}`.toLowerCase();
    for (const rule of this.settings.rules) {
      const query = rule.query.toLowerCase();
      if ((query.startsWith('tag:') && node.kind === 'tag' && haystack.includes(query.slice(4))) || (query.startsWith('path:') && node.path.toLowerCase().includes(query.slice(5))) || (!query.includes(':') && haystack.includes(query))) return rule.color;
    }
    return COLORS[node.kind];
  }

  private renderDrawer(): void {
    const existing = this.root.querySelector('.obsidian-graph-drawer'); existing?.remove();
    const drawer = document.createElement('aside'); drawer.className = 'obsidian-graph-drawer';
    drawer.style.cssText = `position:absolute;top:12px;right:12px;width:280px;max-height:85vh;overflow-y:auto;background:#262626;border:1px solid #363636;border-radius:8px;color:#dcddde;z-index:5;box-shadow:0 12px 30px rgba(0,0,0,.45);padding:10px;display:${this.settings.drawerOpen ? 'block' : 'none'};`;
    const toggle = document.createElement('button'); toggle.textContent = this.settings.drawerOpen ? '⚙' : '⚙'; toggle.title = 'Graph settings'; toggle.style.cssText = 'position:absolute;right:12px;top:12px;z-index:6;background:#262626;color:#dcddde;border:1px solid #363636;border-radius:6px;width:30px;height:30px;cursor:pointer;'; toggle.onclick = () => { this.settings.drawerOpen = !this.settings.drawerOpen; this.persist(); this.renderDrawer(); };
    this.root.appendChild(toggle); this.root.appendChild(drawer);
    const section = (key: string, title: string, content: HTMLElement): void => { const header = document.createElement('button'); header.textContent = `${this.settings.sections[key] ? '▾' : '▸'} ${title}`; header.style.cssText = 'width:100%;text-align:left;background:transparent;color:#a882ff;border:0;border-top:1px solid #363636;padding:10px 4px;cursor:pointer;font-weight:600;'; header.onclick = () => { this.settings.sections[key] = !this.settings.sections[key]; this.persist(); this.renderDrawer(); }; drawer.appendChild(header); if (this.settings.sections[key]) drawer.appendChild(content); };
    section('filters', 'Filters', this.filtersPanel()); section('groups', 'Groups', this.groupsPanel()); section('display', 'Display', this.displayPanel()); section('forces', 'Forces', this.forcesPanel());
  }

  private panelBody(): HTMLDivElement { const body = document.createElement('div'); body.style.cssText = 'padding:4px;display:grid;gap:8px;'; return body; }
  private label(text: string, control: HTMLElement): HTMLLabelElement { const label = document.createElement('label'); label.textContent = text; label.style.cssText = 'display:grid;gap:4px;color:#b8b8b8;font-size:12px;'; label.appendChild(control); return label; }
  private slider(value: number, min: number, max: number, step: number, onChange: (value: number) => void): HTMLInputElement { const input = document.createElement('input'); input.type = 'range'; input.min = String(min); input.max = String(max); input.step = String(step); input.value = String(value); input.style.accentColor = '#8b5cf6'; input.oninput = () => onChange(Number(input.value)); return input; }
  private toggle(text: string, checked: boolean, onChange: (value: boolean) => void): HTMLLabelElement { const input = document.createElement('input'); input.type = 'checkbox'; input.checked = checked; input.onchange = () => onChange(input.checked); const label = document.createElement('label'); label.style.cssText = 'display:flex;align-items:center;gap:7px;color:#b8b8b8;font-size:12px;'; label.append(input, document.createTextNode(text)); return label; }
  private darkButton(text: string, action: () => void): HTMLButtonElement { const button = document.createElement('button'); button.textContent = text; button.style.cssText = 'background:#1e1e1e;color:#dcddde;border:1px solid #363636;border-radius:4px;padding:7px;cursor:pointer;text-align:left;'; button.onclick = action; return button; }

  private filtersPanel(): HTMLDivElement { const body = this.panelBody(); const search = document.createElement('input'); search.value = this.settings.search; search.placeholder = 'Search, tag:, path:, -exclude'; search.style.cssText = 'background:#1e1e1e;color:#dcddde;border:1px solid #363636;border-radius:4px;padding:7px;'; search.oninput = () => { this.settings.search = search.value; this.refresh(); }; body.append(search, this.toggle('Tags', this.settings.showTags, (value) => { this.settings.showTags = value; this.refresh(); }), this.toggle('Attachments', this.settings.showAttachments, (value) => { this.settings.showAttachments = value; this.refresh(); }), this.toggle('Existing files only', this.settings.existingOnly, (value) => { this.settings.existingOnly = value; this.refresh(); }), this.toggle('Orphans', this.settings.showOrphans, (value) => { this.settings.showOrphans = value; this.refresh(); }), this.darkButton(this.settings.mode === 'global' ? 'Switch to Local Graph' : 'Switch to Global Graph', () => { this.settings.mode = this.settings.mode === 'global' ? 'local' : 'global'; this.refresh(); }), this.label('Depth', this.slider(this.settings.depth, 1, 5, 1, (value) => { this.settings.depth = value; this.refresh(); })), this.toggle('Incoming links', this.settings.incoming, (value) => { this.settings.incoming = value; this.refresh(); }), this.toggle('Outgoing links', this.settings.outgoing, (value) => { this.settings.outgoing = value; this.refresh(); }), this.toggle('Neighbor links', this.settings.neighbor, (value) => { this.settings.neighbor = value; this.refresh(); })); return body; }
  private groupsPanel(): HTMLDivElement { const body = this.panelBody(); this.settings.rules.forEach((rule, index) => { const row = document.createElement('div'); row.style.cssText = 'display:grid;grid-template-columns:1fr 36px 28px 28px 28px;gap:4px;align-items:center;'; const query = document.createElement('input'); query.value = rule.query; query.style.cssText = 'background:#1e1e1e;color:#dcddde;border:1px solid #363636;border-radius:4px;padding:5px;'; query.onchange = () => { rule.query = query.value; this.persist(); this.rebuildSimulation(); }; const color = document.createElement('input'); color.type = 'color'; color.value = rule.color; color.oninput = () => { rule.color = color.value; this.persist(); }; const up = this.darkButton('↑', () => { if (index > 0) [this.settings.rules[index - 1], this.settings.rules[index]] = [this.settings.rules[index], this.settings.rules[index - 1]]; this.refresh(); }); const down = this.darkButton('↓', () => { if (index < this.settings.rules.length - 1) [this.settings.rules[index + 1], this.settings.rules[index]] = [this.settings.rules[index], this.settings.rules[index + 1]]; this.refresh(); }); const del = this.darkButton('×', () => { this.settings.rules.splice(index, 1); this.refresh(); }); row.append(query, color, up, down, del); body.appendChild(row); }); body.appendChild(this.darkButton('+ Add color rule', () => { this.settings.rules.push({ query: 'tag:#work', color: '#a882ff' }); this.refresh(); })); return body; }
  private displayPanel(): HTMLDivElement { const body = this.panelBody(); body.append(this.toggle('Arrows', this.settings.arrows, (value) => { this.settings.arrows = value; this.persist(); }), this.label('Text fade threshold', this.slider(this.settings.textFadeThreshold, 0.1, 2, 0.05, (value) => { this.settings.textFadeThreshold = value; this.persist(); })), this.label('Node size', this.slider(this.settings.nodeSizeMultiplier, 0.5, 2, 0.05, (value) => { this.settings.nodeSizeMultiplier = value; this.refresh(); })), this.label('Link thickness', this.slider(this.settings.linkThickness, 0.5, 4, 0.1, (value) => { this.settings.linkThickness = value; this.persist(); })), this.darkButton('▶ Animate time-lapse', () => this.playTimeLapse())); return body; }
  private forcesPanel(): HTMLDivElement { const body = this.panelBody(); body.append(this.label('Center force', this.slider(this.settings.centerForce, 0, 1, 0.01, (value) => { this.settings.centerForce = value; this.refresh(); })), this.label('Repel force', this.slider(this.settings.repelForce, 50, 600, 10, (value) => { this.settings.repelForce = value; this.refresh(); })), this.label('Link force', this.slider(this.settings.linkForce, 0.05, 1, 0.05, (value) => { this.settings.linkForce = value; this.refresh(); })), this.label('Link distance', this.slider(this.settings.linkDistance, 30, 250, 5, (value) => { this.settings.linkDistance = value; this.refresh(); })), this.darkButton('Reset forces', () => { this.settings.centerForce = DEFAULT_SETTINGS.centerForce; this.settings.repelForce = DEFAULT_SETTINGS.repelForce; this.settings.linkForce = DEFAULT_SETTINGS.linkForce; this.settings.linkDistance = DEFAULT_SETTINGS.linkDistance; this.refresh(); })); return body; }
  private playTimeLapse(): void { if (this.timeLapseTimer !== null) window.clearInterval(this.timeLapseTimer); const dates = this.nodes.map((node) => node.created).sort((a, b) => a - b); if (!dates.length) return; let index = 0; this.settings.search = ''; this.timeLapseTimer = window.setInterval(() => { const cutoff = dates[Math.min(index, dates.length - 1)]; this.visibleNodes = this.nodes.filter((node) => node.created <= cutoff); const ids = new Set(this.visibleNodes.map((node) => node.id)); this.visibleLinks = this.links.filter((link) => ids.has(typeof link.source === 'string' ? link.source : link.source.id) && ids.has(typeof link.target === 'string' ? link.target : link.target.id)); this.simulation.nodes(this.visibleNodes).alpha(0.7).restart(); index += 1; if (index >= dates.length) { window.clearInterval(this.timeLapseTimer!); this.timeLapseTimer = null; } }, 250); }
}

export function mountObsidianGraphView(root: HTMLElement, source: GraphSource): ObsidianGraphView { const current = (root as HTMLElement & { __obsidianGraph?: ObsidianGraphView }).__obsidianGraph; current?.destroy(); const view = new ObsidianGraphView(root, source); (root as HTMLElement & { __obsidianGraph?: ObsidianGraphView }).__obsidianGraph = view; return view; }
export function destroyObsidianGraphView(root: HTMLElement): void { const holder = root as HTMLElement & { __obsidianGraph?: ObsidianGraphView }; holder.__obsidianGraph?.destroy(); holder.__obsidianGraph = undefined; }

const browserWindow = window as Window & { mountObsidianGraphView?: typeof mountObsidianGraphView; destroyObsidianGraphView?: typeof destroyObsidianGraphView };
browserWindow.mountObsidianGraphView = mountObsidianGraphView;
browserWindow.destroyObsidianGraphView = destroyObsidianGraphView;

"""Generate the private Windows companion in desktop/page, leaving the shared phone client intact."""
import json
from pathlib import Path
src=Path('../sobran/src')
s=(src/'main/assets/pc/index.html').read_text()
seed=json.loads((src/'personal/assets/seed.json').read_text())
j=json.loads((src/'personalUltra/assets/history.json').read_text())
j.update(habits=seed['habits'],tracker={**seed['tracker'],'freeLabel':''},records=[],places=[])
for d in j['days']:d['note']=''
for m in j['missions']:
 for k in ['notes','motto','objectives']:m.pop(k,None)
s=s.replace('<p id="loginErr"', '''<p><button class="btn ghost" onclick="journey()">My journal · 04 Nov – 16 Dec 2026</button></p><p id="loginErr"''')

s=s.replace("function syncNow(show){","function syncNow(show){ if(window.snapshotMode)return;").replace("async function op(body) {","async function op(body) { if(window.snapshotMode)return;")
s=s.replace("function go(t){ tab = t;", "function go(t){ if(window.snapshotMode){tab=t==='graph'?'graph':'journal';renderTabs();render();return} tab = t;")
s=s.replace("= TABS.map(([k,v])", "= TABS.filter(([k])=>!window.snapshotMode||['journal','graph'].includes(k)).map(([k,v])")
s=s.replace("  translateDom($('main'));","""  if(window.snapshotMode && tab==='journal') {
    document.querySelectorAll('#main td input,#main td select').forEach(el=>el.disabled=true);
    $('main').insertAdjacentHTML('afterbegin','<p>Personal snapshot · 43 days · Read only · Connect your phone for live changes</p>');
  }
  translateDom($('main'));""")
s=s.replace("const GTYPES = [","const GTYPES = [['day','Days','#21bcb1'],['habit','Habits','#a8ce39'],")
s=s.replace('function graphData(){','const JOURNAL='+json.dumps(j,ensure_ascii=False).replace('<','&lt;')+';\n'+Path('explore.js').read_text()+'\nfunction graphData(){')
s=s.replace('  let ns = [...nodes.values()]',"""  const history=Object.keys(S.habitHistory||{}).sort();
  for(const d of S.days){
    const did=add('d:'+d.date,'day',d.date,{kind:'day',d});
    const mission=S.missions.find(m=>m.start<=d.date&&d.date<m.end);
    if(mission)link(did,'m:'+mission.id);
    const rules=S.habitHistory?.[history.find(k=>k>d.date)]||S.habits;
    for(const h of rules){
      if(h.archived)continue;
      const due=(h.subtasks||[]).filter(t=>!t.date||t.date===d.date);
      if(h.subtasks ? !due.length||!due.every(t=>d.marks[t.id]==='DONE') : d.marks[h.id]!=='DONE')continue;
      link(did,add('h:'+h.id,'habit',h.name,{kind:'habit',h}));
    }
  }
  let ns = [...nodes.values()]""")
s=s.replace('  return {nodes: ns, edges: es, all: nodes};','  [ns,es]=neighbourhood(ns,es);return {nodes: ns, edges: es, all: nodes};')
s=s.replace('    <div class="gwrap">','    <div id="gtools">${graphTools()}</div><div class="gwrap">')
s=s.replace("  if (R.kind === 'rec') {\n    const r", """  if(R.kind==='day')body=esc((R.d.focusMin||0)+' min · '+(C.days.find(x=>x.date===R.d.date)?.label||''));
  else if(R.kind==='habit')body=esc(R.h.type+' · '+nb.length+(EN?' days':' дн.'));
  else if (R.kind === 'rec') {
    const r""")
s=s.replace("n.type !== 'tag' ?", "n.type !== 'tag' && n.type!=='habit' ?")
s=s.replace("  if (R.kind === 'rec') { sel.rec", """  if(R.kind==='day'||R.kind==='habit'||window.snapshotMode){
    filt.month=R.d?.date.slice(0,7)||'';filt.mission=R.m?.id||'';go('journal');
    const row=R.d&&document.querySelector('[data-k="f'+R.d.date+'"]')?.closest('tr');
    if(row){row.style.outline='2px solid var(--lime)';row.scrollIntoView({block:'center'})}
    return;
  }
  if (R.kind === 'rec') { sel.rec""")
s=s.replace("G.sel=null;$('gside').innerHTML=gSide();translateDom($('gside'));drawGraph()", "G.sel=null;scopeGraph(0)")
s=s.replace("G.sel = null; const sd = $('gside'); if (sd) { sd.innerHTML = gSide(); translateDom(sd); }","G.sel=null;scopeGraph(0);")
s=s.replace("G.sel = id; $('gside').innerHTML = gSide(); translateDom($('gside')); gThumb();", "G.sel=id;G.hover=null;$('gside').innerHTML=gSide();translateDom($('gside'));gThumb();$('gtools').innerHTML=graphTools();")
s=s.replace("if (G.alpha > 0.005)", "if (!G.pause && G.alpha > 0.005)").replace('d - 60','d - G.gap').replace('if (n.id === G.drag)', 'if (G.pins.has(n.id)||n.id === G.drag)')
s=s.replace('!dim && (G.zoom','!dim && (G.labels || G.zoom').replace("c.fillStyle = GCOL[n.type]; c.beginPath();","""c.fillStyle=GCOL[n.type];
    if(!dim){c.shadowColor=GCOL[n.type];c.shadowBlur=near?15:7}
    c.beginPath();""").replace('    if (n.id === G.sel || (match','    c.shadowBlur=0; if (G.pins.has(n.id)||n.id === G.sel || (match')
s=s.replace('  if (!cv.dataset.bound) bindGraph(cv);',"""  if (!cv.dataset.bound) bindGraph(cv);
  $('gq').onkeydown=e=>{if(e.key==='Enter'){const n=G.nodes.find(n=>n.label.toLowerCase().includes(G.q.toLowerCase()));if(n)gPick(n.id)}};
  if(G.pause&&fresh)gFit();""")
s=s.replace("  window.addEventListener('mouseup', () => {\n    if (!down)", "  cv.addEventListener('mouseup', () => {\n    if (!down)").replace("cv.addEventListener('mouseleave', () => { G.hover", "cv.addEventListener('mouseleave', () => { down=null;G.drag=null;G.hover")
s=s.replace("    const cells = hs.map(h => {","""    const cells = hs.map(h => {
      if(h.subtasks){
        const rules=S.habitHistory?.[Object.keys(S.habitHistory||{}).sort().find(k=>k>cd.date)]||S.habits;
        const tasks=(rules.find(x=>x.id===h.id)?.subtasks||[]).filter(t=>!t.date||t.date===cd.date);
        return `<td>${tasks.map(t=>`<label style="display:block"><input type="checkbox" ${d.marks[t.id]==='DONE'?'checked':''} data-task="${esc(t.id)}" onchange="setMark('${cd.date}',this.dataset.task,this.checked?'DONE':'')">${esc(t.name)}</label>`).join('')}</td>`;
      }""")
Path('page').mkdir(exist_ok=True)
s=s.replace("const f = 900 * a / d2", "const f = 2800 * a * (1+0.12*(ns[i].deg+ns[j].deg)) / d2")
s=s.replace('4 + Math.min(10, Math.sqrt(n.deg) * 2.2)','3 + Math.min(7, Math.sqrt(n.deg) * 1.65)')
s=s.replace(" : line; c.globalAlpha = near", " : (THEME==='dark'?'#435166':line); c.globalAlpha = near")
s=s.replace("  c.font = '12px system-ui, sans-serif';", "  const labels=[]; c.font = '12px system-ui, sans-serif';")
a=s.index('    if (showLabel) { const t')
b=s.index('  c.globalAlpha = 1;',a)
s=s[:a]+"""    if(showLabel && (n.type!=='day'||near||G.labels||match||G.zoom>2)){
      labels.push({n,x,y:y+r+15,priority:n.id===focus?9999:n.type==='day'?0:10+n.deg});
    }
  }
  c.globalAlpha=1;
  const occupied=[];
  for(const {n,x,y} of labels.sort((a,b)=>b.priority-a.priority)){
    const label=String(n.label).slice(0,30),w=c.measureText(label).width+10;
    if(occupied.some(o=>Math.abs(o.x-x)<(o.w+w)/2&&Math.abs(o.y-y)<17))continue;
    occupied.push({x,y,w});
    c.fillStyle=THEME==='dark'?'#161921e6':'#ffffffed';c.fillRect(x-w/2,y-13,w,17);
    c.fillStyle=THEME==='dark'?'#eff4ff':'#232736';c.fillText(label,x,y);
  }
"""+s[b:]
s=s.replace("Math.max(420, window.innerHeight - 250)", "Math.max(380, window.innerHeight - 280)")
s=s.replace("if (!n) return `<h3 style=\"margin-top:0\">Граф связей", """if(!n) return `<h3 style="margin-top:0">${EN?'Explore connections':'Исследуйте связи'}</h3>
  <p class="muted">${EN?'Pick a node, then choose a depth to follow its connections. Double-click to open.':'Выберите узел и глубину связей. Двойной щелчок открывает запись.'}</p>
  <h4>${EN?'Most connected':'Больше всего связей'}</h4>
  ${G.nodes.slice().sort((a,b)=>b.deg-a.deg).slice(0,8).map(x=>`<button class="btn ghost sm" style="display:block;margin:8px 0" onclick="gPick(this.dataset.id)" data-id="${esc(x.id)}">${esc(x.label)} · ${x.deg}</button>`).join('')}`;
  if (!n) return `<h3 style="margin-top:0">Граф связей""")
s='\n'.join(l for l in s.splitlines() if 'if (!n) return `<h3 style="margin-top:0">Граф связей' not in l)
Path('page/index.html').write_text(s)

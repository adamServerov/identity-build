// Local neighbourhood is computed after type filters, before rendering.
Object.assign(G, {depth:0, root:null, labels:false, pause:false, gap:90, pins:new Set(),trail:[]});
function neighbourhood(ns,es){
  const adj=new Map(ns.map(n=>[n.id,[]]));
  for(const [a,b] of es){adj.get(a).push(b);adj.get(b).push(a)}
  if(!adj.has(G.root)){G.depth=0;G.root=null}
  if(!adj.has(G.sel)) G.sel=null;
  if(!G.depth) return [ns,es];
  const distance=new Map([[G.root,0]]), queue=[G.root];
  for(const a of queue){
    if(distance.get(a)>=G.depth) continue;
    for(const b of adj.get(a)) if(!distance.has(b)){distance.set(b,distance.get(a)+1);queue.push(b)}
  }
  return [ns.filter(n=>distance.has(n.id)),es.filter(([a,b])=>distance.has(a)&&distance.has(b))];
}
function scopeGraph(depth){
  if(depth&&!G.sel)return;
  G.root=depth?G.sel:null; G.depth=depth; G.hover=null; G.fitted=true;
  render(); gFit(); drawGraph();
}
function graphTools(){
 const b=(name,action,on=false)=>'<button class="btn sm '+(on?'':'ghost')+'" onclick="'+action+'">'+name+'</button>';
 return '<div class="gfil" style="margin:6px 0 12px">'+b(EN?'All':'Все','scopeGraph(0)',!G.depth)+
 (G.sel?[1,2,3,4].map(d=>b((EN?'Depth ':'Глубина ')+d,'scopeGraph('+d+')',G.depth===d)).join(''):'<small>'+(EN?'Select a node for local depth':'Выберите узел для настройки глубины')+'</small>')+
 b(EN?'Labels':'Подписи','G.labels=!G.labels;render()',G.labels)+
 b(G.pause?(EN?'Resume':'Пуск'):(EN?'Pause':'Пауза'),'G.pause=!G.pause;render()',G.pause)+
 (G.sel?b(G.pins.has(G.sel)?(EN?'Unpin':'Открепить'):(EN?'Pin':'Закрепить'),'togglePin()',G.pins.has(G.sel)):'')+
 '<label style="display:flex;align-items:center;gap:8px">'+(EN?'Spacing':'Интервал')+'<input style="width:92px" type="range" min="45" max="200" value="'+G.gap+'" oninput="G.gap=+this.value;G.alpha=.85;G.fitted=false"></label>'+
 b('PNG','exportMap()')+'<small style="margin-left:auto">'+G.nodes.length+(EN?' nodes · ':' узлов · ')+G.edges.length+(EN?' links':' связей')+'</small></div>';
}
function togglePin(){if(G.pins.has(G.sel))G.pins.delete(G.sel);else G.pins.add(G.sel);render()}
function exportMap(){
 const out=document.createElement('canvas'), ctx=out.getContext('2d');
 out.width=G.cv.width;out.height=G.cv.height;
 ctx.fillStyle=getComputedStyle($('gcan')).backgroundColor;ctx.fillRect(0,0,out.width,out.height);ctx.drawImage(G.cv,0,0);
 const a=document.createElement('a');a.download='Sobran-graph.png';a.href=out.toDataURL();a.click()
}
function journey(){
 const data=JOURNAL;window.beforeJourney={tab,EN,THEME,S,C};
 S=data; C={today:'2026-12-16',streak:4,best:13,balance7:-360,focusTotalMin:2765,alerts:[],pro:true,
 days:S.days.map(d=>({date:d.date,colour:d.importedColour,label:d.importedColour,why:d.breach?'Rule breach':'',mission:S.missions.find(m=>m.start<=d.date&&m.end>d.date)?.name||''}))};
 EN=true; THEME='dark'; $('login').classList.add('hidden');$('app').classList.remove('hidden');
 document.querySelector('.conn').style.display='none'; document.querySelector('header').insertAdjacentHTML('beforeend','<button class="btn sm" id="backPhone" onclick="leaveJourney()">Connect phone</button>');
 window.snapshotMode=true;tab='graph';renderTabs();render();
}

function leaveJourney(){
 stopGraph();window.snapshotMode=false;
 ({tab,EN,THEME,S,C}=window.beforeJourney);
 G.sel=null;G.root=null;G.depth=0;G.q='';G.hover=null;
 $('backPhone').remove();document.querySelector('.conn').style.display='';
 applyTheme();showLogin();
}

// Device-scoped notes are independent of the phone's sync queue.
function taskKey(){return 'sobran.pages.1.'+(window.snapshotMode?'snapshot':PHONE||'local')}
function taskPages(){return JSON.parse(localStorage.getItem(taskKey())||'{}')}
function taskIndex(){
  const titles=new Map(), children=new Map(), pages=taskPages()
  for(const h of S.habits){
    const id='h:'+h.id
    titles.set(id,h.name)
    for(const t of h.subtasks||[]){
      const sub='s:'+t.id
      titles.set(sub,t.name);children.set(sub,id)
    }
  }
  for(const m of S.missions)for(const o of m.objectives||[])titles.set('o:'+m.id+':'+o.id,o.text)
  const native=new Map()
  for(const m of S.missions){titles.set('m:'+m.id,m.name);native.set('m:'+m.id,m.notes)}
  for(const d of S.days){titles.set('d:'+d.date,d.date);native.set('d:'+d.date,d.note)}
  for(const p of S.places){titles.set('p:'+p.id,p.name||p.code||p.id);native.set('p:'+p.id,p.notes)}
  for(const r of S.records)if(!r.archived){titles.set('r:'+r.id,title(r));native.set('r:'+r.id,r.notes)}
  for(const [id,p] of Object.entries(pages))if(p.name&&!titles.has(id))titles.set(id,p.name)
  const names=new Map()
  for(const [id,title] of titles){
    const key=title.trim().toLowerCase()
    names.set(key,names.has(key)?null:id)
  }
  const refs=new Map()
  for(const id of new Set([...Object.keys(pages),...native.keys()])){
    const p=pages[id]||{}
    const links=new Set((p.links||[]).filter(x=>titles.has(x)))
    for(const m of ((native.get(id)||'')+' '+(p.body||'')).matchAll(/\[\[([^\]]+)\]\]/g)){
      const dest=names.get(m[1].trim().toLowerCase())
      if(dest)links.add(dest)
    }
    links.delete(id)
    refs.set(id,links)
    if(p.parent)children.set(id,p.parent)
  }
  const attach=(id,dest)=>{
    if(!titles.has(id)||!titles.has(dest)||id===dest)return
    if(!refs.has(id))refs.set(id,new Set())
    refs.get(id).add(dest)
  }
  for(const r of S.records){
    if(r.placeId)attach('r:'+r.id,'p:'+r.placeId)
    for(const k of r.links||[])attach('r:'+r.id,'r:'+k)
  }
  for(const p of S.places)if(p.parentId)attach('p:'+p.id,'p:'+p.parentId)
  for(const m of S.missions)for(const o of m.objectives||[])attach('o:'+m.id+':'+o.id,'m:'+m.id)
  for(const d of S.days){
    const m=S.missions.find(m=>m.start<=d.date&&d.date<m.end)
    if(m)attach('d:'+d.date,'m:'+m.id)
  }
  return {titles,children,pages,refs,names}
}
function taskGraph(add,link,texts){
  const {titles,children,pages,refs}=taskIndex()
  const days=new Map(S.days.map(d=>['d:'+d.date,d]))
  for(const [id,title] of titles){
    if(id.startsWith('d:'))add(id,'day',title,{kind:'day',d:days.get(id)||{date:title}})
    else add(id,id.startsWith('n:')?'note':id.startsWith('h:')?'habit':'objective',title,{kind:id.startsWith('n:')?'note':'task'})
    if(children.has(id))link(children.get(id),id)
    for(const dest of refs.get(id)||[])link(id,dest)
    if(pages[id]?.body)texts.push([id,pages[id].body.replace(/\[\[[^\]]+\]\]/g,'')])
  }
}
function resetGraph(){
  for(const [k] of GTYPES)G.show[k]=true
  Object.assign(G,{q:'',depth:0,sel:null,root:null,hover:null,lonely:false,fitted:false,alpha:.4,zoom:1,px:0,py:0})
  saveG();render();gFit();wakeGraph()
}
function taskPage(id,trail=[]){
  const key=taskKey(),{titles,children,pages,refs,names}=taskIndex()
  const t=(en,ru)=>EN?en:ru
  if(!titles.has(id))return
  const p=pages[id]||{name:titles.get(id)}
  const goTo=x=>['n','m','d','p','r'].includes(x[0])?openNote(x):taskPage(x,[...trail,id].slice(-30))
  const save=()=>{
    try{
      const data=JSON.parse(localStorage.getItem(key)||'{}')
      data[id]=p
      return storePages(data)
    }catch{alert(t('Unable to save. Check free space.','Ошибка сохранения. Проверьте место.'));return false}
  }
  openModal('task')
  const box=$('modalBox')
  box.innerHTML=`<div class="bar"><button class="btn ghost sm" id="taskBack">←</button>
    ${noteButton(id)}<small class="muted">${t('TASK PAGE · SAVED ON THIS PC','ЗАДАЧА · НА ЭТОМ ПК')}</small>
    <button class="btn ghost sm" id="taskMap">${t('Graph','Граф')}</button><button class="btn sm" onclick="closeModal()">✓</button></div>
    <h2 style="overflow-wrap:anywhere">${esc(titles.get(id))}</h2><div id="taskParent"></div>
    <textarea id="taskBody" rows="4" style="width:100%" placeholder="${t('Description, [[task name]], #tag','Описание, [[задача]], #тег')}"></textarea>
    <h4 id="taskCount"></h4><div id="taskChildren"></div>
    <form class="bar" id="taskForm"><input required maxlength="160" id="taskNew" placeholder="${t('New subtask','Новая подзадача')}"><button class="btn sm">＋</button></form>
    <h4>${t('Links','Ссылки')}</h4><div class="bar"><select id="taskTarget" style="max-width:70%"></select><button class="btn sm" id="taskLink">${t('Link','Связать')}</button></div>
    <div id="taskOut"></div><h4>${t('Backlinks','Обратные ссылки')}</h4><div id="taskIn"></div>`
  $('taskBody').value=p.body||''
  const refresh=()=>taskPage(id,trail)
  $('taskBody').oninput=ev=>{
    p.body=ev.target.value
    if(save())showLinks()
  }
  $('taskBack').disabled=!trail.length
  $('taskBack').onclick=()=>taskPage(trail.at(-1),trail.slice(0,-1))
  $('taskMap').onclick=()=>{
    closeModal();go('graph');resetGraph();gPick(id);scopeGraph(1)
  }
  function button(parent,title,action){
    const b=document.createElement('button')
    b.className='btn ghost sm';b.textContent=title;b.onclick=action;b.style.margin='3px'
    parent.append(b)
  }
  function jump(parent,x){button(parent,titles.get(x),()=>goTo(x))}
  if(titles.has(children.get(id)))jump($('taskParent'),children.get(id))
  const kids=[...children].filter(([,parent])=>parent===id).map(([x])=>x)
  $('taskCount').textContent=t('Checklist','Подзадачи')+' · '+kids.filter(x=>pages[x]?.done).length+'/'+kids.length
  for(const x of kids){
    const row=document.createElement('div'),c=document.createElement('input')
    c.type='checkbox';c.checked=!!pages[x]?.done
    c.onchange=()=>{
      const data=taskPages()
      data[x]={...data[x],done:c.checked}
      storePages(data);refresh()
    }
    row.append(c);jump(row,x);$('taskChildren').append(row)
  }
  $('taskForm').onsubmit=ev=>{
    ev.preventDefault()
    const name=$('taskNew').value.trim()
    if(!name)return
    const data=taskPages()
    data['u:'+uid()]={name,parent:id}
    storePages(data);refresh()
  }
  for(const [x,title] of titles)if(x!==id)$('taskTarget').add(new Option(title+(names.get(title.trim().toLowerCase())?'':' · '+x.slice(-6)),x))
  $('taskLink').onclick=()=>{
    const dest=$('taskTarget').value
    if(dest){p.links=[...new Set([...(p.links||[]),dest])];if(save())refresh()}
  }
  function showLinks(){
    const out=$('taskOut')
    out.replaceChildren()
    const index=taskIndex()
    for(const x of index.refs.get(id)||[]){
      jump(out,x)
      if(p.links?.includes(x))button(out,'×',()=>{p.links=p.links.filter(k=>k!==x);if(save())refresh()})
    }
    for(const m of (p.body||'').matchAll(/\[\[([^\]]+)\]\]/g)){
      const title=m[1].trim(),k=title.toLowerCase()
      if(title&&!names.has(k))button(out,'＋ '+title,()=>{
        const data=taskPages()
        data['u:'+uid()]={name:title}
        storePages(data);refresh()
      })
    }
  }
  showLinks()
  for(const [x,links] of refs)if(links.has(id)&&titles.has(x))jump($('taskIn'),x)
}

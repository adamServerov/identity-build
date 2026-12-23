// Notebook annotations live alongside the original desktop task pages.
const word=(en,ru)=>EN?en:ru
const book={page:null,trail:[],query:'',mode:'write',folder:'',index:null}
function caption(id){
 return ({n:word('Note','Заметка'),d:word('Day','День'),m:word('Mission','Миссия'),p:word('Place','Место'),r:word('Archive','Архив'),o:word('Objective','Цель')})[id[0]]||word('Task','Задача')
}
function nativeText(id){
 const k=id.slice(2)
 if(id.startsWith('d:'))return dayOf(k).note
 if(id.startsWith('m:'))return S.missions.find(x=>x.id===k)?.notes
 if(id.startsWith('r:'))return S.records.find(x=>x.id===k)?.notes
 if(id.startsWith('p:'))return S.places.find(x=>x.id===k)?.notes
}
function noteButton(id,label){
 return `<button class="btn ghost sm" data-id="${esc(id)}" onclick="openNote(this.dataset.id)">↗ ${esc(label||word('Notes','Заметки'))}</button>`
}
function headerBook(editing){
 return `<div class="kbhead"><div class="kswitch"><button class="${editing?'':'active'}" onclick="showMap()">${word('Graph','Граф')}</button><button class="${editing?'active':''}" onclick="openNote()">${word('Notebook','Блокнот')}</button></div>
 <button class="btn" onclick="newNote()">＋ ${word('New note','Заметка')}</button>
 ${editing?`<button class="btn ghost" onclick="backupPages()">${word('Backup','Копия')}</button><button class="btn ghost" onclick="this.nextElementSibling.click()">${word('Import','Импорт')}</button><input hidden type=file accept=".md,.json" onchange="importPages(this.files[0])">`:''} </div>`
}
function openNote(id){
 if(modalKind)closeModal()
 if(book.key!==taskKey()){Object.assign(book,{key:taskKey(),page:null,trail:[],folder:'',query:''})}
 if(id&&book.page&&id!==book.page)book.trail=[...book.trail,book.page].slice(-40)
 book.page=id||book.page
 book.mode='write';go('notes')
}
function showMap(id){
 if(id){
  for(const [k] of GTYPES)G.show[k]=true
  Object.assign(G,{root:id,sel:id,depth:1,lonely:false,q:'',fitted:false})
 }
 go('graph')
}
function sourcePage(id){
 if(['h','o','s','u'].includes(id[0]))return taskPage(id)
 const k=id.slice(2)
 if(id[0]==='d'){filt.month=k.slice(0,7);filt.mission='';go('journal');document.querySelector('[data-k="f'+CSS.escape(k)+'"]')?.closest('tr')?.scrollIntoView({block:'center'})}
 if(id[0]==='r'){sel.rec=k;Object.assign(filt,{q:'',cat:'',kind:''});go('archive')}
 if(id[0]==='p'){sel.place=k;go('places')}
 if(id[0]==='m'){sel.mission=k;if(window.snapshotMode){filt.mission=k;filt.month='';go('journal')}else go('missions')}
}
function storePages(data){
 const key=taskKey(),old=localStorage.getItem(key)
 try{
  if(old&&old!=='{}'&&Date.now()-Number(localStorage.getItem(key+'.at')||0)>300000){
   localStorage.setItem(key+'.last',old);localStorage.setItem(key+'.at',Date.now())
  }
  localStorage.setItem(key,JSON.stringify(data));return true
 }catch(e){alert(word('Storage full. Export before leaving.','Недостаточно места. Экспортируйте перед выходом.'));return false}
}
function saveText(name,body){
 const a=document.createElement('a');a.download=name;a.href=URL.createObjectURL(new Blob([body],{type:'text/plain;charset=utf-8'}));a.click();setTimeout(()=>URL.revokeObjectURL(a.href),5000)
}
function backupPages(){saveText('Sobran-notes.json',JSON.stringify({format:'sobran-1',pages:taskPages()},null,2))}
function restorePages(){
 const last=localStorage.getItem(taskKey()+'.last')
 if(last&&ask(word('Replace notes with the last snapshot?','Заменить заметки последней копией?'))){backupPages();if(storePages(JSON.parse(last)))openNote()}
}
async function importPages(file){
 if(!file)return
 try{
 if(file.size>4500000)throw Error()
 const text=await file.text()
 if(/\.md$/i.test(file.name))return newNote(file.name.slice(0,-3),text)
 const obj=JSON.parse(text)
 const valid=x=>typeof x==='string'&&/^[nsuohmrpd]:[\w:.-]+$/.test(x)
 if(obj.format!=='sobran-1'||!obj.pages||Array.isArray(obj.pages)||typeof obj.pages!=='object')throw Error()
 for(const [id,p] of Object.entries(obj.pages)){
  if(!valid(id)||!p||typeof p!=='object'||['name','folder','body'].some(k=>k in p&&typeof p[k]!=='string')||
  (p.parent&&!valid(p.parent))||(p.links&&(!Array.isArray(p.links)||!p.links.every(valid))))throw Error()
 }
 if(ask(word('Merge backup? Matching pages will be replaced.','Объединить копию с заменой совпадающих страниц?'))){
  backupPages();if(storePages({...taskPages(),...obj.pages}))openNote()
 }
 }catch{alert(word('Invalid or oversized backup','Ошибка формата или размера файла'))}
}
function newNote(name='',body=''){
 const index=taskIndex(),base=name.trim()||word('Untitled','Без названия')
 let fresh=base,i=1
 while(index.names.has(fresh.toLowerCase()))fresh=base+' '+(++i)
 const id='n:'+uid()
 index.pages[id]={name:fresh,folder:book.folder,body,updated:Date.now()}
 if(storePages(index.pages)){book.query='';openNote(id);$('ntitle')?.select()}
}
function changeTitle(){
 const id=book.page,pages=taskPages(),p=pages[id],s=$('ntitle').value.trim(),old=p.name
 if(!s||/[\[\]\n]/.test(s)||[...taskIndex().titles].some(([k,v])=>k!==id&&v.toLowerCase()===s.toLowerCase())){
 $('ntitle').value=old;toast(word('Choose a unique title','Выберите другое название'));return}
 if(s===old)return
 p.name=s
 for(const x of Object.values(pages))if(x.body)x.body=x.body.replace(/\[\[([^\]]+)\]\]/g,(raw,k)=>k.trim().toLowerCase()===old.toLowerCase()?'[['+s+']]':raw)
 if(storePages(pages)){book.index=taskIndex();noteList();noteLinks()}
}
function removeNote(){
 if(!book.page.startsWith('n:')||!ask(word('Delete this note?','Удалить заметку?')))return
 const data=taskPages();delete data[book.page]
 for(const p of Object.values(data))if(p.links)p.links=p.links.filter(x=>x!==book.page)
 if(storePages(data)){book.page=null;book.trail=[];openNote()}
}
function notebook(){
 const index=book.index=taskIndex(),{pages,titles}=index
 if(!titles.has(book.page))book.page=Object.keys(pages).find(x=>x.startsWith('n:'))||null
 const id=book.page,p=pages[id]||{},own=id?.startsWith('n:'),label=titles.get(id)
 return headerBook(true)+`<div class="notebook"><aside><input id="nsearch" placeholder="${word('Search titles and text','Поиск по тексту')}" value="${esc(book.query)}" oninput="book.query=this.value;noteList()">
 <div id="nlist"></div></aside>
 <article>${id?`<div class="kbtools"><button onclick="const x=book.trail.pop();book.page=null;openNote(x)" ${book.trail.length?'':'disabled'}>←</button><small>${caption(id)}</small>
 <button onclick="showMap(book.page)">◎ ${word('Local graph','Локальный граф')}</button>
 ${own?`<button onclick="removeNote()">${word('Delete','Удалить')}</button>`:`<button onclick="sourcePage(book.page)">${word('Open source','Открыть')}</button>`}
 <button onclick="saveText(taskIndex().titles.get(book.page)+'.md',$('nbody').value)">↓ .md</button></div>
 ${own?`<input id="ntitle" maxlength="160" value="${esc(label)}" onchange="changeTitle()">
 <input id="nfolder" placeholder="${word('Folder / Project','Папка / Проект')}" value="${esc(p.folder)}" onchange="saveNoteBody();book.folder='';noteList()">`:`<h2>${esc(label)}</h2>${nativeText(id)?'<blockquote>'+esc(nativeText(id))+'</blockquote>':''}`}
 <div class="kbtools"><button onclick="wrapNote('**')"><b>B</b></button><button onclick="wrapNote('## ','')">H₂</button><button onclick="wrapNote('- [ ] ','')">☑</button>
 <button id="makeLink" onclick="wrapNote('[[' ,']]')">[[ ${word('Link','Связь')} ]]</button><button onclick="toggleRead()">${word('Edit / Read','Правка / Чтение')}</button></div>
 <div id="suggest" hidden></div><textarea id="nbody" data-k="note" placeholder="${word('Write here. Type [[ to link a page or # to tag it.','Пишите здесь. Введите [[ для связи или # для метки.')}">${esc(p.body||'')}</textarea>
 <div id="nread" hidden></div><small id="nstate">${word('Autosaved on this PC','Автосохранение на ПК')}</small>`:
 `<h2>${word('Your notebook','Ваш блокнот')}</h2><p>${word('Pick a task or record to annotate it, or start a new page.','Выберите задачу или запись слева либо создайте страницу.')}</p><button class="btn" onclick="newNote()">＋ ${word('Create page','Создать страницу')}</button>`}</article>
 <aside><div id="nlinks"></div>${localStorage.getItem(taskKey()+'.last')?`<button class="btn ghost sm" onclick="restorePages()">${word('Restore snapshot','Восстановить копию')}</button>`:''}</aside></div>`
}

function noteList(){
 const {titles,pages}=book.index,q=book.query.trim().toLowerCase()
 const folders=new Set()
 for(const p of Object.values(pages))if(p.folder){
  const parts=p.folder.split('/')
  parts.forEach((v,i)=>folders.add(parts.slice(0,i+1).join('/')))
 }
 const all=[...titles].filter(([id,t])=>(!book.folder||pages[id]?.folder===book.folder||pages[id]?.folder?.startsWith(book.folder+'/'))&&(!q||[t,pages[id]?.body,nativeText(id)].join(' ').toLowerCase().includes(q)))
 all.sort(([a],[b])=>Number(b.startsWith('n:'))-Number(a.startsWith('n:'))||(pages[b]?.updated||0)-(pages[a]?.updated||0))
 $('nlist').innerHTML=`<h4>${word('Folders','Папки')}</h4>`+['',...Array.from(folders).sort()].map(s=>`<button class="linebtn ${book.folder===s?'chosen':''}" data-folder="${esc(s)}" onclick="book.folder=this.dataset.folder;noteList()">▱　${esc(s||word('All pages','Все страницы'))}</button>`).join('')+
 `<h4>${word('Pages','Страницы')} · ${all.length}</h4>`+all.slice(0,200).map(([id,t])=>`<button class="linebtn ${id===book.page?'chosen':''}" data-id="${esc(id)}" onclick="openNote(this.dataset.id)"><small>${caption(id)}</small>${esc(t)}</button>`).join('')+(all.length>200?word('Search to narrow results','Уточните поиск'):'')
}
function noteLinks(){
 if(!$('nbody'))return
 const {titles,refs,names,pages,children}=book.index,id=book.page
 const out=[...(refs.get(id)||[])],back=[...refs].filter(([k,v])=>v.has(id)&&titles.has(k)).map(([k])=>k)
 const missing=new Set()
 for(const m of $('nbody').value.matchAll(/\[\[([^\]]+)\]\]/g))if(!names.has(m[1].trim().toLowerCase()))missing.add(m[1].trim())
 const list=(name,ids)=>`<h4>${name} · ${ids.length}</h4>`+ids.map(x=>noteButton(x,titles.get(x))).join(' ')
 const related=[children.get(id),...[...children].filter(([,v])=>v===id).map(([k])=>k)].filter(x=>titles.has(x))
 $('nlinks').innerHTML=list(word('Links','Связи'),out)+[...missing].filter(Boolean).map(s=>`<button class="linebtn" data-title="${esc(s)}" onclick="newNote(this.dataset.title)">＋ ${esc(s)}</button>`).join('')+list(word('Backlinks','Обратные ссылки'),back)+(related.length?list(word('Checklist','Подзадачи'),related):'')+
 `<h4>${word('Insert link','Вставить ссылку')}</h4><input id="nfind" placeholder="${word('Find a page…','Найти страницу…')}" oninput="suggestNotes(this.value,false)"><div id="nfound"></div>`
}
function saveNoteBody(){
 const id=book.page,pages=taskPages(),data=pages[id]||{}
 data.body=$('nbody').value;data.updated=Date.now()
 if($('nfolder'))data.folder=$('nfolder').value.split('/').map(x=>x.trim()).filter(Boolean).join('/')
 pages[id]=data
 const ok=storePages(pages)
 $('nstate').textContent=ok?word('Saved on this PC','Сохранено на ПК'):word('Save failed','Не сохранено')
 if(ok){book.index=taskIndex();noteLinks()}
}
function suggestNotes(q,inline=true){
 const box=$(inline?'suggest':'nfound')
 const hits=[...book.index.titles].filter(([id,t])=>id!==book.page&&t.toLowerCase().includes(q.toLowerCase())).slice(0,7)
 box.hidden=!hits.length
 box.innerHTML=hits.map(([id,t])=>`<button class="linebtn" data-id="${esc(id)}" onmousedown="event.preventDefault()" onclick="insertNote(this.dataset.id,${inline})">${esc(t)} · ${caption(id)}</button>`).join('')
}
function insertNote(id,inline){
 const input=$('nbody'),{titles,names}=book.index,t=titles.get(id)
 if(input.hidden)toggleRead()
 if(names.get(t.trim().toLowerCase())!==id){
  const pages=taskPages(),p=pages[book.page]||={}
  p.links=[...new Set([...(p.links||[]),id])];storePages(pages)
  if(inline)input.setRangeText('',input.value.lastIndexOf('[[',input.selectionStart),input.selectionEnd)
 }else{
  const a=inline?input.value.lastIndexOf('[[',input.selectionStart):input.selectionStart
  const b=input.selectionEnd+(inline&&input.value.slice(input.selectionEnd).startsWith(']]')?2:0)
  input.setRangeText('[['+t+']]',a,b,'end')
 }
 $('suggest').hidden=true;saveNoteBody();input.focus()
}
function wrapNote(left,right=left){
 const input=$('nbody');if(input.hidden)toggleRead();const a=input.selectionStart,b=input.selectionEnd
 input.setRangeText(left+input.value.slice(a,b)+right,a,b,'end')
 if(a===b)input.setSelectionRange(a+left.length,a+left.length)
 input.focus();input.dispatchEvent(new Event('input'))
}
function toggleRead(){
 const ed=$('nbody'),view=$('nread')
 ed.hidden=!ed.hidden;view.hidden=!ed.hidden;$('suggest').hidden=true
 if(!ed.hidden)return ed.focus()
 view.innerHTML=ed.value.split('\n').map((line,i)=>{
  const heading=line.match(/^(#{1,4}) /),task=line.match(/^- \[([ xX])\] /)
  let t=esc(line.slice((heading||task)?.[0].length||0)).replace(/\*\*(.+?)\*\*/g,'<b>$1</b>')
  t=t.replace(/\[\[([^\]]+)\]\]/g,(_,name)=>`<button class="wikilink" data-name="${name}" onclick="followName(this.dataset.name)">${name}</button>`)
  if(heading)return '<h3>'+t+'</h3>'
  if(task)return `<label><input type="checkbox" ${task[1]!==' '?'checked':''} onchange="toggleLine(${i},this.checked)"> ${t}</label>`
  return t
 }).join('<br>')
}
function toggleLine(i,checked){
 const ed=$('nbody'),lines=ed.value.split('\n')
 lines[i]=lines[i].replace(/^- \[.\]/,checked?'- [x]':'- [ ]')
 ed.value=lines.join('\n');saveNoteBody()
}
function followName(name){
 const key=name.trim().toLowerCase(),id=book.index.names.get(key)
 if(id)openNote(id)
 else if(!book.index.names.has(key))newNote(name.trim())
 else {$('nfind').value=name;suggestNotes(name,false)}
}
function initNotes(){
 noteList();noteLinks()
 const input=$('nbody');if(!input)return
 input.oninput=()=>{
  saveNoteBody()
  const m=input.value.slice(0,input.selectionStart).match(/\[\[([^\]\n[]*)$/)
  if(m)suggestNotes(m[1]);else $('suggest').hidden=true
 }
 input.onkeydown=e=>{
  if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='l'){e.preventDefault();wrapNote('[[',']]')}
  if(!$('suggest').hidden&&e.key==='Enter'){e.preventDefault();$('suggest').firstChild.click()}
  if(e.key==='Escape')$('suggest').hidden=true
 }
}

// Deterministic groups keep the overview stable when the phone reconnects.
function clusterView(W,H){
 const signature=JSON.stringify([W,H,G.gap,G.nodes.map(n=>n.id),G.edges])
 if(signature===G.clusterKey&&G.staticMap)return
 G.clusterKey=signature
 const groups=new Map(),placed=new Set()
 const put=(n,x,y)=>{
  placed.add(n.id)
  if(!G.pins.has(n.id))G.pos[n.id]={x,y,vx:0,vy:0}
 }
 for(const n of G.nodes)if(n.type==='mission')groups.set(n.id,[n])
 for(const n of G.nodes)if(n.type!=='mission'){
  const group=G.nbr[n.id]?.find(k=>groups.has(k)&&k.startsWith('m:'))||(['habit','day'].includes(n.type)?'activities':['place','payment','item'].includes(n.type)?'archive':'notes')
  if(!groups.has(group))groups.set(group,[])
  groups.get(group).push(n)
 }
 const cols=Math.ceil(Math.sqrt(groups.size*Math.min(2.2,W/H))),rows=Math.ceil(groups.size/cols)
 let i=0
 for(const [key,ns] of groups){
  const count=Math.min(cols,groups.size-Math.floor(i/cols)*cols)
  const x=(i%cols-(count-1)/2)*300,y=(Math.floor(i/cols)-(rows-1)/2)*248
  const mission=key.startsWith('m:')
  if(mission)put(ns.shift(),x,y)
  ns.forEach((n,j)=>{
   const a=j*2*Math.PI/ns.length-Math.PI/2,r=ns.length===1&&!mission?0:Math.min(116,(G.gap*.62+ns.length*3))
   put(n,x+1.23*r*Math.cos(a),y+r*Math.sin(a))
  })
  i++
 }
 G.fitted=false
}

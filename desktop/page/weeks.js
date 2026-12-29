let weekChoice=-1,forecastSpan=4,weekRows=[],weekCSV=[]
const wh=m=>(m/60).toFixed(1),percentW=p=>p==null?'—':(100*p).toFixed(1)+'%'
function computeWeeks(){
 const log=new Map(S.days.filter(d=>d.date<=C.today).map(d=>[d.date,d]))
 const dates=[...log.keys()].sort(),end=dates.at(-1)
 if(!end)return []
 const missions=new Set(S.missions.map(m=>m.start))
 const history=Object.keys(S.tracker.priorPlans||{}).sort(),calc=new Map(C.days.map(d=>[d.date,d]))
 const rows=[]
 let k=[dates[0],...missions].sort()[0],sum=0,target=0
 while(k<=end){
  if(log.get(k)?.type==='NEUTRAL'&&!missions.has(k)){k=addDays(k,1);continue}
  const start=k,days=[]
  let actual=0,plan=0,biz=0,bad=0,active=0
  do{
   const d=log.get(k)||{},cd=calc.get(k)||{},colour=cd.colour||d.importedColour||'OPEN'
   days.push({k,colour})
   if(d.type!=='NEUTRAL'){
    active++;actual+=d.focusMin||0;biz+=Math.min(d.businessMin||0,d.focusMin||0)
    if(d.type!=='LIGHT')plan+=Math.min(1440,Math.max(0,S.tracker.priorPlans?.[history.find(x=>x>k)]??S.tracker.focusPlanMin??120))
    bad+=cd.breaches??(Number(!!d.breach)+Number(S.tracker.phoneLimit>0&&d.phoneMin>S.tracker.phoneLimit))
   }
   k=addDays(k,1)
  }while(k<=end&&days.length<7&&!missions.has(k))
  if(!active)continue
  sum+=actual;target+=plan
  const mission=S.missions.slice().reverse().find(x=>x.start<=start&&start<x.end)
  const count=s=>days.filter(x=>x.colour.startsWith(s)).length
  rows.push({start,days,active,actual,plan,biz,bad,sum,target,ratio:plan?actual/plan:null,name:mission?.name||'',complete:days.length===7||k<=end,g:count('GREEN'),b:count('BLUE'),r:count('RED')})
 }
 return rows
}
function weekView(){
 const rows=weekRows=computeWeeks(),last=rows.at(-1)
 if(!last)return ''
 const t=word,rate=last.target?last.sum/last.target:null,n=rows.length,i=weekChoice<0||weekChoice>=n?n-1:weekChoice,w=rows[i],closed=rows.filter(x=>x.complete)
 const rank=closed.filter(x=>x.ratio!=null).slice().sort((a,b)=>a.ratio-b.ratio)
 const plans=[98,75,50],near=plans.slice().sort((a,b)=>Math.abs(a-rate*100)-Math.abs(b-rate*100))[0]
 const fields=['#',t('Week','Начало'),t('Mission','Миссия'),t('Actual','Факт'),t('Plan','План'),'%', 'Σ h','Σ 98%','Σ 75%','Σ 50%',t('Σ floor','Σ порог'),'10h','🟢','🔵','🔴',t('Breaches','Нарушения'),t('Code','Код'),t('Business','Бизнес')]
 const data=rows.map((r,j)=>[j+1,r.start,r.name,wh(r.actual),wh(r.plan),percentW(r.ratio),wh(r.sum),...plans.map(p=>wh(r.target*p/100)),(j+1)*10,r.actual>=600?'✓':r.complete?'×':'…',r.g,r.b,r.r,r.bad,wh(r.actual-r.biz),wh(r.biz)])
 weekCSV=[fields,...data.map(row=>row.map(x=>typeof x==='string'&&/^[=+@-]/.test(x)?"'"+x:x))]
 const metric=(title,val,sub)=>`<div><small>${title}</small><strong>${val}</strong><small>${sub}</small></div>`
 const f=forecastSpan,delta=7*Math.min(1440,Math.max(0,S.tracker.focusPlanMin??120)),future=last.sum+f*delta*rate
 const cap=Math.max(1,future,last.target+delta*f,(n+f)*600)
 const colors=['#16b49b','#9981ee','#548dec','#eca642','#dc657d']
 const values=[[0,0,0,0,0],...rows.map((r,j)=>[r.sum,...plans.map(p=>p*r.target/100),(j+1)*600])]
 for(let j=1;j<=f;j++)values.push([last.sum+rate*delta*j,...plans.map(p=>p*(last.target+j*delta)/100),(n+j)*600])
 const X=j=>40+j*740/(n+f),Y=v=>190-v*172/cap
 const line=(a,b,p)=>`<polyline fill="none" stroke="${colors[p]}" stroke-width="${p?1.8:3.6}" ${a?'stroke-dasharray="6 6" opacity=".65"':''} points="${values.slice(a,b).map((v,j)=>X(j+a)+','+Y(v[p])).join(' ')}"/>`
 return `<section class="weekbox"><div class="kbhead"><h2>${t('Work rhythm','Рабочий ритм')}</h2><button class="btn ghost" onclick="download('Sobran-weeks.csv',weekCSV)">↓ CSV</button></div>
 <div class="numbers">
 ${metric(t('Logged','Факт'),Math.floor(last.sum/60)+'h '+last.sum%60+'m',t('Through ','По ')+last.days.at(-1).k)}
 ${metric(t('Adherence','Выполнение'),percentW(rate),wh(last.target)+'h · '+t('planned','план'))}
 ${metric(t('Weeks ≥ 10h','Недель ≥ 10 ч'),closed.filter(r=>r.actual>=600).length+' / '+closed.length,'Ø '+wh(last.sum/rows.reduce((a,r)=>a+r.active,0))+'h / '+t('day','день'))}
 ${metric(t('Nearest plan','Ближайший план'),rate==null?'—':near+'%',t('Streak / best','Серия / рекорд')+' '+(C.streak??'—')+' / '+(C.best??'—'))}
 </div>
 <div class="charts"><div><div class="kbhead"><b>${t('Cumulative hours','Накопленные часы')}</b>${[0,4,12].map(j=>`<button class="btn sm ${j===f?'':'ghost'}" onclick="forecastSpan=${j};render()">${j?'+'+j:t('Now','Сейчас')}</button>`).join('')}</div>
 <svg viewBox="0 0 810 218" style="width:100%">${[0,.25,.5,.75,1].map(p=>`<path stroke="var(--line)" d="M40 ${Y(p*cap)}H790"/><text x="0" y="${Y(p*cap)+4}" fill="currentColor" font-size="12">${Math.round(p*cap/60)}</text>`).join('')}
 ${[4,3,2,1,0].map(p=>line(0,n+1,p)+line(n,n+f+1,p)).join('')}
 ${rows.map((r,j)=>`<circle cx="${X(j+1)}" cy="${Y(r.sum)}" r="${j===i?6:3}" fill="${colors[0]}" onclick="weekChoice=${j};render()"><title>${r.start} · ${wh(r.sum)}h</title></circle>`).join('')}
 <text x="40" y="214" fill="currentColor" font-size="12">${rows[0].start}</text><text x="780" y="214" text-anchor="end" fill="currentColor" font-size="12">${f?'+'+f+t(' weeks',' нед.')+' ≈ '+wh(future)+'h':last.days.at(-1).k}</text></svg>
 ${[t('Actual','Факт'),'98%','75%','50%',t('10h floor','Порог 10ч')].map((s,j)=>`<span style="margin-right:15px"><b style="color:${colors[j]}">●</b> ${s}</span>`).join('')}
 </div><aside><select style="width:100%" onchange="weekChoice=+this.value;render()">${rows.map((r,j)=>`<option value="${j}" ${i===j?'selected':''}>${r.start}　${esc(r.name)}</option>`).join('')}</select>
 <h2>${wh(w.actual)} / ${wh(w.plan)}h　${percentW(w.ratio)}</h2>
 <div class="splitbar"><i style="width:${100*w.biz/(w.actual||1)}%"></i></div>
 <p>${t('Code','Код')} ${wh(w.actual-w.biz)}h　·　${t('Business','Бизнес')} ${wh(w.biz)}h</p>
 <p>${i?t('vs previous','К прошлой неделе')+'　'+(w.actual>=rows[i-1].actual?'+':'')+wh(w.actual-rows[i-1].actual)+'h':''}</p>
 ${rank.length?t('Best / lowest adherence','Лучший / низший результат')+'　#'+(rows.indexOf(rank.at(-1))+1)+' / #'+(rows.indexOf(rank[0])+1):''}</aside></div>
 <div class="heat">${rows.slice(-53).map(r=>`<div>${r.days.map(d=>`<button title="${d.k} · ${d.colour}" onclick="sourcePage('d:${d.k}')" style="background:${COL[d.colour]||'var(--line)'}"></button>`).join('')}</div>`).join('')}</div>
 <small>${t('Up to 53 weeks · Click a day to open the journal. Business is part of total focus. Dashed lines assume no breaks.','До 53 недель · Нажмите на день для перехода. Бизнес входит в общий фокус. Пунктир — прогноз без перерывов.')}</small>
 <details><summary>${t('Weekly log','Недельный отчёт')} · ${n}</summary><div style="overflow:auto"><table><thead><tr>${fields.map(x=>'<th>'+x+'</th>').join('')}</tr></thead><tbody>${data.map((r,j)=>`<tr onclick="weekChoice=${j};render()" style="cursor:pointer">${r.map(x=>'<td>'+esc(x)+'</td>').join('')}</tr>`).join('')}</tbody></table></div></details></section>`
}

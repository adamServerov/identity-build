// Live cards for Sobran entities. They read the phone's data and write back through the same sync queue as every other tab.
import { opState, scorecard, habitsOn, habitState, dayIndex, human, addDays } from './core.js';
const w = (en, ru) => EN ? en : ru;
export const ro = () => !!window.snapshotMode;
const p100 = x => x == null ? '—' : Math.round(x * 100) + '%';
const hm = m => Math.floor(m / 60) + w('h ', ' ч ') + String(m % 60).padStart(2, '0') + w('m', ' м');
export const TONE = { GREEN: 'green', GREEN_R: 'green', BLUE: 'blue', RED: 'red', NEUTRAL: 'grey', MISSING: 'orange', PROGRESS: 'violet', OPEN: 'open' };
export const dayWord = c => ({ GREEN: w('Green', 'Зелёный'), GREEN_R: w('Green (rule 1)', 'Зелёный (правило 1)'), BLUE: w('Blue', 'Синий'), RED: w('Red', 'Красный'), NEUTRAL: w('Neutral', 'Нейтральный'), MISSING: w('No entry', 'Нет записи'), PROGRESS: w('In progress', 'В процессе'), OPEN: w('Not started', 'Не начат') })[c] || c;
export const resultWord = k => ({ WON: w('Won', 'Победа'), LOST: w('Lost', 'Поражение'), RUNNING: w('Active', 'Идёт'), SOON: w('Upcoming', 'Скоро'), UNFINISHED: w('Unfinished', 'Не завершена'), NO_GOALS: w('No objectives', 'Нет целей') })[k] || k;
const RT = { WON: 'green', LOST: 'red', UNFINISHED: 'red', RUNNING: 'violet', SOON: 'grey', NO_GOALS: 'grey' };
const link = (id, t, c = '') => `<button class="bl ${c}" data-open="${esc(id)}">${esc(t)}</button>`;
const strip = days => `<div class="strip">${days.map(d => `<button class="sq ${TONE[d.colour]}" data-open="d:${d.date}" title="${human(d.date)} · ${esc(dayWord(d.colour))}" aria-label="${human(d.date)}, ${esc(dayWord(d.colour))}"></button>`).join('')}</div>`;

/** What it takes to win, in one sentence. */
export function forecast(s) {
  if (s.chance === null) return s.total ? '' : w('No objectives were set, so this operation has no result.', 'Цели не заданы, поэтому результата нет.');
  const d = (n) => EN ? `${n} more non-red ${n === 1 ? 'day' : 'days'}` : `ещё ${n} дн. без красного`, g = n => EN ? `${n} more ${n === 1 ? 'objective' : 'objectives'}` : `ещё целей: ${n}`;
  if (s.chance === 'lost') return w(`Winning is out of reach: ${s.needDays} non-red days are needed and ${s.open} are left. The days still count for the streak.`, `Победа уже недоступна: нужно ${s.needDays} дн. без красного, осталось ${s.open}. Дни всё равно идут в серию.`);
  if (s.chance === 'nogoals') return w('Set the objectives: without them the operation cannot be won.', 'Задайте цели: без них операцию нельзя выиграть.') + (s.needDays ? ' ' + w(`Days: ${d(s.needDays)} of ${s.open} left.`, `Дни: ${d(s.needDays)} из ${s.open} оставшихся.`) : '');
  if (s.chance === 'won') return w('Both win conditions are already met. Hold the line.', 'Оба условия победы уже выполнены. Держите темп.');
  const need = [s.needDays ? d(s.needDays) + w(` (${s.open} left)`, ` (осталось ${s.open})`) : '', s.needGoals ? g(s.needGoals) : ''].filter(Boolean).join(w(' and ', ' и '));
  return w('To win: ', 'До победы: ') + need + '.' + (s.chance === 'tight' ? ' ' + w('No red day can be spared.', 'Ни одного красного дня в запасе.') : '');
}

export function opCard(m, compact = false) {
  const s = opState(S, C, m), dis = ro() ? 'disabled' : '';
  const goals = (m.objectives || []).map(o => `<label class="goal ${o.done ? 'on' : ''}"><input type="checkbox" ${o.done ? 'checked' : ''} ${dis} data-goal="${esc(m.id)}|${esc(o.id)}"><span>${esc(o.text) || w('(empty)', '(пусто)')}</span>${compact ? '' : `<button class="bl ic" data-open="o:${esc(m.id)}:${esc(o.id)}" title="${w('Open page', 'Открыть страницу')}">↗</button>`}</label>`).join('');
  return `<section class="ent"><div class="erow"><span class="pl ${RT[s.key]}">${esc(resultWord(s.key))}</span><span class="mut">${human(m.start)} – ${human(addDays(m.end, -1))}</span>${m.motto ? `<i class="mut">«${esc(m.motto)}»</i>` : ''}${compact ? link('m:' + m.id, m.name, 'end') : ''}</div>
    <div class="nums"><div><b>${s.total ? p100(s.pct) : '—'}</b><small>${w('objectives', 'цели')} ${s.done}/${s.total}</small></div><div><b>${s.good}<em>/${s.len - s.neutral}</em></b><small>${w('days non-red', 'дней без красного')}</small></div><div><b>${hm(s.focus)}</b><small>${esc(S.tracker?.focusName || w('Focus', 'Фокус'))}</small></div>
      <div class="gbr"><span class="dotc green"></span>${s.green} <span class="dotc blue"></span>${s.blue} <span class="dotc red"></span>${s.red}${s.missing ? ` <span class="dotc orange" title="${w('No entry', 'Нет записи')}"></span>${s.missing}` : ''}${s.neutral ? ` <span class="dotc grey"></span>${s.neutral}` : ''}</div></div>
    ${strip(s.days)}${forecast(s) ? `<p class="fore">${esc(forecast(s))}</p>` : ''}
    ${goals ? `<div class="goals">${goals}</div>` : ''}${compact || ro() ? '' : `<form class="addgoal" data-addgoal="${esc(m.id)}"><input placeholder="${w('Add an objective and press Enter', 'Добавьте цель и нажмите Enter')}" maxlength="300"></form>`}
    ${compact ? '' : `<div class="erow">${s.chance === null ? `<button class="btn sm" data-act="review">${w('Write the review', 'Написать разбор')}</button>` : ''}${ro() ? '' : `<button class="btn ghost sm" data-act="source">${w('Dates and motto', 'Даты и девиз')}</button>`}</div>`}</section>`;
}
export function dayCard(d) {
  const ix = dayIndex(S, C), c = ix.colour(d.date), calc = ix.calc.get(d.date) || {}, m = S.missions.find(x => x.start <= d.date && d.date < x.end), dis = ro() ? 'disabled' : '';
  const hs = habitsOn(S, d.date).filter(h => !h.subtasks || habitState(h, d) !== null);
  const box = h => {
    const st = habitState(h, d);
    if (h.subtasks) return h.subtasks.filter(t => !t.date || t.date === d.date).map(t => `<label class="goal ${d.marks?.[t.id] === 'DONE' ? 'on' : ''}"><input type="checkbox" ${dis} ${d.marks?.[t.id] === 'DONE' ? 'checked' : ''} data-mark="${d.date}|${esc(t.id)}"><span>${esc(t.name)}</span></label>`).join('');
    if (h.type === 'ANCHOR') return `<div class="goal anchor"><span>${esc(h.name)}</span><select ${dis} data-mark="${d.date}|${esc(h.id)}"><option value="">—</option>${Object.entries({ DONE: w('Done', 'Сделано'), MISSED: w('Missed', 'Пропуск'), ...(h.allowRest ? { REST: w('Rest', 'Отдых') } : {}), SICK: w('Sick', 'Болезнь') }).map(([k, v]) => `<option value="${k}" ${st === k ? 'selected' : ''}>${v}</option>`).join('')}</select><button class="bl ic" data-open="h:${esc(h.id)}" title="${w('Open page', 'Открыть страницу')}">↗</button></div>`;
    return `<label class="goal ${st === 'DONE' ? 'on' : ''}"><input type="checkbox" ${dis} ${st === 'DONE' ? 'checked' : ''} data-mark="${d.date}|${esc(h.id)}"><span>${esc(h.name)}</span><button class="bl ic" data-open="h:${esc(h.id)}" title="${w('Open page', 'Открыть страницу')}">↗</button></label>`;
  };
  return `<section class="ent"><div class="erow"><span class="pl ${TONE[c]}">${esc(dayWord(c))}</span>${m ? link('m:' + m.id, m.name) : ''}${calc.why ? `<span class="mut">${esc(calc.why)}</span>` : ''}<span class="end">${link('d:' + addDays(d.date, -1), '‹')}${d.date < C.today ? link('d:' + addDays(d.date, 1), '›') : ''}</span></div>
    <div class="goals two">${hs.map(box).join('')}</div>
    <div class="erow"><label class="mut">${esc(S.tracker?.focusName || w('Focus', 'Фокус'))}, ${w('min', 'мин')} <input type="number" min="0" ${dis} value="${d.focusMin || 0}" data-day="${d.date}|focusMin"></label><input class="grow" ${dis} placeholder="${w('Short note on the phone', 'Короткая заметка на телефоне')}" value="${esc(d.note || '')}" data-day="${d.date}|note"></div></section>`;
}
const STATE = () => ({ holding: [w('Holding', 'Держится'), 'green'], slipping: [w('Slipping', 'Проседает'), 'orange'], absent: [w('Not happening', 'Не происходит'), 'red'] });
const TREND = () => ({ up: w('improving', 'растёт'), down: w('getting worse', 'падает'), same: w('steady', 'без изменений') });
const readOf = r => { const [t, c] = STATE()[r.state] || ['—', 'grey']; return `<span class="pl ${c}">${t}</span> <span class="mut">${r.trend ? TREND()[r.trend] : ''}</span>`; };
export function habitCard(h) {
  const s = scorecard(S, C), r = s?.rows.find(x => x.id === h.id), cost = s?.cost.find(x => x.id === h.id), days = [...S.days].filter(d => d.date <= C.today).sort((a, b) => a.date < b.date ? -1 : 1).slice(-63);
  return `<section class="ent"><div class="erow"><span class="pl ${h.type === 'ANCHOR' ? 'lime' : 'violet'}">${h.type === 'ANCHOR' ? w('Anchor', 'Якорь') : w('Core task', 'Задача')}</span>${r ? readOf(r) : ''}</div>
    ${r ? `<div class="nums"><div><b>${p100(r.last7)}</b><small>${w('last 7 days', 'последние 7 дней')}</small></div><div><b>${p100(r.prev7)}</b><small>${w('7 before', '7 до этого')}</small></div><div><b>${p100(r.all)}</b><small>${w('all days', 'все дни')}</small></div>${h.type === 'ANCHOR' ? `<div><b>${cost?.n || 0}</b><small>${w('red days it caused', 'красных дней из-за него')}</small></div>` : ''}</div>` : ''}
    <div class="strip">${days.map(d => { const st = habitState(h, d); return `<button class="sq ${st === 'DONE' ? 'green' : st === 'REST' || st === 'SICK' ? 'grey' : d.type === 'NEUTRAL' || !st ? 'open' : 'red'}" data-open="d:${d.date}" title="${human(d.date)} · ${st ? esc(MARK[st] || st) : '—'}"></button>`; }).join('')}</div></section>`;
}
export function goalCard(o, m) { return `<section class="ent"><label class="goal ${o.done ? 'on' : ''}"><input type="checkbox" ${o.done ? 'checked' : ''} ${ro() ? 'disabled' : ''} data-goal="${esc(m.id)}|${esc(o.id)}"><span>${o.done ? w('Done', 'Выполнена') + (o.doneDate ? ' · ' + human(o.doneDate) : '') : w('Not done yet', 'Ещё не выполнена')}</span></label><div class="erow">${link('m:' + m.id, m.name)}</div></section>`; }
export function recCard(r) {
  const row = (k, v) => v ? `<div class="kv"><span>${k}</span><b>${v}</b></div>` : '';
  return `<section class="ent"><div class="erow"><span class="pl ${r.kind === 'PAYMENT' ? 'teal' : 'sky'}">${esc(tr(KIND[r.kind] || r.kind))}</span>${r.category ? `<span class="mut">${esc(r.category)}</span>` : ''}</div>
    ${row(w('Kept in', 'Где лежит'), r.placeId ? link('p:' + r.placeId, C.paths?.[r.placeId] || S.places.find(p => p.id === r.placeId)?.name || '') : '')}${row(w('Amount', 'Сумма'), r.amountKop != null ? esc(rub(r.amountKop)) + (r.kind === 'PAYMENT' && !r.paid ? ` <span class="pl orange">${w('to pay', 'к оплате')}</span>` : '') : '')}${row(w('Date', 'Дата'), fmtD(r.date))}${row(w('Due', 'Срок'), fmtD(r.dueDate))}${row(w('With', 'Контрагент'), esc(r.counterparty || ''))}${row(w('Decision', 'Решение'), esc(tr(r.decision || '')))}
    ${r.notes ? `<p>${esc(r.notes)}</p>` : ''}<div class="erow">${(r.files || []).map(f => `<button class="btn ghost sm" data-file="${esc(f.path)}">📎 ${esc(f.name)}</button>`).join('')}<button class="btn ghost sm" data-act="source">${w('Open in Archive', 'Открыть в архиве')}</button></div></section>`;
}
export function placeCard(p) {
  const inside = S.places.filter(x => x.parentId === p.id), recs = S.records.filter(r => r.placeId === p.id && !r.archived);
  return `<section class="ent"><div class="erow"><span class="pl orange">${esc(tr(PKIND[p.kind] || p.kind || ''))}</span><span class="mut">${esc(C.paths?.[p.id] || '')}</span></div>${p.notes ? `<p>${esc(p.notes)}</p>` : ''}
    <div class="chips">${inside.map(x => link('p:' + x.id, '▣ ' + (x.name || x.code))).join('')}${recs.map(r => link('r:' + r.id, title(r))).join('')}${inside.length + recs.length ? '' : `<span class="mut">${w('Nothing is stored here yet.', 'Здесь пока ничего нет.')}</span>`}</div><div class="erow"><button class="btn ghost sm" data-act="source">${w('Open in Places', 'Открыть в местах')}</button></div></section>`;
}

/** The Scorecard sheet as a panel; [slim] is the version embedded in notes. */
export function scoreHtml(slim = false) {
  const s = scorecard(S, C); if (!s) return `<p class="mut">${w('No days logged yet.', 'Пока нет записанных дней.')}</p>`;
  const bar = v => `<span class="bar7"><i style="width:${Math.round((v || 0) * 100)}%" class="${v >= .8 ? 'green' : v >= .5 ? 'orange' : 'red'}"></i></span>`;
  const rows = s.rows.map(r => `<tr><td>${link('h:' + r.id, r.name)}</td><td class="n">${p100(r.last7)}</td><td class="b">${bar(r.last7)}</td><td class="n mut">${p100(r.prev7)}</td><td class="n mut">${p100(r.all)}</td>${slim ? '' : `<td>${readOf(r)}</td>`}</tr>`).join('');
  const facts = [
    s.weakest ? [w('Weakest right now', 'Самое слабое место'), `${esc(s.weakest.name)} · ${p100(s.weakest.last7)}`] : null,
    s.cost[0] ? [w('Costs the most red days', 'Чаще всего красит дни в красный'), `${esc(s.cost[0].name)} · ${s.cost[0].n} ${w('of', 'из')} ${s.reds}`] : null,
    [w('Days since the last red', 'Дней с последнего красного'), s.sinceRed == null ? '—' : s.sinceRed],
    ...s.rest.map(r => [w('Rest used', 'Отдых') + ': ' + esc(r.name), `${r.n} / ${r.cap}${r.n > r.cap ? ' ⚠' : ''}`]),
    [w('Blue days under 20 min of work', 'Синие дни, где работы меньше 20 мин'), s.blueUnderFloor],
    C.balance7 != null ? [w('Work debt, 7 days', 'Долг по работе, 7 дней'), (C.balance7 > 0 ? '+' : '') + C.balance7 + ' ' + w('min', 'мин')] : null,
  ].filter(Boolean);
  return `<section class="${slim ? 'ent' : 'weekbox'} score"><div class="kbhead"><h2>${w('Which habits are holding', 'Какие привычки держатся')}</h2><small class="mut">${w('Up to', 'По')} ${human(s.last)} · ${s.n7} ${w('days counted, neutral days left out', 'дн. в расчёте, нейтральные не считаются')}</small></div>
    <div class="scgrid"><table><thead><tr><th></th><th colspan="2">${w('Last 7', '7 дней')}</th><th>${w('Before', 'До этого')}</th><th>${w('All', 'Всего')}</th>${slim ? '' : '<th></th>'}</tr></thead><tbody>${rows}</tbody></table>
    ${slim ? '' : `<div class="facts">${facts.map(([k, v]) => `<div class="kv"><span>${k}</span><b>${v}</b></div>`).join('')}</div>`}</div></section>`;
}

// ---------- ready-made notes ----------
export function reviewText(m) {
  const s = opState(S, C, m), sc = scorecard({ ...S, days: S.days.filter(d => d.date < m.end) }, { ...C, today: C.today < m.end ? C.today : addDays(m.end, -1) });
  const missed = (m.objectives || []).filter(o => !o.done).map(o => `- [ ] ${o.text}`).join('\n'), did = (m.objectives || []).filter(o => o.done).map(o => `- [x] ${o.text}`).join('\n');
  const reds = s.days.filter(d => d.colour === 'RED').map(d => `[[${d.date}]]`).join(', ');
  return `## ${w('Observe: what happened', 'Наблюдение: что произошло')}\n${resultWord(s.key)}. ${w('Objectives', 'Цели')} ${s.done}/${s.total}, ${w('non-red days', 'дней без красного')} ${s.good}/${s.len - s.neutral}, ${hm(s.focus)} ${w('of work', 'работы')}.\n${reds ? w('Red days: ', 'Красные дни: ') + reds + '\n' : ''}${did ? '\n' + did + '\n' : ''}${missed ? '\n' + missed + '\n' : ''}\n## ${w('Orient: why', 'Ориентация: почему')}\n${sc?.weakest ? w('Weakest habit at the end: ', 'Самая слабая привычка к концу: ') + `[[${sc.weakest.name}]] (${p100(sc.weakest.last7)}).\n` : ''}- \n\n## ${w('Decide: what changes in the next operation', 'Решение: что меняется в следующей операции')}\n- \n\n## ${w('Act: the first step and its date', 'Действие: первый шаг и дата')}\n- [ ] \n\n#${w('review', 'разбор')}\n`;
}
export const projectText = () => `## ${w('Outcome', 'Результат')}\n\n## ${w('Next steps', 'Следующие шаги')}\n- [ ] \n\n## ${w('Links', 'Связи')}\n${(m => m ? `[[${m.name}]]` : '')(S.missions.find(m => m.start <= C.today && C.today < m.end))}\n\n#${w('project', 'проект')}\n`;
/** A ```sobran block: "scorecard", "operation: name" or "today". */
export function blockHtml(src, resolve) {
  const out = [];
  for (const line of src.split('\n').map(x => x.trim()).filter(Boolean)) {
    const m = /^(operation|операция)\s*:\s*(.+)$/i.exec(line);
    if (m) { const id = resolve(m[2].replace(/^\[\[|\]\]$/g, '')), op = id && S.missions.find(x => 'm:' + x.id === id); out.push(op ? opCard(op, true) : `<p class="mut">${w('No such operation', 'Нет такой операции')}: ${esc(m[2])}</p>`); }
    else if (/^(scorecard|привычки)$/i.test(line)) out.push(scoreHtml(true));
    else if (/^(today|сегодня)$/i.test(line)) out.push(dayCard(S.days.find(d => d.date === C.today) || { date: C.today, marks: {} }));
    else if (/^(active|текущая)$/i.test(line)) { const op = S.missions.find(x => x.start <= C.today && C.today < x.end); out.push(op ? opCard(op, true) : `<p class="mut">${w('No operation is running.', 'Сейчас нет активной операции.')}</p>`); }
    else out.push(`<p class="mut">${w('Unknown line', 'Непонятная строка')}: ${esc(line)}. ${w('Use: active, today, scorecard, operation: name', 'Можно: текущая, сегодня, привычки, операция: название')}</p>`);
  }
  return out.join('');
}

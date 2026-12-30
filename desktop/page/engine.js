'use strict';
// The phone's rules, on the computer: day colours, streak, missions, reminders, timer minutes, payments.
// A port of the Kotlin files Tracker.kt, Weekly.kt, Categories.kt, TimerDay.kt, Logic.kt and AppVm.kt; keep them in step.
// No DOM, no network. (o) in the functions below is {personal, en}: the personal edition has a few rules of its own.
const Rules = (() => {
  const DAY = 864e5, MARK_DONE = 'DONE';
  const iso = n => new Date(n * DAY).toISOString().slice(0, 10);
  /** ISO date -> day number, or null when it is not a real date. */
  const num = s => { if (typeof s !== 'string' || !/^\d{4}-\d\d-\d\d$/.test(s)) return null; const t = Date.parse(s + 'T00:00:00Z'); return isNaN(t) || iso(t / DAY) !== s ? null : t / DAY; };
  const localDay = ms => { const d = new Date(ms); return new Date(d - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10); };
  const COLOURS = { GREEN: ['Зелёный', 'Green'], GREEN_R: ['Зелёный (правило)', 'Green (rule)'], BLUE: ['Синий', 'Blue'], RED: ['Красный', 'Red'],
    NEUTRAL: ['Нейтральный', 'Neutral'], MISSING: ['Нет записи', 'No entry'], OPEN: ['Не начат', 'Not started'], PROGRESS: ['В процессе', 'In progress'] };
  const RESULTS = { SOON: ['Скоро', 'Upcoming'], RUNNING: ['Идёт', 'Running'], UNFINISHED: ['Не завершена', 'Unfinished'],
    NO_GOALS: ['Нет целей', 'No objectives'], WON: ['Победа', 'Won'], LOST: ['Поражение', 'Lost'] };
  const KINDS = { DOCUMENT: ['Документ', 'Document'], CONTRACT: ['Договор', 'Contract'], PAYMENT: ['Платёж', 'Payment'], WARRANTY: ['Гарантия', 'Warranty'], THING: ['Вещь', 'Item'] };
  const PLACES = { ROOM: ['Комната', 'Room'], FURNITURE: ['Шкаф / мебель', 'Wardrobe / furniture'], SHELF: ['Полка', 'Shelf'], DRAWER: ['Ящик', 'Drawer'],
    BOX: ['Коробка', 'Box'], FOLDER: ['Папка с документами', 'Document folder'], OTHER: ['Другое', 'Other'] };
  const REPEAT = { NONE: 0, MONTHLY: 1, QUARTERLY: 3, HALF_YEAR: 6, YEARLY: 12 };
  const MONTHS = [['январь', 'февраль', 'март', 'апрель', 'май', 'июнь', 'июль', 'август', 'сентябрь', 'октябрь', 'ноябрь', 'декабрь'],
    ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']];
  const sum = (list, f) => list.reduce((a, x) => a + (f(x) || 0), 0);

  // ---------- tasks and days ----------
  const due = (h, date) => (h.subtasks || []).filter(x => !x.date || x.date === date);
  const typeOf = d => (d && d.type) || 'NORMAL';
  function withCategoryMarks(day, active) {
    const cats = active.filter(h => h.subtasks);
    if (!cats.length) return day;
    const marks = day.marks || {}, out = { ...marks };
    for (const c of cats) { const list = due(c, day.date); if (list.length && list.every(x => marks[x.id] === MARK_DONE)) out[c.id] = MARK_DONE; else delete out[c.id]; }
    return { ...day, marks: out };
  }

  function engine(store, today, o = {}) {
    const personal = !!o.personal, L = (ru, en) => o.en ? en : ru, t = store.tracker || {}, now = num(today);
    const history = personal ? store.habitHistory || {} : null, bounds = history ? Object.keys(history).sort() : [];
    const cfg = { phoneLimit: t.phoneLimit || 0, restCap: t.restCap ?? 3, mode: t.breachMode || 'RED', plan: t.focusPlanMin ?? 60, window: t.debtWindow ?? 7 };
    const habitsOn = date => {
      const key = bounds.find(k => k > date);
      return ((key && history[key]) || store.habits || []).filter(h => !h.archived && (!h.subtasks || (personal && due(h, date).length > 0)));
    };
    const cache = {}, on = date => cache[date] || (cache[date] = habitsOn(date));
    const isAnchor = h => h.type === 'ANCHOR', anchorsOn = date => on(date).filter(isAnchor);
    const days = (store.days || []).filter(d => num(d.date) != null).map(d => personal ? withCategoryMarks(d, on(d.date)) : d);
    const byDate = new Map(days.map(d => [num(d.date), d]));
    const marks = d => (d && d.marks) || {};
    const opened = d => {
      if (!d) return false;
      const req = anchorsOn(d.date), m = marks(d);
      return typeOf(d) === 'NEUTRAL' || req.some(h => m[h.id] != null) || (!req.length && Object.keys(m).length > 0) ||
        req.some(h => due(h, d.date).some(x => m[x.id] === MARK_DONE));
    };
    const max = list => list.length ? list.reduce((a, b) => Math.max(a, b)) : null, min = list => list.length ? list.reduce((a, b) => Math.min(a, b)) : null;
    const latest = max(days.filter(opened).map(d => num(d.date)));
    const start = num(t.trackStart) ?? min(days.map(d => num(d.date))) ?? now;
    const last = latest != null && latest > now ? latest : now;
    const capFrom = num(t.restCapFrom);

    const restCount = (h, d) => { let n = 0; for (let i = 0; i < 7; i++) if (marks(byDate.get(d - i))[h.id] === 'REST') n++; return n; };
    const met = (h, d, day) => { const m = marks(day)[h.id];
      return m === MARK_DONE || m === 'SICK' || (m === 'REST' && !!h.allowRest && ((capFrom != null && d < capFrom) || restCount(h, d) <= cfg.restCap)); };
    const left = day => {
      if (!opened(day) || typeOf(day) === 'NEUTRAL') return null;
      const core = on(day.date).filter(h => !isAnchor(h));
      return (typeOf(day) === 'LIGHT' ? core.filter(h => h.lightOk) : core).filter(h => marks(day)[h.id] !== MARK_DONE).length;
    };
    const overPhone = day => cfg.phoneLimit > 0 && (day.phoneMin || 0) > cfg.phoneLimit;
    const breaches = day => !day || !opened(day) ? 0 : (overPhone(day) ? 1 : 0) + (day.breach ? 1 : 0);

    const raws = new Map(), results = new Map();
    function raw(d) { if (!raws.has(d)) raws.set(d, rawOf(d)); return raws.get(d); }
    function rawOf(d) {
      const day = byDate.get(d), date = iso(d);
      if (personal && day && COLOURS[day.importedColour]) return day.importedColour;
      const anchors = anchorsOn(date), m = marks(day);
      if (day && typeOf(day) === 'NEUTRAL') return 'NEUTRAL';
      if (!opened(day)) return latest != null && d < latest && d >= start ? 'MISSING' : 'OPEN';
      if (d >= now && anchors.some(h => m[h.id] == null) && !anchors.some(h => m[h.id] === 'MISSED')) return 'PROGRESS';
      const l = left(day) || 0, b = breaches(day);
      if (!anchors.every(h => met(h, d, day))) return 'RED';
      if (l === 0) return b === 0 ? 'GREEN' : cfg.mode === 'RED' ? 'RED' : cfg.mode === 'CAP_AT_BLUE' ? 'BLUE' : 'GREEN';
      return b > 0 && cfg.mode === 'RED' ? 'RED' : 'BLUE';
    }
    /** A Green next day can lift a Blue one; on the day the tasks changed, the earlier tasks decide. */
    function nextGreen(d) {
      const prior = history && history[iso(d)];
      if (!prior) return raw(d) === 'GREEN';
      const week = []; for (let i = 0; i < 7; i++) { const x = byDate.get(d - i); if (x) week.push(x); }
      return engine({ ...store, habits: prior, habitHistory: {}, days: week }, today, o).raw(d) === 'GREEN';
    }
    function result(d) {
      if (results.has(d)) return results.get(d);
      const day = byDate.get(d), st = raw(d), l = left(day), b = breaches(day);
      const fin = (!personal || !day || day.importedColour == null) && st === 'BLUE' && l === 1 && nextGreen(d + 1) && !(b > 0 && cfg.mode === 'CAP_AT_BLUE') ? 'GREEN_R' : st;
      const r = { d, day, colour: fin, breaches: b, why: why(d, day, st, fin, l || 0, b), planned: planned(d, day) };
      results.set(d, r); return r;
    }
    function why(d, day, st, fin, l, b) {
      if (personal && day && day.importedColour === 'RED' && !day.breach && !day.phoneMin && anchorsOn(day.date).every(h => met(h, d, day))) return L('Цвет из журнала', 'Colour from imported journal');
      if (fin === 'GREEN_R') return L('Засчитан по правилу: не хватило одной задачи, следующий день зелёный', 'Counted by the rule: one task short, next day Green');
      if (st === 'GREEN' || st === 'OPEN') return '';
      if (st === 'PROGRESS') return L('Отметьте все якоря', 'Mark all anchors') + (l > 0 ? L(' · задач осталось: ', ' · tasks left: ') + l : '');
      if (st === 'NEUTRAL') return L('Нейтральный день', 'Neutral day');
      if (st === 'MISSING') return L('Нет записи за этот день', 'No entry for this day');
      const missed = anchorsOn(iso(d)).filter(h => !met(h, d, day)), parts = [];
      if (day && overPhone(day)) parts.push(L(`телефон ${day.phoneMin} > ${cfg.phoneLimit} мин`, `phone ${day.phoneMin} > ${cfg.phoneLimit} min`));
      if (day && day.breach) parts.push(L('отмечено вручную', 'marked by hand'));
      const br = parts.join('; ');
      if (missed.length) return L('Пропущен якорь: ', 'Missed anchor: ') + missed.map(h => h.name + (marks(day)[h.id] === 'REST' ? L(' (лимит отдыха)', ' (rest limit)') : '')).join(', ');
      if (b > 0 && st === 'RED') return L('Нарушение: ', 'Breach: ') + br;
      if (b > 0 && st === 'BLUE' && l === 0) return L('Нарушение, не выше синего: ', 'Breach, capped at Blue: ') + br;
      return L('Осталось задач: ', 'Tasks left: ') + l + (b > 0 ? L('; нарушение: ', '; breach: ') + br : '');
    }
    const planOn = d => { const plans = t.priorPlans || {}, k = Object.keys(plans).filter(x => x > iso(d)).sort()[0]; return Math.min(1440, Math.max(0, k ? plans[k] : cfg.plan)); };
    function planned(d, day) {
      if (latest == null || d > latest || d < start) return null;
      return day && typeOf(day) !== 'NORMAL' ? 0 : personal ? planOn(d) : cfg.plan;
    }
    function balance(d) {
      if (d == null || planned(d, byDate.get(d)) == null) return null;
      let s = 0;
      for (let k = 0; k < cfg.window; k++) { const x = d - k; if (x < start) break; const y = byDate.get(x); s += ((y && y.focusMin) || 0) - (planned(x, y) || 0); }
      return s;
    }
    const good = c => c === 'GREEN' || c === 'GREEN_R' || c === 'BLUE', still = c => c === 'NEUTRAL' || c === 'PROGRESS';
    function streak() {
      let n = 0;
      if (latest != null) for (let d = latest; d >= start; d--) { const c = result(d).colour; if (good(c)) n++; else if (!still(c)) break; }
      return n;
    }
    function best() {
      let top = 0, cur = 0;
      if (latest != null) for (let d = start; d <= latest; d++) { const c = result(d).colour; if (good(c)) top = Math.max(top, ++cur); else if (!still(c)) cur = 0; }
      return top;
    }
    const count = (from, to) => { const n = { green: 0, blue: 0, red: 0, neutral: 0 };
      for (let d = from; d < to; d++) { const c = result(d).colour; if (c === 'GREEN' || c === 'GREEN_R') n.green++; else if (c === 'BLUE') n.blue++; else if (c === 'RED') n.red++; else if (c === 'NEUTRAL') n.neutral++; }
      return n; };
    const missions = (store.missions || []).filter(m => num(m.start) != null && num(m.end) != null);
    const missionFor = d => missions.findLast(m => d >= num(m.start) && d < num(m.end));
    function missionStats(m) {
      const first = num(m.start), end = num(m.end), n = count(first, end);
      let focusMin = 0; for (let d = first; d < end; d++) focusMin += (byDate.get(d) || {}).focusMin || 0;
      const goals = m.objectives || [], done = goals.filter(x => x.done).length, total = goals.length;
      const key = now < first ? 'SOON' : latest == null || latest < end - 1 ? (now < end ? 'RUNNING' : 'UNFINISHED') : total === 0 ? 'NO_GOALS'
        : (n.green + n.blue) / Math.max(1, end - first - n.neutral) >= (t.daysThreshold ?? 5 / 7) - 1e-9 && done / total >= (t.objectivesThreshold ?? 0.7) - 1e-9 ? 'WON' : 'LOST';
      return { id: m.id, result: L(...RESULTS[key]), resultKey: key, first: iso(first), last: iso(end - 1), ...n, done, total, focusMin };
    }
    function rates() {
      if (latest == null) return [];
      const span = (lo, hi) => days.filter(d => num(d.date) > lo && num(d.date) <= hi && opened(d) && typeOf(d) !== 'NEUTRAL');
      const w1 = span(latest - 7, latest), w2 = span(latest - 14, latest - 7);
      const rate = (w, h) => { const x = w.filter(d => on(d.date).some(y => y.id === h.id)); return x.length ? x.filter(d => marks(d)[h.id] === MARK_DONE).length / x.length : null; };
      return on(today).map(h => ({ habitId: h.id, name: h.name, last7: rate(w1, h), prev7: rate(w2, h) }));
    }
    function overall() {
      if (latest == null) return {};
      const n = count(start, latest + 1);
      return { [L('Дней в дневнике', 'Days in journal')]: n.green + n.blue + n.red + n.neutral, [L('Зелёных', 'Green')]: n.green, [L('Синих', 'Blue')]: n.blue, [L('Красных', 'Red')]: n.red, [L('Нейтральных', 'Neutral')]: n.neutral };
    }
    return { raw, result, start, last, latest, streak, best, balance, missions, missionFor, missionStats, rates, overall };
  }

  // ---------- reminders and places ----------
  const label = (r, en) => r.title && r.title.trim() ? r.title : en ? 'Untitled ' + KINDS[r.kind || 'DOCUMENT'][1].toLowerCase() : KINDS[r.kind || 'DOCUMENT'][0] + ' без названия';
  function alerts(store, today, en) {
    const L = (ru, e) => en ? e : ru, warn = (store.settings || {}).expiryWarnDays ?? 30, now = num(today), out = [];
    const pay = (n, w) => n < 0 ? L(`${w} просрочен на ${-n} дн.`, `${w} overdue by ${-n} d`) : n === 0 ? L(`${w} сегодня`, `${w} today`) : n === 1 ? L(`${w} завтра`, `${w} tomorrow`) : L(`${w} через ${n} дн.`, `${w} in ${n} d`);
    const exp = (n, w) => n < 0 ? L(`${w} истёк ${-n} дн. назад`, `${w} expired ${-n} d ago`) : n === 0 ? L(`${w} истекает сегодня`, `${w} expires today`) : L(`${w} истекает через ${n} дн.`, `${w} expires in ${n} d`);
    for (const r of store.records || []) {
      const at = num(r.dueDate); if (r.archived || at == null) continue;
      const n = at - now, remind = r.remindDays ?? 3; let text = null;
      if (r.kind === 'PAYMENT') { if (r.paid === false && n <= Math.max(remind, 7)) text = pay(n, L('Оплатить', 'Payment due')); }
      else if (r.kind === 'CONTRACT') { if ((r.repeat || 'NONE') !== 'NONE') { if (n <= Math.max(remind, 1)) text = pay(n, L('Платёж', 'Payment')); } else if (n <= warn) text = exp(n, L('Договор', 'Contract')); }
      else if (r.kind === 'WARRANTY') { if ((n >= 0 && n <= warn) || (n >= -30 && n <= -1)) text = exp(n, L('Гарантия', 'Warranty')); }
      else if (n <= warn) text = exp(n, L('Срок', 'Validity'));
      if (text) out.push({ n, a: { id: r.id, title: label(r, en), text, overdue: n < 0 } });
    }
    return out.sort((x, y) => x.n - y.n).map(x => x.a);
  }
  function paths(store, en) {
    const by = new Map((store.places || []).map(p => [p.id, p])), out = {};
    const name = p => { const n = p.name && p.name.trim() ? p.name : PLACES[p.kind || 'OTHER'][en ? 1 : 0]; return p.code && p.code.trim() && !n.includes(p.code) ? n + ' №' + p.code : n; };
    for (const p of by.values()) { const chain = []; for (let x = p, i = 0; x && i < 50; x = by.get(x.parentId), i++) chain.unshift(name(x)); out[p.id] = chain.join(' → '); }
    return out;
  }

  /** Everything the phone sends next to the data, worked out here. */
  function compute(store, today, o = {}) {
    const e = engine(store, today, o), days = [];
    for (let d = e.start; d <= e.last; d++) { const r = e.result(d), m = e.missionFor(d);
      days.push({ date: iso(d), colour: r.colour, label: COLOURS[r.colour][o.en ? 1 : 0], why: r.why, mission: m ? m.name : '', planned: r.planned, breaches: r.breaches }); }
    return { today, lang: o.en ? 'en' : 'ru', days, missions: e.missions.map(e.missionStats), streak: e.streak(), best: e.best(), balance7: e.balance(e.latest),
      focusTotalMin: sum(store.days || [], d => d.focusMin), alerts: alerts(store, today, o.en), paths: paths(store, o.en), rates: e.rates(), overall: e.overall(), pro: o.pro !== false };
  }

  // ---------- edits: the same bookkeeping the phone does when it saves ----------
  const dayOf = (s, date) => s.days.find(d => d.date === date) || { date, type: 'NORMAL', importedColour: null, marks: {}, focusMin: 0, businessMin: 0, phoneMin: 0, breach: false, note: '', taskMin: {}, sessions: [], autoMin: {} };
  const sameMarks = (a, b) => { const x = a || {}, y = b || {}, k = Object.keys(x); return k.length === Object.keys(y).length && k.every(i => x[i] === y[i]); };
  /** Ticking a focus task adds its minutes (less what the timer logged); unticking takes back only those. */
  function credit(old, d, habits) {
    const x = { ...d, taskMin: { ...d.taskMin }, autoMin: { ...d.autoMin }, focusMin: d.focusMin || 0 };
    for (const h of habits) {
      if (!h.countsFocus || !(h.minutes > 0)) continue;
      const was = (old.marks || {})[h.id] === MARK_DONE, is = (d.marks || {})[h.id] === MARK_DONE;
      if (is && !was) {
        const have = x.taskMin[h.id] || 0, add = Math.max(0, h.minutes - have);
        if (add > 0) { x.focusMin += add; x.taskMin[h.id] = have + add; x.autoMin[h.id] = add; }
      } else if (was && !is) {
        const c = x.autoMin[h.id] || 0;
        if (c > 0) { x.focusMin = Math.max(0, x.focusMin - c); x.taskMin[h.id] = Math.max(0, (x.taskMin[h.id] || 0) - c); delete x.autoMin[h.id]; }
      }
    }
    return x;
  }
  function saveDay(s, d, o, at) {
    const old = dayOf(s, d.date);
    let x = { ...credit(old, d, s.habits), upd: d.upd || at || Date.now(), importedColour: null };
    if (o.personal) {
      const same = typeOf(old) === typeOf(d) && !!old.breach === !!d.breach && sameMarks(old.marks, d.marks) && (old.phoneMin || 0) === (d.phoneMin || 0);
      x = { ...x, businessMin: Math.min(Math.max(0, x.businessMin || 0), Math.max(0, x.focusMin)), importedColour: same ? old.importedColour ?? null : null };
    }
    if (!s.tracker.trackStart) s.tracker = { ...s.tracker, trackStart: d.date };
    s.days = s.days.filter(y => y.date !== d.date).concat([x]);
    return x;
  }
  function setHabits(s, next, today, o) {
    if (o.personal && !(s.habitHistory || {})[today] && JSON.stringify(next) !== JSON.stringify(s.habits)) s.habitHistory = { ...s.habitHistory, [today]: s.habits };
    s.habits = next;
  }
  function saveHabit(s, h, today, o) {
    const i = s.habits.findIndex(x => x.id === h.id);
    setHabits(s, i >= 0 ? s.habits.map(x => x.id === h.id ? h : x) : h.subtasks ? [h, ...s.habits] : [...s.habits, h], today, o);
  }
  function setTracker(s, t, today, o) {
    const old = s.tracker, plans = old.priorPlans || {};
    s.tracker = !o.personal ? t : { ...t, priorPlans: old.focusPlanMin !== t.focusPlanMin && !(today in plans) ? { ...plans, [today]: old.focusPlanMin } : plans };
  }

  // the timer
  const elapsed = (t, now) => (t.accumulatedMs || 0) + (t.startedAt ? now - t.startedAt : 0);
  const timerToday = (t, now) => localDay(t.firstStart > 0 ? t.firstStart : t.startedAt || 0) === localDay(now);
  const setTimer = (s, timer) => { s.tracker = { ...s.tracker, timer }; };
  /** Personal edition: a timer left from an earlier day is dropped. True when it was. */
  function expireTimer(s, now, o) { const t = s.tracker.timer; if (!o.personal || !t || timerToday(t, now)) return false; setTimer(s, null); return true; }
  function stopTimer(s, now, o) {
    if (expireTimer(s, now, o)) return 0;
    const t = s.tracker.timer; if (!t) return 0;
    const all = elapsed(t, now), ms = t.targetMin > 0 ? Math.min(all, t.targetMin * 60000) : all, mins = Math.floor((ms + 30000) / 60000);
    setTimer(s, null);
    if (mins <= 0) return 0;
    const d = dayOf(s, localDay(now)), h = t.habitId ? s.habits.find(x => x.id === t.habitId) : null;
    const nd = { ...d, upd: 0, sessions: [...(d.sessions || []), { habitId: t.habitId || null, start: t.firstStart, end: now - Math.max(0, all - ms), minutes: mins }] };
    if (!h) nd.focusMin = (d.focusMin || 0) + mins;
    else {
      const total = ((d.taskMin || {})[h.id] || 0) + mins;
      nd.taskMin = { ...d.taskMin, [h.id]: total };
      if (h.countsFocus) nd.focusMin = (d.focusMin || 0) + mins;
      if (h.minutes > 0 && total >= h.minutes) nd.marks = { ...d.marks, [h.id]: MARK_DONE };
    }
    saveDay(s, nd, o, now);
    return mins;
  }
  function startTimer(s, habitId, targetMin, now, o) {
    expireTimer(s, now, o);
    const cur = s.tracker.timer;
    if (cur && (cur.habitId || null) === (habitId || null)) { if (!cur.startedAt) setTimer(s, { ...cur, startedAt: now }); return; }
    if (cur) stopTimer(s, now, o);
    setTimer(s, { habitId: habitId || null, targetMin: targetMin || 0, startedAt: now, accumulatedMs: 0, firstStart: now });
  }

  // payments
  function nextDue(date, repeat) {
    const n = num(date); if (n == null) return null;
    const add = REPEAT[repeat || 'NONE'] || 0; if (!add) return date;
    const [y, m, d] = date.split('-').map(Number), k = y * 12 + m - 1 + add, yy = Math.floor(k / 12), mm = k % 12;
    return iso(Date.UTC(yy, mm, Math.min(d, new Date(Date.UTC(yy, mm + 1, 0)).getUTCDate())) / DAY);
  }
  /** A paid payment under a contract; the contract moves to its next date. Returns {payment, contract} or null. */
  function recordPayment(s, id, newId, today, stamp, upd, en) {
    const c = s.records.find(r => r.id === id); if (!c) return null;
    const per = num(c.dueDate) != null ? c.dueDate : today;
    const payment = { id: newId, kind: 'PAYMENT', title: (en ? 'Payment: ' : 'Оплата: ') + label(c, en), category: c.category || '', date: today, amountKop: c.amountKop ?? null, counterparty: c.counterparty || '', number: c.number || '',
      period: MONTHS[en ? 1 : 0][+per.slice(5, 7) - 1] + ' ' + per.slice(0, 4), paid: true, dueDate: null, repeat: 'NONE', remindDays: 3, location: '', placeId: null, decision: '', links: [c.id], files: [], notes: '', archived: false, created: stamp, updated: stamp, upd };
    const contract = { ...c, links: [...(c.links || []), newId], dueDate: nextDue(c.dueDate, c.repeat), updated: stamp, upd };
    s.records = s.records.map(r => r.id === id ? contract : r).concat([payment]);
    return { payment, contract };
  }

  // ---------- an empty start, and the two languages ----------
  const HABITS = [['h_wake', 'Подъём вовремя', 'Wake up on time', { type: 'ANCHOR' }], ['h_sport', 'Спорт 15 минут', 'Sport 15 min', { type: 'ANCHOR', allowRest: true, minutes: 15 }],
    ['h_skill', 'Главный навык 30 минут', 'Main skill 30 min', { minutes: 30, countsFocus: true }], ['h_read', 'Чтение 20 минут', 'Reading 20 min', { lightOk: true, minutes: 20 }],
    ['h_lang', 'Иностранный язык 15 минут', 'Foreign language 15 min', { lightOk: true, minutes: 15 }]];
  const RULES = [
    ['Якоря — основа дня: без них день красный. Остальное можно догнать.', 'Anchors are the base of the day: without them the day is Red. Everything else can be caught up.'],
    ['Зелёный день — все якоря и все задачи. Синий — якоря выполнены. Красный — пропущен якорь.', 'Green day: all anchors and all tasks. Blue: the anchors are done. Red: an anchor was missed.'],
    ['Если в синем дне не хватило одной задачи, а следующий день зелёный — он тоже становится зелёным.', 'If a Blue day missed exactly one task and the next day is Green, it becomes Green too.'],
    ['Нейтральный день объявляется утром: он не оценивается и не прерывает серию.', "A Neutral day is declared in the morning: it isn't scored and doesn't break the streak."],
    ['Лёгкий день: без компьютера или в дороге — нужны только задачи с пометкой «и в лёгкий день».', 'Light day (no computer, travelling): only the tasks marked «also on a light day» are needed.'],
    ['Отдых засчитывает спорт, но не больше 3 раз за любые 7 дней. Болезнь — засчитывает всегда.', 'Rest counts for sport, but no more than 3 times in any 7 days. Being sick always counts.'],
    ['Время фокуса сверх плана погашает недобор, но только за последние 7 дней.', 'Focus time above the plan pays back shortfalls, but only from the last 7 days.'],
    ['Миссия выиграна, если 5 из 7 дней не красные и выполнено 70% целей.', 'A mission is won when 5 of 7 days are not Red and 70% of the objectives are done.'],
    ['Правила не меняются посреди миссии — только между миссиями.', "Rules don't change in the middle of a mission, only between missions."]];
  const CATS = [['ЖКХ и коммунальные услуги', 'Utilities and bills'], ['Налоги и госпошлины', 'Taxes and fees'], ['Автомобиль', 'Car'], ['Дом и недвижимость', 'Home and property'], ['Здоровье', 'Health'],
    ['Техника и покупки', 'Electronics and purchases'], ['Банк и кредиты', 'Bank and loans'], ['Страхование', 'Insurance'], ['Личные документы', 'Personal documents'], ['Работа', 'Work'], ['Образование', 'Education'], ['Семья и дети', 'Family and children'], ['Прочее', 'Other']];
  function defaults(en) {
    const i = en ? 1 : 0;
    return { version: 1, records: [], categories: CATS.map(x => x[i]), places: [], settings: { remindersOn: true, expiryWarnDays: 30, language: en ? 'en' : 'ru', lockOn: false, lockPin: '', onboarded: false, license: '' },
      habits: HABITS.map(([id, ru, e, x]) => ({ id, name: en ? e : ru, type: 'CORE', allowRest: false, lightOk: false, archived: false, minutes: 0, countsFocus: false, upd: 0, subtasks: null, ...x })),
      journalImported: false, journalRevision: 0, habitHistory: {}, days: [], missions: [], rules: RULES.map(x => x[i]), reviews: [],
      tracker: { focusName: en ? 'Focus' : 'Фокус', focusPlanMin: 60, priorPlans: {}, phoneLimit: 0, breachMode: 'RED', daysThreshold: 5 / 7, objectivesThreshold: 0.7, restCap: 3, restCapFrom: null, debtWindow: 7, streakGoal: 30, trackStart: null, freeLabel: '', freeSince: null, timer: null } };
  }
  /** Renames the texts the app itself created; what the user typed stays. */
  function setLanguage(s, en) {
    const map = new Map([...CATS, ...RULES, ...HABITS.map(h => [h[1], h[2]]), ['Фокус', 'Focus']].map(([ru, e]) => en ? [ru, e] : [e, ru])), t = x => map.get(x) ?? x;
    const re = en ? /^Миссия (\d+)$/ : /^Mission (\d+)$/;
    s.categories = [...new Set((s.categories || []).map(t))];
    s.records = s.records.map(r => map.has(r.category) ? { ...r, category: t(r.category) } : r);
    s.rules = (s.rules || []).map(t);
    s.habits = s.habits.map(h => map.has(h.name) ? { ...h, name: t(h.name) } : h);
    s.missions = s.missions.map(m => re.test(m.name) ? { ...m, name: m.name.replace(re, (en ? 'Mission' : 'Миссия') + ' $1') } : m);
    s.tracker = { ...s.tracker, focusName: t(s.tracker.focusName) };
    s.settings = { ...s.settings, language: en ? 'en' : 'ru' };
  }

  // ---------- joining with the phone ----------
  /** Puts what changed between [base] and [mine] onto [theirs]; used while this computer has not yet seen the phone's data. */
  function merge(theirs, base, mine) {
    if (!theirs) return mine;
    const out = { ...theirs }, plain = x => x && typeof x === 'object' && !Array.isArray(x);
    for (const k of Object.keys(mine)) {
      const a = (base || {})[k], b = mine[k];
      if (JSON.stringify(a ?? null) === JSON.stringify(b ?? null)) continue;
      if (plain(b) && plain(theirs[k])) { const x = { ...theirs[k] }; for (const i of new Set([...Object.keys(a || {}), ...Object.keys(b)])) if ((a || {})[i] !== b[i]) { if (i in b) x[i] = b[i]; else delete x[i]; } out[k] = x; }
      else out[k] = b;
    }
    return out;
  }
  /** The same for a day: minutes from both sides add up, a task ticked on both counts once, notes are kept. */
  function mergeDay(theirs, base, mine) {
    const out = merge(theirs, base, mine), b = base || {}, at = (x, k) => (x || {})[k] || 0;
    let twice = 0; out.taskMin = { ...theirs.taskMin };
    for (const k of new Set([...Object.keys(mine.taskMin || {}), ...Object.keys(b.taskMin || {})])) {
      const both = at(b.autoMin, k) ? 0 : Math.min(at(theirs.autoMin, k), at(mine.autoMin, k)); twice += both;
      const v = Math.max(0, at(theirs.taskMin, k) + at(mine.taskMin, k) - at(b.taskMin, k) - both); if (v || k in out.taskMin) out.taskMin[k] = v;
    }
    out.focusMin = Math.max(0, (theirs.focusMin || 0) + (mine.focusMin || 0) - (b.focusMin || 0) - twice);
    out.businessMin = Math.min(out.focusMin, Math.max(0, (theirs.businessMin || 0) + (mine.businessMin || 0) - (b.businessMin || 0)));
    const old = new Set((b.sessions || []).map(x => x.start)); out.sessions = [...(theirs.sessions || []), ...(mine.sessions || []).filter(x => !old.has(x.start))];
    if ((mine.note || '') !== (b.note || '') && theirs.note && theirs.note !== b.note && theirs.note !== mine.note) out.note = theirs.note + (mine.note ? '\n' + mine.note : '');
    return out;
  }
  const size = s => s ? (s.days || []).length + (s.records || []).length + (s.missions || []).length + (s.places || []).length : 0;

  return { compute, engine, num, iso, localDay, dayOf, saveDay, saveHabit, setHabits, setTracker, startTimer, stopTimer, expireTimer, elapsed, nextDue, recordPayment, defaults, setLanguage, merge, mergeDay, size, KINDS };
})();
if (typeof module !== 'undefined') module.exports = Rules;

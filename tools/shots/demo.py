"""Invented data for store screenshots. Nothing here comes from a real person. Usage: demo.py ru|en > sobran.json"""
import datetime as d, json, random, sys
ru = sys.argv[1] == 'ru'; L = lambda r, e: r if ru else e
today = d.date.today(); iso = lambda n: (today + d.timedelta(n)).isoformat(); rnd = random.Random(7)
hab = [('h_wake', L('Подъём до 7:00', 'Up by 7:00'), 'ANCHOR', 0, 0), ('h_sport', L('Спорт 15 минут', 'Sport 15 min'), 'ANCHOR', 15, 0), ('h_skill', L('Дизайн 45 минут', 'Design 45 min'), 'CORE', 45, 1),
       ('h_read', L('Чтение 20 минут', 'Reading 20 min'), 'CORE', 20, 0), ('h_lang', L('Испанский 15 минут', 'Spanish 15 min'), 'CORE', 15, 0)]
habits = [dict(id=i, name=n, type=t, allowRest=i == 'h_sport', lightOk=i in ('h_read', 'h_lang'), minutes=m, countsFocus=bool(f)) for i, n, t, m, f in hab]
days = []
for k in range(-41, 0):
    r = rnd.random(); marks = {i: 'DONE' for i, *_ in hab}
    if r < .12: marks['h_wake'] = 'MISSED'; marks['h_read'] = 'MISSED'
    elif r < .5: marks[rnd.choice(['h_read', 'h_lang'])] = 'MISSED'; marks['h_skill'] = 'DONE'
    days.append(dict(date=iso(k), marks=marks, focusMin=rnd.choice([45, 60, 75, 90]) if marks['h_skill'] == 'DONE' else 0, type='NEUTRAL' if k in (-20,) else 'NORMAL'))
days.append(dict(date=iso(0), marks={'h_wake': 'DONE', 'h_sport': 'DONE', 'h_skill': 'DONE'}, focusMin=50, taskMin={'h_skill': 45}))
def mission(i, name, start, goals, done): return dict(id=i, name=name, start=iso(start), end=iso(start + 7), objectives=[dict(id=f'{i}{n}', text=t, done=n < done) for n, t in enumerate(goals)])
missions = [mission('a', L('Разобрать кладовку', 'Clear the storage room'), -18, [L('Подписать коробки', 'Label the boxes'), L('Отдать лишнее', 'Give away extras'), L('Повесить полку', 'Put up a shelf')], 3),
            mission('b', L('Новое портфолио', 'New portfolio'), -11, [L('Выбрать 5 работ', 'Pick 5 projects'), L('Написать тексты', 'Write the texts'), L('Собрать страницу', 'Build the page')], 2),
            mission('c', L('Подготовка к поездке', 'Trip preparation'), -3, [L('Купить билеты', 'Buy tickets'), L('Забронировать жильё', 'Book a place to stay'), L('Оформить страховку', 'Get insurance'), L('Собрать аптечку', 'Pack a first-aid kit')], 2)]
P = lambda i, par, name, kind, code='': dict(id=i, parentId=par, name=name, kind=kind, code=code)
places = [P('room', None, L('Комната', 'Living room'), 'ROOM'), P('ward', 'room', L('Шкаф у окна', 'Window cabinet'), 'FURNITURE', '1'), P('dr', 'ward', L('Верхний ящик', 'Top drawer'), 'DRAWER', '2'), P('fold', 'dr', L('Папка «Дом»', 'Home folder'), 'FOLDER', '4'),
          P('hall', None, L('Кладовка', 'Storage room'), 'ROOM'), P('box', 'hall', L('Коробка с инструментами', 'Tool box'), 'BOX', '7'), P('box2', 'hall', L('Зимние вещи', 'Winter things'), 'BOX', '8')]
now = d.datetime.now().replace(microsecond=0).isoformat()
def rec(i, kind, title, cat, place, **k): return dict(id=i, kind=kind, title=title, category=cat, placeId=place, created=now, updated=now, **k)
H, E, C, I = L('Дом и недвижимость', 'Home and property'), L('Техника и покупки', 'Electronics and purchases'), L('ЖКХ и коммунальные услуги', 'Utilities and bills'), L('Страхование', 'Insurance')
records = [rec('1', 'WARRANTY', L('Гарантия на холодильник', 'Fridge warranty'), E, 'fold', date=iso(-200), dueDate=iso(530)), rec('2', 'CONTRACT', L('Договор на интернет', 'Internet contract'), C, 'fold', date=iso(-300), dueDate=iso(9), repeat='MONTHLY', amountKop=65000, counterparty=L('Провайдер', 'Provider')),
           rec('3', 'DOCUMENT', L('Инструкция к стиральной машине', 'Washing machine manual'), E, 'dr'), rec('4', 'THING', L('Дрель', 'Power drill'), H, 'box'), rec('5', 'THING', L('Набор отвёрток', 'Screwdriver set'), H, 'box'), rec('6', 'THING', L('Лыжные ботинки', 'Ski boots'), H, 'box2'),
           rec('7', 'DOCUMENT', L('Страховка для поездки', 'Travel insurance'), I, 'fold', date=iso(-2), dueDate=iso(25)), rec('8', 'PAYMENT', L('Электричество', 'Electricity'), C, None, date=iso(-6), amountKop=184000, paid=True), rec('9', 'PAYMENT', L('Интернет', 'Internet'), C, None, date=iso(-21), amountKop=65000, paid=True)]
print(json.dumps(dict(records=records, places=places, habits=habits, days=days, missions=missions, settings=dict(language=sys.argv[1], onboarded=True, remindersOn=False),
    tracker=dict(focusName=L('Дизайн', 'Design'), focusPlanMin=45, trackStart=iso(-41))), ensure_ascii=False))

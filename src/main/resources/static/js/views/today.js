// «Сегодня» — доска диспетчера: что ждёт решения, где рейсы и что в цистернах, ближайшие прибытия на АЗС.
// Страница появляется сразу после сводки, подробности рейсов дочитываются порциями:
// доска работает и при сотнях активных рейсов.

import {
  h, get, navigate, limited, pressable, L, n, time, day, dt, duration, plural, shortName,
  TRIP_STATUS, DEVIATION_TYPE, status, panel,
} from '../core.js';
import { productLabel, tripTrack, tanker, compartmentsOf } from '../viz.js';

const MONTHS = ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'];
const DAYS = ['Воскресенье', 'Понедельник', 'Вторник', 'Среда', 'Четверг', 'Пятница', 'Суббота'];

const ON_BOARD = 6;    // рейсов на доске сразу и по кнопке «Показать ещё»
const PROBE = 40;      // по стольким ближайшим рейсам собираются прибытия
const IN_FEED = 5;     // строк в каждом перечне под доской
const NOT_POURED = ['planned', 'arrived', 'admitted', 'discharging', 'measured'];

export async function todayPage() {
  const [trips, submitted, deviations, compartments] = await Promise.all([
    get('/trips?active=true'), get('/requests?status=submitted'), get('/deviations'), get('/compartments'),
  ]);
  const now = new Date();
  const active = trips.sort((a, b) => new Date(a.planned_start) - new Date(b.planned_start));
  const open = deviations.filter(d => d.status === 'open')
    .sort((a, b) => new Date(a.registered_at) - new Date(b.registered_at));
  const count = (...s) => active.filter(t => s.includes(t.status)).length;
  const suspended = count('suspended');

  const cache = new Map();
  const details = t => {
    if (!cache.has(t.id)) cache.set(t.id, limited(() => get(`/trips/${t.id}`)));
    return cache.get(t.id);
  };

  // порядок доски: сначала то, где нужен диспетчер, затем опаздывающие, в пути и готовящиеся
  const overdue = t => new Date(t.actual_start ? t.planned_end : t.planned_start) < now;
  const rank = t => (t.status === 'suspended' || Number(t.open_deviations) > 0 ? 0 : overdue(t) ? 1 : t.status === 'in_progress' ? 2 : 3);
  const board = [...active].sort((a, b) => rank(a) - rank(b));

  const list = h('ul.board');
  const foot = h('div.board-foot', h('span.muted', 'Загружаем рейсы'));
  let shown = 0;
  const showMore = async () => {
    const part = board.slice(shown, shown + ON_BOARD);
    const loaded = await Promise.all(part.map(details));
    shown += part.length;
    list.append(...loaded.map(t => boardRow(t, compartments, now)));
    const left = board.length - shown;
    foot.hidden = left === 0;
    foot.replaceChildren(h('button.btn', {
      type: 'button',
      onclick: e => { e.currentTarget.disabled = true; showMore().catch(() => { foot.replaceChildren(h('span.late', 'Не удалось загрузить рейсы, обновите страницу')); }); },
    }, `Показать ещё ${Math.min(ON_BOARD, left)} из ${left}`));
  };

  const metric = (cls, href, label, value, note) => h(`a.metric${cls}`, { href },
    h('div.label', label), h('div.value', n(value)), h('div.note', note));

  const feed = (items, render) => h('ul.feed', items.slice(0, IN_FEED).map(render),
    items.length > IN_FEED ? h('li.muted', h('span'), `и ещё ${items.length - IN_FEED}`) : null);

  const arrivalsBox = h('div', h('div.panel-empty', 'Загружаем прибытия'));
  const showArrivals = async () => {
    const all = await Promise.all(active.slice(0, PROBE).map(details));
    const arrivals = all
      .flatMap(t => t.stops.filter(s => !s.actual_arrival).map(s => ({ t, s, at: new Date(s.planned_arrival) })))
      .sort((a, b) => a.at - b.at);
    const late = arrivals.filter(a => a.at < now);
    const next = arrivals.filter(a => a.at >= now);
    arrivalsBox.replaceChildren(...[
      late.length ? h('div.feed-label.late', `Просрочены: ${late.length}`) : null,
      late.length ? feed(late, a => arrivalRow(a, now)) : null,
      late.length && next.length ? h('div.feed-label', 'Ближайшие') : null,
      next.length ? feed(next, a => arrivalRow(a, now)) : null,
      arrivals.length ? null : h('div.panel-empty', 'Прибытий не запланировано'),
    ].filter(Boolean));
  };

  // сначала рейсы на доске, затем прибытия; страница их не ждёт
  if (active.length) {
    showMore().catch(() => foot.replaceChildren(h('span.late', 'Не удалось загрузить рейсы, обновите страницу')));
  }
  showArrivals().catch(() => arrivalsBox.replaceChildren(h('div.panel-empty', 'Не удалось загрузить прибытия, обновите страницу')));

  return [
    h('div.page-head', h('div',
      h('h1.page-title', `Сегодня, ${now.getDate()} ${MONTHS[now.getMonth()]}`),
      h('div.page-sub', DAYS[now.getDay()]))),

    h('section.panel.metrics',
      metric(submitted.length ? '.lead' : '', '#/requests?status=submitted', 'Заявки ждут планирования', submitted.length,
        submitted.length ? `до ${L(submitted.reduce((s, r) => s + Number(r.total_max || 0), 0))}` : 'все распределены по рейсам'),
      metric(open.length ? '.alarm' : '', '#/deviations?status=open', 'Отклонения ждут решения', open.length,
        suspended ? `${suspended} ${plural(suspended, 'рейс приостановлен', 'рейса приостановлено', 'рейсов приостановлено')}` : 'приостановленных рейсов нет'),
      metric('', '#/trips?group=work', 'Рейсы в пути', count('in_progress'), 'выехали с нефтебазы'),
      metric('', '#/trips?group=work', 'Готовятся к выезду', count('approved', 'loading', 'ready'), 'утверждены, грузятся или готовы')),

    panel('Активные рейсы', active.length ? n(active.length) : null,
      active.length ? [list, foot] : h('div.panel-empty', 'Активных рейсов нет')),

    h('div.grid.two',
      panel('Прибытия на АЗС', active.length > PROBE ? `по ${PROBE} ближайшим рейсам` : null,
        arrivalsBox),
      panel('Отклонения без решения', null, open.length ? feed(open, d => pressableItem(`#/deviations/${d.id}`,
        h('div', h('div.when', time(d.registered_at)), h('div.day', day(d.registered_at))),
        h('div', { style: { minWidth: 0 } }, h('div.strong', DEVIATION_TYPE[d.type] || d.type),
          h('div.sub.clip', { title: d.description }, d.description)),
        h('div.cargo.secondary', h('span', `Рейс № ${d.trip_id}`), h('span', d.station_name || 'рейс в целом'))))
        : h('div.panel-empty', 'Все отклонения урегулированы'))),
  ];
}

const pressableItem = (href, ...children) => pressable(h('li', children), () => navigate(href));

function arrivalRow({ t, s, at }, now) {
  return pressableItem(`#/trips/${t.id}`,
    h('div', h('div.when', time(at)), h(`div.day${at < now ? '.late' : ''}`, at.toDateString() === now.toDateString() ? 'сегодня' : day(at))),
    h('div', { style: { minWidth: 0 } }, h('div.strong', s.station_name),
      h('div.sub', `Рейс № ${t.id}, `, h('span.mono', t.reg_number || '—'))),
    h('div.cargo', s.deliveries.slice(0, 3).map(x => h('span.product', productLabel(x.product_name), h('span.num', L(x.planned_volume)))),
      s.deliveries.length > 3 ? h('span.muted', `и ещё ${s.deliveries.length - 3}`) : null));
}

/** Рейс на доске: кто едет, что в цистерне, где по маршруту и что дальше. */
function boardRow(t, compartments, now) {
  const comps = compartmentsOf(t, compartments);
  const sum = key => t.loads.reduce((s, l) => s + Number(l[key] || 0), 0);
  const loaded = t.loads.some(l => l.actual_volume != null);

  return pressable(h('li',
    h('div.board-who',
      h('div.top', h('a', { href: `#/trips/${t.id}` }, `№ ${t.id}`), status(TRIP_STATUS, t.status)),
      h('div.mono', t.reg_number || '—'),
      h('div.muted.clip', { title: t.driver_name || null }, shortName(t.driver_name))),
    h('div.board-load', tanker(comps),
      h('p', h('span', loaded ? 'в цистерне' : 'по плану'),
        h('span.num', loaded ? `${n(sum('current_volume'))} из ${L(sum('actual_volume'))}` : L(sum('planned_volume'))))),
    tripTrack(t),
    h('div.board-next', nextStep(t, now))), () => navigate(`#/trips/${t.id}`));
}

function nextStep(t, now) {
  const at = (title, planned, word) => {
    const d = new Date(planned);
    const lag = now - d;
    return [h('div.strong', title), lag > 0
      ? h('div.late', `${word} на ${duration(lag)}`)
      : h('div.secondary.num', `к ${time(d)}${d.toDateString() === now.toDateString() ? '' : `, ${day(d)}`}`)];
  };
  if (t.status === 'suspended') {
    const d = t.deviations.find(x => x.status === 'open');
    return [h('div.strong', d ? DEVIATION_TYPE[d.type] || d.type : 'Рейс приостановлен'),
      h('div.late', d ? 'ждёт решения диспетчера' : 'ждёт закрытия отклонения')];
  }
  if (!t.actual_start) return at('Выезд с нефтебазы', t.planned_start, 'опоздание');
  const stops = [...t.stops].sort((a, b) => a.seq_no - b.seq_no);
  const pouring = stops.find(s => s.actual_arrival && s.deliveries.some(d => NOT_POURED.includes(d.status)));
  if (pouring) return [h('div.strong', pouring.station_name), h('div.secondary.num', `слив, прибыл ${dt(pouring.actual_arrival)}`)];
  const next = stops.find(s => !s.actual_arrival);
  if (next) return at(next.station_name, next.planned_arrival, 'опоздание');
  return [h('div.strong', 'Все АЗС пройдены'), h('div.secondary', 'рейс можно завершить')];
}

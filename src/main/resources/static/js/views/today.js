// «Сегодня» — обзор диспетчера: что ждёт решения, где сейчас рейсы, ближайшие прибытия на АЗС.

import { h, get, navigate, L, n, time, dt, TRIP_STATUS, DEVIATION_TYPE, status, panel } from '../core.js';
import { routeStrip, productLabel } from '../viz.js';

const ACTIVE = ['approved', 'loading', 'ready', 'in_progress', 'suspended'];
const MONTHS = ['января', 'февраля', 'марта', 'апреля', 'мая', 'июня', 'июля', 'августа', 'сентября', 'октября', 'ноября', 'декабря'];
const DAYS = ['воскресенье', 'понедельник', 'вторник', 'среда', 'четверг', 'пятница', 'суббота'];

export async function todayPage() {
  const [trips, submitted, deviations] = await Promise.all([
    get('/trips'), get('/requests?status=submitted'), get('/deviations'),
  ]);
  const active = trips.filter(t => ACTIVE.includes(t.status));
  const details = await Promise.all(active.map(t => get(`/trips/${t.id}`)));
  const open = deviations.filter(d => d.status === 'open');
  const moving = active.filter(t => t.status === 'in_progress');
  const preparing = active.filter(t => ['approved', 'loading', 'ready'].includes(t.status));
  const suspended = active.filter(t => t.status === 'suspended');


  // ближайшие прибытия: остановки активных рейсов без фактического прибытия
  const arrivals = details.flatMap(t => t.stops.filter(s => !s.actual_arrival).map(s => ({ t, s })))
    .sort((a, b) => new Date(a.s.planned_arrival) - new Date(b.s.planned_arrival))
    .slice(0, 6);

  const now = new Date();
  const title = `${now.getDate()} ${MONTHS[now.getMonth()]}`;

  const kpi = (cls, href, label, value, note) => h(`a.kpi${cls}`, { href },
    h('div.label', label), h('div.value', value), note ? h('div.note', note) : null);

  const tripRows = h('ul.trip-rows', details.map(t => {
    const stops = [...t.stops].sort((a, b) => a.seq_no - b.seq_no);
    const names = [String(t.depot_name || '').replace(/^Нефтебаза\s*/, ''), ...stops.map(s => s.station_name)];
    const done = 1 + stops.filter(s => s.actual_arrival).length;
    const next = t.stops.find(s => !s.actual_arrival);
    return h('li', { onclick: () => navigate(`#/trips/${t.id}`) },
      h('span.id', `№ ${t.id}`),
      status(TRIP_STATUS, t.status),
      routeStrip(names, t.actual_start ? done : 0),
      h('span.eta', next ? `${next.station_name} к ${time(next.planned_arrival)}` : 'все АЗС пройдены'));
  }));

  return [
    h('div.page-head',
      h('div', h('h1.page-title', 'Сегодня, ', title), h('div.page-sub', `${DAYS[now.getDay()]}, рейсы и заявки на текущий момент`))),
    h('div.kpis',
      kpi('.lead', '#/requests?status=submitted', 'Заявок ждут планирования', n(submitted.length),
        submitted.length ? `${L(submitted.reduce((s, r) => s + Number(r.total_max || 0), 0))} по максимуму` : 'все заявки распределены'),
      kpi('', '#/trips?group=work', 'Рейсов в пути', n(moving.length), suspended.length ? `ещё ${suspended.length} приостановлено` : 'приостановленных нет'),
      kpi('', '#/trips?group=work', 'Готовятся к выезду', n(preparing.length), 'утверждены, грузятся или готовы'),
      kpi('', '#/deviations?status=open', 'Отклонений ждут решения', n(open.length), open.length ? 'рейсы стоят до решения' : 'всё урегулировано')),
    h('div.grid.main-side',
      panel('Активные рейсы', active.length ? `${active.length}` : null,
        active.length ? tripRows : h('div.panel-empty', 'Активных рейсов нет')),
      h('div.stack',
        panel('Ближайшие прибытия', null, arrivals.length ? h('ul.arrivals', arrivals.map(({ t, s }) => {
          const d = new Date(s.planned_arrival);
          const today = d.toDateString() === now.toDateString();
          return h('li', { onclick: () => navigate(`#/trips/${t.id}`) },
            h('div', h('div.when', time(s.planned_arrival)), h('div.day', today ? 'сегодня' : dt(s.planned_arrival).split(',')[0])),
            h('div',
              h('div.what', s.station_name),
              h('div.sub', `рейс № ${t.id} · ${t.reg_number || ''}`),
              h('div', { style: { display: 'flex', gap: '12px', marginTop: '4px', flexWrap: 'wrap' } },
                s.deliveries.map(x => h('span.sub', productLabel(x.product_name), ' ', h('span.num', L(x.planned_volume)))))));
        })) : h('div.panel-empty', 'Прибытий не запланировано')),
        panel('Ждут решения', open.length ? `${open.length}` : null, open.length ? h('ul.arrivals', open.map(d => h('li', {
          onclick: () => navigate(`#/deviations/${d.id}`),
        },
          h('div', h('div.when', time(d.registered_at)), h('div.day', `№ ${d.id}`)),
          h('div', h('div.what', DEVIATION_TYPE[d.type] || d.type), h('div.sub', `рейс № ${d.trip_id} · ${d.station_name || 'рейс в целом'}`))))) : h('div.panel-empty', 'Открытых отклонений нет')))),
  ];
}

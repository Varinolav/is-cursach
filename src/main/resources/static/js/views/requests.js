// Заявки АЗС (UC-01): список, карточка с исполнением и историей, создание и изменение черновика.

import {
  h, icon, get, post, put, session, role, navigate, act, toast, confirmAction, errorCallout,
  L, n, dt, span, toLocalInput, fromLocalInput, dayAt, numOrNull,
  REQUEST_STATUS, TRIP_STATUS, DELIVERY_STATUS, status, pageHead, panel, table, facts, history, segmented,
  field, input, select, checkbox,
} from '../core.js';
import { productLabel, lineGauge } from '../viz.js';

const ORDER = ['draft', 'submitted', 'planned', 'in_progress', 'partially_done', 'done', 'cancelled'];

export async function requestsPage({ query }) {
  const all = await get('/requests');
  const current = query.status || '';
  const rows = current ? all.filter(r => r.status === current) : all;
  const station = role('station_operator');
  const dispatcher = role('dispatcher');

  const counts = Object.fromEntries(ORDER.map(s => [s, all.filter(r => r.status === s).length]));
  const options = [{ value: '', label: 'Все', count: all.length }]
    .concat(ORDER.filter(s => counts[s] > 0 || s === current).map(s => ({ value: s, label: REQUEST_STATUS[s].label, count: counts[s] })));

  const selected = new Set();
  const selCount = h('span');
  const planBtn = h('button.btn.primary', {
    type: 'button',
    onclick: () => navigate(`#/trips/plan?requests=${[...selected].join(',')}`),
  }, icon('route'), 'Спланировать рейс');
  const selectionBar = h('div.selection-bar', { hidden: true }, selCount, planBtn);
  const updateSelection = () => {
    selectionBar.hidden = selected.size === 0;
    selCount.textContent = `Выбрано заявок: ${selected.size}`;
  };

  const columns = [
    dispatcher ? {
      cls: 'w-check',
      render: r => r.status === 'submitted' ? h('input', {
        type: 'checkbox', 'aria-label': `Выбрать заявку ${r.id}`, style: { accentColor: 'var(--accent)' },
        onchange: e => {
          e.target.checked ? selected.add(r.id) : selected.delete(r.id);
          e.target.closest('tr').classList.toggle('selected', e.target.checked);
          updateSelection();
        },
      }) : null,
    } : null,
    { label: '№', render: r => h('span.id', r.id) },
    station ? null : { label: 'АЗС', render: r => r.station_name },
    { label: 'Статус', render: r => status(REQUEST_STATUS, r.status) },
    { label: 'Строк', cls: 'r', render: r => h('span.num', r.line_count) },
    { label: 'Объём', cls: 'r', render: r => h('span.num', `${n(r.total_min)} – ${L(r.total_max)}`) },
    { label: 'Подана', render: r => h('span.num.secondary', dt(r.submitted_at)) },
    { label: 'Комментарий', render: r => h('div.clip.secondary', r.comment || '') },
  ].filter(Boolean);

  return [
    pageHead({
      title: 'Заявки',
      sub: station ? 'Заявки вашей АЗС на поставку топлива'
        : dispatcher ? 'Отметьте поданные заявки, чтобы спланировать по ним рейс' : 'Заявки АЗС на поставку топлива',
      actions: station ? [h('a.btn.primary', { href: '#/requests/new' }, icon('plus'), 'Новая заявка')] : [],
    }),
    h('section.panel',
      h('div.toolbar', segmented(options, current, v => navigate(v ? `#/requests?status=${v}` : '#/requests'))),
      table(columns, rows, {
        onRow: r => navigate(`#/requests/${r.id}`),
        empty: current ? 'Заявок в этом состоянии нет' : 'Заявок пока нет',
      }),
      dispatcher ? selectionBar : null),
  ];
}

export async function requestPage({ params, rerender }) {
  const id = params[0];
  const r = await get(`/requests/${id}`);
  const station = role('station_operator');
  const actions = [];

  if (station && r.status === 'draft') {
    actions.push(h('a.btn', { href: `#/requests/${id}/edit` }, icon('edit'), 'Изменить'));
  }
  if (station && (r.status === 'draft' || r.status === 'submitted')) {
    actions.push(h('button.btn.danger', {
      type: 'button',
      onclick: () => confirmAction({
        title: `Отменить заявку № ${id}`,
        text: 'Заявка будет снята с планирования. Отменённую заявку нельзя вернуть.',
        label: 'Отменить заявку', kind: 'primary',
        run: async () => { await post(`/requests/${id}/cancel`); toast('Заявка отменена'); await rerender(); },
      }),
    }, 'Отменить'));
  }
  if (station && r.status === 'draft') {
    actions.push(h('button.btn.primary', {
      type: 'button',
      onclick: () => act(() => post(`/requests/${id}/submit`), 'Заявка подана диспетчеру', rerender),
    }, 'Подать'));
  }
  if (role('dispatcher') && r.status === 'submitted') {
    actions.push(h('a.btn.primary', { href: `#/trips/plan?requests=${id}` }, icon('route'), 'Спланировать рейс'));
  }

  const lineCols = [
    { label: 'Резервуар', render: l => h('div', productLabel(l.product_name), h('div.muted', `Резервуар № ${l.tank_number}`)) },
    { label: 'Окно приёма', render: l => h('span.num', span(l.window_start, l.window_end)) },
    {
      label: 'Объём', cls: 'r', render: l => h('div',
        h('div.num', `${n(l.min_volume)} – ${L(l.max_volume)}`),
        l.preferred_volume != null ? h('div.num.muted', `желательно ${n(l.preferred_volume)}`) : null),
    },
    {
      label: 'Исполнение', cls: 'wrap', render: l => h('div', { style: { minWidth: '160px' } },
        lineGauge({ min: l.min_volume, max: l.max_volume, accepted: l.accepted_total, inWork: l.in_work_total }),
        h('div.gauge-legend', h('span', `принято ${n(l.accepted_total)}`), h('span', `в работе ${n(l.in_work_total)}`))),
    },
    { label: '', cls: 'w-actions', render: l => l.needs_pump ? h('span.flag', 'Нужен насос') : null },
  ];

  const deliveryCols = [
    { label: 'Рейс', render: d => h('a.id', { href: `#/trips/${d.trip_id}` }, `№ ${d.trip_id}`) },
    { label: 'Рейс в состоянии', render: d => status(TRIP_STATUS, d.trip_status) },
    { label: 'Резервуар', render: d => lineTank(r, d.request_line_id) },
    { label: 'План', cls: 'r', render: d => h('span.num', L(d.planned_volume)) },
    { label: 'Отпущено', cls: 'r', render: d => h('span.num', L(d.dispensed_volume)) },
    { label: 'Принято', cls: 'r', render: d => h('span.num', L(d.accepted_volume)) },
    { label: 'Поставка', render: d => status(DELIVERY_STATUS, d.status) },
  ];

  return [
    pageHead({
      back: { href: '#/requests', label: 'Заявки' },
      title: `Заявка № ${r.id}`,
      badge: status(REQUEST_STATUS, r.status),
      sub: [r.station_name, h('span.sep', '·'), `создана ${dt(r.created_at)}`],
      actions,
    }),
    h('div.grid.main-side',
      h('div.stack',
        panel('Строки заявки', `${r.lines.length}`, table(lineCols, r.lines)),
        panel('Поставки по заявке', null, table(deliveryCols, r.deliveries, { empty: 'Заявка ещё не включена в рейс' }))),
      h('div.stack',
        panel('Сведения', null, h('div.panel-body', facts([
          ['АЗС', r.station_name],
          ['Создана', h('span.num', dt(r.created_at))],
          ['Подана', h('span.num', dt(r.submitted_at))],
          ['Комментарий', r.comment || '—'],
        ]))),
        panel('История', null, history(r.history, REQUEST_STATUS)))),
  ];
}

function lineTank(r, lineId) {
  const l = r.lines.find(x => x.id === lineId);
  return l ? h('span', `№ ${l.tank_number} · ${l.product_name}`) : '—';
}

// ---------- Создание и изменение ----------

export async function requestFormPage({ params }) {
  const id = params[0];
  const [tanksAll, products, existing] = await Promise.all([
    get('/tanks'), get('/products'), id ? get(`/requests/${id}`) : null,
  ]);
  const stationId = session.user.station_id;
  const tanks = tanksAll.filter(t => t.station_id === stationId).sort((a, b) => a.number - b.number);
  const productName = Object.fromEntries(products.map(p => [p.id, p.name]));

  if (existing && existing.status !== 'draft') {
    return [
      pageHead({ back: { href: `#/requests/${id}`, label: `Заявка № ${id}` }, title: `Заявка № ${id}` }),
      errorCallout({ message: 'Изменять можно только черновик заявки' }),
    ];
  }

  const comment = h('textarea.textarea', { rows: 2, placeholder: 'Например, пополнение АИ-92 и ДТ' }, existing?.comment || '');
  const linesBox = h('div.lines');
  const rows = [];

  const tankOptions = tanks.map(t => ({
    value: t.id,
    label: `№ ${t.number} · ${productName[t.product_id] || ''} · примет ${L(t.available_volume)}`,
  }));

  function addLine(data = {}) {
    const tank = select(tankOptions, data.tank_id ?? tanks[0]?.id);
    const min = input({ type: 'number', value: data.min_volume ?? '', min: 0 });
    const max = input({ type: 'number', value: data.max_volume ?? '', min: 0 });
    const pref = input({ type: 'number', value: data.preferred_volume ?? '', min: 0 });
    const from = input({ type: 'datetime-local', value: toLocalInput(data.window_start || dayAt(1, 8)) });
    const to = input({ type: 'datetime-local', value: toLocalInput(data.window_end || dayAt(1, 18)) });
    const pump = checkbox('Нужен насос бензовоза', !!data.needs_pump);
    const hint = h('span.hint');
    const showHint = () => {
      const t = tanks.find(x => String(x.id) === tank.value);
      hint.textContent = t ? `Вместимость ${L(t.capacity)}, остаток ${L(t.current_volume)}, замер ${dt(t.measured_at)}` : '';
    };
    tank.addEventListener('change', showHint);
    showHint();

    const card = h('div.line-card',
      h('div.line-card-head', h('span.line-no'),
        h('button.btn.ghost.sm', { type: 'button', onclick: () => { rows.splice(rows.indexOf(row), 1); card.remove(); renumber(); } }, icon('trash'), 'Убрать')),
      h('div.line-grid',
        h('label.field.span-tank', h('span', 'Резервуар'), tank, hint),
        field('Мин, л', min),
        field('Макс, л', max),
        field('Желательно, л', pref),
        field('Окно приёма с', from),
        field('по', to)),
      h('div', { style: { marginTop: '12px' } }, pump));
    const row = {
      card,
      collect: () => ({
        tank_id: Number(tank.value),
        min_volume: numOrNull(min.value),
        max_volume: numOrNull(max.value),
        preferred_volume: numOrNull(pref.value),
        window_start: fromLocalInput(from.value),
        window_end: fromLocalInput(to.value),
        needs_pump: pump.querySelector('input').checked,
      }),
    };
    rows.push(row);
    linesBox.append(card);
    renumber();
  }

  function renumber() {
    rows.forEach((r, i) => { r.card.querySelector('.line-no').textContent = `Строка ${i + 1}`; });
  }

  (existing?.lines?.length ? existing.lines : [{}]).forEach(addLine);

  const errorBox = h('div');
  const buttons = [];
  async function save(submit) {
    errorBox.replaceChildren();
    buttons.forEach(b => { b.disabled = true; });
    const body = { comment: comment.value.trim() || null, lines: rows.map(r => r.collect()) };
    let rid = id;
    try {
      if (id) await put(`/requests/${id}`, body);
      else rid = (await post('/requests', body)).id;
    } catch (e) {
      errorBox.replaceChildren(errorCallout(e));
      buttons.forEach(b => { b.disabled = false; });
      return;
    }
    if (submit) {
      try {
        await post(`/requests/${rid}/submit`);
        toast('Заявка подана диспетчеру');
      } catch (e) {
        toast(`Черновик сохранён, но не подан: ${e.message}`, true);
      }
    } else {
      toast('Черновик сохранён');
    }
    navigate(`#/requests/${rid}`);
  }
  buttons.push(
    h('button.btn', { type: 'button', onclick: () => save(false) }, 'Сохранить черновик'),
    h('button.btn.primary', { type: 'button', onclick: () => save(true) }, 'Сохранить и подать'));

  const back = id ? { href: `#/requests/${id}`, label: `Заявка № ${id}` } : { href: '#/requests', label: 'Заявки' };
  return [
    pageHead({
      back,
      title: id ? `Изменение заявки № ${id}` : 'Новая заявка',
      sub: 'Укажите резервуары, объёмы и окно, когда АЗС может принять топливо',
    }),
    tanks.length ? null : errorCallout({ message: 'У вашей АЗС нет резервуаров: обратитесь к администратору' }),
    h('div.stack',
      panel('Строки', h('button.btn.sm', { type: 'button', onclick: () => addLine() }, icon('plus'), 'Добавить строку'),
        h('div.panel-body', linesBox)),
      panel('Комментарий', null, h('div.panel-body', comment)),
      errorBox,
      h('div.actions', { style: { justifyContent: 'flex-end' } }, h('a.btn.ghost', { href: back.href }, 'Отмена'), buttons)),
  ];
}

// Рейсы: планирование (UC-01) и исполнение с приёмкой топлива (UC-02).

import {
  h, icon, get, post, put, session, role, navigate, act, toast, modal, confirmAction, errorCallout,
  L, n, kg, dt, span, plural, shortName, limited, dataTable, clip, toLocalInput, fromLocalInput, dayAt, numOrNull,
  TRIP_STATUS, DELIVERY_STATUS, DEVIATION_STATUS, DEVIATION_TYPE, DISCHARGE_MODE, RESIDUAL,
  status, pageHead, panel, table, facts, history, segmented, field, input, select,
} from '../core.js';
import { productLabel, truckDiagram, truckLegend, routeStrip, compartmentsOf } from '../viz.js';

const ACTIVE = ['approved', 'loading', 'ready', 'in_progress', 'suspended'];

// ---------- Список ----------

export async function tripsPage({ query }) {
  const all = await get('/trips');
  const groups = {
    '': ['Все', () => true],
    work: ['В работе', t => t.status === 'draft' || ACTIVE.includes(t.status)],
    completed: ['Завершённые', t => t.status === 'completed'],
    cancelled: ['Отменённые', t => t.status === 'cancelled'],
  };
  const current = groups[query.group] ? query.group : '';
  const rows = all.filter(groups[current][1]);
  const options = Object.entries(groups).map(([value, [label, fn]]) => ({ value, label, count: all.filter(fn).length }));

  const sub = {
    dispatcher: 'Все рейсы бензовозов',
    admin: 'Все рейсы бензовозов',
    depot_operator: 'Рейсы, которые загружаются на вашей нефтебазе',
    driver: 'Рейсы, на которые вы назначены',
    station_operator: 'Рейсы с остановкой на вашей АЗС',
  }[session.user.role];

  const columns = [
    { label: '№', render: t => h('span.id', t.id), sort: t => t.id },
    { label: 'Статус', render: t => status(TRIP_STATUS, t.status), sort: t => Object.keys(TRIP_STATUS).indexOf(t.status) },
    {
      label: 'Отклонения', sort: t => Number(t.open_deviations),
      render: t => Number(t.open_deviations) > 0 ? h('span.status.t-bad', `${t.open_deviations} без решения`) : h('span.muted', '—'),
    },
    { label: 'Время по плану', render: t => h('span.num', span(t.planned_start, t.planned_end)), sort: t => Date.parse(t.planned_start) },
    {
      label: 'Бензовоз и водитель', sort: t => t.reg_number,
      render: t => h('div', h('div.mono', t.reg_number || '—'), h('div.muted.clip', { title: t.driver_name || null }, shortName(t.driver_name))),
    },
    { label: 'Маршрут', render: listStrip },
  ];

  return [
    pageHead({
      title: 'Рейсы',
      sub,
      actions: role('dispatcher') ? [h('a.btn.primary', { href: '#/trips/plan' }, icon('route'), 'Спланировать рейс')] : [],
    }),
    dataTable({
      key: 'trips', filter: current, columns, rows,
      toolbar: segmented(options, current, v => navigate(v ? `#/trips?group=${v}` : '#/trips')),
      search: t => [t.id, t.reg_number, t.driver_name, t.depot_name, t.route].join(' '),
      placeholder: 'Номер, водитель, АЗС',
      onRow: t => navigate(`#/trips/${t.id}`), empty: 'Рейсов нет',
    }),
  ];
}

// ---------- Планирование ----------

export async function planPage({ query }) {
  const [requests, depots, trucks, drivers] = await Promise.all([
    get('/requests?status=submitted'), get('/depots'), get('/trucks'), get('/drivers'),
  ]);
  const preselected = new Set(String(query.requests || '').split(',').filter(Boolean).map(Number));
  const chosen = new Set(requests.filter(r => preselected.has(r.id)).map(r => r.id));

  const depot = select(depots.map(d => ({ value: d.id, label: d.name })), depots[0]?.id);
  const start = input({ type: 'datetime-local', value: toLocalInput(dayAt(1, 6)) });
  const truck = select([{ value: '', label: 'Подобрать автоматически' }]);
  const driver = select([{ value: '', label: 'Подобрать автоматически' }]
    .concat(drivers.map(d => ({ value: d.id, label: d.full_name }))));
  const truckHint = h('span.hint');

  async function refreshTrucks() {
    const keep = truck.value;
    const from = fromLocalInput(start.value);
    let free = null;
    if (from) {
      const to = new Date(new Date(from).getTime() + 12 * 3600e3).toISOString();
      try {
        free = new Set((await get(`/trucks/available?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`)).map(t => t.truck_id));
      } catch { free = null; }
    }
    truck.replaceChildren(h('option', { value: '' }, 'Подобрать автоматически'),
      ...trucks.filter(t => t.available).map(t => {
        const busy = free && !free.has(t.id);
        const extra = [`${n(t.total_capacity)} л`, t.has_pump ? 'насос' : null, t.has_meter ? 'счётчик' : null, busy ? 'занят' : null].filter(Boolean).join(', ');
        return h('option', { value: t.id, disabled: busy }, `${t.reg_number} · ${extra}`);
      }));
    truck.value = keep && [...truck.options].some(o => o.value === keep && !o.disabled) ? keep : '';
    truckHint.textContent = free ? `Свободно на 12 часов от начала: ${free.size} из ${trucks.filter(t => t.available).length}` : '';
  }
  start.addEventListener('change', refreshTrucks);
  await refreshTrucks();

  const reqCols = [
    {
      cls: 'w-check', render: r => h('input', {
        type: 'checkbox', checked: chosen.has(r.id), 'aria-label': `Заявка ${r.id}`,
        onchange: e => {
          e.target.checked ? chosen.add(r.id) : chosen.delete(r.id);
          e.target.closest('tr').classList.toggle('selected', e.target.checked);
          updateChosen();
        },
      }),
    },
    { label: '№', render: r => h('span.id', r.id), sort: r => r.id },
    { label: 'АЗС', render: r => h('div.clip', { title: r.station_name }, r.station_name), sort: r => r.station_name },
    { label: 'Строк', cls: 'r', render: r => h('span.num', r.line_count), sort: r => Number(r.line_count) },
    { label: 'Объём', cls: 'r', render: r => h('span.num', `${n(r.total_min)} – ${L(r.total_max)}`), sort: r => Number(r.total_max) },
    { label: 'Подана', render: r => h('span.num.secondary', dt(r.submitted_at)), sort: r => Date.parse(r.submitted_at) },
    { label: 'Комментарий', render: r => clip(r.comment) },
  ];

  const chosenText = h('p.secondary');
  function updateChosen() {
    const list = requests.filter(r => chosen.has(r.id));
    const sum = k => list.reduce((s, r) => s + Number(r[k] || 0), 0);
    chosenText.textContent = list.length
      ? `Выбрано заявок: ${list.length}, ${n(sum('total_min'))} – ${L(sum('total_max'))}`
      : 'Отметьте заявки, которые войдут в рейс';
  }
  updateChosen();

  const errorBox = h('div');
  const submit = h('button.btn.primary', {
    type: 'button',
    onclick: async () => {
      errorBox.replaceChildren();
      submit.disabled = true;
      try {
        const res = await post('/trips/plan', {
          request_ids: [...chosen],
          depot_id: Number(depot.value),
          start: fromLocalInput(start.value),
          truck_id: truck.value ? Number(truck.value) : null,
          driver_id: driver.value ? Number(driver.value) : null,
        });
        toast(`Сформирован черновик рейса № ${res.trip_id}`);
        navigate(`#/trips/${res.trip_id}`);
      } catch (e) {
        errorBox.replaceChildren(errorCallout(e));
      } finally {
        submit.disabled = false;
      }
    },
  }, 'Сформировать план');

  return [
    pageHead({
      back: { href: '#/trips', label: 'Рейсы' },
      title: 'Планирование рейса',
      sub: 'План распределит заявки по отсекам и проверит вместимость, правила наполнения, нагрузку на оси и окна приёма',
    }),
    h('div.grid.main-side',
      dataTable({
        key: 'plan', columns: reqCols, fill: false, size: 20,
        rows: [...requests].sort((a, b) => preselected.has(b.id) - preselected.has(a.id)),
        toolbar: h('h2.strong', { style: { fontSize: '15px' } }, 'Поданные заявки'),
        search: r => [r.id, r.station_name, r.comment].join(' '), placeholder: 'Номер, АЗС',
        rowClass: r => chosen.has(r.id) ? 'selected' : '',
        empty: 'Нет заявок, ожидающих планирования',
      }),
      h('div.stack.side.plan-side.sticky',
        panel('Параметры рейса', null, h('div.panel-body.form',
          field('Нефтебаза', depot),
          field('Начало рейса', start),
          h('label.field', h('span', 'Бензовоз'), truck, truckHint),
          field('Водитель', driver))),
        h('div.stack', { style: { gap: '12px' } }, chosenText, submit, errorBox))),
  ];
}

// ---------- Карточка рейса ----------

export async function tripPage({ params, rerender }) {
  const id = params[0];
  const [t, compartments] = await Promise.all([get(`/trips/${id}`), get('/compartments')]);
  const u = session.user;
  const st = t.status;
  const running = st === 'in_progress';
  const actions = [];
  const redo = () => rerender();

  // --- действия по роли ---
  if (role('dispatcher')) {
    if (st === 'draft') {
      actions.push(h('button.btn.primary', {
        type: 'button', onclick: () => act(() => post(`/trips/${id}/approve`), 'План рейса утверждён', redo),
      }, icon('check'), 'Утвердить план'));
    }
    if (st === 'draft' || st === 'approved') {
      actions.push(h('button.btn.danger', {
        type: 'button', onclick: () => confirmAction({
          title: `Отменить рейс № ${id}`,
          text: 'Заявки рейса вернутся к планированию.',
          label: 'Отменить рейс',
          run: async () => { await post(`/trips/${id}/cancel`); toast('Рейс отменён'); await redo(); },
        }),
      }, 'Отменить рейс'));
    }
    if (running || st === 'suspended') {
      actions.push(h('button.btn.primary', { type: 'button', onclick: () => completeDialog(t, redo) }, 'Завершить рейс'));
    }
  }
  if (role('depot_operator')) {
    if (st === 'approved') {
      actions.push(h('button.btn.primary', {
        type: 'button', onclick: () => act(() => post(`/trips/${id}/start-loading`), 'Загрузка начата', redo),
      }, 'Начать загрузку'));
    }
    if (st === 'loading') {
      actions.push(h('button.btn.primary', {
        type: 'button', onclick: () => act(() => post(`/trips/${id}/confirm-loading`), 'Загрузка подтверждена, рейс готов к выезду', redo),
      }, icon('check'), 'Подтвердить загрузку'));
    }
  }
  if (role('driver') && st === 'ready') {
    actions.push(h('button.btn.primary', {
      type: 'button', onclick: () => act(() => post(`/trips/${id}/depart`), 'Выезд отмечен', redo),
    }, icon('arrow'), 'Выехать'));
  }
  if (role('depot_operator', 'driver', 'station_operator') && ACTIVE.includes(st)) {
    actions.unshift(h('button.btn', { type: 'button', onclick: () => deviationDialog(t, redo) }, icon('alert'), 'Сообщить об отклонении'));
  }

  // --- цистерна ---
  const comps = compartmentsOf(t, compartments);
  const sum = (k) => t.loads.reduce((s, l) => s + Number(l[k] || 0), 0);
  const anyActual = t.loads.some(l => l.actual_volume != null);
  const anyCurrent = anyActual && t.loads.some(l => l.current_volume != null);

  const truckPanel = h('section.panel',
    h('div.stats',
      stat('По плану', L(sum('planned_volume'))),
      stat('Загружено', anyActual ? L(sum('actual_volume')) : '—'),
      stat('В цистерне сейчас', anyCurrent ? L(sum('current_volume')) : '—'),
      stat('Вместимость', L(comps.reduce((s, c) => s + Number(c.capacity || 0), 0)))),
    h('div.truck-panel', truckDiagram(comps), truckLegend(comps)));

  // --- загрузка ---
  const editLoads = role('depot_operator') && st === 'loading';
  const loadCols = [
    { label: 'Отсек', render: l => h('span.id', `№ ${l.compartment_number}`) },
    { label: 'Продукт', render: l => productLabel(l.product_name, l.product_id) },
    { label: 'Слив', render: l => DISCHARGE_MODE[l.discharge_mode] || l.discharge_mode || '—' },
    { label: 'Вместимость', cls: 'r', render: l => h('span.num', L(l.capacity)) },
    { label: 'План', cls: 'r', render: l => h('span.num', L(l.planned_volume)) },
    {
      label: 'Факт', cls: 'r', render: l => editLoads ? loadInput(t, l, redo) : h('span.num', L(l.actual_volume)),
    },
    { label: 'Сейчас', cls: 'r', render: l => h('span.num', L(l.current_volume)) },
  ];

  // --- маршрут ---
  const routePanel = panel('Маршрут', `${t.stops.length} ${plural(t.stops.length, 'остановка', 'остановки', 'остановок')}`,
    t.stops.length ? t.stops.map(s => stopBlock(t, s, u, running, redo)) : h('div.panel-empty', 'Остановок нет'));

  // --- сбоку ---
  const info = panel('Сведения', null, h('div.panel-body', facts([
    ['Масса', h('span.num', `${n(t.curb_mass)} – ${kg(t.max_gross_mass)}`)],
    ['Оснащение', t.has_pump || t.has_meter
      ? h('span.flags', t.has_pump ? h('span.flag', 'насос') : null, t.has_meter ? h('span.flag', 'счётчик') : null) : 'нет'],
    ['План', h('span.num', span(t.planned_start, t.planned_end))],
    ['Факт', h('span.num', t.actual_start ? span(t.actual_start, t.actual_end) : '—')],
    t.residual_action ? ['Остаток', RESIDUAL[t.residual_action] || t.residual_action] : null,
  ])));

  const violations = t.violations?.length ? h('div.callout.warn',
    h('strong', 'Проверка плана нашла нарушения'),
    h('ul', t.violations.map(v => h('li', h('span.mono', v.rule_code), ' ', v.details)))) : null;

  const devPanel = panel('Отклонения', null,
    table([
      { label: 'Тип', cls: 'wrap', render: d => DEVIATION_TYPE[d.type] || d.type },
      { label: 'Статус', render: d => status(DEVIATION_STATUS, d.status) },
    ], t.deviations, { onRow: d => navigate(`#/deviations/${d.id}`), empty: 'Отклонений нет' }));

  return [
    pageHead({
      back: { href: '#/trips', label: 'Рейсы' },
      title: `Рейс № ${t.id}`,
      badge: status(TRIP_STATUS, st),
      sub: [h('span.mono', t.reg_number || '—'), h('span.sep', '·'), t.driver_name || 'водитель не назначен', h('span.sep', '·'), t.depot_name],
      actions,
    }),
    st === 'suspended' ? h('div.callout.bad',
      h('strong', 'Рейс приостановлен'), 'Операции продолжатся после решения диспетчера по отклонению') : null,
    h('div.grid.main-side', truckPanel, h('div.stack.side', violations, info, devPanel)),
    editLoads ? null : routePanel,
    h('div.grid.main-side',
      h('div.stack',
        panel('Загрузка по отсекам', editLoads ? 'Введите фактический объём каждого отсека' : null, table(loadCols, t.loads, { empty: 'Отсеки не распределены' })),
        editLoads ? routePanel : null),
      h('div.stack.side', panel('История', null, history(t.history, { ...TRIP_STATUS, ...DELIVERY_STATUS })))),
  ];
}

/**
 * Полоса маршрута в списке. В строке списка нет отметок о прибытии, поэтому для рейсов
 * в пути пройденные АЗС уточняются по карточке рейса.
 */
function listStrip(t) {
  const stations = String(t.route || '').split('→').map(x => x.trim()).filter(Boolean);
  const done = t.status === 'completed' ? stations.length + 1 : (t.actual_start ? 1 : 0);
  const box = h('div', routeStrip(t.depot_name, stations, done));
  if (['in_progress', 'suspended'].includes(t.status)) {
    // к моменту запроса строка уже на экране; если её успели пролистать, запрос не нужен
    setTimeout(() => limited(() => (box.isConnected ? get(`/trips/${t.id}`) : Promise.reject()))
      .then(full => box.replaceChildren(routeStrip(t.depot_name, stations, 1 + full.stops.filter(s => s.actual_arrival).length)))
      .catch(() => {}), 50);
  }
  return box;
}

function stat(label, value) {
  return h('div.stat', h('div.label', label), h('div.value', value));
}

function loadInput(t, l, redo) {
  const inp = input({ type: 'number', value: l.actual_volume ?? l.planned_volume ?? '', class: 'sm', 'aria-label': `Факт отсека ${l.compartment_number}` });
  const save = h('button.btn.sm', {
    type: 'button',
    onclick: () => act(() => put(`/trips/${t.id}/loads/${l.id}`, { volume: numOrNull(inp.value) }), `Отсек № ${l.compartment_number}: факт сохранён`, redo),
  }, 'Сохранить');
  return h('div', { style: { display: 'inline-flex', gap: '8px', alignItems: 'center' } }, inp, save);
}

function stopBlock(t, s, u, running, redo) {
  const arrived = !!s.actual_arrival;
  const myStation = role('station_operator') && s.station_id === u.station_id;
  const driver = role('driver');
  // колонка действий появляется сразу у всех остановок, если действие есть хотя бы в одной
  const ctx = { myStation, driver, running, redo };
  const hasActions = t.stops.some(x => x.deliveries.some(d =>
    deliveryAction(t, d, { ...ctx, myStation: role('station_operator') && x.station_id === u.station_id })));

  const head = h('div.stop-head',
    h('div',
      h('div.stop-name', s.station_name),
      h('div.stop-meta', s.address, h('span.sep', '·'),
        h('span.num', arrived ? `прибыл ${dt(s.actual_arrival)}` : `прибытие по плану ${dt(s.planned_arrival)}`))),
    driver && running && !arrived ? h('button.btn.sm.primary', {
      type: 'button', onclick: () => act(() => post(`/stops/${s.id}/arrive`), `Прибытие на ${s.station_name} отмечено`, redo),
    }, 'Отметить прибытие') : null);

  const cols = [
    {
      label: 'Продукт', render: d => h('div', productLabel(d.product_name),
        h('div.muted', `отсек № ${d.compartment_number} → резервуар № ${d.tank_number}${d.needs_pump ? ', насос' : ''}`)),
    },
    { label: 'План', cls: 'r', render: d => h('span.num', L(d.planned_volume)) },
    { label: 'Отпущено', cls: 'r', render: d => h('span.num', L(d.dispensed_volume)) },
    { label: 'Принято', cls: 'r', render: d => h('span.num', L(d.accepted_volume)) },
    { label: 'Состояние', render: d => status(DELIVERY_STATUS, d.status) },
    hasActions ? { label: '', cls: 'r', render: d => deliveryAction(t, d, ctx) } : null,
  ].filter(Boolean);

  return h(`div.stop${arrived ? '.arrived' : ''}${hasActions ? '.has-actions' : ''}`,
    h('div.stop-no', s.seq_no),
    h('div', head, h('div.deliveries', table(cols, s.deliveries, { empty: 'Поставок нет' }))));
}

function deliveryAction(t, d, { myStation, driver, running, redo }) {
  if (myStation && d.status === 'arrived') {
    return h('button.btn.sm.primary', {
      type: 'button',
      onclick: () => confirmAction({
        title: 'Допуск к сливу',
        text: `Резервуар № ${d.tank_number} (${d.product_name}) может принять ${L(d.tank_available)} по последнему замеру. Планируется слить ${L(d.planned_volume)}.`,
        label: 'Допустить к сливу',
        run: async () => { await post(`/deliveries/${d.id}/admit`); toast('Слив допущен'); await redo(); },
      }),
    }, 'Допустить');
  }
  if (myStation && d.status === 'measured') {
    return h('button.btn.sm.primary', { type: 'button', onclick: () => volumeDialog({
      title: 'Приёмка топлива',
      text: `Отпущено ${L(d.dispensed_volume)} ${d.product_name} в резервуар № ${d.tank_number}. Укажите объём, принятый по замеру АЗС.`,
      label: 'Принять',
      value: d.dispensed_volume,
      run: async v => { await post(`/deliveries/${d.id}/accept`, { volume: v }); toast('Приёмка зарегистрирована'); await redo(); },
    }) }, 'Принять');
  }
  if (driver && running && d.status === 'admitted') {
    return h('button.btn.sm.primary', {
      type: 'button', onclick: () => act(() => post(`/deliveries/${d.id}/start`), 'Слив начат', redo),
    }, 'Начать слив');
  }
  if (driver && running && d.status === 'discharging') {
    return h('button.btn.sm.primary', { type: 'button', onclick: () => volumeDialog({
      title: 'Завершение слива',
      text: `Отсек № ${d.compartment_number}, ${d.product_name}, по плану ${L(d.planned_volume)}. Укажите отпущенный объём.`,
      label: 'Завершить слив',
      value: d.planned_volume,
      run: async v => {
        const res = await post(`/deliveries/${d.id}/finish`, { volume: v });
        await redo();
        if (!res.movement_allowed) {
          modal({
            title: 'Дальнейшее движение недопустимо',
            body: h('div.callout.warn', h('strong', 'После слива нарушены условия перевозки'),
              h('ul', res.warnings.map(w => h('li', w)))),
            actions: [{ label: 'Сообщить об отклонении', kind: 'primary', onClick: () => deviationDialog(t, redo, d.id) }, { label: 'Закрыть' }],
          });
        } else {
          toast('Слив завершён');
        }
      },
    }) }, 'Завершить слив');
  }
  return null;
}

function volumeDialog({ title, text, label, value, run }) {
  const v = input({ type: 'number', value: value ?? '', min: 0 });
  modal({
    title,
    body: h('div', h('p.secondary', text), h('div', { style: { marginTop: '16px' } }, field('Объём, л', v))),
    actions: [{ label: 'Отмена', kind: 'ghost' }, { label, kind: 'primary', onClick: () => run(numOrNull(v.value)) }],
  });
}

function completeDialog(t, redo) {
  const opts = Object.entries(RESIDUAL).map(([value, label], i) => h('label.radio-card',
    h('input', { type: 'radio', name: 'residual', value, checked: i === 0 }),
    h('div', label, h('small', value === 'no_residual' ? 'Все отсеки пусты после слива' : 'Оставшееся топливо возвращается и оприходуется на нефтебазе'))));
  modal({
    title: `Завершение рейса № ${t.id}`,
    body: h('div', h('p.secondary', 'Процедура проверит, что все поставки отработаны и отклонения закрыты.'),
      h('div.radio-list', { style: { marginTop: '16px' } }, opts)),
    actions: [{ label: 'Отмена', kind: 'ghost' }, {
      label: 'Завершить рейс', kind: 'primary',
      onClick: async () => {
        const value = opts.map(o => o.querySelector('input')).find(i => i.checked)?.value;
        await post(`/trips/${t.id}/complete`, { residual_action: value });
        toast('Рейс завершён');
        await redo();
      },
    }],
  });
}

/** Регистрация отклонения участником рейса (FR-26). */
export function deviationDialog(t, redo, deliveryId) {
  const u = session.user;
  const type = select(Object.entries(DEVIATION_TYPE).map(([value, label]) => ({ value, label })), 'insufficient_space');
  const deliveries = t.stops.flatMap(s => s.deliveries.map(d => ({ ...d, station: s.station_name, stationId: s.station_id })))
    .filter(d => !role('station_operator') || d.stationId === u.station_id);
  const delivery = select([{ value: '', label: 'Рейс в целом' }].concat(deliveries.map(d => ({
    value: d.id, label: `${d.station} · отсек № ${d.compartment_number} · ${d.product_name} · ${L(d.planned_volume)}`,
  }))), deliveryId ?? '');
  const text = h('textarea.textarea', { rows: 3, placeholder: 'Фактические данные, например: в резервуаре 3 есть место только для 4000 л' });
  modal({
    title: `Отклонение по рейсу № ${t.id}`,
    body: h('div.form', field('Тип', type), field('Поставка', delivery), field('Описание', text),
      h('p.muted', 'Выполняемый рейс будет приостановлен до решения диспетчера.')),
    actions: [{ label: 'Отмена', kind: 'ghost' }, {
      label: 'Зарегистрировать', kind: 'primary',
      onClick: async () => {
        const res = await post('/deviations', {
          trip_id: t.id, delivery_id: delivery.value ? Number(delivery.value) : null,
          type: type.value, description: text.value.trim(),
        });
        toast(`Отклонение № ${res.id} зарегистрировано`);
        await redo();
      },
    }],
  });
}

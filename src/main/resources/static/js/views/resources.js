// Резервуары АЗС (замер оператором, FR-07; справочник администратора) и нефтебазы с запасами продуктов.

import {
  h, icon, get, put, session, role, modal, toast,
  L, n, dec, dt, numOrNull, pageHead, panel, table, field, input, facts, dataTable, segmented, navigate,
  matcher, searchInput, portion,
} from '../core.js';
import { productLabel, productColor, tankGauge } from '../viz.js';
import { recordDialog } from './catalog.js';

// ---------- Резервуары ----------

export async function tanksPage({ query, rerender }) {
  const [tanksAll, stations, products] = await Promise.all([get('/tanks'), get('/stations'), get('/products')]);
  const station = role('station_operator');
  const admin = role('admin');
  const pName = Object.fromEntries(products.map(p => [p.id, p.name]));
  const tanks = station ? tanksAll.filter(t => t.station_id === session.user.station_id) : tanksAll;
  const byStation = Object.fromEntries(stations.map(s => [s.id, s]));
  const stationName = t => byStation[t.station_id]?.name || 'АЗС не указана';

  const tankFields = [
    { key: 'station_id', label: 'АЗС', type: 'select', options: stations.map(s => ({ value: s.id, label: s.name })) },
    { key: 'product_id', label: 'Продукт', type: 'select', options: products.map(p => ({ value: p.id, label: p.name })) },
    { key: 'number', label: 'Номер резервуара', type: 'number' },
    { key: 'capacity', label: 'Вместимость, л', type: 'number' },
    { key: 'current_volume', label: 'Остаток, л', type: 'number' },
    { key: 'available_volume', label: 'Можно принять, л', type: 'number' },
  ];
  const edit = t => recordDialog({
    title: t ? `Резервуар № ${t.number}` : 'Новый резервуар',
    fields: tankFields, value: t || {}, path: '/tanks', id: t?.id, onDone: rerender,
  });

  const columns = [
    { label: 'Резервуар', render: t => h('span.id', `№ ${t.number}`) },
    { label: 'Продукт', render: t => productLabel(pName[t.product_id], t.product_id) },
    {
      label: 'Уровень', render: t => h('div', { style: { minWidth: '208px' } },
        tankGauge({ capacity: t.capacity, current: t.current_volume, available: t.available_volume, product: pName[t.product_id], productId: t.product_id }),
        h('div.gauge-legend', h('span', `остаток ${n(t.current_volume)}`), h('span', `примет ${n(t.available_volume)}`))),
    },
    { label: 'Вместимость', cls: 'r', render: t => h('span.num', L(t.capacity)) },
    { label: 'Замер', render: t => h('span.num.secondary', dt(t.measured_at)) },
    station ? {
      label: '', cls: 'w-actions',
      render: t => h('button.btn.sm', { type: 'button', onclick: () => measureDialog(t, pName[t.product_id], rerender) }, icon('ruler'), 'Замер'),
    } : null,
  ].filter(Boolean);

  // резервуары одной АЗС идут подряд под её названием
  const sorted = [...tanks].sort((a, b) => stationName(a).localeCompare(stationName(b), 'ru', { numeric: true })
    || a.station_id - b.station_id || a.number - b.number);
  const present = products.filter(p => tanks.some(t => t.product_id === p.id));
  const current = present.some(p => String(p.id) === query.product) ? query.product : '';
  const rows = current ? sorted.filter(t => String(t.product_id) === current) : sorted;
  const options = [{ value: '', label: 'Все', count: tanks.length }]
    .concat(present.map(p => ({ value: p.id, label: p.name, count: tanks.filter(t => t.product_id === p.id).length })));

  return [
    pageHead({
      title: 'Резервуары',
      sub: station ? 'Укажите остаток и сколько резервуар может принять: по этим данным планируется доставка' : 'Остатки и свободный объём резервуаров АЗС по последнему замеру',
      actions: [
        h('div.legend', { style: { margin: '8px 8px 0 0' } },
          h('span', h('span.swatch', { style: { background: 'var(--text-3)' } }), 'остаток'),
          h('span', h('span.swatch.free'), 'можно принять')),
        admin ? h('button.btn.primary', { type: 'button', onclick: () => edit(null) }, icon('plus'), 'Новый резервуар') : null,
      ],
    }),
    dataTable({
      key: 'tanks', filter: current, columns, rows,
      toolbar: tanks.length > 10 && present.length > 1 ? segmented(options, current, v => navigate(v ? `#/tanks?product=${v}` : '#/tanks')) : null,
      search: t => [stationName(t), byStation[t.station_id]?.address, pName[t.product_id]].join(' '),
      placeholder: 'АЗС, адрес, продукт',
      group: t => ({
        key: t.station_id,
        node: h('div.group-row', h('span.strong', stationName(t)), h('span.secondary', byStation[t.station_id]?.address)),
      }),
      onRow: admin ? t => edit(t) : null, empty: 'Резервуаров нет',
    }),
  ];
}

function measureDialog(t, productName, rerender) {
  const current = input({ type: 'number', value: t.current_volume ?? '', min: 0 });
  const available = input({ type: 'number', value: t.available_volume ?? '', min: 0 });
  const suggest = () => {
    const c = numOrNull(current.value);
    if (c !== null) available.value = Math.max(0, Math.round(Number(t.capacity) * 0.95 - c));
  };
  modal({
    title: `Замер резервуара № ${t.number}`,
    body: h('div.form',
      h('p.secondary', `${productName}, вместимость ${L(t.capacity)}. Последний замер ${dt(t.measured_at)}.`),
      h('div.form-row', field('Остаток, л', current), field('Можно принять, л', available)),
      h('div', h('button.btn.sm', { type: 'button', onclick: suggest }, 'Рассчитать: 95 % вместимости минус остаток'))),
    actions: [{ label: 'Отмена', kind: 'ghost' }, {
      label: 'Сохранить замер', kind: 'primary',
      onClick: async () => {
        await put(`/tanks/${t.id}/measurement`, { current_volume: numOrNull(current.value), available_volume: numOrNull(available.value) });
        toast(`Замер резервуара № ${t.number} сохранён`);
        await rerender();
      },
    }],
  });
}

// ---------- Нефтебазы ----------

export async function depotsPage({ rerender }) {
  const [depots, products] = await Promise.all([get('/depots'), get('/products')]);
  const admin = role('admin');
  const pName = Object.fromEntries(products.map(p => [p.id, p.name]));
  const mine = session.user.depot_id;
  const ordered = [...depots].sort((a, b) => (b.id === mine) - (a.id === mine) || a.name.localeCompare(b.name));
  const maxStock = Math.max(1, ...depots.flatMap(d => d.stock.map(s => Number(s.available_volume) || 0)));

  const fields = [
    { key: 'name', label: 'Название' },
    { key: 'address', label: 'Адрес' },
    { key: 'latitude', label: 'Широта', type: 'number' },
    { key: 'longitude', label: 'Долгота', type: 'number' },
    {
      key: 'stock', label: 'Запас продуктов', type: 'pairs', pairKey: 'product_id', pairValue: 'available_volume',
      pairLabel: 'Объём, л', addLabel: 'Добавить продукт', options: products.map(p => ({ value: p.id, label: p.name })),
    },
  ];
  const edit = d => recordDialog({
    title: d ? d.name : 'Новая нефтебаза', fields, value: d || {}, path: '/depots', id: d?.id, onDone: rerender,
  });

  const card = d => {
    const stock = [...d.stock].sort((a, b) => Number(b.available_volume) - Number(a.available_volume));
    return panel(d.name,
      admin ? h('button.btn.sm', { type: 'button', onclick: () => edit(d) }, icon('edit'), 'Изменить')
        : (d.id === mine ? h('span.meta', 'ваша нефтебаза') : null),
      h('div.panel-body', facts([
        ['Адрес', d.address],
        ['Координаты', d.latitude != null ? h('span.num', `${dec(d.latitude, 3)}; ${dec(d.longitude, 3)}`) : '—'],
      ])),
      table([
        { label: 'Продукт', render: s => productLabel(pName[s.product_id], s.product_id) },
        {
          label: 'Запас', render: s => h('div.gauge-bar', { style: { minWidth: '96px' } },
            h('i', { style: { width: `${Math.min(100, Number(s.available_volume) / maxStock * 100)}%`, background: productColor(pName[s.product_id], s.product_id) } })),
        },
        { label: '', cls: 'r', render: s => h('span.num', L(s.available_volume)) },
      ], stock, { empty: 'Запасов нет' }));
  };

  // при большом числе нефтебаз — поиск и показ порциями
  const find = matcher(ordered, d => [d.name, d.address].join(' '));
  const box = h('div.page-list');
  const draw = q => {
    const found = find(q);
    box.replaceChildren(...(found.length ? portion(found, card, 12, h('div.grid.cards')) : [h('div.empty-page', 'Нефтебаз не найдено')]));
  };
  draw('');

  return [
    pageHead({
      title: 'Нефтебазы',
      sub: 'Запасы продуктов, доступные для загрузки бензовозов',
      actions: [
        ordered.length > 6 ? searchInput('Название, адрес', '', draw) : null,
        admin ? h('button.btn.primary', { type: 'button', onclick: () => edit(null) }, icon('plus'), 'Новая нефтебаза') : null,
      ],
    }),
    box,
  ];
}

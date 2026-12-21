// Справочники администратора (FR-03, FR-04): АЗС, продукты, парк бензовозов с осями, отсеками и правилами
// наполнения, пользователи. Общая форма создания и изменения записи.

import {
  h, icon, get, post, put, del, role, navigate, toast, modal, confirmAction, errorCallout,
  L, n, kg, dec, numOrNull, ROLE, FILL_PURPOSE, pageHead, panel, table, field, input, select, checkbox,
  dataTable, segmented, plural,
} from '../core.js';
import { productLabel, truckDiagram } from '../viz.js';

// ---------- Форма записи ----------

/**
 * fields: [{key, label, type: text|password|textarea|number|select|checkbox|multi|pairs, options, nullable,
 *           hint, placeholder, pairKey, pairValue, pairLabel}]
 */
function buildForm(fields, value) {
  const getters = [];
  const rows = fields.map(f => {
    const v = value[f.key];
    let control, read;
    switch (f.type) {
      case 'number':
        control = input({ type: 'number', value: v ?? '', step: 'any', placeholder: f.placeholder });
        read = () => numOrNull(control.value);
        break;
      case 'password':
        control = input({ type: 'password', autocomplete: 'new-password', placeholder: f.placeholder });
        read = () => control.value || null;
        break;
      case 'textarea':
        control = h('textarea.textarea', { rows: 3 }, v ?? '');
        read = () => control.value.trim() || null;
        break;
      case 'select': {
        const opts = (f.nullable ? [{ value: '', label: f.nullable === true ? '—' : f.nullable }] : []).concat(f.options);
        control = select(opts, v ?? (f.nullable ? '' : opts[0]?.value));
        read = () => (control.value === '' ? null : (f.string ? control.value : Number(control.value)));
        break;
      }
      case 'checkbox':
        control = checkbox(f.text || f.label, v ?? f.default ?? false);
        read = () => control.querySelector('input').checked;
        break;
      case 'multi': {
        const set = new Set(v || []);
        control = h('div.checks', f.options.map(o => checkbox(o.label, set.has(o.value), { value: o.value })));
        read = () => [...control.querySelectorAll('input:checked')].map(i => Number(i.value));
        break;
      }
      case 'pairs': {
        const list = h('div.pairs');
        const addPair = (p = {}) => {
          const k = select(f.options, p[f.pairKey] ?? f.options[0]?.value);
          const val = input({ type: 'number', value: p[f.pairValue] ?? '', step: 'any', placeholder: f.pairLabel });
          const row = h('div.pair', k, val, h('button.btn.ghost.icon-only', { type: 'button', 'aria-label': 'Убрать', onclick: () => row.remove() }, icon('x')));
          row.read = () => ({ [f.pairKey]: Number(k.value), [f.pairValue]: numOrNull(val.value) });
          list.append(row);
        };
        (v || []).forEach(addPair);
        control = h('div', list, f.options.length
          ? h('button.btn.sm', { type: 'button', style: { marginTop: '8px' }, onclick: () => addPair() }, icon('plus'), f.addLabel || 'Добавить')
          : h('span.hint', f.emptyHint || 'Нет вариантов для выбора'));
        read = () => [...list.children].map(r => r.read()).filter(p => p[f.pairValue] !== null);
        break;
      }
      default:
        control = input({ value: v ?? '', placeholder: f.placeholder });
        read = () => control.value.trim() || null;
    }
    getters.push([f.key, read]);
    if (f.type === 'checkbox') return h('div.field', control, f.hint ? h('span.hint', f.hint) : null);
    return f.type === 'multi' || f.type === 'pairs'
      ? h('div.field', h('span', f.label), control, f.hint ? h('span.hint', f.hint) : null)
      : field(f.label, control, f.hint);
  });
  return { node: h('div.form', rows), collect: () => Object.fromEntries(getters.map(([k, r]) => [k, r()])) };
}

/** Окно создания или изменения записи; при изменении можно удалить. */
export function recordDialog({ title, fields, value = {}, fixed = {}, path, id, deletable = true, onDone, saveLabel }) {
  const form = buildForm(fields, value);
  const actions = [];
  if (id && deletable) {
    actions.push({
      label: 'Удалить', kind: 'danger', left: true,
      onClick: async () => {
        confirmAction({
          title: `${title}: удаление`,
          text: 'Запись будет удалена без возможности восстановления. Если она используется в других данных, база данных не даст её удалить.',
          label: 'Удалить', kind: 'primary',
          run: async () => { await del(`${path}/${id}`); toast('Запись удалена'); await onDone?.(null); },
        });
      },
    });
  }
  actions.push({ label: 'Отмена', kind: 'ghost' }, {
    label: saveLabel || (id ? 'Сохранить' : 'Добавить'), kind: 'primary',
    onClick: async () => {
      const body = { ...value, ...form.collect(), ...fixed };
      delete body.id;
      const res = id ? await put(`${path}/${id}`, body) : await post(path, body);
      toast(id ? 'Изменения сохранены' : 'Запись добавлена');
      await onDone?.(res);
    },
  });
  modal({ title, body: form.node, actions, wide: fields.some(f => f.type === 'pairs' || f.type === 'multi') });
}

/** Панель справочника: таблица и кнопка добавления; строка открывает форму изменения. */
export function crudPanel({ title, meta, items, columns, fields, path, fixed, deletable, rerender, empty, addLabel, editTitle }) {
  const admin = role('admin');
  const open = item => recordDialog({
    title: item ? (editTitle ? editTitle(item) : title) : (addLabel || 'Новая запись'),
    fields: typeof fields === 'function' ? fields(item) : fields,
    value: item || {}, fixed, path, id: item?.id, deletable, onDone: rerender,
  });
  return panel(title,
    admin ? h('button.btn.sm', { type: 'button', onclick: () => open(null) }, icon('plus'), addLabel || 'Добавить') : meta,
    table(columns, items, { onRow: admin ? open : null, empty }));
}

/** Справочник на весь экран: заголовок с кнопкой добавления и список с поиском. */
function crudPage({ title, sub, addLabel, key, filter, toolbar, search, placeholder, items, columns, fields, path, deletable, rerender, editTitle, empty }) {
  const open = item => recordDialog({
    title: item ? editTitle(item) : addLabel,
    fields: typeof fields === 'function' ? fields(item) : fields,
    value: item || {}, path, id: item?.id, deletable, onDone: rerender,
  });
  const admin = role('admin');
  return [
    pageHead({
      title, sub,
      actions: admin ? [h('button.btn.primary', { type: 'button', onclick: () => open(null) }, icon('plus'), addLabel)] : [],
    }),
    dataTable({ key, filter, toolbar, search, placeholder, columns, rows: items, onRow: admin ? open : null, empty }),
  ];
}

// ---------- АЗС ----------

const coord = (a, b) => (a != null && b != null ? h('span.num.secondary', `${dec(a, 3)}; ${dec(b, 3)}`) : h('span.muted', '—'));

export async function stationsPage({ rerender }) {
  const stations = await get('/stations');
  return crudPage({
    title: 'АЗС', sub: 'Автозаправочные станции, их адреса и время обслуживания бензовоза',
    key: 'stations', search: s => [s.name, s.address].join(' '), placeholder: 'Название, адрес', empty: 'АЗС пока нет',
    items: stations, path: '/stations', rerender, addLabel: 'Новая АЗС',
    editTitle: s => s.name,
    columns: [
      { label: 'Название', render: s => s.name, sort: s => s.name },
      { label: 'Адрес', render: s => h('span.secondary', s.address), sort: s => s.address },
      { label: 'Координаты', render: s => coord(s.latitude, s.longitude) },
      { label: 'Обслуживание', cls: 'r', render: s => h('span.num', `${n(s.service_minutes)} мин`), sort: s => Number(s.service_minutes) },
    ],
    fields: [
      { key: 'name', label: 'Название' },
      { key: 'address', label: 'Адрес' },
      { key: 'latitude', label: 'Широта', type: 'number' },
      { key: 'longitude', label: 'Долгота', type: 'number' },
      { key: 'service_minutes', label: 'Время обслуживания, мин', type: 'number', hint: 'Сколько бензовоз стоит на АЗС при сливе' },
    ],
  });
}

// ---------- Продукты ----------

export async function productsPage({ rerender }) {
  const products = await get('/products');
  return crudPage({
    title: 'Продукты', sub: 'Виды нефтепродуктов и их плотность для расчёта массы и нагрузки на оси',
    key: 'products', search: p => p.name, placeholder: 'Название', empty: 'Продуктов пока нет',
    items: products, path: '/products', rerender, addLabel: 'Новый продукт',
    editTitle: p => p.name,
    columns: [
      { label: 'Название', render: p => productLabel(p.name, p.id) },
      { label: 'Плотность', cls: 'r', render: p => h('span.num', `${dec(p.density, 3)} кг/л`) },
    ],
    fields: [
      { key: 'name', label: 'Название' },
      { key: 'density', label: 'Плотность, кг/л', type: 'number', placeholder: '0,750' },
    ],
  });
}

// ---------- Парк бензовозов ----------

const truckFields = [
  { key: 'reg_number', label: 'Государственный номер', placeholder: 'А123ВС78' },
  { key: 'curb_mass', label: 'Масса без груза, кг', type: 'number' },
  { key: 'max_gross_mass', label: 'Допустимая полная масса, кг', type: 'number' },
  { key: 'has_pump', label: 'Насос', type: 'checkbox', text: 'Есть насос для слива' },
  { key: 'has_meter', label: 'Счётчик', type: 'checkbox', text: 'Есть счётчик для дозированного слива' },
  { key: 'available', label: 'Доступен', type: 'checkbox', text: 'Доступен для планирования', default: true },
];

function truckFlags(t) {
  return t.has_pump || t.has_meter
    ? h('span.flags', t.has_pump ? h('span.flag', 'насос') : null, t.has_meter ? h('span.flag', 'счётчик') : null)
    : h('span.muted', '—');
}

export async function fleetPage({ rerender }) {
  const trucks = await get('/trucks');
  const admin = role('admin');
  return [
    pageHead({
      title: 'Парк бензовозов',
      sub: 'Бензовозы, их отсеки, оси и правила наполнения',
      actions: admin ? [h('button.btn.primary', {
        type: 'button',
        onclick: () => recordDialog({
          title: 'Новый бензовоз', fields: truckFields, value: { available: true }, path: '/trucks',
          onDone: res => navigate(`#/fleet/${res.id}`),
        }),
      }, icon('plus'), 'Новый бензовоз')] : [],
    }),
    dataTable({
      key: 'fleet', rows: trucks, search: t => t.reg_number, placeholder: 'Госномер',
      columns: [
        { label: 'Госномер', render: t => h('span.mono', t.reg_number), sort: t => t.reg_number },
        { label: 'Состояние', render: t => h(`span.status.t-${t.available ? 'ok' : 'off'}`, t.available ? 'Доступен' : 'Выведен из работы'), sort: t => (t.available ? 0 : 1) },
        { label: 'Вместимость', cls: 'r', render: t => h('span.num', L(t.total_capacity)), sort: t => Number(t.total_capacity) },
        { label: 'Масса без груза', cls: 'r', render: t => h('span.num', kg(t.curb_mass)), sort: t => Number(t.curb_mass) },
        { label: 'Полная масса', cls: 'r', render: t => h('span.num', kg(t.max_gross_mass)), sort: t => Number(t.max_gross_mass) },
        { label: 'Оснащение', render: truckFlags },
      ],
      onRow: t => navigate(`#/fleet/${t.id}`), empty: 'Бензовозов нет',
    }),
  ];
}

export async function truckPage({ params, rerender }) {
  const id = Number(params[0]);
  const [trucks, axles, comps, rules, products] = await Promise.all([
    get('/trucks'), get('/axle-groups'), get('/compartments'), get('/fill-rules'), get('/products'),
  ]);
  const t = trucks.find(x => x.id === id);
  if (!t) return [pageHead({ back: { href: '#/fleet', label: 'Парк бензовозов' }, title: 'Бензовоз' }), errorCallout({ message: 'Бензовоз не найден' })];
  const admin = role('admin');
  const myAxles = axles.filter(a => a.truck_id === id);
  const myComps = comps.filter(c => c.truck_id === id).sort((a, b) => a.number - b.number);
  const compIds = new Set(myComps.map(c => c.id));
  const myRules = rules.filter(r => compIds.has(r.compartment_id));
  const pName = Object.fromEntries(products.map(p => [p.id, p.name]));
  const axleName = Object.fromEntries(myAxles.map(a => [a.id, a.name]));
  const compNo = Object.fromEntries(myComps.map(c => [c.id, c.number]));

  const diagram = myComps.length ? h('section.panel', h('div.truck-panel', truckDiagram(myComps.map(c => ({
    number: c.number, capacity: c.capacity, product: null,
    label: compLabel(c.product_ids || [], pName, products.length),
  }))))) : null;

  const actions = admin ? [
    h('button.btn', {
      type: 'button',
      onclick: () => recordDialog({
        title: `Бензовоз ${t.reg_number}`, fields: truckFields, value: t, path: '/trucks', id,
        onDone: res => (res === null ? navigate('#/fleet') : rerender()),
      }),
    }, icon('edit'), 'Изменить'),
  ] : [];

  return [
    pageHead({
      back: { href: '#/fleet', label: 'Парк бензовозов' },
      title: h('span.mono', t.reg_number),
      badge: h(`span.status.t-${t.available ? 'ok' : 'off'}`, t.available ? 'Доступен' : 'Выведен из работы'),
      sub: [`Вместимость ${L(t.total_capacity)}`, h('span.sep', '·'), `масса ${kg(t.curb_mass)}, полная до ${kg(t.max_gross_mass)}`,
        t.has_pump || t.has_meter ? [h('span.sep', '·'), [t.has_pump ? 'насос' : null, t.has_meter ? 'счётчик' : null].filter(Boolean).join(', ')] : null],
      actions,
    }),
    diagram,
    h('div.stack',
      crudPanel({
        title: 'Отсеки', items: myComps, path: '/compartments', fixed: { truck_id: id }, rerender, addLabel: 'Добавить отсек',
        editTitle: c => `Отсек № ${c.number}`,
        columns: [
          { label: '№', render: c => h('span.id', c.number) },
          { label: 'Вместимость', cls: 'r', render: c => h('span.num', L(c.capacity)) },
          { label: 'Продукты', render: c => (c.product_ids || []).map(p => pName[p]).join(', ') || h('span.muted', '—') },
          { label: 'Нагрузка на оси', cls: 'wrap', render: c => h('span.secondary', (c.axle_loads || []).map(a => `${axleName[a.axle_group_id] || a.axle_group_id} ${n(a.load_share * 100)} %`).join(' · ') || '—') },
        ],
        fields: [
          { key: 'number', label: 'Номер отсека', type: 'number' },
          { key: 'capacity', label: 'Вместимость, л', type: 'number' },
          { key: 'product_ids', label: 'Разрешённые продукты', type: 'multi', options: products.map(p => ({ value: p.id, label: p.name })) },
          {
            key: 'axle_loads', label: 'Доли нагрузки на группы осей', type: 'pairs', pairKey: 'axle_group_id', pairValue: 'load_share',
            pairLabel: 'Доля, 0–1', addLabel: 'Добавить ось',
            options: myAxles.map(a => ({ value: a.id, label: a.name })),
            emptyHint: 'Сначала добавьте группы осей бензовоза',
            hint: 'Какая часть массы груза отсека приходится на группу осей; сумма по отсеку — 1',
          },
        ],
      })),
    h('div.grid.two',
      crudPanel({
        title: 'Группы осей', items: myAxles, path: '/axle-groups', fixed: { truck_id: id }, rerender, addLabel: 'Добавить группу',
        editTitle: a => a.name,
        columns: [
          { label: 'Название', render: a => a.name },
          { label: 'Без груза', cls: 'r', render: a => h('span.num', kg(a.empty_load)) },
          { label: 'Предел', cls: 'r', render: a => h('span.num', kg(a.max_load)) },
        ],
        fields: [
          { key: 'name', label: 'Название', placeholder: 'Задняя тележка' },
          { key: 'empty_load', label: 'Нагрузка без груза, кг', type: 'number' },
          { key: 'max_load', label: 'Допустимая нагрузка, кг', type: 'number' },
        ],
      }),
      crudPanel({
        title: 'Правила наполнения', items: myRules, path: '/fill-rules', rerender, addLabel: 'Добавить правило',
        editTitle: r => `Правило для отсека № ${compNo[r.compartment_id]}`,
        empty: myComps.length ? 'Правил нет' : 'Сначала добавьте отсеки',
        columns: [
          { label: 'Отсек', render: r => h('span.id', `№ ${compNo[r.compartment_id]}`) },
          { label: 'Когда', render: r => FILL_PURPOSE[r.purpose] || r.purpose },
          { label: 'Допустимый объём', cls: 'r', render: r => h('span.num', `${n(r.min_volume)} – ${L(r.max_volume)}`) },
        ],
        fields: [
          { key: 'compartment_id', label: 'Отсек', type: 'select', options: myComps.map(c => ({ value: c.id, label: `№ ${c.number}, ${L(c.capacity)}` })) },
          { key: 'purpose', label: 'Когда действует', type: 'select', string: true, options: Object.entries(FILL_PURPOSE).map(([value, label]) => ({ value, label })) },
          { key: 'min_volume', label: 'Минимум, л', type: 'number' },
          { key: 'max_volume', label: 'Максимум, л', type: 'number' },
        ],
      })),
  ];
}

/** Подпись отсека на схеме: короткая, полный список продуктов — в таблице. */
function compLabel(ids, pName, total) {
  if (!ids.length) return 'Без продуктов';
  if (ids.length === total) return 'Любой продукт';
  const text = ids.map(p => pName[p]).join(', ');
  return text.length > 14 ? `${ids.length} ${plural(ids.length, 'продукт', 'продукта', 'продуктов')}` : text;
}

// ---------- Пользователи ----------

export async function usersPage({ query, rerender }) {
  const [users, roles, stations, depots] = await Promise.all([get('/users'), get('/roles'), get('/stations'), get('/depots')]);
  const stationName = Object.fromEntries(stations.map(s => [s.id, s.name]));
  const depotName = Object.fromEntries(depots.map(d => [d.id, d.name]));
  const fields = item => [
    { key: 'full_name', label: 'ФИО' },
    { key: 'login', label: 'Логин' },
    {
      key: 'password', label: 'Пароль', type: 'password',
      placeholder: item ? 'Оставьте пустым, чтобы не менять' : 'Не менее 6 символов',
    },
    { key: 'role_id', label: 'Роль', type: 'select', options: roles.map(r => ({ value: r.id, label: ROLE[r.name] || r.name })) },
    { key: 'station_id', label: 'АЗС', type: 'select', nullable: 'Не привязан', options: stations.map(s => ({ value: s.id, label: s.name })), hint: 'Для оператора АЗС' },
    { key: 'depot_id', label: 'Нефтебаза', type: 'select', nullable: 'Не привязан', options: depots.map(d => ({ value: d.id, label: d.name })), hint: 'Для оператора нефтебазы' },
    { key: 'active', label: 'Активен', type: 'checkbox', text: 'Учётная запись активна', default: true },
  ];
  const sorted = [...users].sort((a, b) => (a.role || '').localeCompare(b.role || '') || a.login.localeCompare(b.login));
  const present = Object.keys(ROLE).filter(r => users.some(u => u.role === r));
  const current = present.includes(query.role) ? query.role : '';
  const options = [{ value: '', label: 'Все', count: users.length }]
    .concat(present.map(r => ({ value: r, label: ROLE[r], count: users.filter(u => u.role === r).length })));
  const place = u => stationName[u.station_id] || depotName[u.depot_id];
  return crudPage({
    title: 'Пользователи', sub: 'Учётные записи и роли. Удаление не предусмотрено: отключите учётную запись',
    key: 'users', filter: current, empty: 'Учётных записей нет',
    toolbar: segmented(options, current, v => navigate(v ? `#/users?role=${v}` : '#/users')),
    search: u => [u.full_name, u.login, ROLE[u.role], place(u)].join(' '), placeholder: 'ФИО, логин, АЗС',
    items: current ? sorted.filter(u => u.role === current) : sorted, path: '/users', rerender, addLabel: 'Новый пользователь', deletable: false,
    editTitle: u => u.full_name,
    columns: [
      { label: 'ФИО', render: u => u.full_name, sort: u => u.full_name },
      { label: 'Логин', render: u => h('span.mono', u.login), sort: u => u.login },
      { label: 'Роль', render: u => ROLE[u.role] || u.role, sort: u => ROLE[u.role] || u.role },
      { label: 'Привязка', render: u => place(u) || h('span.muted', '—'), sort: place },
      { label: 'Состояние', render: u => h(`span.status.t-${u.active ? 'ok' : 'off'}`, u.active ? 'Активна' : 'Отключена') },
    ],
    fields,
  });
}

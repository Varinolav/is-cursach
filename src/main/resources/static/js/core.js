// Общие средства интерфейса: запросы к API, вход, построение DOM, форматы, подписи, окна и уведомления.

// ---------- API и вход ----------

const AUTH_KEY = 'fuel.auth';

export const session = {
  user: null,
  get token() { return sessionStorage.getItem(AUTH_KEY); },
  set token(v) { v ? sessionStorage.setItem(AUTH_KEY, v) : sessionStorage.removeItem(AUTH_KEY); },
};

export class ApiError extends Error {
  constructor(message, reasons = [], status = 0) {
    super(message);
    this.reasons = reasons;
    this.status = status;
  }
}

export function basicToken(login, password) {
  const bytes = new TextEncoder().encode(`${login}:${password}`);
  let bin = '';
  bytes.forEach(b => { bin += String.fromCharCode(b); });
  return btoa(bin);
}

let onUnauthorized = () => {};
export function setUnauthorizedHandler(fn) { onUnauthorized = fn; }

export async function api(method, path, body, token = session.token) {
  const headers = { Accept: 'application/json' };
  if (token) headers.Authorization = `Basic ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let res;
  try {
    res = await fetch(`/api${path}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError('Сервер недоступен. Проверьте, что приложение запущено');
  }
  const text = await res.text();
  let data = null;
  if (text) {
    try { data = JSON.parse(text); } catch { data = null; }
  }
  if (res.status === 401) {
    if (session.token === token && session.user) onUnauthorized();
    throw new ApiError('Неверный логин или пароль', [], 401);
  }
  if (!res.ok) {
    throw new ApiError(data?.message || `Ошибка сервера (${res.status})`, data?.reasons || [], res.status);
  }
  return data;
}

export const get = path => api('GET', path);
export const post = (path, body) => api('POST', path, body);
export const put = (path, body) => api('PUT', path, body);
export const del = path => api('DELETE', path);

export function role(...names) {
  return !!session.user && names.includes(session.user.role);
}

// ---------- DOM ----------

/** h('div.class#id', {attrs}, ...children) — элементы строятся без innerHTML, текст экранируется. */
export function h(tag, attrs, ...children) {
  const [, name = 'div', rest = ''] = tag.match(/^([a-z0-9-]*)(.*)$/i);
  const el = document.createElement(name || 'div');
  rest.replace(/([.#])([^.#]+)/g, (_, kind, value) => {
    if (kind === '.') el.classList.add(value); else el.id = value;
  });
  if (attrs && (typeof attrs !== 'object' || attrs instanceof Node || Array.isArray(attrs))) {
    children.unshift(attrs);
    attrs = null;
  }
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === undefined || v === null || v === false) continue;
    if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'class') String(v).split(/\s+/).filter(Boolean).forEach(c => el.classList.add(c));
    else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
    else if (k === 'value') el.value = v;
    else if (k === 'checked' || k === 'disabled' || k === 'selected' || k === 'required') el[k] = !!v;
    else if (k === 'html') el.innerHTML = v; // только для собственных статичных SVG
    else el.setAttribute(k, v === true ? '' : v);
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c === null || c === undefined || c === false || c === '') continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export function svgNode(markup) {
  const t = document.createElement('template');
  t.innerHTML = markup.trim();
  return t.content.firstElementChild;
}

export function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

// ---------- Иконки (набор lucide, ISC) ----------

const ICONS = {
  requests: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/><path d="M10 9H8"/><path d="M16 13H8"/><path d="M16 17H8"/>',
  truck: '<path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M15 18H9"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.624l-3.48-4.35A1 1 0 0 0 17.52 8H14"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/>',
  alert: '<path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"/><path d="M12 9v4"/><path d="M12 17h.01"/>',
  tank: '<ellipse cx="12" cy="5" rx="9" ry="3"/><path d="M3 5v14a9 3 0 0 0 18 0V5"/>',
  depot: '<path d="M22 8.35V20a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8.35A2 2 0 0 1 3.26 6.5l8-3.2a2 2 0 0 1 1.48 0l8 3.2A2 2 0 0 1 22 8.35Z"/><path d="M6 18h12"/><path d="M6 14h12"/><rect width="12" height="12" x="6" y="10"/>',
  droplet: '<path d="M12 22a7 7 0 0 0 7-7c0-2-1-3.9-3-5.5s-3.5-4-4-6.5c-.5 2.5-2 4.9-4 6.5C6 11.1 5 13 5 15a7 7 0 0 0 7 7z"/>',
  pin: '<path d="M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0"/><circle cx="12" cy="10" r="3"/>',
  users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
  logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5"/><path d="M21 12H9"/>',
  plus: '<path d="M5 12h14"/><path d="M12 5v14"/>',
  back: '<path d="m12 19-7-7 7-7"/><path d="M19 12H5"/>',
  x: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  edit: '<path d="M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z"/>',
  trash: '<path d="M3 6h18"/><path d="M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6"/><path d="M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"/>',
  ruler: '<path d="M21.3 15.3a2.4 2.4 0 0 1 0 3.4l-2.6 2.6a2.4 2.4 0 0 1-3.4 0L2.7 8.7a2.41 2.41 0 0 1 0-3.4l2.6-2.6a2.41 2.41 0 0 1 3.4 0Z"/><path d="m14.5 12.5 2-2"/><path d="m11.5 9.5 2-2"/><path d="m8.5 6.5 2-2"/><path d="m17.5 15.5 2-2"/>',
  route: '<circle cx="6" cy="19" r="3"/><path d="M9 19h8.5a3.5 3.5 0 0 0 0-7h-11a3.5 3.5 0 0 1 0-7H15"/><circle cx="18" cy="5" r="3"/>',
  arrow: '<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>',
};

export function icon(name) {
  return svgNode(`<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">${ICONS[name] || ''}</svg>`);
}

// ---------- Форматы ----------

const numFmt = new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 2 });
const MONTHS = ['янв', 'фев', 'мар', 'апр', 'мая', 'июн', 'июл', 'авг', 'сен', 'окт', 'ноя', 'дек'];

export const n = v => (v === null || v === undefined || v === '' ? '—' : numFmt.format(Number(v)));
export const dec = (v, digits) => (v === null || v === undefined || v === '' ? '—'
  : new Intl.NumberFormat('ru-RU', { minimumFractionDigits: digits, maximumFractionDigits: digits }).format(Number(v)));
export const L = v => (v === null || v === undefined || v === '' ? '—' : `${n(v)} л`);
export const kg = v => (v === null || v === undefined ? '—' : `${n(v)} кг`);

export function dt(v) {
  if (!v) return '—';
  const d = new Date(v);
  return `${d.getDate()} ${MONTHS[d.getMonth()]}, ${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function time(v) {
  if (!v) return '—';
  const d = new Date(v);
  return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** Интервал: «24 дек, 08:00 – 18:00» в пределах дня, иначе две даты. */
export function span(a, b) {
  if (!a && !b) return '—';
  if (!a || !b) return dt(a || b);
  const da = new Date(a), db = new Date(b);
  return da.toDateString() === db.toDateString() ? `${dt(a)} – ${time(b)}` : `${dt(a)} – ${dt(b)}`;
}

const pad = x => String(x).padStart(2, '0');

/** Значение для <input type="datetime-local"> по местному времени. */
export function toLocalInput(v) {
  if (!v) return '';
  const d = new Date(v);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function fromLocalInput(s) {
  return s ? new Date(s).toISOString() : null;
}

export function dayAt(offsetDays, hour) {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  d.setHours(hour, 0, 0, 0);
  return d;
}

export const numOrNull = v => (v === '' || v === null || v === undefined ? null : Number(String(v).replace(',', '.').replace(/\s/g, '')));

// ---------- Подписи ----------

export const ROLE = {
  admin: 'Администратор',
  dispatcher: 'Диспетчер',
  station_operator: 'Оператор АЗС',
  depot_operator: 'Оператор нефтебазы',
  driver: 'Водитель',
};

const S = (label, tone) => ({ label, tone });

export const REQUEST_STATUS = {
  draft: S('Черновик', 'off'),
  submitted: S('Подана', 'active'),
  planned: S('Запланирована', 'active'),
  in_progress: S('Исполняется', 'active'),
  partially_done: S('Исполнена частично', 'warn'),
  done: S('Исполнена', 'ok'),
  cancelled: S('Отменена', 'off'),
};

export const TRIP_STATUS = {
  draft: S('Черновик', 'off'),
  approved: S('Утверждён', 'active'),
  loading: S('Загрузка', 'active'),
  ready: S('Готов к выезду', 'active'),
  in_progress: S('В пути', 'active'),
  suspended: S('Приостановлен', 'warn'),
  completed: S('Завершён', 'ok'),
  cancelled: S('Отменён', 'off'),
};

export const DELIVERY_STATUS = {
  planned: S('Запланирована', 'off'),
  arrived: S('Бензовоз на АЗС', 'active'),
  admitted: S('Допущена к сливу', 'active'),
  discharging: S('Идёт слив', 'active'),
  measured: S('Слив завершён', 'active'),
  accepted: S('Принята', 'ok'),
  partially_accepted: S('Принята частично', 'warn'),
  rejected: S('Не принята', 'bad'),
  cancelled: S('Отменена', 'off'),
};

export const DEVIATION_STATUS = {
  open: S('Ждёт решения', 'warn'),
  decided: S('Решение принято', 'active'),
  closed: S('Закрыто', 'ok'),
};

export const DEVIATION_TYPE = {
  loading_mismatch: 'Расхождение при загрузке',
  product_shortage: 'Нехватка продукта на нефтебазе',
  insufficient_space: 'Нет места в резервуаре',
  product_mismatch: 'Несоответствие продукта',
  equipment_failure: 'Неисправность оборудования',
  delay: 'Задержка',
  other: 'Другое',
};

export const DECISION = {
  wait: { label: 'Ожидание', hint: 'Рейс ждёт устранения причины, план не меняется' },
  reschedule: { label: 'Перенос поставки', hint: 'Поставка снимается с рейса, заявка вернётся к планированию' },
  cancel_delivery: { label: 'Отмена поставки', hint: 'Поставка отменяется, остаток остаётся в отсеке' },
  partial_discharge: { label: 'Частичный слив', hint: 'Слить меньший объём, который примет резервуар' },
};

export const RESIDUAL = {
  no_residual: 'Остатка нет',
  return_to_depot: 'Возврат остатка на нефтебазу',
};

export const DISCHARGE_MODE = { full: 'Полный', metered: 'Через счётчик' };
export const FILL_PURPOSE = { loading: 'При загрузке', transit: 'В пути' };

export function status(map, value) {
  const s = map[value] || { label: value || '—', tone: 'off' };
  return h(`span.status.t-${s.tone}`, s.label);
}

// ---------- Окна ----------

/**
 * Модальное окно. body — узел или функция (close) => узел.
 * actions: [{label, kind: 'primary'|'danger'|..., left, onClick: async (close) => {...}}].
 * Ошибка из onClick показывается в окне.
 */
export function modal({ title, body, actions = [], wide = false }) {
  const dlg = h(`dialog.modal${wide ? '.wide' : ''}`);
  const errorBox = h('div');
  const close = () => { dlg.close(); };
  dlg.addEventListener('close', () => dlg.remove());
  const content = typeof body === 'function' ? body(close) : body;
  const buttons = actions.map(a => {
    const b = h(`button.btn${a.kind ? '.' + a.kind : ''}${a.left ? '.left' : ''}`, { type: 'button' }, a.label);
    b.addEventListener('click', async () => {
      if (!a.onClick) return close();
      errorBox.replaceChildren();
      buttons.forEach(x => { x.disabled = true; });
      try {
        const keep = await a.onClick(close, errorBox);
        if (keep !== true) close();
      } catch (e) {
        errorBox.replaceChildren(errorCallout(e));
      } finally {
        buttons.forEach(x => { x.disabled = false; });
      }
    });
    return b;
  });
  dlg.append(
    h('div.modal-head', h('h2', title),
      h('button.btn.ghost.sm.icon-only', { type: 'button', 'aria-label': 'Закрыть', onclick: close }, icon('x'))),
    h('div.modal-body', content, errorBox),
    buttons.length ? h('div.modal-foot', buttons) : null,
  );
  document.body.append(dlg);
  dlg.showModal();
  const first = dlg.querySelector('.modal-body input:not([type=checkbox]):not([type=radio]), .modal-body select, .modal-body textarea');
  if (first) first.focus();
  return close;
}

export function confirmAction({ title, text, label, kind = 'primary', run }) {
  return modal({
    title,
    body: h('p.secondary', text),
    actions: [{ label: 'Отмена', kind: 'ghost' }, { label, kind, onClick: run }],
  });
}

export function errorCallout(e) {
  const reasons = e?.reasons || [];
  return h('div.callout.bad',
    h('strong', e?.message || String(e)),
    reasons.length ? h('ul', reasons.map(r => h('li', r))) : null);
}

export function toast(text, bad = false) {
  const el = h(`div.toast${bad ? '.bad' : ''}`, text);
  document.getElementById('toasts').append(el);
  setTimeout(() => { el.style.opacity = '0'; }, 3200);
  setTimeout(() => el.remove(), 3500);
}

/** Выполнить действие с уведомлением и перерисовкой экрана; ошибки показываются уведомлением. */
export async function act(fn, done, rerender) {
  try {
    await fn();
    if (done) toast(done);
    if (rerender) await rerender();
  } catch (e) {
    const more = e.reasons?.length ? `: ${e.reasons.join('; ')}` : '';
    toast(e.message + more, true);
  }
}

// ---------- Поля форм ----------

export function field(label, control, hint) {
  return h('label.field', h('span', label), control, hint ? h('span.hint', hint) : null);
}

export function input(attrs = {}) {
  const numeric = attrs.type === 'number';
  // числа вводятся в текстовом поле: так принимаются и запятая, и точка; разбирает numOrNull
  const { min, step, ...rest } = attrs;
  return h(`input.input${numeric ? '.num' : ''}`, { type: 'text', ...rest, ...(numeric ? { type: 'text', inputmode: 'decimal' } : {}) });
}

export function select(options, value, attrs = {}) {
  return h('select.select', attrs,
    options.map(o => h('option', { value: o.value ?? '', selected: String(o.value ?? '') === String(value ?? '') }, o.label)));
}

export function checkbox(label, checked, attrs = {}) {
  return h('label.check', h('input', { type: 'checkbox', checked, ...attrs }), label);
}

// ---------- Разметка страниц ----------

export function pageHead({ back, title, badge, sub, actions }) {
  return [
    back ? h('a.back', { href: back.href }, icon('back'), back.label) : null,
    h('div.page-head',
      h('div', h('h1.page-title', title, badge || null), sub ? h('div.page-sub', sub) : null),
      actions && actions.length ? h('div.actions', actions) : null),
  ];
}

export function panel(title, meta, ...content) {
  return h('section.panel',
    title ? h('div.panel-head', h('h2', title), meta ? (meta instanceof Node ? meta : h('span.meta', meta)) : null) : null,
    ...content);
}

export function table(columns, rows, { onRow, rowClass, empty = 'Записей нет' } = {}) {
  if (!rows.length) return h('div.panel-empty', empty);
  return h('div.table-wrap', h('table.table',
    h('thead', h('tr', columns.map(c => h('th', { class: c.cls || '' }, c.label || '')))),
    h('tbody', rows.map(r => {
      const tr = h('tr', { class: [onRow ? 'link' : '', rowClass ? rowClass(r) : ''].join(' ') },
        columns.map(c => h('td', { class: c.cls || '' }, c.render ? c.render(r) : r[c.key])));
      if (onRow) tr.addEventListener('click', e => { if (!e.target.closest('button, a, input, label, select')) onRow(r); });
      return tr;
    }))));
}

export function facts(pairs) {
  return h('dl.facts', pairs.filter(Boolean).map(([k, v]) => h('div', h('dt', k), h('dd', v ?? '—'))));
}

const ACTION = { insert: 'Создание', update: 'Изменение', delete: 'Удаление' };

/** Журнал операций: действие и состояние после него; statusMap переводит код состояния в подпись. */
export function history(items, statusMap = {}) {
  if (!items?.length) return h('div.panel-empty', 'Операций пока нет');
  return h('ol.timeline', items.map(it => {
    const st = it.status ? (statusMap[it.status]?.label || it.status) : null;
    const what = it.action === 'update' && st ? st : (ACTION[it.action] || it.action);
    return h('li',
      h('time', dt(it.performed_at)),
      h('div', h('div', what), h('div.who', it.user_name || 'Система')));
  }));
}

export function segmented(options, value, onChange) {
  return h('div.segmented', { role: 'tablist' }, options.map(o => h(`button${String(o.value) === String(value) ? '.on' : ''}`,
    { type: 'button', onclick: () => onChange(o.value) }, o.label, o.count !== undefined ? h('span.n', o.count) : null)));
}

export function navigate(hash) {
  if (location.hash === hash) window.dispatchEvent(new HashChangeEvent('hashchange'));
  else location.hash = hash;
}

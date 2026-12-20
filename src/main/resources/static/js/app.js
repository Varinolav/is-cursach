// Вход, оболочка с навигацией по роли и маршрутизация по hash.

import { h, icon, api, session, basicToken, setUnauthorizedHandler, ROLE, field, input, errorCallout, svgNode } from './core.js';
import { todayPage } from './views/today.js';
import { requestsPage, requestPage, requestFormPage } from './views/requests.js';
import { tripsPage, tripPage, planPage } from './views/trips.js';
import { deviationsPage, deviationPage } from './views/deviations.js';
import { tanksPage, depotsPage } from './views/resources.js';
import { stationsPage, productsPage, fleetPage, truckPage, usersPage } from './views/catalog.js';

const root = document.getElementById('app');

const NAV = {
  station_operator: [[null, ['requests', 'trips', 'deviations', 'tanks']]],
  dispatcher: [[null, ['today', 'requests', 'trips', 'deviations']], ['Ресурсы', ['tanks', 'depots', 'fleet']]],
  depot_operator: [[null, ['trips', 'deviations', 'depots']]],
  driver: [[null, ['trips', 'deviations']]],
  admin: [[null, ['today', 'requests', 'trips', 'deviations']], ['Справочники', ['stations', 'tanks', 'depots', 'products', 'fleet', 'users']]],
};

const ITEMS = {
  today: ['Сегодня', 'route'],
  requests: ['Заявки', 'requests'],
  trips: ['Рейсы', 'truck'],
  deviations: ['Отклонения', 'alert'],
  tanks: ['Резервуары', 'tank'],
  depots: ['Нефтебазы', 'depot'],
  stations: ['АЗС', 'pin'],
  products: ['Продукты', 'droplet'],
  fleet: ['Парк бензовозов', 'truck'],
  users: ['Пользователи', 'users'],
};

const ROUTES = [
  [/^today$/, todayPage],
  [/^requests$/, requestsPage],
  [/^requests\/new$/, requestFormPage],
  [/^requests\/(\d+)\/edit$/, requestFormPage],
  [/^requests\/(\d+)$/, requestPage],
  [/^trips$/, tripsPage],
  [/^trips\/plan$/, planPage],
  [/^trips\/(\d+)$/, tripPage],
  [/^deviations$/, deviationsPage],
  [/^deviations\/(\d+)$/, deviationPage],
  [/^tanks$/, tanksPage],
  [/^depots$/, depotsPage],
  [/^stations$/, stationsPage],
  [/^products$/, productsPage],
  [/^fleet$/, fleetPage],
  [/^fleet\/(\d+)$/, truckPage],
  [/^users$/, usersPage],
];

function home() {
  const r = session.user?.role;
  if (r === 'dispatcher' || r === 'admin') return '#/today';
  return r === 'depot_operator' || r === 'driver' ? '#/trips' : '#/requests';
}

// ---------- Вход ----------

const DEMO = [
  ['dispatch1', 'Диспетчер'],
  ['station1', 'Оператор АЗС № 1'],
  ['depot1', 'Оператор нефтебазы'],
  ['driver1', 'Водитель'],
  ['admin', 'Администратор'],
];

function brandMark() {
  return svgNode('<svg class="brand-mark" viewBox="0 0 20 20" aria-hidden="true"><rect width="20" height="20" rx="5" fill="#e0861a"/><path d="M5 13h10M5 10h6M5 7h10" stroke="#15171a" stroke-width="1.5" stroke-linecap="round"/></svg>');
}

function renderLogin(message) {
  const login = input({ name: 'login', autocomplete: 'username', required: true });
  const password = input({ name: 'password', type: 'password', autocomplete: 'current-password', required: true });
  const errorBox = h('div', message ? errorCallout({ message }) : null);
  const submit = h('button.btn.primary', { type: 'submit', style: { width: '100%' } }, 'Войти');

  const form = h('form.form', {
    onsubmit: async e => {
      e.preventDefault();
      errorBox.replaceChildren();
      submit.disabled = true;
      const token = basicToken(login.value.trim(), password.value);
      try {
        const me = await api('GET', '/auth/me', undefined, token);
        session.token = token;
        session.user = me;
        if (!location.hash || location.hash === '#/') location.hash = home();
        renderShell();
      } catch (err) {
        errorBox.replaceChildren(errorCallout(err));
      } finally {
        submit.disabled = false;
      }
    },
  }, field('Логин', login), field('Пароль', password), errorBox, submit);

  root.replaceChildren(h('div.login',
    h('div.login-form-side', h('div.login-box',
      h('div.brand', { style: { padding: 0, margin: 0 } }, brandMark(), h('div', 'Доставка нефтепродуктов', h('small', 'Нефтебазы, бензовозы, АЗС'))),
      h('h1', 'Вход в систему'),
      h('p.lead', 'Заявки АЗС, рейсы бензовозов, слив и приёмка топлива'),
      form,
      h('div.demo-accounts',
        h('div.nav-label', 'Тестовые учётные записи, пароль password'),
        h('div.demo-list', DEMO.map(([l, r]) => h('button', {
          type: 'button',
          onclick: () => { login.value = l; password.value = 'password'; password.focus(); },
        }, h('span', r), h('span.mono', l)))))))));
  login.focus();
}

// ---------- Оболочка ----------

let mainEl = null;
let navEl = null;

function renderShell() {
  const u = session.user;
  navEl = h('nav');
  (NAV[u.role] || []).forEach(([label, keys]) => {
    navEl.append(h('div.nav-group',
      label ? h('div.nav-label', label) : null,
      keys.map(k => h('a.nav-item', { href: `#/${k}`, 'data-key': k }, icon(ITEMS[k][1]), ITEMS[k][0]))));
  });
  mainEl = h('main.main');
  root.replaceChildren(h('div.shell',
    h('aside.sidebar',
      h('a.brand', { href: home() }, brandMark(), h('div', 'Доставка нефтепродуктов', h('small', ROLE[u.role] || u.role))),
      navEl,
      h('div.sidebar-foot',
        h('div.who-name', u.full_name),
        h('div.who-role', [ROLE[u.role], u.login].join(' · ')),
        h('button.logout', { type: 'button', onclick: logout }, icon('logout'), 'Выйти'))),
    mainEl));
  route();
}

function logout() {
  session.token = null;
  session.user = null;
  location.hash = '';
  renderLogin();
}

setUnauthorizedHandler(() => {
  session.token = null;
  session.user = null;
  renderLogin('Сеанс завершён, войдите снова');
});

// ---------- Маршрутизация ----------

let routeSeq = 0;

async function route(soft = false) {
  if (!session.user || !mainEl) return;
  const raw = location.hash.replace(/^#\/?/, '');
  const [path, qs = ''] = raw.split('?');
  if (!path) { location.replace(home()); return; }
  const query = Object.fromEntries(new URLSearchParams(qs));

  const section = path.split('/')[0];
  navEl.querySelectorAll('.nav-item').forEach(a => a.classList.toggle('active', a.dataset.key === section));

  const match = ROUTES.map(([re, view]) => [path.match(re), view]).find(([m]) => m);
  const seq = ++routeSeq;
  const scroll = window.scrollY;
  if (!soft) mainEl.replaceChildren(h('div.page', h('div.loading', 'Загрузка')));

  let content;
  try {
    if (!match) content = h('div.empty-page', 'Страница не найдена');
    else {
      const [m, view] = match;
      content = await view({ params: m.slice(1), query, rerender: () => route(true) });
    }
  } catch (e) {
    content = h('div', errorCallout(e));
  }
  if (seq !== routeSeq) return;
  const page = h('div.page', content);
  if (soft) page.style.animation = 'none';
  mainEl.replaceChildren(page);
  if (soft) window.scrollTo(0, scroll); else window.scrollTo(0, 0);
}

window.addEventListener('hashchange', () => route());

// ---------- Старт ----------

(async function start() {
  if (session.token) {
    try {
      session.user = await api('GET', '/auth/me');
      renderShell();
      return;
    } catch {
      session.token = null;
    }
  }
  renderLogin();
})();

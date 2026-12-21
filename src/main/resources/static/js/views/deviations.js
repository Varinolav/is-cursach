// Урегулирование отклонений (UC-03): список, решение диспетчера с пересчётом плана, результат и закрытие.

import {
  h, get, post, role, navigate, toast, errorCallout, act,
  L, dt, numOrNull, DEVIATION_STATUS, DEVIATION_TYPE, DECISION, TRIP_STATUS, DELIVERY_STATUS,
  status, pageHead, panel, table, facts, segmented, field, input, dataTable, clip,
} from '../core.js';

export async function deviationsPage({ query }) {
  const all = await get('/deviations');
  const current = DEVIATION_STATUS[query.status] ? query.status : '';
  const rows = (current ? all.filter(d => d.status === current) : all)
    .sort((a, b) => new Date(b.registered_at) - new Date(a.registered_at));
  const options = [{ value: '', label: 'Все', count: all.length }]
    .concat(Object.entries(DEVIATION_STATUS).map(([value, s]) => ({ value, label: s.label, count: all.filter(d => d.status === value).length })));

  const columns = [
    { label: '№', render: d => h('span.id', d.id), sort: d => d.id },
    { label: 'Статус', render: d => status(DEVIATION_STATUS, d.status), sort: d => Object.keys(DEVIATION_STATUS).indexOf(d.status) },
    { label: 'Тип', render: d => DEVIATION_TYPE[d.type] || d.type, sort: d => DEVIATION_TYPE[d.type] },
    { label: 'Рейс', render: d => h('div', `№ ${d.trip_id}`, h('div.mono.muted', d.reg_number || '—')), sort: d => d.trip_id },
    { label: 'АЗС', render: d => d.station_name || h('span.muted', 'рейс в целом'), sort: d => d.station_name },
    { label: 'Решение', render: d => d.decision ? DECISION[d.decision]?.label || d.decision : h('span.muted', '—') },
    { label: 'Зарегистрировано', render: d => h('span.num.secondary', dt(d.registered_at)), sort: d => Date.parse(d.registered_at) },
    { label: 'Описание', render: d => clip(d.description) },
  ];

  return [
    pageHead({
      title: 'Отклонения',
      sub: role('dispatcher', 'admin') ? 'Отклонения по всем рейсам' : 'Отклонения по рейсам, в которых вы участвуете',
    }),
    dataTable({
      key: 'deviations', filter: current, columns, rows,
      toolbar: segmented(options, current, v => navigate(v ? `#/deviations?status=${v}` : '#/deviations')),
      search: d => [d.id, DEVIATION_TYPE[d.type], d.trip_id, d.reg_number, d.station_name, d.description].join(' '),
      placeholder: 'Рейс, АЗС, описание',
      onRow: d => navigate(`#/deviations/${d.id}`), empty: 'Отклонений нет',
    }),
  ];
}

export async function deviationPage({ params, rerender }) {
  const id = Number(params[0]);
  const d = (await get('/deviations')).find(x => x.id === id);
  if (!d) {
    return [pageHead({ back: { href: '#/deviations', label: 'Отклонения' }, title: `Отклонение № ${id}` }),
      errorCallout({ message: 'Отклонение не найдено или недоступно' })];
  }
  const dispatcher = role('dispatcher');
  const actions = [];
  if (dispatcher && d.status === 'decided' && d.result) {
    actions.push(h('button.btn.primary', {
      type: 'button', onclick: () => act(() => post(`/deviations/${id}/close`), 'Отклонение закрыто', rerender),
    }, 'Закрыть отклонение'));
  }

  const side = h('div.stack.side',
    panel('Сведения', null, h('div.panel-body', facts([
      ['Рейс', h('a.flags', { href: `#/trips/${d.trip_id}`, style: { gap: '4px 12px' } }, `№ ${d.trip_id}`, status(TRIP_STATUS, d.trip_status))],
      ['Бензовоз', h('span.mono', d.reg_number || '—')],
      ['АЗС', d.station_name || 'рейс в целом'],
      d.delivery_id ? ['Поставка', h('span.num', `№ ${d.delivery_id}, ${L(d.delivery_planned)}`)] : null,
      ['Регистрация', h('span.num', dt(d.registered_at))],
      ['Решение', h('span.num', dt(d.decided_at))],
      ['Закрытие', h('span.num', dt(d.closed_at))],
    ]))));

  const main = h('div.stack',
    panel('Что произошло', null, h('div.panel-body',
      h('div.strong', { style: { marginBottom: '4px' } }, DEVIATION_TYPE[d.type] || d.type),
      h('p.secondary', d.description))));

  if (d.status === 'open' && dispatcher) main.append(decisionPanel(d, rerender));
  else if (d.status === 'open') {
    main.append(h('div.callout', h('strong', 'Ждёт решения диспетчера'), 'Рейс приостановлен, пока диспетчер не выберет решение'));
  }

  if (d.decision) {
    main.append(panel('Решение диспетчера', null, h('div.panel-body',
      h('div.strong', { style: { marginBottom: '4px' } }, DECISION[d.decision]?.label || d.decision),
      h('p.secondary', DECISION[d.decision]?.hint || ''))));
  }

  if (d.status === 'decided' && !d.result && !role('admin')) main.append(resultPanel(d, rerender));
  if (d.result) {
    main.append(panel('Результат выполнения', null, h('div.panel-body', h('p', d.result))));
    if (dispatcher && d.status === 'decided') {
      main.append(h('div.callout', h('strong', 'Результат зарегистрирован'), 'Проверьте его и закройте отклонение'));
    }
  }

  return [
    pageHead({
      back: { href: '#/deviations', label: 'Отклонения' },
      title: `Отклонение № ${d.id}`,
      badge: status(DEVIATION_STATUS, d.status),
      sub: [`Рейс № ${d.trip_id}`, h('span.sep', '·'), d.station_name || 'рейс в целом'],
      actions,
    }),
    h('div.grid.main-side', main, side),
  ];
}

function decisionPanel(d, rerender) {
  const allowed = d.delivery_id ? Object.keys(DECISION) : ['wait'];
  const volume = input({ type: 'number', min: 0, placeholder: 'Объём, л' });
  const volumeField = h('div', { style: { marginTop: '12px' }, hidden: true }, field('Объём частичного слива, л', volume));
  const radios = allowed.map((value, i) => h('label.radio-card',
    h('input', { type: 'radio', name: 'decision', value, checked: i === 0 }),
    h('div', DECISION[value].label, h('small', DECISION[value].hint))));
  const previewBox = h('div');
  const errorBox = h('div');
  let previewed = null;

  const decisionInput = () => {
    const decision = radios.map(r => r.querySelector('input')).find(i => i.checked).value;
    return { decision, volume: decision === 'partial_discharge' ? numOrNull(volume.value) : null };
  };
  const sameAsPreview = () => previewed && JSON.stringify(previewed) === JSON.stringify(decisionInput());

  const decideBtn = h('button.btn.primary', { type: 'button', disabled: true }, 'Утвердить решение');
  const previewBtn = h('button.btn', { type: 'button' }, 'Пересчитать план');

  const invalidate = () => {
    volumeField.hidden = decisionInput().decision !== 'partial_discharge';
    decideBtn.disabled = !sameAsPreview();
  };
  radios.forEach(r => r.querySelector('input').addEventListener('change', invalidate));
  volume.addEventListener('input', invalidate);

  previewBtn.addEventListener('click', async () => {
    errorBox.replaceChildren();
    previewBtn.disabled = true;
    try {
      const body = decisionInput();
      const p = await post(`/deviations/${d.id}/preview`, body);
      previewed = p.allowed ? body : null;
      previewBox.replaceChildren(previewView(p));
      invalidate();
    } catch (e) {
      previewed = null;
      previewBox.replaceChildren();
      errorBox.replaceChildren(errorCallout(e));
      invalidate();
    } finally {
      previewBtn.disabled = false;
    }
  });

  decideBtn.addEventListener('click', async () => {
    errorBox.replaceChildren();
    decideBtn.disabled = true;
    try {
      await post(`/deviations/${d.id}/decide`, decisionInput());
      toast('Решение утверждено');
      await rerender();
    } catch (e) {
      errorBox.replaceChildren(errorCallout(e));
      decideBtn.disabled = false;
    }
  });

  return panel('Решение', 'Пересчёт не сохраняет изменений', h('div.panel-body',
    h('div.radio-list', radios),
    volumeField,
    d.delivery_id ? null : h('p.muted', { style: { marginTop: '12px' } }, 'Отклонение не относится к поставке, поэтому доступно только ожидание'),
    h('div.preview', previewBox, errorBox),
    h('div.actions', { style: { marginTop: '16px' } }, previewBtn, decideBtn)));
}

function previewView(p) {
  return h('div',
    h(`div.callout.${p.allowed ? 'ok' : 'bad'}`,
      h('strong', p.allowed ? 'Решение допустимо' : 'Решение недопустимо'),
      (p.message || '').replace(/^Решение (не)?допустимо[:.]?\s*/i, '').replace(/^./, c => c.toUpperCase()) || null),
    p.deliveries?.length ? h('div.deliveries', { style: { marginTop: '12px' } }, table([
      { label: 'Порядок', render: x => h('span.id', x.seq_no) },
      { label: 'АЗС', render: x => x.station_name },
      { label: 'Отсек', render: x => h('span.id', `№ ${x.compartment_number}`) },
      { label: 'План', cls: 'r', render: x => h('span.num', L(x.planned_volume)) },
      { label: 'Состояние', render: x => status(DELIVERY_STATUS, x.status) },
    ], p.deliveries)) : null);
}

function resultPanel(d, rerender) {
  const text = h('textarea.textarea', { rows: 3, placeholder: 'Например: слито 4000 л, остаток ДТ возвращается на нефтебазу' });
  const errorBox = h('div');
  const save = h('button.btn.primary', {
    type: 'button',
    onclick: async () => {
      errorBox.replaceChildren();
      save.disabled = true;
      try {
        await post(`/deviations/${d.id}/result`, { result: text.value.trim() });
        toast('Результат зарегистрирован');
        await rerender();
      } catch (e) {
        errorBox.replaceChildren(errorCallout(e));
        save.disabled = false;
      }
    },
  }, 'Сохранить результат');
  return panel('Результат выполнения', 'Регистрирует участник рейса после выполнения решения',
    h('div.panel-body.form', text, errorBox, h('div', save)));
}

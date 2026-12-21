// Схемы уровней: цистерна бензовоза по отсекам и мерная шкала резервуара или строки заявки.
// Цвет здесь означает продукт; остальной интерфейс нейтральный.

import { h, svgNode, esc, n, L, time, day } from './core.js';

const PRODUCT_COLORS = {
  'АИ-92': '#6f9a72',
  'АИ-95': '#5e86a6',
  'АИ-98': '#b06446',
  'ДТ': '#4a5662',
};
const FALLBACK = ['#7a8f9e', '#9c8a6e', '#7d7396', '#6e968e'];

export function productColor(name, id) {
  if (name && PRODUCT_COLORS[name]) return PRODUCT_COLORS[name];
  const k = Number(id) || String(name || '').length;
  return FALLBACK[k % FALLBACK.length];
}

export function productLabel(name, id) {
  return h('span.product', h('span.swatch', { style: { background: productColor(name, id) } }), name || '—');
}

/**
 * Бензовоз в боковой проекции: седельный тягач 4×2 с кабиной над двигателем и трёхосный полуприцеп-цистерна.
 * Геометрия задана в миллиметрах по габаритам реальной техники и переводится в единицы viewBox одним масштабом.
 * Отсеки — по вместимости, № 1 у тягача. Заливка — объём в отсеке цветом продукта, пунктир — план, деления по 10 %.
 * comps: [{number, capacity, product, productId, fill, planned, label}]
 */
let svgSeq = 0;

export function truckDiagram(comps) {
  const uid = `tk${++svgSeq}`;
  // масштаб: 16 000 мм ≈ 952 единицы; ось x — от заднего торца полуприцепа вперёд, y — от земли вверх
  const S = 0.0595, OX = 22, G = 266, W = 1000, H = 324;
  const X = mm => +(OX + mm * S).toFixed(2);
  const Y = mm => +(G - mm * S).toFixed(2);
  const U = mm => +(mm * S).toFixed(2);
  const P = (x, y) => `${X(x)} ${Y(y)}`;
  const rect = (x1, y1, x2, y2, attrs = '') => `<rect x="${X(x1)}" y="${Y(y2)}" width="${U(x2 - x1)}" height="${U(y2 - y1)}" ${attrs}/>`;

  const INK = '#18191a', LINE = 'stroke="#18191a" stroke-opacity="0.55" stroke-width="1"';
  const DARK = '#2e3134', STEEL = '#4b4f54', MID = '#8b8f94', LIGHT = '#c4c7ca', BODY = '#e7e8ea';

  // ---- размеры, мм ----
  const R = 530;                                   // радиус шины
  const trailerAxles = [2150, 3460, 4770];         // тридем, шаг 1310
  const KING = 11250;                              // шкворень полуприцепа = центр седла
  const DRIVE = 10750, FRONT = 14450;              // база тягача 3700
  const T0 = 250, T1 = 12250, TB = 1300, TT = 3250, HEAD = 300; // цистерна
  const FW = 1150;                                 // высота седла

  // ---- отсеки: № 1 у тягача ----
  const ordered = [...comps].sort((a, b) => Number(b.number) - Number(a.number));
  const total = ordered.reduce((s, c) => s + Number(c.capacity || 0), 0) || 1;
  const ih = U(TT - TB), yBase = Y(TB);
  const parts = [], ticks = [], seams = [], hatches = [], labels = [], posts = [T0 + 450, T1 - 450];
  let x = T0;
  ordered.forEach((c, i) => {
    const w = (T1 - T0) * Number(c.capacity || 0) / total;
    const cx = x + w / 2, xs = X(x), ws = U(w);
    const color = productColor(c.product, c.productId);
    const fr = c.fill != null ? Math.min(1, Number(c.fill) / Number(c.capacity)) : null;
    const pr = c.planned != null ? Math.min(1, Number(c.planned) / Number(c.capacity)) : null;
    if (fr != null && fr > 0) {
      parts.push(`<rect x="${xs}" y="${yBase - ih * fr}" width="${ws}" height="${ih * fr + 2}" fill="${color}"/>`);
    } else if (fr == null && pr != null && pr > 0) {
      parts.push(`<rect x="${xs}" y="${yBase - ih * pr}" width="${ws}" height="${ih * pr + 2}" fill="${color}" fill-opacity="0.16"/>`);
    }
    if (pr != null && pr > 0) {
      const py = yBase - ih * pr;
      parts.push(`<line x1="${xs + 8}" x2="${xs + ws - 8}" y1="${py}" y2="${py}" stroke="${INK}" stroke-width="1.5" stroke-dasharray="6 4"/>`);
    }
    for (let t = 1; t < 10; t++) {
      const ty = yBase - ih * t / 10;
      ticks.push(`<line x1="${xs + 5}" x2="${xs + (t === 5 ? 15 : 10)}" y1="${ty}" y2="${ty}" stroke="${INK}" stroke-opacity="0.3"/>`);
    }
    if (i > 0) {
      seams.push(`<line x1="${xs}" x2="${xs}" y1="${Y(TT)}" y2="${Y(TB)}" stroke="${INK}" stroke-opacity="0.38"/>`);
      posts.push(x);
    }
    // горловина с крышкой
    hatches.push(rect(cx - 320, TT - 10, cx + 320, TT + 110, `rx="1.5" fill="${LIGHT}" ${LINE}`),
      rect(cx - 260, TT + 110, cx + 260, TT + 170, `rx="1" fill="${STEEL}"`));
    const volume = c.fill != null ? c.fill : c.planned;
    // в узком отсеке подпись короче, чтобы соседние не наезжали друг на друга
    const cap = `${esc(n(c.capacity))} л`;
    const amount = volume == null ? cap : ws < 128 ? `${esc(n(volume))} л` : `${esc(n(volume))} / ${cap}`;
    const name = String(c.label ?? c.product ?? 'Пусто');
    const fit = Math.max(3, Math.floor(ws / 9));
    labels.push(
      `<text x="${X(cx)}" y="20" text-anchor="middle" font-size="16" fill="#6a6d70">№ ${esc(c.number)}</text>`,
      `<text x="${X(cx)}" y="294" text-anchor="middle" font-size="17" fill="${INK}">${esc(name.length > fit ? `${name.slice(0, fit - 1)}…` : name)}</text>`,
      ws < 64 ? '' : `<text x="${X(cx)}" y="316" text-anchor="middle" font-size="16" fill="#4c4f52">${amount}</text>`,
    );
    x += w;
  });

  const ry = U((TT - TB) / 2), rx = U(HEAD);
  const shell = `M${P(T0 + HEAD, TT)} H${X(T1 - HEAD)} A${rx} ${ry} 0 0 1 ${P(T1 - HEAD, TB)} H${X(T0 + HEAD)} A${rx} ${ry} 0 0 1 ${P(T0 + HEAD, TT)} Z`;

  // ---- колесо: шина, диск, гайки, ступица ----
  const wheel = cx => {
    const c = `cx="${X(cx)}" cy="${Y(R)}"`;
    const nuts = Array.from({ length: 10 }, (_, k) => {
      const a = k * Math.PI / 5;
      return `<circle cx="${(X(cx) + U(170) * Math.cos(a)).toFixed(2)}" cy="${(Y(R) + U(170) * Math.sin(a)).toFixed(2)}" r="0.9" fill="${STEEL}"/>`;
    }).join('');
    return `<circle ${c} r="${U(R)}" fill="${DARK}"/>
      <circle ${c} r="${U(R - 60)}" fill="none" stroke="#45484c" stroke-width="1"/>
      <circle ${c} r="${U(290)}" fill="${LIGHT}"/>
      <circle ${c} r="${U(235)}" fill="#b3b6ba"/>
      <circle ${c} r="${U(120)}" fill="${MID}"/>${nuts}
      <circle ${c} r="${U(55)}" fill="${STEEL}"/>`;
  };

  // ---- кабина: нижний пояс (бампер, арка, ступени) и кузов кабины ----
  const ARCH = 640;
  const lower = `M${P(13250, 1280)} L${P(15700, 1280)} Q${P(15880, 1280)} ${P(15880, 1100)} L${P(15880, 520)} Q${P(15880, 430)} ${P(15790, 430)}
    L${P(FRONT + ARCH, 430)} L${P(FRONT + ARCH, R)} A${U(ARCH)} ${U(ARCH)} 0 0 0 ${P(FRONT - ARCH, R)} L${P(FRONT - ARCH, 430)}
    L${P(13330, 430)} Q${P(13250, 430)} ${P(13250, 510)} Z`;
  const cab = `M${P(13560, 1280)} L${P(13560, 3740)} Q${P(13560, 3900)} ${P(13720, 3900)} L${P(15480, 3900)} Q${P(15630, 3900)} ${P(15655, 3760)}
    L${P(15800, 2330)} L${P(15830, 1280)} Z`;
  const door = `M${P(14060, 1340)} L${P(14060, 3470)} L${P(15130, 3470)} L${P(15470, 2380)} L${P(15470, 1340)} Z`;
  const glass = `M${P(14180, 2500)} L${P(14180, 3350)} L${P(15060, 3350)} L${P(15340, 2500)} Z`;
  const windscreen = `M${P(15560, 3760)} L${P(15640, 3760)} L${P(15790, 2420)} L${P(15715, 2420)} Z`;

  const rail = posts.sort((a, b) => a - b);

  return svgNode(`
<svg class="truck-svg" viewBox="0 0 ${W} ${H}" role="img" aria-label="Бензовоз: седельный тягач и полуприцеп-цистерна, заполнение по отсекам">
  <defs>
    <clipPath id="${uid}c"><path d="${shell}"/></clipPath>
    <linearGradient id="${uid}s" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#fff" stop-opacity="0.6"/>
      <stop offset="0.28" stop-color="#fff" stop-opacity="0"/>
      <stop offset="0.78" stop-color="#000" stop-opacity="0"/>
      <stop offset="1" stop-color="#000" stop-opacity="0.12"/>
    </linearGradient>
    <linearGradient id="${uid}b" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#f3f4f5"/><stop offset="1" stop-color="#dcdee0"/>
    </linearGradient>
  </defs>

  <!-- полуприцеп: поручень площадки обслуживания -->
  <line x1="${X(rail[0])}" x2="${X(rail[rail.length - 1])}" y1="${Y(TT + 400)}" y2="${Y(TT + 400)}" stroke="${STEEL}" stroke-width="1.75" stroke-linecap="round"/>
  ${rail.map(px => `<line x1="${X(px)}" x2="${X(px)}" y1="${Y(TT + 400)}" y2="${Y(TT)}" stroke="${STEEL}" stroke-width="1.25"/>`).join('')}

  <!-- полуприцеп: задняя рама с подвеской, передняя рама со шкворнем, опорное устройство -->
  ${rect(120, 1180, 5600, TB + 20, `fill="${STEEL}"`)}
  ${trailerAxles.map(a => rect(a - 700, 560, a - 560, 1180, `fill="${DARK}"`)).join('')}
  ${rect(a0(trailerAxles) + 560, 560, a0(trailerAxles) + 700, 1180, `fill="${DARK}"`)}
  ${rect(9550, FW, T1 - 150, TB + 20, `fill="${STEEL}"`)}
  ${rect(9800, 160, 9940, FW, `fill="${MID}"`)}
  ${rect(9690, 60, 10050, 160, `rx="1" fill="${STEEL}"`)}
  ${rect(9940, 820, 10060, 900, `fill="${STEEL}"`)}

  <!-- задний бампер с фонарями и противоподкатным брусом -->
  ${rect(470, 480, 620, 1180, `fill="${STEEL}"`)}
  ${rect(120, 440, 700, 600, `rx="1" fill="${DARK}"`)}
  ${rect(120, 960, 700, 1180, `rx="1" fill="${STEEL}"`)}
  ${rect(120, 1000, 260, 1140, `fill="#a3392e"`)}
  ${rect(270, 1000, 380, 1140, `fill="#d9a441"`)}

  <!-- ящик для рукавов, пенал рукавов, боковая защита -->
  ${rect(5750, 1150, 9500, TB, `rx="${U(65)}" fill="${LIGHT}" ${LINE}`)}
  ${rect(5900, 440, 7500, 1150, `rx="1.5" fill="url(#${uid}b)" ${LINE}`)}
  <line x1="${X(6700)}" x2="${X(6700)}" y1="${Y(1150)}" y2="${Y(440)}" stroke="${INK}" stroke-opacity="0.3"/>
  ${rect(6520, 760, 6640, 800, `fill="${STEEL}"`)}${rect(6760, 760, 6880, 800, `fill="${STEEL}"`)}
  ${[7750, 9400].map(px => rect(px, 480, px + 70, 1150, `fill="${MID}"`)).join('')}
  ${rect(7650, 500, 9550, 600, `fill="${MID}"`)}
  ${rect(7650, 830, 9550, 930, `fill="${MID}"`)}

  <!-- тягач: рама, седельно-сцепное устройство, топливный бак, крыло ведущей оси -->
  ${rect(10000, 760, 15400, 1060, `fill="${STEEL}"`)}
  ${rect(10500, 1060, 12000, FW, `rx="1" fill="${DARK}"`)}
  ${rect(10650, 980, 11850, 1060, `fill="${MID}"`)}
  ${rect(11650, 470, 13150, 1030, `rx="${U(140)}" fill="url(#${uid}b)" ${LINE}`)}
  ${rect(11800, 1030, 11900, 1100, `fill="${STEEL}"`)}${rect(12900, 1030, 13000, 1100, `fill="${STEEL}"`)}
  ${rect(DRIVE - R - 200, 200, DRIVE - R - 140, 1060, `fill="${DARK}"`)}

  <!-- цистерна: единая обечайка, заливка по отсекам ограничена clipPath -->
  <path d="${shell}" fill="#eef0f1"/>
  <g clip-path="url(#${uid}c)">
    ${parts.join('')}${ticks.join('')}${seams.join('')}
    <rect x="${X(T0)}" y="${Y(TT)}" width="${U(T1 - T0)}" height="${U(TT - TB)}" fill="url(#${uid}s)"/>
  </g>
  <path d="${shell}" fill="none" stroke="${INK}" stroke-opacity="0.62" stroke-width="1.25"/>
  ${hatches.join('')}

  <!-- колёса полуприцепа и крыло тридема -->
  ${trailerAxles.map(wheel).join('')}
  <path d="M${P(trailerAxles[0] - 690, 760)} L${P(trailerAxles[0] - 690, 980)} Q${P(trailerAxles[0] - 690, 1150)} ${P(trailerAxles[0] - 500, 1150)}
    L${P(trailerAxles[2] + 500, 1150)} Q${P(trailerAxles[2] + 690, 1150)} ${P(trailerAxles[2] + 690, 980)} L${P(trailerAxles[2] + 690, 760)}"
    fill="none" stroke="${DARK}" stroke-width="2.5" stroke-linejoin="round"/>
  ${rect(trailerAxles[0] - 740, 220, trailerAxles[0] - 690, 980, `fill="${DARK}"`)}

  <!-- тягач: ведущее колесо с крылом -->
  ${wheel(DRIVE)}
  <path d="M${P(DRIVE - 600 * Math.cos(0.35), R + 600 * Math.sin(0.35))} A${U(600)} ${U(600)} 0 0 1 ${P(DRIVE + 600 * Math.cos(0.35), R + 600 * Math.sin(0.35))}" fill="none" stroke="${DARK}" stroke-width="2.5"/>

  <!-- кабина -->
  <path d="${lower}" fill="url(#${uid}b)" stroke="${INK}" stroke-opacity="0.55" stroke-width="1"/>
  <path d="M${P(15080, 760)} L${P(15880, 760)} L${P(15880, 520)} Q${P(15880, 430)} ${P(15790, 430)} L${P(15080, 430)} Z" fill="${STEEL}"/>
  ${rect(13250, 430, FRONT - ARCH, 1100, `fill="${STEEL}"`)}
  <path d="M${P(FRONT + ARCH, R)} A${U(ARCH)} ${U(ARCH)} 0 0 0 ${P(FRONT - ARCH, R)} L${P(FRONT - ARCH, 430)} L${P(FRONT + ARCH, 430)} Z" fill="#26282b"/>
  ${rect(13320, 540, 13740, 620, `fill="${MID}"`)}${rect(13320, 860, 13740, 940, `fill="${MID}"`)}
  <path d="${cab}" fill="url(#${uid}b)" stroke="${INK}" stroke-opacity="0.6" stroke-width="1.25" stroke-linejoin="round"/>
  <path d="${windscreen}" fill="#5f6a73"/>
  <path d="M${P(15420, 3820)} L${P(15700, 3820)} L${P(15690, 3740)} L${P(15420, 3740)} Z" fill="${STEEL}"/>
  <path d="${door}" fill="none" stroke="${INK}" stroke-opacity="0.35"/>
  <path d="${glass}" fill="#9aa6af" stroke="${INK}" stroke-opacity="0.45"/>
  <path d="M${P(14180, 3350)} L${P(15060, 3350)} L${P(14700, 2500)} L${P(14180, 2500)} Z" fill="#fff" fill-opacity="0.14"/>
  ${rect(14220, 2160, 14500, 2230, `rx="0.6" fill="${STEEL}"`)}
  ${[13760, 13880, 14000].map(px => `<line x1="${X(px)}" x2="${X(px)}" y1="${Y(3500)}" y2="${Y(2900)}" stroke="${INK}" stroke-opacity="0.18"/>`).join('')}
  ${rect(15700, 1110, 15880, 1250, `fill="#f1ead8" ${LINE}`)}
  <line x1="${X(13560)}" x2="${X(15830)}" y1="${Y(1280)}" y2="${Y(1280)}" stroke="${INK}" stroke-opacity="0.5"/>
  <!-- зеркала -->
  <path d="M${P(15650, 3150)} L${P(15900, 3150)} M${P(15720, 2350)} L${P(15900, 2350)}" stroke="${DARK}" stroke-width="1.5"/>
  ${rect(15880, 2300, 16010, 3230, `rx="${U(50)}" fill="${DARK}"`)}

  <!-- переднее колесо в арке -->
  ${wheel(FRONT)}

  <line x1="6" x2="994" y1="${G + 0.5}" y2="${G + 0.5}" stroke="${INK}" stroke-opacity="0.16"/>
  ${labels.join('')}
</svg>`);
}

/** Задняя ось тридема — для подвески за последним колесом. */
function a0(axles) { return axles[axles.length - 1]; }

/** Легенда к схеме цистерны: продукты и обозначения. */
export function truckLegend(comps, { plan = true } = {}) {
  const seen = new Map();
  comps.forEach(c => { if (c.product && !seen.has(c.product)) seen.set(c.product, c.productId); });
  return h('div.legend',
    [...seen].map(([name, id]) => h('span', h('span.swatch', { style: { background: productColor(name, id) } }), name)),
    plan ? h('span', h('span.plan-line'), 'план загрузки') : null);
}

/**
 * Мерная шкала резервуара: остаток (цвет продукта), объём, который можно принять (штриховка), деления по 10 %.
 */
export function tankGauge({ capacity, current, available, product, productId }) {
  const cap = Number(capacity) || 1;
  const cur = Math.max(0, Number(current) || 0);
  const free = Math.max(0, Number(available) || 0);
  const pc = Math.min(100, cur / cap * 100);
  const pf = Math.min(100 - pc, free / cap * 100);
  return h('div.gauge',
    h('div.gauge-bar',
      h('i', { style: { width: `${pc}%`, background: productColor(product, productId) } }),
      h('i.free', { style: { left: `${pc}%`, width: `${pf}%` } })),
    h('div.gauge-ticks'));
}

/** Исполнение строки заявки: принято (акцент), в работе (штриховка), отметка минимального объёма. */
export function lineGauge({ min, max, accepted, inWork }) {
  const scale = Number(max) || 1;
  const pa = Math.min(100, (Number(accepted) || 0) / scale * 100);
  const pw = Math.min(100 - pa, (Number(inWork) || 0) / scale * 100);
  const pm = Math.min(100, (Number(min) || 0) / scale * 100);
  return h('div.gauge',
    h('div.gauge-bar',
      h('i', { style: { width: `${pa}%`, background: 'var(--accent)' } }),
      h('i.free', { style: { left: `${pa}%`, width: `${pw}%` } }),
      h('i.marker', { style: { left: `${pm}%` }, title: 'Минимальный объём' })),
    h('div.gauge-ticks'));
}

/** Отсеки бензовоза вместе с загрузкой рейса: пустые отсеки тоже видны. */
export function compartmentsOf(t, compartments) {
  const own = compartments.filter(c => c.truck_id === t.truck_id).sort((a, b) => a.number - b.number);
  const loads = Object.fromEntries(t.loads.map(l => [l.compartment_number, l]));
  return (own.length ? own : t.loads.map(l => ({ number: l.compartment_number, capacity: l.capacity }))).map(c => {
    const l = loads[c.number];
    return {
      number: c.number, capacity: c.capacity, product: l?.product_name || null, productId: l?.product_id,
      planned: l?.planned_volume ?? null,
      // до фактической загрузки в отсеке ничего нет: показываем только план
      fill: l && l.actual_volume != null ? (l.current_volume ?? l.actual_volume) : null,
    };
  });
}

/** Мини-цистерна для списков: отсек № 1 справа, у тягача, как на большой схеме. */
export function tanker(comps) {
  const text = comps.map(c => `№ ${c.number}: ${c.product ? `${c.product}, ${c.fill != null ? L(c.fill) : `план ${L(c.planned)}`}` : 'пусто'}`);
  return h('div.tanker', { role: 'img', title: text.join('\n'), 'aria-label': text.join('; ') },
    [...comps].sort((a, b) => b.number - a.number).map(c => {
      const volume = c.fill ?? c.planned;
      const level = volume ? Math.min(100, Number(volume) / (Number(c.capacity) || 1) * 100) : 0;
      return h('span', { style: { flex: `${Number(c.capacity) || 1} 1 0` } },
        level ? h(`i${c.fill == null ? '.plan' : ''}`, { style: { height: `${level}%`, background: productColor(c.product, c.productId) } }) : null);
    }));
}

/**
 * Какие точки длинного маршрута показать: нефтебаза, последняя пройденная, следующие и конечная.
 * Возвращает индексы и пропуски {gap: сколько скрыто}.
 */
function visibleStops(total, done, max) {
  if (total <= max) return Array.from({ length: total }, (_, i) => i);
  const keep = new Set([0, total - 1]);
  // при трёх точках в середине остаётся следующая, при большем числе — ещё и последняя пройденная
  for (let i = Math.min(Math.max(1, max > 3 ? done - 1 : done), total - 2); keep.size < max - 1 && i < total; i++) keep.add(i);
  for (let i = total - 2; keep.size < max - 1; i--) keep.add(i);
  const out = [];
  let prev = -1;
  [...keep].sort((a, b) => a - b).forEach(i => {
    if (i - prev > 1) out.push({ gap: i - prev - 1 });
    out.push(i);
    prev = i;
  });
  return out;
}

const depotShort = name => String(name || 'Нефтебаза').replace(/^Нефтебаза\s*/, '') || 'Нефтебаза';

/** Полоса маршрута: нефтебаза ■ — АЗС ● — АЗС ○; done — сколько точек пройдено, считая нефтебазу. */
export function routeStrip(depot, stations, done = 0) {
  const names = [depotShort(depot), ...stations];
  const el = h('div.route-strip', { title: names.join(' → ') });
  visibleStops(names.length, done, names.length > 4 ? 3 : 4).forEach((p, k) => {
    const passed = i => i < done;
    if (p.gap) { el.append(h('span.seg'), h('span.more', `ещё ${p.gap}`)); return; }
    if (k > 0) el.append(h(`span.seg${passed(p) ? '.done' : ''}`));
    el.append(h(`span.node${p === 0 ? '.depot' : ''}${passed(p) ? '.done' : ''}`, h('b', names[p])));
  });
  return el;
}

/** Маршрут рейса на доске: точки со временем, фактическим или плановым. */
export function tripTrack(t) {
  const now = new Date();
  const stops = [...t.stops].sort((a, b) => a.seq_no - b.seq_no);
  const points = [{ name: depotShort(t.depot_name), actual: t.actual_start, planned: t.planned_start },
    ...stops.map(s => ({ name: s.station_name, actual: s.actual_arrival, planned: s.planned_arrival }))];
  const done = points.filter(p => p.actual).length;
  const shown = visibleStops(points.length, done, 5);
  let lastDay = '';
  return h('div.track', { title: points.map(p => p.name).join(' → ') }, shown.map((i, k) => {
    if (i.gap) return h('div.gap', h('span.track-dot'), h('div', `ещё ${i.gap}`));
    const p = points[i];
    const d = new Date(p.actual || p.planned);
    const date = d.toDateString() === lastDay ? '' : `, ${day(d)}`; // дата — только там, где она сменилась
    lastDay = d.toDateString();
    const following = shown[k + 1];
    const passed = p.actual && following !== undefined && !following.gap && points[following].actual;
    return h('div', { class: [i === 0 ? 'depot' : '', p.actual ? 'done' : '', passed ? 'passed' : ''].join(' ') },
      h('span.track-dot'),
      h('div.clip', p.name),
      h('time', { class: !p.actual && d < now ? 'late' : '', title: p.actual ? 'фактически' : 'по плану' },
        `${time(d)}${date}`));
  }));
}

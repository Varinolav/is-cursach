// Автоматическая проверка сценариев README (UC-01 – UC-03) через REST API на ЧИСТОЙ базе.
// Запуск: приложение запущено на http://localhost:8080, затем: node scripts/check-scenarios.mjs
// Другой адрес: переменная окружения API_URL (например, http://localhost:8081/api).
let failures = 0;
async function call(user, method, path, body) {
  const res = await fetch((process.env.API_URL || 'http://localhost:8080/api') + path, {
    method,
    headers: { Authorization: 'Basic ' + Buffer.from(user + ':password').toString('base64'), 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const t = await res.text();
  return { status: res.status, data: t ? JSON.parse(t) : null };
}
async function expect(name, user, method, path, body, ok = true, contains = '') {
  const r = await call(user, method, path, body);
  const good = (r.status < 300) === ok && (!contains || JSON.stringify(r.data).includes(contains));
  if (!good) failures++;
  console.log((good ? 'OK   ' : 'FAIL ') + name + (good ? '' : ' → ' + r.status + ' ' + JSON.stringify(r.data).slice(0, 300)));
  return r.data;
}
const day = n => { const d = new Date(); d.setDate(d.getDate() + n); d.setHours(6, 0, 0, 0); return d; };
const at = (n, h) => { const d = day(n); d.setHours(h); return d.toISOString(); };

// ---------- UC-01 ----------
console.log('== UC-01');
await expect('A1 min>max', 'station1', 'POST', '/requests', { lines: [{ tank_id: 1, min_volume: 5000, max_volume: 3000, window_start: at(2, 8), window_end: at(2, 18) }] }, false, 'Минимальный');
await expect('tank measurement', 'station2', 'PUT', '/tanks/5/measurement', { current_volume: 12500, available_volume: 11250 });
await expect('submit draft 10', 'station2', 'POST', '/requests/10/submit');
await expect('A2 truck 4', 'dispatch1', 'POST', '/trips/plan', { request_ids: [8], depot_id: 1, start: day(1).toISOString(), truck_id: 4 }, false, 'распределяется');
await expect('A2 req 9 truck 3', 'dispatch1', 'POST', '/trips/plan', { request_ids: [9], depot_id: 1, start: day(2).toISOString(), truck_id: 3 }, false, 'распределяется');
const plan = await expect('plan request 8', 'dispatch1', 'POST', '/trips/plan', { request_ids: [8], depot_id: 1, start: day(1).toISOString() });
const tripId = plan.trip_id;
await expect('A3 tank changed', 'station6', 'PUT', '/tanks/20/measurement', { current_volume: 14000, available_volume: 1000 });
await expect('A3 approve rejected', 'dispatch1', 'POST', `/trips/${tripId}/approve`, undefined, false, 'устарел');
await expect('A3 restore tank', 'station6', 'PUT', '/tanks/20/measurement', { current_volume: 14000, available_volume: 14500 });
await expect('approve', 'dispatch1', 'POST', `/trips/${tripId}/approve`);
await expect('request 8 planned', 'station6', 'GET', '/requests/8', undefined, true, '"status":"planned"');
await expect('depot1 sees trip', 'depot1', 'GET', `/trips/${tripId}`);

// ---------- UC-02 (trip 3) ----------
console.log('== UC-02');
await expect('start loading', 'depot2', 'POST', '/trips/3/start-loading');
await expect('load 1', 'depot2', 'PUT', '/trips/3/loads/6', { volume: 6000 });
await expect('A1 load 2 = 5000', 'depot2', 'PUT', '/trips/3/loads/7', { volume: 5000 });
await expect('A1 confirm rejected', 'depot2', 'POST', '/trips/3/confirm-loading', undefined, false, 'не совпадает');
const dev = await expect('A1 register deviation', 'depot2', 'POST', '/deviations', { trip_id: 3, delivery_id: 8, type: 'loading_mismatch', description: '5000 вместо 6000' });
await expect('UC03-A2 no valid decision', 'dispatch1', 'POST', `/deviations/${dev.id}/preview`, { decision: 'wait' }, true, '"allowed":false');
await expect('fix load 2', 'depot2', 'PUT', '/trips/3/loads/7', { volume: 6000 });
await expect('UC03-A3 preview ok', 'dispatch1', 'POST', `/deviations/${dev.id}/preview`, { decision: 'wait' }, true, '"allowed":true');
await expect('decide wait', 'dispatch1', 'POST', `/deviations/${dev.id}/decide`, { decision: 'wait' });
await expect('result', 'depot2', 'POST', `/deviations/${dev.id}/result`, { result: 'Отсек долит до 6000 л' });
await expect('close', 'dispatch1', 'POST', `/deviations/${dev.id}/close`);
await expect('confirm loading', 'depot2', 'POST', '/trips/3/confirm-loading');
await expect('depart', 'driver3', 'POST', '/trips/3/depart');
await expect('arrive st5', 'driver3', 'POST', '/stops/5/arrive');
await expect('A2 tank 15 avail 3000', 'station5', 'PUT', '/tanks/15/measurement', { current_volume: 9000, available_volume: 3000 });
await expect('A2 admit rejected', 'station5', 'POST', '/deliveries/7/admit', undefined, false, 'превышает');
await expect('restore tank 15', 'station5', 'PUT', '/tanks/15/measurement', { current_volume: 9000, available_volume: 14750 });
await expect('admit', 'station5', 'POST', '/deliveries/7/admit');
await expect('A3 complete too early', 'dispatch1', 'POST', '/trips/3/complete', { residual_action: 'no_residual' }, false, 'не по всем');
await expect('start', 'driver3', 'POST', '/deliveries/7/start');
await expect('finish', 'driver3', 'POST', '/deliveries/7/finish', { volume: 6000 }, true, '"movement_allowed":true');
await expect('accept', 'station5', 'POST', '/deliveries/7/accept', { volume: 6000 });
await expect('request 5 done', 'station5', 'GET', '/requests/5', undefined, true, '"status":"done"');
await expect('arrive st6', 'driver3', 'POST', '/stops/6/arrive');
await expect('admit st6', 'station6', 'POST', '/deliveries/8/admit');
await expect('start st6', 'driver3', 'POST', '/deliveries/8/start');
await expect('finish st6', 'driver3', 'POST', '/deliveries/8/finish', { volume: 6000 });
await expect('accept st6', 'station6', 'POST', '/deliveries/8/accept', { volume: 6000 });
await expect('complete', 'dispatch1', 'POST', '/trips/3/complete', { residual_action: 'no_residual' });

// ---------- UC-03 (trip 4) ----------
console.log('== UC-03');
await expect('blocked while suspended', 'station5', 'POST', '/deliveries/9/admit', undefined, false, 'приостановлен');
await expect('A1 partial 1500 preview', 'dispatch1', 'POST', '/deviations/3/preview', { decision: 'partial_discharge', volume: 1500 }, true, '4900');
await expect('A1 partial 1500 decide', 'dispatch1', 'POST', '/deviations/3/decide', { decision: 'partial_discharge', volume: 1500 }, false, '4900');
await expect('cancel preview', 'dispatch1', 'POST', '/deviations/3/preview', { decision: 'cancel_delivery' }, true, '"allowed":true');
await expect('cancel decide', 'dispatch1', 'POST', '/deviations/3/decide', { decision: 'cancel_delivery' });
await expect('trip resumed', 'dispatch1', 'GET', '/trips/4', undefined, true, '"status":"in_progress"');
await expect('close without result', 'dispatch1', 'POST', '/deviations/3/close', undefined, false, 'результат');
await expect('result', 'driver4', 'POST', '/deviations/3/result', { result: 'Возврат на нефтебазу' });
await expect('close', 'dispatch1', 'POST', '/deviations/3/close');
await expect('complete no_residual rejected', 'dispatch1', 'POST', '/trips/4/complete', { residual_action: 'no_residual' }, false, 'возврат');
await expect('complete return', 'dispatch1', 'POST', '/trips/4/complete', { residual_action: 'return_to_depot' });

// ---------- права ----------
console.log('== rights');
await expect('station cannot plan', 'station1', 'POST', '/trips/plan', {}, false);
await expect('driver cannot see requests', 'driver1', 'GET', '/requests', undefined, false);
await expect('station1 cannot see trip 4', 'station1', 'GET', '/trips/4', undefined, false);
await expect('wrong password', 'nobody', 'GET', '/auth/me', undefined, false);
console.log(failures === 0 ? 'ALL PASSED' : failures + ' FAILED');

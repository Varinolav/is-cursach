import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { get, post, put } from '../api';
import { useUser } from '../App';
import { Badge, ErrorBox, Info, useAction, useLoad } from '../components/common';
import History from '../components/History';
import {
  DELIVERY_STATUS, DEVIATION_STATUS, DEVIATION_TYPE, DECISION, MODE, RESIDUAL, TRIP_STATUS, dt, vol,
} from '../labels';

/**
 * Карточка рейса. Набор действий зависит от роли:
 * диспетчер — утверждение, отмена, завершение; оператор нефтебазы — загрузка;
 * водитель — выезд, прибытие, слив; оператор АЗС — допуск к сливу и приёмка.
 */
export default function TripPage() {
  const { id } = useParams();
  const user = useUser();
  const { data: t, error, reload } = useLoad(() => get('/trips/' + id), [id]);
  const { run, feedback, setMessage } = useAction(reload);
  const [volumes, setVolumes] = useState<Record<string, string>>({});
  const [residual, setResidual] = useState('no_residual');

  if (error) return <ErrorBox error={error} />;
  if (!t) return null;

  const role = user.role;
  const v = (key: string) => volumes[key] ?? '';
  const setV = (key: string, value: string) => setVolumes({ ...volumes, [key]: value });
  const num = (key: string) => (v(key) === '' ? null : Number(v(key)));
  const running = t.status === 'in_progress';
  const rest = t.loads.reduce((s: number, l: any) => s + Number(l.current_volume), 0);

  return (
    <>
      <h1>Рейс № {t.id} <Badge value={t.status} labels={TRIP_STATUS} /></h1>
      <div className="card grid2">
        <div>
          <div>Бензовоз: <b>{t.reg_number}</b> (насос: {t.has_pump ? 'есть' : 'нет'}, измерительная система: {t.has_meter ? 'есть' : 'нет'})</div>
          <div>Снаряжённая масса {t.curb_mass} кг, допустимая полная {t.max_gross_mass} кг</div>
          <div>Водитель: <b>{t.driver_name}</b></div>
          <div>Нефтебаза: <b>{t.depot_name}</b></div>
        </div>
        <div>
          <div>План: {dt(t.planned_start)} – {dt(t.planned_end)}</div>
          <div>Факт: {dt(t.actual_start)} – {dt(t.actual_end)}</div>
          {t.residual_action && <div>Решение по остатку: {RESIDUAL[t.residual_action]}</div>}
        </div>
      </div>

      {/* ---- действия диспетчера ---- */}
      {role === 'dispatcher' && (
        <div className="card">
          <div className="actions">
            {t.status === 'draft' && (
              <button onClick={() => run(() => post(`/trips/${t.id}/approve`), 'План утверждён, участники получили рейс')}>
                Утвердить план
              </button>
            )}
            {(t.status === 'draft' || t.status === 'approved') && (
              <button className="danger" onClick={() => run(() => post(`/trips/${t.id}/cancel`), 'Рейс отменён, заявки снова ожидают планирования')}>
                Отменить рейс
              </button>
            )}
            {(running || t.status === 'suspended') && (
              <>
                <label>Остаток в отсеках: {vol(rest)}. Решение по остатку
                  <select value={residual} onChange={e => setResidual(e.target.value)}>
                    {Object.entries(RESIDUAL).map(([k, x]) => <option key={k} value={k}>{x}</option>)}
                  </select>
                </label>
                <button onClick={() => run(() => post(`/trips/${t.id}/complete`, { residual_action: residual }), 'Рейс завершён')}>
                  Завершить рейс
                </button>
              </>
            )}
          </div>
          {t.status === 'draft' && <Info>Проверьте план загрузки, остановки и результаты проверки ниже, затем утвердите план.</Info>}
          {feedback}
        </div>
      )}

      {/* ---- действия оператора нефтебазы ---- */}
      {role === 'depot_operator' && (
        <div className="card">
          <div className="actions">
            {t.status === 'approved' && (
              <button onClick={() => run(() => post(`/trips/${t.id}/start-loading`), 'Загрузка начата')}>Начать загрузку</button>
            )}
            {t.status === 'loading' && (
              <button onClick={() => run(() => post(`/trips/${t.id}/confirm-loading`), 'Загрузка подтверждена, рейс готов к выезду')}>
                Подтвердить завершение загрузки
              </button>
            )}
          </div>
          {t.status === 'loading' && <Info>Внесите фактический объём по каждому отсеку в таблице «План загрузки» и подтвердите загрузку.</Info>}
          {feedback}
        </div>
      )}

      {/* ---- водитель и оператор АЗС: общие сообщения ---- */}
      {(role === 'driver' || role === 'station_operator') && (
        <div className="card">
          {role === 'driver' && t.status === 'ready' && (
            <button onClick={() => run(() => post(`/trips/${t.id}/depart`), 'Рейс начат')}>Выехать с нефтебазы</button>
          )}
          {t.status === 'suspended' && <Info>Рейс приостановлен до решения диспетчера по отклонению.</Info>}
          {role === 'station_operator' && (
            <Info>
              Перед допуском к сливу проверьте резервуар и актуальный свободный объём на странице{' '}
              <Link to="/tanks">«Резервуары»</Link>.
            </Info>
          )}
          {feedback}
        </div>
      )}

      {/* ---- план загрузки ---- */}
      <h2>План загрузки по отсекам</h2>
      <table>
        <thead>
          <tr><th>Отсек</th><th>Вместимость</th><th>Продукт</th><th>Режим</th><th>План</th><th>Факт</th><th>Остаток</th>
            {role === 'depot_operator' && t.status === 'loading' && <th>Фактически загружено</th>}</tr>
        </thead>
        <tbody>
          {t.loads.map((l: any) => {
            const mismatch = l.actual_volume !== null && Number(l.actual_volume) !== Number(l.planned_volume);
            return (
              <tr key={l.id}>
                <td>{l.compartment_number}</td>
                <td>{vol(l.capacity)}</td>
                <td>{l.product_name}</td>
                <td>{MODE[l.discharge_mode]}</td>
                <td>{vol(l.planned_volume)}</td>
                <td style={mismatch ? { color: '#a33', fontWeight: 'bold' } : {}}>
                  {vol(l.actual_volume)}{mismatch && ' — расхождение с планом'}
                </td>
                <td>{vol(l.current_volume)}</td>
                {role === 'depot_operator' && t.status === 'loading' && (
                  <td>
                    <input type="number" style={{ width: 90 }} value={v('load' + l.id)}
                           placeholder={String(l.actual_volume ?? l.planned_volume)}
                           onChange={e => setV('load' + l.id, e.target.value)} />{' '}
                    <button className="secondary"
                            onClick={() => run(() => put(`/trips/${t.id}/loads/${l.id}`, { volume: num('load' + l.id) ?? Number(l.planned_volume) }), 'Объём отсека ' + l.compartment_number + ' сохранён')}>
                      Сохранить
                    </button>
                  </td>
                )}
              </tr>
            );
          })}
        </tbody>
      </table>

      {/* ---- остановки и поставки ---- */}
      <h2>Маршрут и поставки</h2>
      {t.stops.map((s: any) => (
        <div className="card" key={s.id}>
          <h3>
            Остановка {s.seq_no}: {s.station_name} ({s.address}). План прибытия {dt(s.planned_arrival)},
            факт {dt(s.actual_arrival)}
          </h3>
          {role === 'driver' && running && !s.actual_arrival && (
            <button onClick={() => run(() => post(`/stops/${s.id}/arrive`), 'Прибытие на ' + s.station_name + ' отмечено')}>
              Отметить прибытие
            </button>
          )}
          <table>
            <thead>
              <tr><th>Поставка</th><th>Заявка</th><th>Продукт</th><th>Отсек</th><th>Резервуар</th><th>Статус</th><th>План</th><th>Отпущено</th><th>Принято</th><th>Действия</th></tr>
            </thead>
            <tbody>
              {s.deliveries.map((d: any) => (
                <tr key={d.id}>
                  <td>{d.id}</td>
                  <td>{role === 'depot_operator' || role === 'driver' ? d.request_id : <Link to={'/requests/' + d.request_id}>№ {d.request_id}</Link>}</td>
                  <td>{d.product_name}{d.needs_pump && ' (нужен насос)'}</td>
                  <td>{d.compartment_number} ({MODE[d.discharge_mode]})</td>
                  <td>№ {d.tank_number}: остаток {vol(d.tank_current)}, свободно {vol(d.tank_available)}</td>
                  <td><Badge value={d.status} labels={DELIVERY_STATUS} /></td>
                  <td>{vol(d.planned_volume)}</td>
                  <td>{vol(d.dispensed_volume)}</td>
                  <td>{vol(d.accepted_volume)}</td>
                  <td>
                    <DeliveryActions d={d} role={role} running={running} stationId={s.station_id} userStation={user.station_id}
                                     value={v('d' + d.id)} setValue={x => setV('d' + d.id, x)}
                                     run={run} setMessage={setMessage} />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ))}

      {/* ---- проверка плана ---- */}
      <h2>Проверка ограничений плана (BR-04 – BR-11)</h2>
      {t.violations.length === 0
        ? <div className="success">Нарушений нет: объёмы, остатки перед каждым участком, масса, нагрузки на оси и окна приёма допустимы.</div>
        : (
          <div className="error">
            <b>Обнаружены нарушения:</b>
            <ul>{t.violations.map((x: any, i: number) => <li key={i}>{x.rule_code}: {x.details}</li>)}</ul>
          </div>
        )}

      {/* ---- отклонения ---- */}
      <h2>Отклонения</h2>
      {t.deviations.length > 0 && (
        <table>
          <thead><tr><th>№</th><th>Тип</th><th>Поставка</th><th>Описание</th><th>Статус</th><th>Решение</th><th>Результат</th></tr></thead>
          <tbody>
            {t.deviations.map((d: any) => (
              <tr key={d.id}>
                <td>{d.id}</td>
                <td>{DEVIATION_TYPE[d.type]}</td>
                <td>{d.delivery_id ?? '—'}</td>
                <td>{d.description}</td>
                <td><Badge value={d.status} labels={DEVIATION_STATUS} /></td>
                <td>{d.decision ? DECISION[d.decision] : '—'}</td>
                <td>{d.result ?? '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p><Link to="/deviations">Перейти к отклонениям</Link></p>
      {['depot_operator', 'driver', 'station_operator'].includes(role) &&
        ['approved', 'loading', 'ready', 'in_progress', 'suspended'].includes(t.status) && (
          <DeviationForm trip={t} onDone={reload} />
        )}

      <History rows={t.history} labels={TRIP_STATUS} />
    </>
  );
}

function DeliveryActions(props: {
  d: any; role: string; running: boolean; stationId: number; userStation: number | null;
  value: string; setValue: (v: string) => void;
  run: (a: () => Promise<unknown>, success?: string) => Promise<void>;
  setMessage: (m: string | null) => void;
}) {
  const { d, role, running, value, setValue, run, setMessage } = props;
  const ownStation = role === 'station_operator' && props.stationId === props.userStation;

  if (role === 'station_operator' && ownStation && running && d.status === 'arrived') {
    return (
      <button onClick={() => run(() => post(`/deliveries/${d.id}/admit`), 'Слив по поставке ' + d.id + ' допущен')}>
        Подтвердить условия и допустить к сливу
      </button>
    );
  }
  if (role === 'station_operator' && ownStation && d.status === 'measured') {
    return (
      <>
        <input type="number" style={{ width: 90 }} placeholder={String(d.dispensed_volume)} value={value}
               onChange={e => setValue(e.target.value)} />{' '}
        <button onClick={() => run(() => post(`/deliveries/${d.id}/accept`, { volume: value === '' ? Number(d.dispensed_volume) : Number(value) }),
          'Приёмка подтверждена, топливо оприходовано')}>
          Подтвердить приёмку
        </button>
      </>
    );
  }
  if (role === 'driver' && running && d.status === 'admitted') {
    return <button onClick={() => run(() => post(`/deliveries/${d.id}/start`), 'Слив начат')}>Начать слив</button>;
  }
  if (role === 'driver' && running && d.status === 'discharging') {
    return (
      <>
        <input type="number" style={{ width: 90 }} placeholder={String(d.planned_volume)} value={value}
               onChange={e => setValue(e.target.value)} />{' '}
        <button onClick={() => run(async () => {
          const r = await post(`/deliveries/${d.id}/finish`, { volume: value === '' ? Number(d.planned_volume) : Number(value) });
          // результат проверки допустимости дальнейшего движения показывается после обновления
          setTimeout(() => setMessage(r.movement_allowed
            ? 'Слив завершён. Дальнейшее движение допустимо.'
            : 'Слив завершён. Дальнейшее движение недопустимо: ' + r.warnings.join('; ')
              + '. Зарегистрируйте отклонение.'), 0);
        })}>
          Завершить слив
        </button>
      </>
    );
  }
  return <span className="muted">—</span>;
}

function DeviationForm({ trip, onDone }: { trip: any; onDone: () => void }) {
  const [type, setType] = useState('other');
  const [deliveryId, setDeliveryId] = useState('');
  const [description, setDescription] = useState('');
  const { run, feedback } = useAction(onDone);
  const deliveries = trip.stops.flatMap((s: any) => s.deliveries.map((d: any) => ({ ...d, station: s.station_name })));

  return (
    <div className="card">
      <h3>Зарегистрировать отклонение</h3>
      <label>Тип
        <select value={type} onChange={e => setType(e.target.value)}>
          {Object.entries(DEVIATION_TYPE).map(([k, x]) => <option key={k} value={k}>{x}</option>)}
        </select>
      </label>
      <label>Затронутая поставка
        <select value={deliveryId} onChange={e => setDeliveryId(e.target.value)}>
          <option value="">— весь рейс —</option>
          {deliveries.map((d: any) => (
            <option key={d.id} value={d.id}>№ {d.id}: {d.station}, {d.product_name}, {d.planned_volume} л</option>
          ))}
        </select>
      </label>
      <label style={{ display: 'flex' }}>Причина и фактические данные
        <textarea value={description} onChange={e => setDescription(e.target.value)} />
      </label>
      <button onClick={() => run(async () => {
        await post('/deviations', {
          trip_id: trip.id, delivery_id: Number(deliveryId) || null, type, description,
        });
        setDescription('');
      }, 'Отклонение зарегистрировано и передано диспетчеру')}>
        Зарегистрировать
      </button>
      {feedback}
    </div>
  );
}

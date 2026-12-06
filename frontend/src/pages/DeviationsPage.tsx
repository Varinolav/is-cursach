import { useState } from 'react';
import { Link } from 'react-router-dom';
import { get, post } from '../api';
import { useUser } from '../App';
import { Badge, ErrorBox, useAction, useLoad } from '../components/common';
import { DECISION, DEVIATION_STATUS, DEVIATION_TYPE, TRIP_STATUS, dt, vol } from '../labels';

/**
 * Урегулирование отклонений (UC-03): диспетчер пересчитывает оставшийся план для выбранного решения
 * и утверждает допустимое решение; участник регистрирует результат; диспетчер закрывает отклонение.
 */
export default function DeviationsPage() {
  const { data, error, reload } = useLoad(() => get('/deviations'));
  return (
    <>
      <h1>Отклонения</h1>
      <ErrorBox error={error} />
      {data?.length === 0 && <div className="muted">Отклонений нет</div>}
      {data?.map((d: any) => <DeviationCard key={d.id} d={d} reload={reload} />)}
    </>
  );
}

function DeviationCard({ d, reload }: { d: any; reload: () => void }) {
  const user = useUser();
  const { run, feedback } = useAction(reload);
  const [decision, setDecision] = useState('wait');
  const [volume, setVolume] = useState('');
  const [preview, setPreview] = useState<any>(null);
  const [result, setResult] = useState('');
  const dispatcher = user.role === 'dispatcher';
  const body = () => ({ decision, volume: volume === '' ? null : Number(volume) });

  return (
    <div className="card">
      <h3>
        Отклонение № {d.id}: {DEVIATION_TYPE[d.type]} <Badge value={d.status} labels={DEVIATION_STATUS} />
      </h3>
      <div>
        Рейс <Link to={'/trips/' + d.trip_id}>№ {d.trip_id}</Link> ({d.reg_number}, <Badge value={d.trip_status} labels={TRIP_STATUS} />)
        {d.delivery_id && <> · поставка № {d.delivery_id} на {d.station_name}, план {vol(d.delivery_planned)}</>}
      </div>
      <div>Описание: {d.description}</div>
      <div className="muted">
        Зарегистрировано {dt(d.registered_at)}; решение {dt(d.decided_at)}; закрыто {dt(d.closed_at)}
      </div>
      {d.decision && <div>Решение диспетчера: <b>{DECISION[d.decision]}</b></div>}
      {d.result && <div>Результат: {d.result}</div>}

      {dispatcher && d.status === 'open' && (
        <div className="row">
          <label>Решение
            <select value={decision} onChange={e => { setDecision(e.target.value); setPreview(null); }}>
              {Object.entries(DECISION).map(([k, x]) => <option key={k} value={k}>{x}</option>)}
            </select>
          </label>
          {decision === 'partial_discharge' && (
            <label>Объём частичного слива, л
              <input type="number" value={volume} onChange={e => { setVolume(e.target.value); setPreview(null); }} />
            </label>
          )}
          <button className="secondary" onClick={() => run(async () => setPreview(await post(`/deviations/${d.id}/preview`, body())))}>
            Пересчитать оставшийся план
          </button>
          <button onClick={() => run(() => post(`/deviations/${d.id}/decide`, body()), 'Решение утверждено')}>
            Утвердить решение
          </button>
        </div>
      )}
      {preview && (
        <div className={preview.allowed ? 'success' : 'error'}>
          {preview.message}
          {preview.deliveries && (
            <ul>
              {preview.deliveries.map((x: any) => (
                <li key={x.id}>Остановка {x.seq_no} ({x.station_name}), поставка {x.id}, отсек {x.compartment_number}: {x.status === 'cancelled' ? 'отменена' : vol(x.planned_volume)}</li>
              ))}
            </ul>
          )}
        </div>
      )}

      {d.status === 'decided' && !dispatcher && (
        <div className="row">
          <label style={{ flex: 1 }}>Результат выполненного действия
            <input value={result} onChange={e => setResult(e.target.value)} />
          </label>
          <button onClick={() => run(() => post(`/deviations/${d.id}/result`, { result }), 'Результат зарегистрирован')}>
            Зарегистрировать результат
          </button>
        </div>
      )}
      {d.status === 'decided' && dispatcher && (
        <div className="actions">
          <button onClick={() => run(() => post(`/deviations/${d.id}/close`), 'Отклонение закрыто')}>Закрыть отклонение</button>
          {!d.result && <span className="muted">Ожидается результат от участника поставки</span>}
        </div>
      )}
      {feedback}
    </div>
  );
}

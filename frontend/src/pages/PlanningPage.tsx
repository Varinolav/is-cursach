import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { get, post } from '../api';
import { Badge, ErrorBox, Info, useLoad } from '../components/common';
import { REQUEST_STATUS, dt, fromLocalInput, toLocalInput, vol } from '../labels';

/**
 * Планирование (UC-01, шаги 3–4): диспетчер выбирает поданные заявки (FR-08), нефтебазу и время начала;
 * система подбирает машину, водителя, распределение по отсекам и порядок остановок (FR-09 – FR-14).
 */
export default function PlanningPage() {
  const navigate = useNavigate();
  const { data: submitted } = useLoad(() => get('/requests?status=submitted'));
  const { data: partial } = useLoad(() => get('/requests?status=partially_done'));
  const { data: depots } = useLoad(() => get('/depots'));
  const { data: drivers } = useLoad(() => get('/drivers'));
  const [selected, setSelected] = useState<number[]>([]);
  const [depotId, setDepotId] = useState('');
  const [start, setStart] = useState(() => {
    const d = new Date();
    d.setDate(d.getDate() + 1);
    d.setHours(6, 0, 0, 0);
    return toLocalInput(d.toISOString());
  });
  const [truckId, setTruckId] = useState('');
  const [driverId, setDriverId] = useState('');
  const [trucks, setTrucks] = useState<any[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  // свободные бензовозы на 12 часов от начала рейса (функция available_trucks)
  useEffect(() => {
    if (!start) return;
    const from = new Date(start);
    const to = new Date(from.getTime() + 12 * 3600 * 1000);
    get(`/trucks/available?from=${encodeURIComponent(from.toISOString())}&to=${encodeURIComponent(to.toISOString())}`)
      .then(setTrucks).catch(() => setTrucks([]));
  }, [start]);

  const requests = [...(submitted ?? []), ...(partial ?? [])];
  const toggle = (id: number) =>
    setSelected(selected.includes(id) ? selected.filter(x => x !== id) : [...selected, id]);

  const plan = async () => {
    setError(null);
    setBusy(true);
    try {
      const r = await post('/trips/plan', {
        request_ids: selected,
        depot_id: Number(depotId) || null,
        start: fromLocalInput(start),
        truck_id: Number(truckId) || null,
        driver_id: Number(driverId) || null,
      });
      navigate('/trips/' + r.trip_id);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <h1>Планирование рейса</h1>
      <Info>
        Отметьте заявки, выберите нефтебазу и время начала рейса. Машину и водителя можно не указывать — система
        подберёт свободные. Сформированный план сохраняется черновиком рейса, который нужно проверить и утвердить.
      </Info>
      <h2>Заявки, ожидающие планирования</h2>
      <table>
        <thead><tr><th></th><th>№</th><th>АЗС</th><th>Статус</th><th>Строк</th><th>Объём (мин–макс)</th><th>Подана</th><th>Комментарий</th></tr></thead>
        <tbody>
          {requests.map(r => (
            <tr key={r.id} className={selected.includes(r.id) ? 'selected' : ''}>
              <td><input type="checkbox" checked={selected.includes(r.id)} onChange={() => toggle(r.id)} /></td>
              <td><Link to={'/requests/' + r.id}>{r.id}</Link></td>
              <td>{r.station_name}</td>
              <td><Badge value={r.status} labels={REQUEST_STATUS} /></td>
              <td>{r.line_count}</td>
              <td>{vol(r.total_min)} – {vol(r.total_max)}</td>
              <td>{dt(r.submitted_at)}</td>
              <td>{r.comment}</td>
            </tr>
          ))}
          {requests.length === 0 && <tr><td colSpan={8} className="muted">Нет поданных заявок</td></tr>}
        </tbody>
      </table>

      <div className="card" style={{ marginTop: 14 }}>
        <label>Нефтебаза
          <select value={depotId} onChange={e => setDepotId(e.target.value)}>
            <option value="">— выберите —</option>
            {depots?.map((d: any) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </label>
        <label>Начало рейса<input type="datetime-local" value={start} onChange={e => setStart(e.target.value)} /></label>
        <label>Бензовоз (необязательно)
          <select value={truckId} onChange={e => setTruckId(e.target.value)}>
            <option value="">подобрать автоматически</option>
            {trucks.map(t => (
              <option key={t.truck_id} value={t.truck_id}>
                {t.reg_number}: {t.total_capacity} л, насос {t.has_pump ? 'есть' : 'нет'}, счётчик {t.has_meter ? 'есть' : 'нет'}
              </option>
            ))}
          </select>
        </label>
        <label>Водитель (необязательно)
          <select value={driverId} onChange={e => setDriverId(e.target.value)}>
            <option value="">подобрать автоматически</option>
            {drivers?.map((d: any) => <option key={d.id} value={d.id}>{d.full_name}</option>)}
          </select>
        </label>
        <div>
          <button disabled={busy || selected.length === 0} onClick={plan}>
            {busy ? 'Поиск плана…' : 'Сформировать план'}
          </button>
        </div>
        <ErrorBox error={error} />
      </div>
    </>
  );
}

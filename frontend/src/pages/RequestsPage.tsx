import { Link } from 'react-router-dom';
import { get } from '../api';
import { useUser } from '../App';
import { Badge, ErrorBox, useLoad } from '../components/common';
import { REQUEST_STATUS, dt, vol } from '../labels';
import { useState } from 'react';

/** Список заявок: оператор АЗС — заявки своей станции, диспетчер и администратор — все. */
export default function RequestsPage() {
  const user = useUser();
  const [status, setStatus] = useState('');
  const { data, error } = useLoad(() => get('/requests' + (status ? '?status=' + status : '')), [status]);

  return (
    <>
      <h1>Заявки</h1>
      <div className="row">
        {user.role === 'station_operator' && <Link to="/requests/new"><button>Новая заявка</button></Link>}
        <label>Статус
          <select value={status} onChange={e => setStatus(e.target.value)}>
            <option value="">все</option>
            {Object.entries(REQUEST_STATUS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
      </div>
      <ErrorBox error={error} />
      <table>
        <thead>
          <tr><th>№</th><th>АЗС</th><th>Статус</th><th>Строк</th><th>Объём (мин–макс)</th><th>Создана</th><th>Подана</th><th>Комментарий</th></tr>
        </thead>
        <tbody>
          {data?.map((r: any) => (
            <tr key={r.id}>
              <td><Link to={'/requests/' + r.id}>{r.id}</Link></td>
              <td>{r.station_name}</td>
              <td><Badge value={r.status} labels={REQUEST_STATUS} /></td>
              <td>{r.line_count}</td>
              <td>{vol(r.total_min)} – {vol(r.total_max)}</td>
              <td>{dt(r.created_at)}</td>
              <td>{dt(r.submitted_at)}</td>
              <td>{r.comment}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

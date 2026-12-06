import { Link } from 'react-router-dom';
import { get } from '../api';
import { Badge, ErrorBox, useLoad } from '../components/common';
import { TRIP_STATUS, dt } from '../labels';

/** Рейсы, доступные пользователю (диспетчер — все; остальные — связанные с их АЗС, нефтебазой или ими самими). */
export default function TripsPage() {
  const { data, error } = useLoad(() => get('/trips'));
  return (
    <>
      <h1>Рейсы</h1>
      <ErrorBox error={error} />
      <table>
        <thead>
          <tr><th>№</th><th>Статус</th><th>Бензовоз</th><th>Водитель</th><th>Нефтебаза</th><th>Маршрут</th><th>План</th><th>Факт</th><th>Отклонения</th></tr>
        </thead>
        <tbody>
          {data?.map((t: any) => (
            <tr key={t.id}>
              <td><Link to={'/trips/' + t.id}>{t.id}</Link></td>
              <td><Badge value={t.status} labels={TRIP_STATUS} /></td>
              <td>{t.reg_number}</td>
              <td>{t.driver_name}</td>
              <td>{t.depot_name}</td>
              <td>{t.route}</td>
              <td>{dt(t.planned_start)} – {dt(t.planned_end)}</td>
              <td>{dt(t.actual_start)} – {dt(t.actual_end)}</td>
              <td>{t.open_deviations > 0 ? <b>{t.open_deviations} незакрытых</b> : '—'}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

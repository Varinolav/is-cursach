import { Link, useParams } from 'react-router-dom';
import { get, post } from '../api';
import { useUser } from '../App';
import { Badge, ErrorBox, useAction, useLoad } from '../components/common';
import { DELIVERY_STATUS, REQUEST_STATUS, TRIP_STATUS, dt, vol } from '../labels';
import History from '../components/History';

/** Карточка заявки: состояние (FR-32), строки и степень исполнения (FR-30), поставки и история. */
export default function RequestViewPage() {
  const { id } = useParams();
  const user = useUser();
  const { data: r, error, reload } = useLoad(() => get('/requests/' + id), [id]);
  const { run, feedback } = useAction(reload);

  if (error) return <ErrorBox error={error} />;
  if (!r) return null;
  const own = user.role === 'station_operator';

  return (
    <>
      <h1>Заявка № {r.id} — {r.station_name} <Badge value={r.status} labels={REQUEST_STATUS} /></h1>
      <div className="card">
        <div>Создана: {dt(r.created_at)}; подана: {dt(r.submitted_at)}</div>
        {r.comment && <div>Комментарий: {r.comment}</div>}
        {own && (
          <div className="actions" style={{ marginTop: 10 }}>
            {r.status === 'draft' && <Link to={'/requests/' + r.id + '/edit'}><button className="secondary">Редактировать</button></Link>}
            {r.status === 'draft' && <button onClick={() => run(() => post('/requests/' + r.id + '/submit'), 'Заявка подана диспетчеру')}>Подать</button>}
            {(r.status === 'draft' || r.status === 'submitted') && (
              <button className="danger" onClick={() => run(() => post('/requests/' + r.id + '/cancel'), 'Заявка отменена')}>Отменить</button>
            )}
          </div>
        )}
        {feedback}
      </div>

      <h2>Строки и исполнение</h2>
      <table>
        <thead>
          <tr><th>Строка</th><th>Продукт</th><th>Резервуар</th><th>Интервал объёма</th><th>Предпочт.</th><th>Окно приёма</th><th>Насос</th><th>Принято</th><th>В работе</th><th>Исполнение</th></tr>
        </thead>
        <tbody>
          {r.lines.map((l: any) => (
            <tr key={l.id}>
              <td>{l.id}</td>
              <td>{l.product_name}</td>
              <td>№ {l.tank_number} (доступно {vol(l.tank_available)})</td>
              <td>{vol(l.min_volume)} – {vol(l.max_volume)}</td>
              <td>{vol(l.preferred_volume)}</td>
              <td>{dt(l.window_start)} – {dt(l.window_end)}</td>
              <td>{l.needs_pump ? 'да' : 'нет'}</td>
              <td>{vol(l.accepted_total)}</td>
              <td>{vol(l.in_work_total)}</td>
              <td>{Math.min(100, Math.round((100 * l.accepted_total) / l.min_volume))} % от минимума</td>
            </tr>
          ))}
        </tbody>
      </table>

      <h2>Поставки по заявке</h2>
      <table>
        <thead><tr><th>Поставка</th><th>Рейс</th><th>Статус</th><th>План</th><th>Отпущено</th><th>Принято</th><th>Оприходовано</th></tr></thead>
        <tbody>
          {r.deliveries.map((d: any) => (
            <tr key={d.id}>
              <td>{d.id}</td>
              <td>
                {user.role === 'depot_operator' ? d.trip_id : <Link to={'/trips/' + d.trip_id}>№ {d.trip_id}</Link>}{' '}
                <Badge value={d.trip_status} labels={TRIP_STATUS} />
              </td>
              <td><Badge value={d.status} labels={DELIVERY_STATUS} /></td>
              <td>{vol(d.planned_volume)}</td>
              <td>{vol(d.dispensed_volume)}</td>
              <td>{vol(d.accepted_volume)}</td>
              <td>{dt(d.posted_at)}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <History rows={r.history} labels={REQUEST_STATUS} />
    </>
  );
}

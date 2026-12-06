import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { get, post, put } from '../api';
import { useUser } from '../App';
import { ErrorBox } from '../components/common';
import { fromLocalInput, toLocalInput } from '../labels';

interface LineForm {
  tank_id: string;
  min_volume: string;
  max_volume: string;
  preferred_volume: string;
  window_start: string;
  window_end: string;
  needs_pump: boolean;
}

const emptyLine = (): LineForm => ({
  tank_id: '', min_volume: '', max_volume: '', preferred_volume: '',
  window_start: '', window_end: '', needs_pump: false,
});

/** Создание заявки и редактирование черновика оператором АЗС (FR-05, FR-06). */
export default function RequestEditPage() {
  const { id } = useParams();
  const user = useUser();
  const navigate = useNavigate();
  const [tanks, setTanks] = useState<any[]>([]);
  const [products, setProducts] = useState<Record<number, string>>({});
  const [comment, setComment] = useState('');
  const [lines, setLines] = useState<LineForm[]>([emptyLine()]);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    get('/tanks').then(all => setTanks(all.filter((t: any) => t.station_id === user.station_id)));
    get('/products').then(all => setProducts(Object.fromEntries(all.map((p: any) => [p.id, p.name]))));
    if (id) {
      get('/requests/' + id).then(r => {
        setComment(r.comment ?? '');
        setLines(r.lines.map((l: any) => ({
          tank_id: String(l.tank_id),
          min_volume: String(l.min_volume),
          max_volume: String(l.max_volume),
          preferred_volume: l.preferred_volume == null ? '' : String(l.preferred_volume),
          window_start: toLocalInput(l.window_start),
          window_end: toLocalInput(l.window_end),
          needs_pump: l.needs_pump,
        })));
      }).catch(setError);
    }
  }, [id, user.station_id]);

  const change = (i: number, field: keyof LineForm, value: string | boolean) =>
    setLines(lines.map((l, k) => (k === i ? { ...l, [field]: value } : l)));

  const save = async (submit: boolean) => {
    setError(null);
    const body = {
      comment: comment || null,
      lines: lines.map(l => ({
        tank_id: Number(l.tank_id) || null,
        min_volume: l.min_volume === '' ? null : Number(l.min_volume),
        max_volume: l.max_volume === '' ? null : Number(l.max_volume),
        preferred_volume: l.preferred_volume === '' ? null : Number(l.preferred_volume),
        window_start: fromLocalInput(l.window_start),
        window_end: fromLocalInput(l.window_end),
        needs_pump: l.needs_pump,
      })),
    };
    try {
      let requestId = id;
      if (id) {
        await put('/requests/' + id, body);
      } else {
        requestId = String((await post('/requests', body)).id);
      }
      if (submit) await post('/requests/' + requestId + '/submit');
      navigate('/requests/' + requestId);
    } catch (e) {
      setError(e);
    }
  };

  return (
    <>
      <h1>{id ? 'Редактирование черновика заявки № ' + id : 'Новая заявка'}</h1>
      <div className="card">
        <label style={{ display: 'flex' }}>Комментарий
          <textarea value={comment} onChange={e => setComment(e.target.value)} />
        </label>
      </div>
      {lines.map((l, i) => (
        <div className="card" key={i}>
          <h3>Строка {i + 1}</h3>
          <label>Резервуар (продукт)
            <select value={l.tank_id} onChange={e => change(i, 'tank_id', e.target.value)}>
              <option value="">— выберите —</option>
              {tanks.map(t => (
                <option key={t.id} value={t.id}>
                  № {t.number} — {products[t.product_id]} (доступно {t.available_volume} л)
                </option>
              ))}
            </select>
          </label>
          <label>Мин. объём, л<input type="number" value={l.min_volume} onChange={e => change(i, 'min_volume', e.target.value)} /></label>
          <label>Макс. объём, л<input type="number" value={l.max_volume} onChange={e => change(i, 'max_volume', e.target.value)} /></label>
          <label>Предпочтительный, л<input type="number" value={l.preferred_volume} onChange={e => change(i, 'preferred_volume', e.target.value)} /></label>
          <label>Начало окна приёма<input type="datetime-local" value={l.window_start} onChange={e => change(i, 'window_start', e.target.value)} /></label>
          <label>Конец окна приёма<input type="datetime-local" value={l.window_end} onChange={e => change(i, 'window_end', e.target.value)} /></label>
          <label className="inline"><input type="checkbox" checked={l.needs_pump} onChange={e => change(i, 'needs_pump', e.target.checked)} />Нужен насос</label>
          {lines.length > 1 && (
            <button className="secondary" onClick={() => setLines(lines.filter((_, k) => k !== i))}>Удалить строку</button>
          )}
        </div>
      ))}
      <div className="actions">
        <button className="secondary" onClick={() => setLines([...lines, emptyLine()])}>Добавить строку</button>
        <button className="secondary" onClick={() => save(false)}>Сохранить черновик</button>
        <button onClick={() => save(true)}>Сохранить и подать</button>
      </div>
      <ErrorBox error={error} />
    </>
  );
}

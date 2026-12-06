import { useState } from 'react';
import { get, put } from '../api';
import { useUser } from '../App';
import { useAction, useLoad } from '../components/common';
import { dt, vol } from '../labels';

/** Резервуары своей АЗС: регистрация текущего остатка и доступного объёма приёма (FR-07). */
export default function TanksPage() {
  const user = useUser();
  const { data: tanks, reload } = useLoad(() => get('/tanks'));
  const { data: products } = useLoad(() => get('/products'));
  const { run, feedback } = useAction(reload);
  const [form, setForm] = useState<Record<number, { current: string; available: string }>>({});

  const name = (id: number) => products?.find((p: any) => p.id === id)?.name;
  const own = (tanks ?? []).filter((t: any) => t.station_id === user.station_id);

  return (
    <>
      <h1>Резервуары АЗС</h1>
      {feedback}
      <table>
        <thead>
          <tr><th>№</th><th>Продукт</th><th>Вместимость</th><th>Текущий остаток</th><th>Доступный объём приёма</th><th>Замер</th><th>Новый замер</th></tr>
        </thead>
        <tbody>
          {own.map((t: any) => {
            const f = form[t.id] ?? { current: String(t.current_volume), available: String(t.available_volume) };
            const set = (k: 'current' | 'available', value: string) => setForm({ ...form, [t.id]: { ...f, [k]: value } });
            return (
              <tr key={t.id}>
                <td>{t.number}</td>
                <td>{name(t.product_id)}</td>
                <td>{vol(t.capacity)}</td>
                <td>{vol(t.current_volume)}</td>
                <td>{vol(t.available_volume)}</td>
                <td>{dt(t.measured_at)}</td>
                <td>
                  <div className="row">
                    <label>Остаток, л<input type="number" style={{ width: 90 }} value={f.current} onChange={e => set('current', e.target.value)} /></label>
                    <label>Доступно, л<input type="number" style={{ width: 90 }} value={f.available} onChange={e => set('available', e.target.value)} /></label>
                    <button onClick={() => run(() => put(`/tanks/${t.id}/measurement`, {
                      current_volume: Number(f.current), available_volume: Number(f.available),
                    }), 'Замер резервуара № ' + t.number + ' сохранён')}>Сохранить</button>
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </>
  );
}

import { useState } from 'react';
import { get, post, put } from '../api';
import { useAction, useLoad } from '../components/common';
import { ROLE } from '../labels';

/** Учётные записи и назначение ролей (FR-04). Оператор АЗС привязывается к АЗС, оператор нефтебазы — к нефтебазе. */
export default function UsersPage() {
  const { data: users, reload } = useLoad(() => get('/users'));
  const { data: roles } = useLoad(() => get('/roles'));
  const { data: stations } = useLoad(() => get('/stations'));
  const { data: depots } = useLoad(() => get('/depots'));
  const { run, feedback } = useAction(reload);
  const empty = { login: '', password: '', full_name: '', role_id: '', station_id: '', depot_id: '', active: true };
  const [form, setForm] = useState<any>(empty);
  const [editId, setEditId] = useState<number | null>(null);

  const set = (k: string, v: any) => setForm({ ...form, [k]: v });
  const name = (rows: any[] | null, id: number | null) => rows?.find(r => r.id === id)?.name ?? '—';

  const save = () => run(async () => {
    const body = {
      ...form,
      role_id: Number(form.role_id) || null,
      station_id: Number(form.station_id) || null,
      depot_id: Number(form.depot_id) || null,
      password: form.password || null,
    };
    if (editId === null) await post('/users', body);
    else await put('/users/' + editId, body);
    setForm(empty);
    setEditId(null);
  }, 'Пользователь сохранён');

  return (
    <>
      <h1>Пользователи и роли</h1>
      <table>
        <thead><tr><th>id</th><th>Логин</th><th>ФИО</th><th>Роль</th><th>АЗС</th><th>Нефтебаза</th><th>Активен</th><th></th></tr></thead>
        <tbody>
          {users?.map((u: any) => (
            <tr key={u.id}>
              <td>{u.id}</td>
              <td>{u.login}</td>
              <td>{u.full_name}</td>
              <td>{ROLE[u.role]}</td>
              <td>{name(stations, u.station_id)}</td>
              <td>{name(depots, u.depot_id)}</td>
              <td>{u.active ? 'да' : 'нет'}</td>
              <td>
                <button className="secondary" onClick={() => {
                  setEditId(u.id);
                  setForm({ ...u, password: '', station_id: u.station_id ?? '', depot_id: u.depot_id ?? '' });
                }}>Изменить</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <div className="card" style={{ marginTop: 14 }}>
        <h2>{editId === null ? 'Новый пользователь' : 'Изменение пользователя ' + editId}</h2>
        <label>Логин<input value={form.login} onChange={e => set('login', e.target.value)} /></label>
        <label>Пароль{editId !== null && ' (пусто — не менять)'}<input type="password" value={form.password} onChange={e => set('password', e.target.value)} /></label>
        <label>ФИО<input value={form.full_name} onChange={e => set('full_name', e.target.value)} /></label>
        <label>Роль
          <select value={form.role_id} onChange={e => set('role_id', e.target.value)}>
            <option value="">—</option>
            {roles?.map((r: any) => <option key={r.id} value={r.id}>{ROLE[r.name] ?? r.name}</option>)}
          </select>
        </label>
        <label>АЗС (для оператора АЗС)
          <select value={form.station_id} onChange={e => set('station_id', e.target.value)}>
            <option value="">—</option>
            {stations?.map((s: any) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </label>
        <label>Нефтебаза (для оператора нефтебазы)
          <select value={form.depot_id} onChange={e => set('depot_id', e.target.value)}>
            <option value="">—</option>
            {depots?.map((d: any) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </label>
        <label className="inline"><input type="checkbox" checked={form.active} onChange={e => set('active', e.target.checked)} />Активен</label>
        <div className="actions">
          <button onClick={save}>Сохранить</button>
          {editId !== null && <button className="secondary" onClick={() => { setEditId(null); setForm(empty); }}>Отмена</button>}
        </div>
        {feedback}
      </div>
    </>
  );
}

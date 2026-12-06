import { useState } from 'react';
import { del, get, post, put } from '../api';
import { useAction, useLoad } from './common';
import { dt, fromLocalInput, toLocalInput } from '../labels';

export interface Field {
  name: string;
  label: string;
  type: 'text' | 'number' | 'bool' | 'datetime' | 'select';
  options?: { value: string | number; label: string }[];
}

/**
 * Таблица справочника с формой добавления и изменения.
 * keys — для таблиц связей без собственного id: запись идентифицируется парой полей,
 * сохранение выполняется POST (вставка или обновление), удаление — DELETE с параметрами.
 */
export default function CrudTable({ title, endpoint, fields, keys, onChange }: {
  title: string; endpoint: string; fields: Field[]; keys?: [string, string]; onChange?: () => void;
}) {
  const { data, reload } = useLoad(() => get(endpoint), [endpoint]);
  const after = () => { reload(); onChange?.(); };
  const { run, feedback } = useAction(after);
  const [form, setForm] = useState<Record<string, any>>({});
  const [editId, setEditId] = useState<number | null>(null);

  const show = (f: Field, value: any) => {
    if (f.type === 'bool') return value ? 'да' : 'нет';
    if (f.type === 'datetime') return dt(value);
    if (f.type === 'select') return f.options?.find(o => String(o.value) === String(value))?.label ?? value;
    return value;
  };

  const toBody = () => {
    const body: Record<string, any> = {};
    for (const f of fields) {
      const value = form[f.name];
      const numeric = f.type === 'number' || (f.type === 'select' && typeof f.options?.[0]?.value === 'number');
      if (value === '' || value == null) body[f.name] = f.type === 'bool' ? false : null;
      else if (numeric) body[f.name] = Number(value);
      else if (f.type === 'bool') body[f.name] = !!value;
      else if (f.type === 'datetime') body[f.name] = fromLocalInput(value ?? '');
      else body[f.name] = value ?? null;
    }
    return body;
  };

  const edit = (row: any) => {
    const values: Record<string, any> = {};
    for (const f of fields) values[f.name] = f.type === 'datetime' ? toLocalInput(row[f.name]) : row[f.name];
    setForm(values);
    setEditId(keys ? null : row.id);
  };

  const save = () => run(async () => {
    if (keys || editId === null) await post(endpoint, toBody());
    else await put(`${endpoint}/${editId}`, toBody());
    setForm({});
    setEditId(null);
  }, 'Сохранено');

  const remove = (row: any) => run(() => (keys
    ? del(`${endpoint}?${keys[0].replace(/_(\w)/g, (_, c) => c.toUpperCase())}=${row[keys[0]]}&${keys[1].replace(/_(\w)/g, (_, c) => c.toUpperCase())}=${row[keys[1]]}`)
    : del(`${endpoint}/${row.id}`)), 'Удалено');

  return (
    <div className="card">
      <h2>{title}</h2>
      <table>
        <thead>
          <tr>{!keys && <th>id</th>}{fields.map(f => <th key={f.name}>{f.label}</th>)}<th></th></tr>
        </thead>
        <tbody>
          {data?.map((row: any, i: number) => (
            <tr key={keys ? i : row.id}>
              {!keys && <td>{row.id}</td>}
              {fields.map(f => <td key={f.name}>{show(f, row[f.name])}</td>)}
              <td className="actions">
                <button className="secondary" onClick={() => edit(row)}>Изменить</button>
                <button className="danger" onClick={() => remove(row)}>Удалить</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <h3>{editId !== null ? `Изменение записи ${editId}` : 'Новая запись'}{keys && ' (или изменение по ключу)'}</h3>
      <div className="row">
        {fields.map(f => (
          <label key={f.name} className={f.type === 'bool' ? 'inline' : ''}>
            {f.type === 'bool' ? (
              <input type="checkbox" checked={!!form[f.name]} onChange={e => setForm({ ...form, [f.name]: e.target.checked })} />
            ) : null}
            {f.label}
            {f.type === 'select' && (
              <select value={form[f.name] ?? ''} onChange={e => setForm({ ...form, [f.name]: e.target.value })}>
                <option value="">—</option>
                {f.options?.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            )}
            {(f.type === 'text' || f.type === 'number' || f.type === 'datetime') && (
              <input type={f.type === 'datetime' ? 'datetime-local' : f.type} value={form[f.name] ?? ''}
                     onChange={e => setForm({ ...form, [f.name]: e.target.value })} />
            )}
          </label>
        ))}
        <button onClick={save}>Сохранить</button>
        {(editId !== null || Object.keys(form).length > 0) && (
          <button className="secondary" onClick={() => { setForm({}); setEditId(null); }}>Очистить</button>
        )}
      </div>
      {feedback}
    </div>
  );
}

import { dt } from '../labels';

const ACTION: Record<string, string> = { insert: 'создание', update: 'изменение', delete: 'удаление' };

/** История операций над объектом из журнала operation_log. */
export default function History({ rows, labels }: { rows: any[]; labels: Record<string, string> }) {
  return (
    <>
      <h2>История операций</h2>
      <table>
        <thead><tr><th>Время</th><th>Действие</th><th>Пользователь</th><th>Состояние после операции</th></tr></thead>
        <tbody>
          {rows.map((h, i) => (
            <tr key={i}>
              <td>{dt(h.performed_at)}</td>
              <td>{ACTION[h.action] ?? h.action}</td>
              <td>{h.user_name ?? 'система (начальные данные)'}</td>
              <td>{labels[h.status] ?? h.status}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

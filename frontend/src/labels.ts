// Русские названия значений перечислимых типов и вспомогательное форматирование.

export const ROLE: Record<string, string> = {
  admin: 'Администратор',
  dispatcher: 'Диспетчер',
  station_operator: 'Оператор АЗС',
  depot_operator: 'Оператор нефтебазы',
  driver: 'Водитель',
};

export const REQUEST_STATUS: Record<string, string> = {
  draft: 'черновик',
  submitted: 'подана',
  planned: 'запланирована',
  in_progress: 'исполняется',
  partially_done: 'частично исполнена',
  done: 'исполнена',
  cancelled: 'отменена',
};

export const TRIP_STATUS: Record<string, string> = {
  draft: 'черновик',
  approved: 'утверждён',
  loading: 'загрузка',
  ready: 'готов к выезду',
  in_progress: 'выполняется',
  suspended: 'приостановлен',
  completed: 'завершён',
  cancelled: 'отменён',
};

export const DELIVERY_STATUS: Record<string, string> = {
  planned: 'запланирована',
  arrived: 'прибыл',
  admitted: 'допущен к сливу',
  discharging: 'слив',
  measured: 'замер выполнен',
  accepted: 'принята',
  partially_accepted: 'принята частично',
  rejected: 'отказ',
  cancelled: 'отменена',
};

export const DEVIATION_TYPE: Record<string, string> = {
  loading_mismatch: 'расхождение загрузки с планом',
  product_shortage: 'недостаток продукта',
  insufficient_space: 'недостаточно места в резервуаре',
  product_mismatch: 'несоответствие продукта',
  equipment_failure: 'неисправность оборудования',
  delay: 'задержка',
  other: 'другое',
};

export const DEVIATION_STATUS: Record<string, string> = {
  open: 'открыто',
  decided: 'решение принято',
  closed: 'закрыто',
};

export const DECISION: Record<string, string> = {
  wait: 'ожидание',
  reschedule: 'перенос (заявка снова ожидает планирования)',
  cancel_delivery: 'отмена поставки',
  partial_discharge: 'частичный слив',
};

export const MODE: Record<string, string> = { full: 'полный слив', metered: 'дозированный' };

export const RESIDUAL: Record<string, string> = {
  no_residual: 'остатка нет',
  return_to_depot: 'возврат на нефтебазу',
};

export function dt(value: string | null | undefined): string {
  if (!value) return '—';
  return new Date(value).toLocaleString('ru-RU', {
    day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit',
  });
}

export function vol(value: number | null | undefined): string {
  if (value === null || value === undefined) return '—';
  return Number(value).toLocaleString('ru-RU') + ' л';
}

/** Значение для <input type="datetime-local"> из ISO-строки. */
export function toLocalInput(value: string | null | undefined): string {
  if (!value) return '';
  const d = new Date(value);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/** ISO-строка с часовым поясом из значения <input type="datetime-local">. */
export function fromLocalInput(value: string): string | null {
  return value ? new Date(value).toISOString() : null;
}

import { ReactNode, useCallback, useEffect, useState } from 'react';
import { ApiError } from '../api';

/** Сообщение об ошибке с причинами (например, причины недопустимости плана). */
export function ErrorBox({ error }: { error: unknown }) {
  if (!error) return null;
  const message = error instanceof Error ? error.message : String(error);
  const reasons = error instanceof ApiError ? error.reasons : [];
  return (
    <div className="error">
      <b>{message}</b>
      {reasons.length > 0 && (
        <ul>
          {reasons.map((r, i) => <li key={i}>{r}</li>)}
        </ul>
      )}
    </div>
  );
}

export function Info({ children }: { children: ReactNode }) {
  return <div className="info">{children}</div>;
}

export function Badge({ value, labels }: { value: string; labels: Record<string, string> }) {
  return <span className={'badge badge-' + value}>{labels[value] ?? value}</span>;
}

/** Загрузка данных с повторным запросом по reload(). */
export function useLoad<T>(loader: () => Promise<T>, deps: unknown[] = []) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<unknown>(null);
  const reload = useCallback(() => {
    loader().then(d => { setData(d); setError(null); }).catch(setError);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  useEffect(() => { reload(); }, [reload]);
  return { data, error, reload };
}

/**
 * Выполнение действия: показывает ошибку или сообщение об успехе и обновляет данные.
 */
export function useAction(after?: () => void) {
  const [error, setError] = useState<unknown>(null);
  const [message, setMessage] = useState<string | null>(null);
  const run = async (action: () => Promise<unknown>, success?: string) => {
    setError(null);
    setMessage(null);
    try {
      await action();
      if (success) setMessage(success);
      after?.();
    } catch (e) {
      setError(e);
    }
  };
  const feedback = (
    <>
      <ErrorBox error={error} />
      {message && <div className="success">{message}</div>}
    </>
  );
  return { run, feedback, setMessage, setError };
}

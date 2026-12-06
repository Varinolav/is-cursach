import { createContext, useContext, useEffect, useState } from 'react';
import { NavLink, Navigate, Route, Routes } from 'react-router-dom';
import { clearCredentials, get, hasCredentials, saveCredentials, User } from './api';
import { ErrorBox } from './components/common';
import { ROLE } from './labels';
import RequestsPage from './pages/RequestsPage';
import RequestEditPage from './pages/RequestEditPage';
import RequestViewPage from './pages/RequestViewPage';
import PlanningPage from './pages/PlanningPage';
import TripsPage from './pages/TripsPage';
import TripPage from './pages/TripPage';
import DeviationsPage from './pages/DeviationsPage';
import TanksPage from './pages/TanksPage';
import AdminPage from './pages/AdminPage';
import UsersPage from './pages/UsersPage';

const UserContext = createContext<User | null>(null);

/** Текущий пользователь (страницы показываются только после входа). */
export function useUser(): User {
  return useContext(UserContext)!;
}

/** Пункты меню по ролям. */
const MENU: Record<User['role'], { to: string; label: string }[]> = {
  admin: [
    { to: '/admin', label: 'Справочники' },
    { to: '/users', label: 'Пользователи' },
    { to: '/requests', label: 'Заявки' },
    { to: '/trips', label: 'Рейсы' },
  ],
  dispatcher: [
    { to: '/planning', label: 'Планирование' },
    { to: '/trips', label: 'Рейсы' },
    { to: '/deviations', label: 'Отклонения' },
    { to: '/requests', label: 'Заявки' },
  ],
  station_operator: [
    { to: '/requests', label: 'Заявки' },
    { to: '/tanks', label: 'Резервуары' },
    { to: '/trips', label: 'Поставки на АЗС' },
    { to: '/deviations', label: 'Отклонения' },
  ],
  depot_operator: [
    { to: '/trips', label: 'Рейсы нефтебазы' },
    { to: '/deviations', label: 'Отклонения' },
  ],
  driver: [
    { to: '/trips', label: 'Мои рейсы' },
    { to: '/deviations', label: 'Отклонения' },
  ],
};

export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(hasCredentials());

  useEffect(() => {
    if (hasCredentials()) {
      get<User>('/auth/me').then(setUser).catch(() => clearCredentials()).finally(() => setChecking(false));
    }
  }, []);

  if (checking) return null;
  if (!user) return <LoginPage onLogin={setUser} />;

  const logout = () => {
    clearCredentials();
    setUser(null);
  };

  return (
    <UserContext.Provider value={user}>
      <header>
        <span className="title">Доставка нефтепродуктов</span>
        <nav>
          {MENU[user.role].map(m => <NavLink key={m.to} to={m.to}>{m.label}</NavLink>)}
        </nav>
        <span className="user">{user.full_name} ({ROLE[user.role]})</span>
        <button className="secondary" onClick={logout}>Выйти</button>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<Navigate to={MENU[user.role][0].to} />} />
          <Route path="/requests" element={<RequestsPage />} />
          <Route path="/requests/new" element={<RequestEditPage />} />
          <Route path="/requests/:id" element={<RequestViewPage />} />
          <Route path="/requests/:id/edit" element={<RequestEditPage />} />
          <Route path="/planning" element={<PlanningPage />} />
          <Route path="/trips" element={<TripsPage />} />
          <Route path="/trips/:id" element={<TripPage />} />
          <Route path="/deviations" element={<DeviationsPage />} />
          <Route path="/tanks" element={<TanksPage />} />
          <Route path="/admin" element={<AdminPage />} />
          <Route path="/users" element={<UsersPage />} />
          <Route path="*" element={<Navigate to="/" />} />
        </Routes>
      </main>
    </UserContext.Provider>
  );
}

function LoginPage({ onLogin }: { onLogin: (u: User) => void }) {
  const [login, setLogin] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<unknown>(null);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    saveCredentials(login, password);
    try {
      onLogin(await get<User>('/auth/me'));
    } catch (err) {
      clearCredentials();
      setError(err);
    }
  };

  return (
    <form className="card login" onSubmit={submit}>
      <h1>Вход в систему</h1>
      <label>Логин<input value={login} onChange={e => setLogin(e.target.value)} autoFocus /></label>
      <label>Пароль<input type="password" value={password} onChange={e => setPassword(e.target.value)} /></label>
      <ErrorBox error={error} />
      <button type="submit">Войти</button>
    </form>
  );
}

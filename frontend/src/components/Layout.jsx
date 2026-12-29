import { Link, useNavigate } from 'react-router-dom';
import { roleHome, useAuth } from '../context/AuthContext.jsx';

export default function Layout({ children }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const onLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <Link to={user ? roleHome(user.role) : '/'} className="brand">QueueLess</Link>
          <nav className="nav-links">
            <Link to="/doctors">Doctors</Link>
            {user?.role === 'PATIENT' && (
              <>
                <Link to="/patient">Dashboard</Link>
                <Link to="/appointments/my">My Appointments</Link>
                <Link to="/queue/my-status">Queue Status</Link>
              </>
            )}
            {user?.role === 'RECEPTIONIST' && (
              <Link to="/receptionist">Receptionist</Link>
            )}
            {user?.role === 'DOCTOR' && (
              <Link to="/doctor">Doctor Queue</Link>
            )}
            {user?.role === 'ADMIN' && (
              <>
                <Link to="/admin">Admin</Link>
                <Link to="/admin/doctors">Manage Doctors</Link>
                <Link to="/admin/reports">Reports</Link>
              </>
            )}
          </nav>
          <div className="nav-user">
            {user ? (
              <>
                <span className="user-pill">{user.name} · {user.role}</span>
                <button type="button" className="btn btn-outline btn-sm" onClick={onLogout}>Logout</button>
              </>
            ) : (
              <>
                <Link to="/login" className="btn btn-outline btn-sm">Login</Link>
                <Link to="/register" className="btn btn-primary btn-sm">Register</Link>
              </>
            )}
          </div>
        </div>
      </header>
      <main className="main-content">{children}</main>
    </div>
  );
}

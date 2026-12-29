import { Navigate } from 'react-router-dom';
import { roleHome, useAuth } from '../context/AuthContext.jsx';

export default function ProtectedRoute({ roles, children }) {
  const { user, loading } = useAuth();

  if (loading) {
    return <div className="container"><p className="muted">Checking session…</p></div>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  if (roles && !roles.includes(user.role)) {
    return (
      <div className="container">
        <div className="card">
          <h2>Access denied</h2>
          <p className="muted">Your role ({user.role}) does not have permission to view this page.</p>
          <a href={roleHome(user.role)} className="btn btn-primary">Go to Dashboard</a>
        </div>
      </div>
    );
  }
  return children;
}

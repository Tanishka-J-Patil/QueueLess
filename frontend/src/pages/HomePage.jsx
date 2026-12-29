import { useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { roleHome, useAuth } from '../context/AuthContext.jsx';
import { fetchHealth } from '../services/api.js';

export default function HomePage() {
  const { user, loading: authLoading } = useAuth();
  const [health, setHealth] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadHealth = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      setHealth(await fetchHealth());
    } catch (err) {
      setHealth(err.response?.data || null);
      setError('Could not reach the backend API.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { loadHealth(); }, [loadHealth]);

  if (!authLoading && user) {
    return <Navigate to={roleHome(user.role)} replace />;
  }

  const backendUp = health?.status === 'UP';
  const dbUp = health?.database?.status === 'UP';

  return (
    <div className="container">
      <div className="card">
        <p className="eyebrow">Smart Clinic Queue Management</p>
        <h1>QueueLess</h1>
        <p className="muted">Book appointments, check in online, track your live token and estimated wait time.</p>
        <div className="btn-group" style={{ margin: '1rem 0 1.25rem' }}>
          <Link to="/doctors" className="btn btn-primary">Browse Doctors</Link>
          <Link to="/login" className="btn btn-outline">Login</Link>
          <Link to="/register" className="btn btn-outline">Create Patient Account</Link>
        </div>
        <div className="grid">
          <div className="stat-card">
            <div className="stat-label">Backend API</div>
            <div style={{ marginTop: '0.35rem' }}>
              <span className={`badge ${backendUp ? 'badge-up' : 'badge-down'}`}>
                {loading ? 'CHECKING' : backendUp ? 'UP' : 'DOWN'}
              </span>
            </div>
          </div>
          <div className="stat-card">
            <div className="stat-label">MySQL Database</div>
            <div style={{ marginTop: '0.35rem' }}>
              <span className={`badge ${dbUp ? 'badge-up' : 'badge-down'}`}>
                {loading ? 'CHECKING' : dbUp ? 'UP' : 'DOWN'}
              </span>
            </div>
          </div>
        </div>
        {error && <div className="alert alert-error" style={{ marginTop: '0.75rem' }}>{error}</div>}
        <button type="button" className="btn btn-outline btn-sm" style={{ marginTop: '0.75rem' }} onClick={loadHealth} disabled={loading}>
          {loading ? 'Checking…' : 'Retry Health Check'}
        </button>
      </div>
    </div>
  );
}

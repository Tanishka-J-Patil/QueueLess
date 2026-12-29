import { useCallback, useState } from 'react';
import { Link } from 'react-router-dom';
import { usePolling } from '../hooks/usePolling.js';
import api, { extractErrorMessage } from '../services/api.js';

export default function QueueTrackingPage() {
  const [entries, setEntries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setError('');
    try {
      const res = await api.get('/api/queue/my-status');
      setEntries(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  const { lastUpdated, refresh } = usePolling(load, 10000, true);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Live Queue Status</h1>
          <p className="muted">
            Auto-refreshes every 10 seconds while visible.
            {lastUpdated && ` Last updated: ${lastUpdated.toLocaleTimeString()}`}
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={refresh}>Refresh Now</button>
      </div>

      {error && <div className="alert alert-error">{error} <button type="button" className="btn btn-outline btn-sm" onClick={refresh}>Retry</button></div>}

      {loading ? <p className="muted">Loading queue status…</p> : entries.length === 0 ? (
        <div className="card">
          <p className="muted">You are not checked in to any queue today.</p>
          <Link to="/appointments/my" className="btn btn-primary btn-sm">Go to My Appointments</Link>
        </div>
      ) : (
        <div className="grid">
          {entries.map((e) => (
            <div key={e.queueEntryId} className="card">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span className="token-big">{e.tokenNumber}</span>
                <span className={`badge badge-${e.status.toLowerCase()}`}>{e.status}</span>
              </div>
              <p><strong>{e.doctorName}</strong> ({e.doctorSpecialization})</p>
              <p className="muted">Date: {e.queueDate}</p>
              <div className="grid" style={{ marginTop: '0.75rem' }}>
                <div className="stat-card">
                  <div className="stat-label">Position</div>
                  <div className="stat-value">{e.status === 'WAITING' ? `#${e.position}` : '—'}</div>
                </div>
                <div className="stat-card">
                  <div className="stat-label">Ahead</div>
                  <div className="stat-value">{e.status === 'WAITING' ? e.patientsAhead : 0}</div>
                </div>
              </div>
              <p style={{ marginTop: '0.9rem', fontWeight: 600 }}>
                Estimated wait: {e.waitMessage || 'Unavailable'}
              </p>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

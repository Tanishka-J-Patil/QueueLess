import { useCallback, useState } from 'react';
import { useAuth } from '../context/AuthContext.jsx';
import { usePolling } from '../hooks/usePolling.js';
import api, { extractErrorMessage, formatToday } from '../services/api.js';

export default function DoctorDashboardPage() {
  const { user } = useAuth();
  const doctorId = user?.doctorId;
  const today = formatToday();
  const [queue, setQueue] = useState([]);
  const [appointments, setAppointments] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    if (!doctorId) return;
    try {
      const [qRes, aRes] = await Promise.all([
        api.get(`/api/queue/doctor/${doctorId}?date=${today}`),
        api.get(`/api/doctors/${doctorId}/appointments?date=${today}`),
      ]);
      setQueue(qRes.data);
      setAppointments(aRes.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  }, [doctorId, today]);

  const { lastUpdated, refresh } = usePolling(load, 10000, Boolean(doctorId));

  const act = async (fn, msg) => {
    setBusy(true); setError(''); setMessage('');
    try {
      await fn();
      setMessage(msg);
      await refresh();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const serving = queue.find((q) => q.status === 'SERVING');
  const waiting = queue.filter((q) => q.status === 'WAITING');
  const completed = queue.filter((q) => q.status === 'COMPLETED');

  if (!doctorId) {
    return <div className="card"><p className="muted">No doctor profile linked to this account.</p></div>;
  }

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{user.name}</h1>
          <p className="muted">
            Today: {today} · Auto-refreshes every 10s.
            {lastUpdated && ` Last updated: ${lastUpdated.toLocaleTimeString()}`}
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={refresh}>Refresh</button>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {message && <div className="alert alert-ok">{message}</div>}

      <div className="card">
        <h2>Current Patient</h2>
        {serving ? (
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
            <div>
              <span className="token-big">{serving.tokenNumber}</span>
              <p style={{ margin: 0 }}><strong>{serving.patientName}</strong> ({serving.bookingType})</p>
            </div>
            <button
              type="button"
              className="btn btn-primary"
              disabled={busy}
              onClick={() => window.confirm('Complete this consultation?') && act(() => api.post(`/api/queue/${serving.id}/complete`), 'Consultation completed.')}
            >
              Complete Consultation
            </button>
          </div>
        ) : (
          <p className="muted">No patient currently being served.</p>
        )}
      </div>

      <div className="grid">
        <div className="card">
          <h2>Next Waiting ({waiting.length})</h2>
          {waiting.length === 0 ? <p className="muted">Queue is empty.</p> : (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Token</th><th>Patient</th><th>Type</th><th>Action</th></tr></thead>
                <tbody>
                  {waiting.map((q, idx) => (
                    <tr key={q.id}>
                      <td><strong>{q.tokenNumber}</strong></td>
                      <td>{q.patientName}</td>
                      <td>{q.bookingType}</td>
                      <td>
                        {idx === 0 && !serving ? (
                          <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={() => act(() => api.post(`/api/queue/${q.id}/start`), `Started ${q.tokenNumber}.`)}>
                            Start
                          </button>
                        ) : '—'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <div className="card">
          <h2>Completed Today ({completed.length})</h2>
          {completed.length === 0 ? <p className="muted">None completed yet.</p> : (
            <div className="table-wrap">
              <table>
                <thead><tr><th>Token</th><th>Patient</th><th>Done At</th></tr></thead>
                <tbody>
                  {completed.map((q) => (
                    <tr key={q.id}>
                      <td>{q.tokenNumber}</td>
                      <td>{q.patientName}</td>
                      <td>{q.completedTime ? new Date(q.completedTime).toLocaleTimeString() : '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      <div className="card">
        <h2>Today&apos;s Appointments ({appointments.length})</h2>
        {appointments.length === 0 ? <p className="muted">No appointments scheduled today.</p> : (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Time</th><th>Patient</th><th>Type</th><th>Status</th></tr></thead>
              <tbody>
                {appointments.map((a) => (
                  <tr key={a.id}>
                    <td>{a.startTime ? a.startTime.slice(0, 5) : 'Walk-in'}</td>
                    <td>{a.patientName}</td>
                    <td>{a.bookingType}</td>
                    <td><span className={`badge badge-${a.status.toLowerCase()}`}>{a.status}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}

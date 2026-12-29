import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { extractErrorMessage, formatToday } from '../services/api.js';

export default function ReportsPage() {
  const [date, setDate] = useState(formatToday);
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get(`/api/admin/reports/daily?date=${date}`);
      setReport(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [date]);

  useEffect(() => { load(); }, [load]);

  return (
    <div>
      <div className="page-header">
        <h1>Daily Reports</h1>
        <div className="btn-group">
          <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          <Link to="/admin" className="btn btn-outline btn-sm">Back to Admin</Link>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {loading && <p className="muted">Loading report…</p>}

      {report && (
        <>
          <div className="grid" style={{ marginBottom: '1rem' }}>
            <div className="stat-card"><div className="stat-label">Total</div><div className="stat-value">{report.totalAppointments}</div></div>
            <div className="stat-card"><div className="stat-label">Online / Walk-in</div><div className="stat-value">{report.onlineAppointments} / {report.walkInAppointments}</div></div>
            <div className="stat-card"><div className="stat-label">Avg Wait (check-in → serving)</div><div className="stat-value">{report.averageWaitMinutes != null ? `${report.averageWaitMinutes}m` : '—'}</div></div>
            <div className="stat-card"><div className="stat-label">Avg Consultation</div><div className="stat-value">{report.averageConsultationMinutes != null ? `${report.averageConsultationMinutes}m` : '—'}</div></div>
          </div>

          <div className="card">
            <h2>Status Breakdown ({report.date})</h2>
            <div className="table-wrap">
              <table>
                <thead><tr><th>Status</th><th>Count</th></tr></thead>
                <tbody>
                  {Object.entries(report.statusCounts || {}).map(([status, count]) => (
                    <tr key={status}>
                      <td><span className={`badge badge-${status.toLowerCase()}`}>{status}</span></td>
                      <td>{count}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
}

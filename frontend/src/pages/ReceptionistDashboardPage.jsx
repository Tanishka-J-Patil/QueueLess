import { useCallback, useEffect, useState } from 'react';
import { usePolling } from '../hooks/usePolling.js';
import api, { extractErrorMessage, formatToday } from '../services/api.js';

export default function ReceptionistDashboardPage() {
  const today = formatToday();
  const [doctors, setDoctors] = useState([]);
  const [selectedDoctorId, setSelectedDoctorId] = useState('');
  const [queue, setQueue] = useState([]);
  const [appointments, setAppointments] = useState([]);
  const [patientQuery, setPatientQuery] = useState('');
  const [patients, setPatients] = useState([]);
  const [walkIn, setWalkIn] = useState({ patientId: '', fullName: '', contactNumber: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    api.get('/api/doctors')
      .then((res) => {
        setDoctors(res.data);
        if (res.data.length > 0) setSelectedDoctorId(String(res.data[0].id));
      })
      .catch((err) => setError(extractErrorMessage(err)));
  }, []);

  const loadData = useCallback(async () => {
    if (!selectedDoctorId) return;
    try {
      const [qRes, aRes] = await Promise.all([
        api.get(`/api/queue/doctor/${selectedDoctorId}?date=${today}`),
        api.get(`/api/appointments?date=${today}&size=100`),
      ]);
      setQueue(qRes.data);
      setAppointments(aRes.data.content || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  }, [selectedDoctorId, today]);

  const { lastUpdated, refresh } = usePolling(loadData, 10000, Boolean(selectedDoctorId));

  const searchPatients = async (e) => {
    e.preventDefault();
    try {
      const res = await api.get(`/api/patients?search=${encodeURIComponent(patientQuery)}`);
      setPatients(res.data.content || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const act = async (fn, successMsg) => {
    setBusy(true); setError(''); setMessage('');
    try {
      await fn();
      if (successMsg) setMessage(successMsg);
      await refresh();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const submitWalkIn = (e) => {
    e.preventDefault();
    if (!selectedDoctorId) return;
    const payload = {
      doctorId: Number(selectedDoctorId),
      patientId: walkIn.patientId ? Number(walkIn.patientId) : null,
      fullName: walkIn.patientId ? null : walkIn.fullName,
      contactNumber: walkIn.contactNumber || null,
    };
    act(async () => {
      const res = await api.post('/api/queue/walk-in', payload);
      setWalkIn({ patientId: '', fullName: '', contactNumber: '' });
      setMessage(`Walk-in added with token ${res.data.tokenNumber}.`);
    });
  };

  const waiting = queue.filter((q) => q.status === 'WAITING');
  const moveWaiting = (entryId, delta) => {
    const idx = waiting.findIndex((w) => w.id === entryId);
    const target = idx + delta;
    if (idx < 0 || target < 0 || target >= waiting.length) return;
    const ids = waiting.map((w) => w.id);
    const [moved] = ids.splice(idx, 1);
    ids.splice(target, 0, moved);
    act(() => api.put(`/api/queue/doctor/${selectedDoctorId}/order`, { orderedQueueEntryIds: ids }), 'Queue order updated.');
  };

  const statusCounts = ['BOOKED', 'WAITING', 'SERVING', 'COMPLETED', 'CANCELLED', 'NO_SHOW'].reduce((acc, s) => {
    acc[s] = appointments.filter((a) => a.status === s).length;
    return acc;
  }, {});

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Receptionist Dashboard</h1>
          <p className="muted">
            Date: {today} · Auto-refreshes every 10s.
            {lastUpdated && ` Last updated: ${lastUpdated.toLocaleTimeString()}`}
          </p>
        </div>
        <div className="btn-group">
          <select value={selectedDoctorId} onChange={(e) => setSelectedDoctorId(e.target.value)} aria-label="Select doctor">
            {doctors.map((d) => <option key={d.id} value={d.id}>{d.name} ({d.specialization})</option>)}
          </select>
          <button type="button" className="btn btn-outline btn-sm" onClick={refresh}>Refresh</button>
          <button type="button" className="btn btn-primary btn-sm" disabled={busy || !selectedDoctorId} onClick={() => act(() => api.post(`/api/queue/doctor/${selectedDoctorId}/call-next`), 'Called next patient.')}>
            Call Next
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {message && <div className="alert alert-ok">{message}</div>}

      <div className="grid" style={{ marginBottom: '1rem' }}>
        {Object.entries(statusCounts).map(([label, val]) => (
          <div key={label} className="stat-card">
            <div className="stat-label">{label}</div>
            <div className="stat-value">{val}</div>
          </div>
        ))}
      </div>

      <div className="card">
        <h2>Live Queue</h2>
        {queue.length === 0 ? <p className="muted">No queue entries for this doctor today.</p> : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Token</th><th>Patient</th><th>Type</th><th>Slot</th><th>Status</th><th>Actions</th></tr>
              </thead>
              <tbody>
                {queue.map((q) => {
                  const wIdx = waiting.findIndex((w) => w.id === q.id);
                  return (
                    <tr key={q.id}>
                      <td><strong>{q.tokenNumber}</strong></td>
                      <td>{q.patientName}</td>
                      <td>{q.bookingType}</td>
                      <td>{q.slotTime ? q.slotTime.slice(0, 5) : '—'}</td>
                      <td><span className={`badge badge-${q.status.toLowerCase()}`}>{q.status}</span></td>
                      <td>
                        <div className="btn-group">
                          {q.status === 'WAITING' && (
                            <>
                              <button type="button" className="btn btn-outline btn-sm" disabled={busy || wIdx === 0} onClick={() => moveWaiting(q.id, -1)}>↑</button>
                              <button type="button" className="btn btn-outline btn-sm" disabled={busy || wIdx === waiting.length - 1} onClick={() => moveWaiting(q.id, 1)}>↓</button>
                              <button type="button" className="btn btn-outline btn-sm" disabled={busy} onClick={() => window.confirm('Mark as NO_SHOW?') && act(() => api.post(`/api/queue/${q.id}/no-show`), 'Marked NO_SHOW.')}>No-Show</button>
                              <button type="button" className="btn btn-danger btn-sm" disabled={busy} onClick={() => window.confirm('Cancel this appointment?') && act(() => api.put(`/api/appointments/${q.appointmentId}/cancel`), 'Cancelled.')}>Cancel</button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="grid">
        <div className="card">
          <h2>Add Walk-In Patient</h2>
          <form onSubmit={submitWalkIn} className="form-grid">
            <label>
              Existing Patient ID (optional)
              <input type="number" value={walkIn.patientId} onChange={(e) => setWalkIn((w) => ({ ...w, patientId: e.target.value }))} placeholder="Leave blank for new patient" />
            </label>
            {!walkIn.patientId && (
              <>
                <label>
                  Full Name
                  <input type="text" required value={walkIn.fullName} onChange={(e) => setWalkIn((w) => ({ ...w, fullName: e.target.value }))} />
                </label>
                <label>
                  Contact Number
                  <input type="text" value={walkIn.contactNumber} onChange={(e) => setWalkIn((w) => ({ ...w, contactNumber: e.target.value }))} />
                </label>
              </>
            )}
            <button type="submit" className="btn btn-primary" disabled={busy || !selectedDoctorId}>Register Walk-In</button>
          </form>
        </div>

        <div className="card">
          <h2>Patient Search</h2>
          <form onSubmit={searchPatients} className="btn-group" style={{ marginBottom: '0.75rem' }}>
            <input type="text" placeholder="Name or phone" value={patientQuery} onChange={(e) => setPatientQuery(e.target.value)} style={{ flex: 1 }} />
            <button type="submit" className="btn btn-outline">Search</button>
          </form>
          {patients.length > 0 && (
            <div className="table-wrap">
              <table>
                <thead><tr><th>ID</th><th>Name</th><th>Phone</th><th>Use</th></tr></thead>
                <tbody>
                  {patients.map((p) => (
                    <tr key={p.id}>
                      <td>{p.id}</td>
                      <td>{p.fullName}</td>
                      <td>{p.contactNumber || '—'}</td>
                      <td><button type="button" className="btn btn-outline btn-sm" onClick={() => setWalkIn((w) => ({ ...w, patientId: String(p.id) }))}>Select</button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      <div className="card">
        <h2>Today&apos;s Appointments</h2>
        {appointments.length === 0 ? <p className="muted">No appointments today.</p> : (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Slot</th><th>Patient</th><th>Doctor</th><th>Type</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {appointments.map((a) => (
                  <tr key={a.id}>
                    <td>{a.startTime ? a.startTime.slice(0, 5) : 'Walk-in'}</td>
                    <td>{a.patientName}</td>
                    <td>{a.doctorName}</td>
                    <td>{a.bookingType}</td>
                    <td><span className={`badge badge-${a.status.toLowerCase()}`}>{a.status}</span></td>
                    <td>
                      <div className="btn-group">
                        {a.status === 'BOOKED' && (
                          <>
                            <button type="button" className="btn btn-primary btn-sm" disabled={busy} onClick={() => act(() => api.post(`/api/queue/check-in/${a.id}`), 'Checked in.')}>Check In</button>
                            <button type="button" className="btn btn-outline btn-sm" disabled={busy} onClick={() => window.confirm('Mark NO_SHOW? (Allowed 15m after slot start)') && act(() => api.post(`/api/appointments/${a.id}/no-show`), 'Marked NO_SHOW.')}>No-Show</button>
                          </>
                        )}
                        {['BOOKED', 'CHECKED_IN', 'WAITING'].includes(a.status) && (
                          <button type="button" className="btn btn-danger btn-sm" disabled={busy} onClick={() => window.confirm('Cancel appointment?') && act(() => api.put(`/api/appointments/${a.id}/cancel`), 'Cancelled.')}>Cancel</button>
                        )}
                      </div>
                    </td>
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

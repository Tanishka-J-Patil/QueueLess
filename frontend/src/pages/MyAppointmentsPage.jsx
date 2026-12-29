import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { extractErrorMessage, formatToday } from '../services/api.js';

export default function MyAppointmentsPage() {
  const [appointments, setAppointments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [reschedule, setReschedule] = useState(null);
  const [slots, setSlots] = useState([]);
  const today = formatToday();

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/api/appointments/my?size=50');
      setAppointments(res.data.content || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const loadRescheduleSlots = useCallback(async (doctorId, date) => {
    try {
      const res = await api.get(`/api/doctors/${doctorId}/available-slots?date=${date}`);
      setSlots(res.data);
    } catch {
      setSlots([]);
    }
  }, []);

  const openReschedule = (appt) => {
    setReschedule({ id: appt.id, doctorId: appt.doctorId, date: appt.appointmentDate, startTime: '' });
    loadRescheduleSlots(appt.doctorId, appt.appointmentDate);
  };

  const onCheckIn = async (id) => {
    setBusyId(id); setError(''); setMessage('');
    try {
      const res = await api.post(`/api/queue/check-in/${id}`);
      setMessage(`Checked in! Your token is ${res.data.tokenNumber}.`);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const onCancel = async (id) => {
    if (!window.confirm('Cancel this appointment?')) return;
    setBusyId(id); setError(''); setMessage('');
    try {
      await api.put(`/api/appointments/${id}/cancel`);
      setMessage('Appointment cancelled.');
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  const onRescheduleSubmit = async () => {
    if (!reschedule?.startTime) return;
    setBusyId(reschedule.id); setError(''); setMessage('');
    try {
      await api.put(`/api/appointments/${reschedule.id}/reschedule`, {
        appointmentDate: reschedule.date,
        startTime: reschedule.startTime,
      });
      setMessage('Appointment rescheduled.');
      setReschedule(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>My Appointments</h1>
          <p className="muted">Check in up to 60 minutes before today&apos;s slot, reschedule, or cancel.</p>
        </div>
        <Link to="/doctors" className="btn btn-primary">Book New</Link>
      </div>

      {error && <div className="alert alert-error">{error} <button type="button" className="btn btn-outline btn-sm" onClick={load}>Retry</button></div>}
      {message && <div className="alert alert-ok">{message}</div>}

      {reschedule && (
        <div className="card">
          <h3>Reschedule Appointment #{reschedule.id}</h3>
          <div className="form-row">
            <label>
              New Date
              <input
                type="date"
                min={today}
                value={reschedule.date}
                onChange={(e) => {
                  const date = e.target.value;
                  setReschedule((r) => ({ ...r, date, startTime: '' }));
                  loadRescheduleSlots(reschedule.doctorId, date);
                }}
              />
            </label>
          </div>
          <div className="slot-grid">
            {slots.length === 0 ? <p className="muted">No slots on this date.</p> : slots.map((s) => (
              <button
                key={s.startTime}
                type="button"
                className={`slot-btn ${reschedule.startTime === s.startTime ? 'selected' : ''}`}
                disabled={!s.available}
                onClick={() => setReschedule((r) => ({ ...r, startTime: s.startTime }))}
              >
                {s.startTime.slice(0, 5)}
              </button>
            ))}
          </div>
          <div className="btn-group" style={{ marginTop: '0.85rem' }}>
            <button type="button" className="btn btn-primary btn-sm" disabled={!reschedule.startTime || busyId === reschedule.id} onClick={onRescheduleSubmit}>
              Save Reschedule
            </button>
            <button type="button" className="btn btn-outline btn-sm" onClick={() => setReschedule(null)}>Close</button>
          </div>
        </div>
      )}

      <div className="card">
        {loading ? <p className="muted">Loading…</p> : appointments.length === 0 ? (
          <p className="muted">No appointments yet.</p>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Date</th><th>Time</th><th>Doctor</th><th>Type</th><th>Status</th><th>Actions</th></tr>
              </thead>
              <tbody>
                {appointments.map((a) => (
                  <tr key={a.id}>
                    <td>{a.appointmentDate}</td>
                    <td>{a.startTime ? a.startTime.slice(0, 5) : 'Walk-in'}</td>
                    <td>{a.doctorName}</td>
                    <td>{a.bookingType}</td>
                    <td><span className={`badge badge-${a.status.toLowerCase()}`}>{a.status}</span></td>
                    <td>
                      <div className="btn-group">
                        {a.status === 'BOOKED' && a.appointmentDate === today && (
                          <button type="button" className="btn btn-primary btn-sm" disabled={busyId === a.id} onClick={() => onCheckIn(a.id)}>
                            Check In
                          </button>
                        )}
                        {a.status === 'BOOKED' && (
                          <button type="button" className="btn btn-outline btn-sm" disabled={busyId === a.id} onClick={() => openReschedule(a)}>
                            Reschedule
                          </button>
                        )}
                        {['BOOKED', 'CHECKED_IN', 'WAITING'].includes(a.status) && (
                          <button type="button" className="btn btn-danger btn-sm" disabled={busyId === a.id} onClick={() => onCancel(a.id)}>
                            Cancel
                          </button>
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

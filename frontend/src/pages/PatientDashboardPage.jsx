import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import api, { extractErrorMessage } from '../services/api.js';

export default function PatientDashboardPage() {
  const { user } = useAuth();
  const [doctors, setDoctors] = useState([]);
  const [appointments, setAppointments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [docRes, apptRes] = await Promise.all([
        api.get('/api/doctors?size=4'),
        api.get('/api/appointments/my?size=10'),
      ]);
      setDoctors(docRes.data.content || []);
      setAppointments(apptRes.data.content || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const upcoming = appointments.filter((a) => ['BOOKED', 'CHECKED_IN', 'WAITING', 'SERVING'].includes(a.status));
  const history = appointments.filter((a) => ['COMPLETED', 'CANCELLED', 'NO_SHOW'].includes(a.status));

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Welcome, {user?.name}</h1>
          <p className="muted">Book appointments or track your live queue status.</p>
        </div>
        <div className="btn-group">
          <Link to="/queue/my-status" className="btn btn-primary">Live Queue Status</Link>
          <Link to="/doctors" className="btn btn-outline">All Doctors</Link>
        </div>
      </div>

      {error && (
        <div className="alert alert-error">
          {error} <button type="button" className="btn btn-outline btn-sm" onClick={load}>Retry</button>
        </div>
      )}

      {loading ? <p className="muted">Loading…</p> : (
        <>
          <div className="card">
            <h2>Upcoming Appointments ({upcoming.length})</h2>
            {upcoming.length === 0 ? (
              <p className="muted">No upcoming appointments. <Link to="/doctors">Book one now.</Link></p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr><th>Date</th><th>Time</th><th>Doctor</th><th>Status</th><th>Action</th></tr>
                  </thead>
                  <tbody>
                    {upcoming.map((a) => (
                      <tr key={a.id}>
                        <td>{a.appointmentDate}</td>
                        <td>{a.startTime ? a.startTime.slice(0, 5) : 'Walk-in'}</td>
                        <td>{a.doctorName} ({a.doctorSpecialization})</td>
                        <td><span className={`badge badge-${a.status.toLowerCase()}`}>{a.status}</span></td>
                        <td><Link to="/appointments/my">Manage</Link></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          <div className="card">
            <h2>Available Doctors</h2>
            {doctors.length === 0 ? <p className="muted">No active doctors available.</p> : (
              <div className="grid">
                {doctors.slice(0, 4).map((d) => (
                  <div key={d.id} className="stat-card">
                    <h3>{d.name}</h3>
                    <p className="muted">{d.specialization}</p>
                    <div className="btn-group">
                      <Link to={`/doctors/${d.id}`} className="btn btn-outline btn-sm">Details</Link>
                      <Link to={`/doctors/${d.id}/book`} className="btn btn-primary btn-sm">Book</Link>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {history.length > 0 && (
            <div className="card">
              <h2>Recent History</h2>
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr><th>Date</th><th>Time</th><th>Doctor</th><th>Status</th></tr>
                  </thead>
                  <tbody>
                    {history.map((a) => (
                      <tr key={a.id}>
                        <td>{a.appointmentDate}</td>
                        <td>{a.startTime ? a.startTime.slice(0, 5) : 'Walk-in'}</td>
                        <td>{a.doctorName}</td>
                        <td><span className={`badge badge-${a.status.toLowerCase()}`}>{a.status}</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}

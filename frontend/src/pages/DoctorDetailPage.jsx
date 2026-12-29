import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import api, { extractErrorMessage } from '../services/api.js';

export default function DoctorDetailPage() {
  const { id } = useParams();
  const [doctor, setDoctor] = useState(null);
  const [availability, setAvailability] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [docRes, availRes] = await Promise.all([
        api.get(`/api/doctors/${id}`),
        api.get(`/api/doctors/${id}/availability`),
      ]);
      setDoctor(docRes.data);
      setAvailability(availRes.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => { load(); }, [load]);

  if (loading) return <p className="muted">Loading doctor details…</p>;
  if (error) {
    return (
      <div className="alert alert-error">
        {error} <button type="button" className="btn btn-outline btn-sm" onClick={load}>Retry</button>
      </div>
    );
  }
  if (!doctor) return null;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{doctor.name}</h1>
          <p className="muted">{doctor.specialization}</p>
        </div>
        <div className="btn-group">
          <Link to="/doctors" className="btn btn-outline">Back</Link>
          {doctor.active && <Link to={`/doctors/${doctor.id}/book`} className="btn btn-primary">Book Appointment</Link>}
        </div>
      </div>

      <div className="card">
        <p><strong>Status:</strong> <span className={`badge ${doctor.active ? 'badge-active' : 'badge-inactive'}`}>{doctor.active ? 'ACTIVE' : 'INACTIVE'}</span></p>
        <p><strong>Default consultation:</strong> about {doctor.defaultConsultationMinutes} min</p>
        {doctor.contactNumber && <p><strong>Contact:</strong> {doctor.contactNumber}</p>}
      </div>

      <div className="card">
        <h2>Weekly Availability</h2>
        {availability.length === 0 ? (
          <p className="muted">Availability has not been configured yet.</p>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Day</th><th>Hours</th><th>Status</th></tr>
              </thead>
              <tbody>
                {availability.map((a) => (
                  <tr key={a.dayOfWeek}>
                    <td>{a.dayOfWeek}</td>
                    <td>{a.startTime.slice(0, 5)} – {a.endTime.slice(0, 5)}</td>
                    <td><span className={`badge ${a.available ? 'badge-active' : 'badge-inactive'}`}>{a.available ? 'AVAILABLE' : 'OFF'}</span></td>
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

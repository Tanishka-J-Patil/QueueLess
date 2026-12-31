import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { extractErrorMessage } from '../services/api.js';

export default function DoctorListPage() {
  const [doctors, setDoctors] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get('/api/doctors');
      setDoctors(res.data.content || []);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Doctors</h1>
          <p className="muted">Choose an active doctor to view availability and book a slot.</p>
        </div>
      </div>

      {error && (
        <div className="alert alert-error">
          {error} <button type="button" className="btn btn-outline btn-sm" onClick={load}>Retry</button>
        </div>
      )}

      {loading ? <p className="muted">Loading doctors…</p> : doctors.length === 0 ? (
        <div className="card"><p className="muted">No active doctors found.</p></div>
      ) : (
        <div className="grid">
          {doctors.map((d) => (
            <div key={d.id} className="card">
              <h2>{d.name}</h2>
              <p className="muted">{d.specialization}</p>
              <p className="muted">Typical consultation: about {d.defaultConsultationMinutes} min</p>
              <div className="btn-group">
                <Link to={`/doctors/${d.id}`} className="btn btn-outline btn-sm">View Details</Link>
                <Link to={`/doctors/${d.id}/book`} className="btn btn-primary btn-sm">Book Appointment</Link>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

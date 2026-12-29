import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import api, { extractErrorMessage, formatToday } from '../services/api.js';

export default function BookAppointmentPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [doctor, setDoctor] = useState(null);
  const [date, setDate] = useState(formatToday);
  const [slots, setSlots] = useState([]);
  const [selectedSlot, setSelectedSlot] = useState('');
  const [loadingSlots, setLoadingSlots] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    api.get(`/api/doctors/${id}`)
      .then((res) => setDoctor(res.data))
      .catch((err) => setError(extractErrorMessage(err)));
  }, [id]);

  const loadSlots = useCallback(async () => {
    setLoadingSlots(true);
    setError('');
    setSelectedSlot('');
    try {
      const res = await api.get(`/api/doctors/${id}/available-slots?date=${date}`);
      setSlots(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
      setSlots([]);
    } finally {
      setLoadingSlots(false);
    }
  }, [id, date]);

  useEffect(() => { loadSlots(); }, [loadSlots]);

  const onBook = async () => {
    if (!selectedSlot) return;
    setSubmitting(true);
    setError('');
    setMessage('');
    try {
      await api.post('/api/appointments', {
        doctorId: Number(id),
        appointmentDate: date,
        startTime: selectedSlot,
      });
      setMessage('Appointment booked successfully!');
      navigate('/appointments/my');
    } catch (err) {
      setError(extractErrorMessage(err));
      loadSlots();
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Book Appointment</h1>
          <p className="muted">{doctor ? `${doctor.name} · ${doctor.specialization}` : 'Loading doctor…'}</p>
        </div>
        <Link to={`/doctors/${id}`} className="btn btn-outline">Back</Link>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {message && <div className="alert alert-ok">{message}</div>}

      <div className="card">
        <div className="form-row">
          <label>
            Appointment date (up to 30 days ahead)
            <input type="date" value={date} min={formatToday()} onChange={(e) => setDate(e.target.value)} />
          </label>
        </div>

        <h3 style={{ marginTop: '1rem' }}>Available Slots</h3>
        {loadingSlots ? (
          <p className="muted">Loading slots…</p>
        ) : slots.length === 0 ? (
          <p className="muted">No slots available on this date.</p>
        ) : (
          <div className="slot-grid">
            {slots.map((s) => (
              <button
                key={s.startTime}
                type="button"
                className={`slot-btn ${selectedSlot === s.startTime ? 'selected' : ''}`}
                disabled={!s.available}
                onClick={() => setSelectedSlot(s.startTime)}
              >
                {s.startTime.slice(0, 5)}
              </button>
            ))}
          </div>
        )}

        <div style={{ marginTop: '1.25rem' }}>
          <button type="button" className="btn btn-primary" disabled={!selectedSlot || submitting} onClick={onBook}>
            {submitting ? 'Booking…' : 'Confirm Booking'}
          </button>
        </div>
      </div>
    </div>
  );
}

import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { extractErrorMessage } from '../services/api.js';

const EMPTY = { name: '', email: '', password: '', specialization: '', contactNumber: '', defaultConsultationMinutes: 15 };

export default function DoctorManagementPage() {
  const [doctors, setDoctors] = useState([]);
  const [form, setForm] = useState(EMPTY);
  const [editingId, setEditingId] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    try {
      const res = await api.get('/api/admin/doctors');
      setDoctors(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const onSubmit = async (e) => {
    e.preventDefault();
    setBusy(true); setError(''); setMessage('');
    try {
      if (editingId) {
        await api.put(`/api/doctors/${editingId}`, {
          name: form.name,
          specialization: form.specialization,
          contactNumber: form.contactNumber || null,
          defaultConsultationMinutes: Number(form.defaultConsultationMinutes),
        });
        setMessage('Doctor updated.');
      } else {
        await api.post('/api/doctors', {
          ...form,
          contactNumber: form.contactNumber || null,
          defaultConsultationMinutes: Number(form.defaultConsultationMinutes),
        });
        setMessage('Doctor created.');
      }
      setForm(EMPTY);
      setEditingId(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const toggleActive = async (d) => {
    setBusy(true); setError(''); setMessage('');
    try {
      await api.patch(`/api/doctors/${d.id}/active`, { active: !d.active });
      setMessage(`Updated ${d.name}.`);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const startEdit = (d) => {
    setEditingId(d.id);
    setForm({
      name: d.name,
      email: d.email,
      password: '',
      specialization: d.specialization,
      contactNumber: d.contactNumber || '',
      defaultConsultationMinutes: d.defaultConsultationMinutes,
    });
  };

  return (
    <div>
      <div className="page-header">
        <h1>Doctor Management</h1>
        <Link to="/admin" className="btn btn-outline btn-sm">Back to Admin</Link>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {message && <div className="alert alert-ok">{message}</div>}

      <div className="card">
        <h2>{editingId ? `Edit Doctor #${editingId}` : 'Add Doctor'}</h2>
        <form onSubmit={onSubmit} className="form-grid">
          <div className="form-row">
            <label>Name<input required value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} /></label>
            <label>Specialization<input required value={form.specialization} onChange={(e) => setForm((f) => ({ ...f, specialization: e.target.value }))} /></label>
            <label>Default Min<input type="number" min="5" max="120" required value={form.defaultConsultationMinutes} onChange={(e) => setForm((f) => ({ ...f, defaultConsultationMinutes: e.target.value }))} /></label>
          </div>
          <div className="form-row">
            {!editingId && (
              <>
                <label>Email<input type="email" required value={form.email} onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))} /></label>
                <label>Password<input type="password" minLength={8} required value={form.password} onChange={(e) => setForm((f) => ({ ...f, password: e.target.value }))} /></label>
              </>
            )}
            <label>Contact<input value={form.contactNumber} onChange={(e) => setForm((f) => ({ ...f, contactNumber: e.target.value }))} /></label>
          </div>
          <div className="btn-group">
            <button type="submit" className="btn btn-primary" disabled={busy}>{editingId ? 'Update Doctor' : 'Create Doctor'}</button>
            {editingId && <button type="button" className="btn btn-outline" onClick={() => { setEditingId(null); setForm(EMPTY); }}>Cancel</button>}
          </div>
        </form>
      </div>

      <div className="card">
        <h2>All Doctors</h2>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Name</th><th>Email</th><th>Specialization</th><th>Default Min</th><th>Status</th><th>Actions</th></tr></thead>
            <tbody>
              {doctors.map((d) => (
                <tr key={d.id}>
                  <td>{d.name}</td>
                  <td>{d.email}</td>
                  <td>{d.specialization}</td>
                  <td>{d.defaultConsultationMinutes}</td>
                  <td><span className={`badge ${d.active ? 'badge-active' : 'badge-inactive'}`}>{d.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
                  <td>
                    <div className="btn-group">
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => startEdit(d)}>Edit</button>
                      <button type="button" className="btn btn-outline btn-sm" disabled={busy} onClick={() => toggleActive(d)}>
                        {d.active ? 'Deactivate' : 'Activate'}
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

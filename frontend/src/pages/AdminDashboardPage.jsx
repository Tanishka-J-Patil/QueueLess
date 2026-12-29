import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { extractErrorMessage } from '../services/api.js';

export default function AdminDashboardPage() {
  const [dashboard, setDashboard] = useState(null);
  const [users, setUsers] = useState([]);
  const [clinic, setClinic] = useState({ name: '', address: '', contactNumber: '', openingTime: '09:00', closingTime: '17:00', slotMinutes: 15 });
  const [recForm, setRecForm] = useState({ name: '', email: '', password: '' });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setError('');
    try {
      const [dRes, uRes] = await Promise.all([
        api.get('/api/admin/dashboard'),
        api.get('/api/admin/users?size=50'),
      ]);
      setDashboard(dRes.data);
      setUsers(uRes.data.content || []);
      try {
        const cRes = await api.get('/api/admin/clinic');
        setClinic({
          ...cRes.data,
          openingTime: cRes.data.openingTime?.slice(0, 5) || '09:00',
          closingTime: cRes.data.closingTime?.slice(0, 5) || '17:00',
          contactNumber: cRes.data.contactNumber || '',
        });
      } catch {
        // Clinic not configured yet
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const saveClinic = async (e) => {
    e.preventDefault();
    setBusy(true); setError(''); setMessage('');
    try {
      await api.put('/api/admin/clinic', { ...clinic, slotMinutes: Number(clinic.slotMinutes) });
      setMessage('Clinic settings saved.');
      load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const createReceptionist = async (e) => {
    e.preventDefault();
    setBusy(true); setError(''); setMessage('');
    try {
      await api.post('/api/admin/receptionists', recForm);
      setRecForm({ name: '', email: '', password: '' });
      setMessage('Receptionist account created.');
      load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const toggleUser = async (u) => {
    setBusy(true); setError(''); setMessage('');
    try {
      await api.patch(`/api/admin/users/${u.id}/active`, { active: !u.active });
      setMessage(`Updated ${u.email}.`);
      load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <h1>Admin Dashboard</h1>
        <div className="btn-group">
          <Link to="/admin/doctors" className="btn btn-primary btn-sm">Manage Doctors</Link>
          <Link to="/admin/reports" className="btn btn-outline btn-sm">Daily Reports</Link>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}
      {message && <div className="alert alert-ok">{message}</div>}

      {dashboard && (
        <div className="grid" style={{ marginBottom: '1rem' }}>
          <div className="stat-card"><div className="stat-label">Doctors (active / total)</div><div className="stat-value">{dashboard.activeDoctors} / {dashboard.totalDoctors}</div></div>
          <div className="stat-card"><div className="stat-label">Receptionists</div><div className="stat-value">{dashboard.totalReceptionists}</div></div>
          <div className="stat-card"><div className="stat-label">Patients</div><div className="stat-value">{dashboard.totalPatients}</div></div>
          <div className="stat-card"><div className="stat-label">Avg Wait Today</div><div className="stat-value">{dashboard.averageWaitMinutesToday != null ? `${dashboard.averageWaitMinutesToday}m` : '—'}</div></div>
        </div>
      )}

      <div className="grid">
        <div className="card">
          <h2>Clinic Settings</h2>
          <form onSubmit={saveClinic} className="form-grid">
            <label>Name<input required value={clinic.name} onChange={(e) => setClinic((c) => ({ ...c, name: e.target.value }))} /></label>
            <label>Address<input required value={clinic.address} onChange={(e) => setClinic((c) => ({ ...c, address: e.target.value }))} /></label>
            <label>Contact<input value={clinic.contactNumber} onChange={(e) => setClinic((c) => ({ ...c, contactNumber: e.target.value }))} /></label>
            <div className="form-row">
              <label>Opening<input type="time" required value={clinic.openingTime} onChange={(e) => setClinic((c) => ({ ...c, openingTime: e.target.value }))} /></label>
              <label>Closing<input type="time" required value={clinic.closingTime} onChange={(e) => setClinic((c) => ({ ...c, closingTime: e.target.value }))} /></label>
              <label>Slot (min)<input type="number" min="5" max="120" required value={clinic.slotMinutes} onChange={(e) => setClinic((c) => ({ ...c, slotMinutes: e.target.value }))} /></label>
            </div>
            <button type="submit" className="btn btn-primary" disabled={busy}>Save Clinic Settings</button>
          </form>
        </div>

        <div className="card">
          <h2>Create Receptionist</h2>
          <form onSubmit={createReceptionist} className="form-grid">
            <label>Name<input required value={recForm.name} onChange={(e) => setRecForm((r) => ({ ...r, name: e.target.value }))} /></label>
            <label>Email<input type="email" required value={recForm.email} onChange={(e) => setRecForm((r) => ({ ...r, email: e.target.value }))} /></label>
            <label>Password (min 8)<input type="password" minLength={8} required value={recForm.password} onChange={(e) => setRecForm((r) => ({ ...r, password: e.target.value }))} /></label>
            <button type="submit" className="btn btn-primary" disabled={busy}>Create Receptionist</button>
          </form>
        </div>
      </div>

      <div className="card">
        <h2>Users</h2>
        <div className="table-wrap">
          <table>
            <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Action</th></tr></thead>
            <tbody>
              {users.map((u) => (
                <tr key={u.id}>
                  <td>{u.name}</td>
                  <td>{u.email}</td>
                  <td>{u.role}</td>
                  <td><span className={`badge ${u.active ? 'badge-active' : 'badge-inactive'}`}>{u.active ? 'ACTIVE' : 'INACTIVE'}</span></td>
                  <td>
                    <button type="button" className="btn btn-outline btn-sm" disabled={busy} onClick={() => toggleUser(u)}>
                      {u.active ? 'Deactivate' : 'Activate'}
                    </button>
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

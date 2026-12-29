import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import { extractErrorMessage } from '../services/api.js';

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: '', email: '', password: '', contactNumber: '' });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const update = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  const onSubmit = async (e) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    try {
      await register(form);
      navigate('/patient', { replace: true });
    } catch (err) {
      setError(extractErrorMessage(err, 'Registration failed.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="auth-wrap">
      <div className="card">
        <h1>Patient Registration</h1>
        <p className="muted">Create your QueueLess patient account.</p>
        {error && <div className="alert alert-error" role="alert">{error}</div>}
        <form onSubmit={onSubmit} className="form-grid">
          <label>
            Full name
            <input type="text" value={form.name} onChange={update('name')} required maxLength={120} />
          </label>
          <label>
            Email
            <input type="email" value={form.email} onChange={update('email')} required maxLength={160} />
          </label>
          <label>
            Contact number (optional)
            <input type="text" value={form.contactNumber} onChange={update('contactNumber')} maxLength={30} />
          </label>
          <label>
            Password (min 8 chars)
            <input type="password" value={form.password} onChange={update('password')} required minLength={8} />
          </label>
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Creating account…' : 'Register'}
          </button>
        </form>
        <p className="muted" style={{ marginTop: '1rem' }}>
          Already registered? <Link to="/login">Login</Link>
        </p>
      </div>
    </div>
  );
}

import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const authState = vi.hoisted(() => ({ user: null, loading: false }));

vi.mock('../context/AuthContext.jsx', () => ({
  useAuth: () => authState,
  roleHome: (role) => `/${role.toLowerCase()}`,
}));

import ProtectedRoute from './ProtectedRoute.jsx';

function renderRoute() {
  render(
    <MemoryRouter initialEntries={['/protected']}>
      <Routes>
        <Route path="/login" element={<div>Login page</div>} />
        <Route
          path="/protected"
          element={
            <ProtectedRoute roles={['ADMIN']}>
              <div>Protected content</div>
            </ProtectedRoute>
          }
        />
      </Routes>
    </MemoryRouter>
  );
}

describe('ProtectedRoute', () => {
  beforeEach(() => {
    authState.user = null;
    authState.loading = false;
  });

  it('redirects unauthenticated users to login', () => {
    renderRoute();
    expect(screen.getByText('Login page')).toBeInTheDocument();
  });

  it('renders children for an authorized role', () => {
    authState.user = { role: 'ADMIN' };
    renderRoute();
    expect(screen.getByText('Protected content')).toBeInTheDocument();
  });

  it('shows access denied for another role', () => {
    authState.user = { role: 'PATIENT' };
    renderRoute();
    expect(screen.getByText('Access denied')).toBeInTheDocument();
  });
});

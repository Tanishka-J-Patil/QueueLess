import { BrowserRouter, Route, Routes } from 'react-router-dom';
import Layout from './components/Layout.jsx';
import ProtectedRoute from './components/ProtectedRoute.jsx';
import { AuthProvider } from './context/AuthContext.jsx';
import AdminDashboardPage from './pages/AdminDashboardPage.jsx';
import BookAppointmentPage from './pages/BookAppointmentPage.jsx';
import DoctorDashboardPage from './pages/DoctorDashboardPage.jsx';
import DoctorDetailPage from './pages/DoctorDetailPage.jsx';
import DoctorListPage from './pages/DoctorListPage.jsx';
import DoctorManagementPage from './pages/DoctorManagementPage.jsx';
import HomePage from './pages/HomePage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import MyAppointmentsPage from './pages/MyAppointmentsPage.jsx';
import PatientDashboardPage from './pages/PatientDashboardPage.jsx';
import QueueTrackingPage from './pages/QueueTrackingPage.jsx';
import ReceptionistDashboardPage from './pages/ReceptionistDashboardPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import ReportsPage from './pages/ReportsPage.jsx';

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Layout>
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/doctors" element={<DoctorListPage />} />
            <Route path="/doctors/:id" element={<DoctorDetailPage />} />

            <Route path="/patient" element={<ProtectedRoute roles={['PATIENT']}><PatientDashboardPage /></ProtectedRoute>} />
            <Route path="/doctors/:id/book" element={<ProtectedRoute roles={['PATIENT', 'RECEPTIONIST']}><BookAppointmentPage /></ProtectedRoute>} />
            <Route path="/appointments/my" element={<ProtectedRoute roles={['PATIENT']}><MyAppointmentsPage /></ProtectedRoute>} />
            <Route path="/queue/my-status" element={<ProtectedRoute roles={['PATIENT']}><QueueTrackingPage /></ProtectedRoute>} />

            <Route path="/receptionist" element={<ProtectedRoute roles={['RECEPTIONIST']}><ReceptionistDashboardPage /></ProtectedRoute>} />
            <Route path="/doctor" element={<ProtectedRoute roles={['DOCTOR']}><DoctorDashboardPage /></ProtectedRoute>} />

            <Route path="/admin" element={<ProtectedRoute roles={['ADMIN']}><AdminDashboardPage /></ProtectedRoute>} />
            <Route path="/admin/doctors" element={<ProtectedRoute roles={['ADMIN']}><DoctorManagementPage /></ProtectedRoute>} />
            <Route path="/admin/reports" element={<ProtectedRoute roles={['ADMIN']}><ReportsPage /></ProtectedRoute>} />
          </Routes>
        </Layout>
      </BrowserRouter>
    </AuthProvider>
  );
}

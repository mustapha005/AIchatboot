import { Routes, Route, Navigate } from 'react-router-dom';
import { useAuth, roleHome } from './auth.jsx';
import Layout from './components/Layout.jsx';
import Login from './pages/Login.jsx';
import ChatPage from './pages/client/ChatPage.jsx';
import MyRequests from './pages/client/MyRequests.jsx';
import RequestsList from './pages/agent/RequestsList.jsx';
import RequestDetail from './pages/agent/RequestDetail.jsx';
import AgentDashboard from './pages/agent/Dashboard.jsx';
import Dashboard from './pages/admin/Dashboard.jsx';
import Users from './pages/admin/Users.jsx';
import RagAdmin from './pages/admin/RagAdmin.jsx';

function Protected({ roles, children }) {
  const { user } = useAuth();
  if (!user) return <Navigate to="/login" replace />;
  if (roles && !roles.includes(user.role)) return <Navigate to={roleHome(user.role)} replace />;
  return children;
}

export default function App() {
  const { user } = useAuth();
  return (
    <Routes>
      <Route
        path="/login"
        element={user ? <Navigate to={roleHome(user.role)} replace /> : <Login />}
      />
      <Route
        element={
          <Protected>
            <Layout />
          </Protected>
        }
      >
        <Route
          path="/chat"
          element={
            <Protected roles={['CLIENT']}>
              <ChatPage />
            </Protected>
          }
        />
        <Route
          path="/mes-demandes"
          element={
            <Protected roles={['CLIENT']}>
              <MyRequests />
            </Protected>
          }
        />
        <Route
          path="/agent/dashboard"
          element={
            <Protected roles={['AGENT', 'ADMIN']}>
              <AgentDashboard />
            </Protected>
          }
        />
        <Route
          path="/agent/demandes"
          element={
            <Protected roles={['AGENT', 'ADMIN']}>
              <RequestsList />
            </Protected>
          }
        />
        <Route
          path="/agent/demandes/:id"
          element={
            <Protected roles={['AGENT', 'ADMIN']}>
              <RequestDetail />
            </Protected>
          }
        />
        <Route
          path="/admin/dashboard"
          element={
            <Protected roles={['ADMIN']}>
              <Dashboard />
            </Protected>
          }
        />
        <Route
          path="/admin/utilisateurs"
          element={
            <Protected roles={['ADMIN']}>
              <Users />
            </Protected>
          }
        />
        <Route
          path="/admin/rag"
          element={
            <Protected roles={['ADMIN']}>
              <RagAdmin />
            </Protected>
          }
        />
      </Route>
      <Route path="*" element={<Navigate to={user ? roleHome(user.role) : '/login'} replace />} />
    </Routes>
  );
}

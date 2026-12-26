import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { useAuth } from './lib/auth'
import { AppShell } from './components/AppShell'
import { Spinner } from './components/ui'

const Landing = lazy(() => import('./pages/Landing'))
const Login = lazy(() => import('./pages/auth/Login'))
const Register = lazy(() => import('./pages/auth/Register'))
const VerifyEmail = lazy(() => import('./pages/auth/VerifyEmail'))
const ForgotPassword = lazy(() => import('./pages/auth/ForgotPassword'))
const ResetPassword = lazy(() => import('./pages/auth/ResetPassword'))
const Onboarding = lazy(() => import('./pages/Onboarding'))
const Dashboard = lazy(() => import('./pages/Dashboard'))
const Discover = lazy(() => import('./pages/Discover'))
const PostRide = lazy(() => import('./pages/PostRide'))
const RideDetails = lazy(() => import('./pages/RideDetails'))
const JoinRequests = lazy(() => import('./pages/JoinRequests'))
const MyRides = lazy(() => import('./pages/MyRides'))
const Chat = lazy(() => import('./pages/Chat'))
const SavedRoutes = lazy(() => import('./pages/SavedRoutes'))
const Notifications = lazy(() => import('./pages/Notifications'))
const Profile = lazy(() => import('./pages/Profile'))
const UserProfile = lazy(() => import('./pages/UserProfile'))
const Settings = lazy(() => import('./pages/Settings'))
const Safety = lazy(() => import('./pages/Safety'))
const PublicTrip = lazy(() => import('./pages/PublicTrip'))
const Admin = lazy(() => import('./pages/admin/Admin'))
const NotFound = lazy(() => import('./pages/NotFound'))

function Loading() {
  return (
    <div className="flex min-h-[60vh] items-center justify-center">
      <Spinner />
    </div>
  )
}

/** Requires a signed-in, verified student. Unverified users go to the verification screen. */
function Protected({ children, admin, allowOnboarding }: { children: ReactNode; admin?: boolean; allowOnboarding?: boolean }) {
  const { user, status } = useAuth()
  const location = useLocation()
  if (status === 'loading') return <Loading />
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  if (!user.emailVerified) return <Navigate to="/verify-email" replace />
  if (!user.onboarded && !allowOnboarding) return <Navigate to="/onboarding" replace />
  if (admin && user.role !== 'ADMIN') return <Navigate to="/dashboard" replace />
  return <>{children}</>
}

function GuestOnly({ children }: { children: ReactNode }) {
  const { user, status } = useAuth()
  if (status === 'loading') return <Loading />
  if (user?.emailVerified) return <Navigate to="/dashboard" replace />
  return <>{children}</>
}

export default function App() {
  return (
    <Suspense fallback={<Loading />}>
      <Routes>
        <Route path="/" element={<GuestOnly><Landing /></GuestOnly>} />
        <Route path="/login" element={<GuestOnly><Login /></GuestOnly>} />
        <Route path="/register" element={<GuestOnly><Register /></GuestOnly>} />
        <Route path="/verify-email" element={<VerifyEmail />} />
        <Route path="/forgot-password" element={<ForgotPassword />} />
        <Route path="/reset-password" element={<ResetPassword />} />
        <Route path="/trip/:token" element={<PublicTrip />} />
        <Route path="/onboarding" element={<Protected allowOnboarding><Onboarding /></Protected>} />

        <Route element={<Protected><AppShell /></Protected>}>
          <Route path="/dashboard" element={<Dashboard />} />
          <Route path="/discover" element={<Discover />} />
          <Route path="/rides/new" element={<PostRide />} />
          <Route path="/rides/:id" element={<RideDetails />} />
          <Route path="/rides/:id/edit" element={<PostRide />} />
          <Route path="/rides/:id/requests" element={<JoinRequests />} />
          <Route path="/rides/:id/chat" element={<Chat />} />
          <Route path="/my-rides" element={<MyRides />} />
          <Route path="/saved-routes" element={<SavedRoutes />} />
          <Route path="/notifications" element={<Notifications />} />
          <Route path="/profile" element={<Profile />} />
          <Route path="/users/:id" element={<UserProfile />} />
          <Route path="/settings" element={<Settings />} />
          <Route path="/safety" element={<Safety />} />
          <Route path="/admin/*" element={<Protected admin><Admin /></Protected>} />
        </Route>
        <Route path="*" element={<NotFound />} />
      </Routes>
    </Suspense>
  )
}

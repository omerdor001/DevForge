import { Navigate, Outlet, useLocation } from 'react-router'

import { ErrorState } from '@/components/common/ErrorState'
import { FullPageSpinner } from '@/components/common/FullPageSpinner'

import { useSession } from './useSession'

/** Only allow redirects to in-app paths (prevents open redirects via router state). */
export function safeRedirect(from: unknown): string {
  return typeof from === 'string' && from.startsWith('/') && !from.startsWith('//')
    ? from
    : '/dashboard'
}

/** Renders child routes only for authenticated users; otherwise redirects to /login. */
export function RequireAuth() {
  const session = useSession()
  const location = useLocation()

  if (session.isPending) return <FullPageSpinner label="Loading your workspace" />
  if (session.isError) {
    return (
      <div className="flex min-h-svh items-center justify-center p-6">
        <ErrorState
          title="Can't reach DevForge"
          message={session.error.message}
          onRetry={() => void session.refetch()}
        />
      </div>
    )
  }
  if (!session.data) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}

/** Sends signed-in users who have not finished (or skipped) onboarding to the wizard first. */
export function RequireOnboarding() {
  const session = useSession()
  if (session.data && !session.data.onboardingCompleted) {
    return <Navigate to="/onboarding" replace />
  }
  return <Outlet />
}

/**
 * Keeps signed-in users away from the login and registration pages. This is also what moves a
 * user into the app after signing in: once the session query holds a user, they are sent to the
 * page they originally asked for (or the dashboard).
 */
export function RedirectIfAuthenticated() {
  const session = useSession()
  const location = useLocation()
  if (session.isPending) return <FullPageSpinner label="Loading" />
  if (session.data) {
    const from = (location.state as { from?: unknown } | null)?.from
    return <Navigate to={safeRedirect(from)} replace />
  }
  return <Outlet />
}

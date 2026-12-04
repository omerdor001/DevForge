import { isRouteErrorResponse, Link, useRouteError } from 'react-router'

import { ErrorState } from '@/components/common/ErrorState'
import { Button } from '@/components/ui/button'

export function RouteError({ notFound: forceNotFound = false }: { notFound?: boolean }) {
  const error = useRouteError()
  const notFound = forceNotFound || (isRouteErrorResponse(error) && error.status === 404)
  return (
    <div className="flex min-h-[60svh] flex-col items-center justify-center gap-4 p-6">
      <ErrorState
        title={notFound ? 'Page not found' : 'Something went wrong'}
        message={
          notFound
            ? "The page you're looking for doesn't exist."
            : 'An unexpected error occurred while showing this page.'
        }
      />
      <Button asChild variant="outline">
        <Link to="/dashboard">Back to dashboard</Link>
      </Button>
    </div>
  )
}

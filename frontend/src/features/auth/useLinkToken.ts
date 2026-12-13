import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'

/**
 * Reads `?token=` from an email link once, then removes it from the address bar so it does not
 * stay in the browser history (or get shared along with a copied URL).
 */
export function useLinkToken(): string | null {
  const location = useLocation()
  const navigate = useNavigate()
  const [token] = useState(() => new URLSearchParams(location.search).get('token'))

  useEffect(() => {
    if (new URLSearchParams(location.search).has('token')) {
      void navigate({ pathname: location.pathname, search: '' }, { replace: true })
    }
  }, [location.pathname, location.search, navigate])

  return token
}

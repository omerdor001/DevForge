import { useMutation, useQueryClient } from '@tanstack/react-query'
import { CircleCheckIcon } from 'lucide-react'
import type * as React from 'react'
import { useEffect, useRef } from 'react'
import { Link } from 'react-router'

import { ApiError } from '@/api/client'
import { authApi, queryKeys } from '@/api/endpoints'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'

import { AuthLayout } from './AuthLayout'
import { useLinkToken } from './useLinkToken'
import { useSession } from './useSession'

/** Target of the link in the verification email. Confirms the address as soon as it opens. */
export function VerifyEmailPage() {
  const token = useLinkToken()
  const queryClient = useQueryClient()
  const session = useSession()
  const started = useRef(false)

  const verify = useMutation({
    mutationFn: authApi.verifyEmail,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: queryKeys.me }),
  })

  useEffect(() => {
    // Tokens are single-use: never send one twice (React runs effects twice in development).
    if (!token || started.current) return
    started.current = true
    verify.mutate({ token })
  }, [token, verify])

  const signedIn = Boolean(session.data)
  const next = signedIn ? (
    <Button asChild>
      <Link to="/dashboard">Go to your dashboard</Link>
    </Button>
  ) : (
    <Button asChild>
      <Link to="/login">Sign in</Link>
    </Button>
  )

  let body: React.ReactNode
  if (!token) {
    body = <FormAlert>This link is incomplete. Open the link from the email again.</FormAlert>
  } else if (verify.isSuccess) {
    body = (
      <p className="flex items-start gap-2 text-sm">
        <CircleCheckIcon className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
        Your email address is confirmed.
      </p>
    )
  } else if (verify.isError) {
    body = (
      <FormAlert>
        {verify.error instanceof ApiError
          ? verify.error.message
          : 'Something went wrong. Please try again.'}
        {signedIn && ' You can send a new link from the banner in the app.'}
      </FormAlert>
    )
  } else {
    body = (
      <p className="text-sm text-muted-foreground" role="status">
        Confirming your email address…
      </p>
    )
  }

  return (
    <AuthLayout
      title="Confirm your email"
      description="One click and your address is verified."
      footer={
        <Link to="/" className="font-medium text-primary underline-offset-4 hover:underline">
          Back to DevForge
        </Link>
      }
    >
      <div className="grid gap-4">
        {body}
        {(verify.isSuccess || verify.isError || !token) && next}
      </div>
    </AuthLayout>
  )
}

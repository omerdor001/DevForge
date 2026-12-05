import { useMutation } from '@tanstack/react-query'
import { MailWarningIcon } from 'lucide-react'

import { ApiError } from '@/api/client'
import { accountApi } from '@/api/endpoints'
import { Button } from '@/components/ui/button'

import { useSession } from './useSession'

/** Reminds signed-in users with an unconfirmed address, with a way to resend the link. */
export function VerifyEmailBanner() {
  const session = useSession()
  const resend = useMutation({ mutationFn: accountApi.resendVerification })

  const me = session.data
  if (!me || me.emailVerified) return null

  let status: string | null = null
  if (resend.isSuccess) status = `Sent. Check ${me.email} for the new link.`
  else if (resend.isError) {
    status =
      resend.error instanceof ApiError && resend.error.code === 'RATE_LIMITED'
        ? 'Too many emails requested. Please try again later.'
        : "Couldn't send the email. Please try again."
  }

  return (
    <div
      role="region"
      aria-label="Email verification"
      className="mb-6 flex flex-wrap items-center gap-x-4 gap-y-2 rounded-md border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-sm"
    >
      <MailWarningIcon className="size-4 shrink-0 text-amber-600" aria-hidden="true" />
      <p className="min-w-0 flex-1">
        Please confirm your email address. We sent a link to{' '}
        <strong className="font-medium break-all">{me.email}</strong>.
        {status && (
          <span className="block text-muted-foreground" role="status">
            {status}
          </span>
        )}
      </p>
      <Button
        size="sm"
        variant="outline"
        disabled={resend.isPending || resend.isSuccess}
        onClick={() => resend.mutate()}
      >
        {resend.isPending ? 'Sending…' : 'Resend email'}
      </Button>
    </div>
  )
}

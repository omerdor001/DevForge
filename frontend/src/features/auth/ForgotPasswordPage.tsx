import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { MailIcon } from 'lucide-react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'

import { authApi } from '@/api/endpoints'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'

import { applyServerErrors } from './applyServerErrors'
import { AuthLayout } from './AuthLayout'
import { FormField } from './FormField'

const forgotSchema = z.object({
  email: z.email('Enter a valid email address').max(254),
})

type ForgotValues = z.infer<typeof forgotSchema>

export function ForgotPasswordPage() {
  const [formError, setFormError] = useState<string | null>(null)
  const [sentTo, setSentTo] = useState<string | null>(null)

  const form = useForm<ForgotValues>({
    resolver: zodResolver(forgotSchema),
    defaultValues: { email: '' },
  })

  const request = useMutation({
    mutationFn: authApi.requestPasswordReset,
    onSuccess: (_, { email }) => setSentTo(email),
    onError: (error) => setFormError(applyServerErrors(error, ['email'], form.setError)),
  })

  const onSubmit = form.handleSubmit((values) => {
    setFormError(null)
    request.mutate(values)
  })

  return (
    <AuthLayout
      title="Reset your password"
      description="We'll email you a link to choose a new password."
      footer={
        <>
          Remembered it?{' '}
          <Link to="/login" className="font-medium text-primary underline-offset-4 hover:underline">
            Sign in
          </Link>
        </>
      }
    >
      {sentTo ? (
        // The API answers the same for unknown addresses, so the message cannot say more.
        <div className="grid gap-3 text-sm" role="status">
          <p className="flex items-start gap-2">
            <MailIcon className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
            <span>
              If <strong className="font-medium break-all">{sentTo}</strong> has a DevForge account,
              a reset link is on its way. It works once and expires in 30 minutes.
            </span>
          </p>
          <p className="text-muted-foreground">
            No email after a few minutes? Check your spam folder.
          </p>
        </div>
      ) : (
        <form className="grid gap-4" onSubmit={onSubmit} noValidate>
          {formError && <FormAlert>{formError}</FormAlert>}
          <FormField
            label="Email"
            type="email"
            autoComplete="email"
            error={form.formState.errors.email?.message}
            {...form.register('email')}
          />
          <Button type="submit" disabled={request.isPending}>
            {request.isPending ? 'Sending…' : 'Send reset link'}
          </Button>
        </form>
      )}
    </AuthLayout>
  )
}

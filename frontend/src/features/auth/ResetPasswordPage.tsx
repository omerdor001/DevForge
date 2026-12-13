import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { CircleCheckIcon } from 'lucide-react'
import type * as React from 'react'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'

import { authApi, queryKeys } from '@/api/endpoints'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'

import { applyServerErrors } from './applyServerErrors'
import { AuthLayout } from './AuthLayout'
import { FormField } from './FormField'
import { useLinkToken } from './useLinkToken'

// Mirrors the registration rules; the server remains the authority.
const resetSchema = z
  .object({
    newPassword: z
      .string()
      .min(10, 'Use at least 10 characters')
      .max(128, 'At most 128 characters'),
    confirmPassword: z.string(),
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Passwords do not match',
  })

type ResetValues = z.infer<typeof resetSchema>

const linkClass = 'font-medium text-primary underline-offset-4 hover:underline'

/** Target of the link in the password-reset email. */
export function ResetPasswordPage() {
  const token = useLinkToken()
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)

  const form = useForm<ResetValues>({
    resolver: zodResolver(resetSchema),
    defaultValues: { newPassword: '', confirmPassword: '' },
  })

  const reset = useMutation({
    mutationFn: authApi.confirmPasswordReset,
    onSuccess: () => {
      // The server signed out every session of the account, this browser's included.
      queryClient.clear()
      queryClient.setQueryData(queryKeys.me, null)
    },
    onError: (error) => setFormError(applyServerErrors(error, ['newPassword'], form.setError)),
  })

  const onSubmit = form.handleSubmit(({ newPassword }) => {
    if (!token) return
    setFormError(null)
    reset.mutate({ token, newPassword })
  })

  const { errors } = form.formState

  let content: React.ReactNode
  if (!token) {
    content = (
      <div className="grid gap-4">
        <FormAlert>This link is incomplete. Open the link from the email again.</FormAlert>
        <Button asChild variant="outline">
          <Link to="/forgot-password">Request a new link</Link>
        </Button>
      </div>
    )
  } else if (reset.isSuccess) {
    content = (
      <div className="grid gap-4" role="status">
        <p className="flex items-start gap-2 text-sm">
          <CircleCheckIcon className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
          Your password has been changed and every device has been signed out.
        </p>
        <Button asChild>
          <Link to="/login">Sign in with your new password</Link>
        </Button>
      </div>
    )
  } else {
    content = (
      <form className="grid gap-4" onSubmit={onSubmit} noValidate>
        {formError && (
          <FormAlert>
            {formError}{' '}
            <Link to="/forgot-password" className={linkClass}>
              Request a new link
            </Link>
          </FormAlert>
        )}
        <FormField
          label="New password"
          type="password"
          autoComplete="new-password"
          error={errors.newPassword?.message}
          {...form.register('newPassword')}
        />
        <FormField
          label="Confirm new password"
          type="password"
          autoComplete="new-password"
          error={errors.confirmPassword?.message}
          {...form.register('confirmPassword')}
        />
        <Button type="submit" disabled={reset.isPending}>
          {reset.isPending ? 'Saving…' : 'Set new password'}
        </Button>
      </form>
    )
  }

  return (
    <AuthLayout
      title="Choose a new password"
      description="Signing in again will be required on every device."
      footer={
        <Link to="/login" className={linkClass}>
          Back to sign in
        </Link>
      }
    >
      {content}
    </AuthLayout>
  )
}

import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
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

// Mirrors the backend limits; the server remains the authority (e.g. common-password checks).
const registerSchema = z
  .object({
    displayName: z.string().trim().min(1, 'Enter your name').max(80, 'At most 80 characters'),
    email: z.email('Enter a valid email address').max(254),
    password: z.string().min(10, 'Use at least 10 characters').max(128, 'At most 128 characters'),
    confirmPassword: z.string(),
  })
  .refine((values) => values.password === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Passwords do not match',
  })

type RegisterValues = z.infer<typeof registerSchema>

export function RegisterPage() {
  const queryClient = useQueryClient()
  const [formError, setFormError] = useState<string | null>(null)

  const form = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { displayName: '', email: '', password: '', confirmPassword: '' },
  })

  const register = useMutation({
    mutationFn: authApi.register,
    // RedirectIfAuthenticated moves the user on once the session is populated.
    onSuccess: (me) => queryClient.setQueryData(queryKeys.me, me),
    onError: (error) =>
      setFormError(applyServerErrors(error, ['displayName', 'email', 'password'], form.setError)),
  })

  const onSubmit = form.handleSubmit(({ displayName, email, password }) => {
    setFormError(null)
    register.mutate({ displayName, email, password })
  })

  const { errors } = form.formState

  return (
    <AuthLayout
      title="Create your account"
      description="Discover, plan and build projects that matter."
      footer={
        <>
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-primary underline-offset-4 hover:underline">
            Sign in
          </Link>
        </>
      }
    >
      <form className="grid gap-4" onSubmit={onSubmit} noValidate>
        {formError && <FormAlert>{formError}</FormAlert>}
        <FormField
          label="Name"
          autoComplete="name"
          error={errors.displayName?.message}
          {...form.register('displayName')}
        />
        <FormField
          label="Email"
          type="email"
          autoComplete="email"
          error={errors.email?.message}
          {...form.register('email')}
        />
        <FormField
          label="Password"
          type="password"
          autoComplete="new-password"
          hint="At least 10 characters. Longer passphrases are best."
          error={errors.password?.message}
          {...form.register('password')}
        />
        <FormField
          label="Confirm password"
          type="password"
          autoComplete="new-password"
          error={errors.confirmPassword?.message}
          {...form.register('confirmPassword')}
        />
        <Button type="submit" disabled={register.isPending}>
          {register.isPending ? 'Creating account…' : 'Create account'}
        </Button>
      </form>
    </AuthLayout>
  )
}

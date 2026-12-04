import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'

import { accountApi, queryKeys } from '@/api/endpoints'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'
import { applyServerErrors } from '@/features/auth/applyServerErrors'
import { FormField } from '@/features/auth/FormField'

const passwordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Enter your current password'),
    newPassword: z
      .string()
      .min(10, 'Use at least 10 characters')
      .max(128, 'At most 128 characters'),
    confirmPassword: z.string(),
  })
  .refine((v) => v.newPassword === v.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Passwords do not match',
  })

type PasswordValues = z.infer<typeof passwordSchema>

export function ChangePasswordCard() {
  const [formError, setFormError] = useState<string | null>(null)
  const form = useForm<PasswordValues>({
    resolver: zodResolver(passwordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  })
  const change = useMutation({
    mutationFn: accountApi.changePassword,
    onSuccess: () => {
      form.reset()
      toast.success('Password changed. Other devices have been signed out.')
    },
    onError: (error) =>
      setFormError(applyServerErrors(error, ['currentPassword', 'newPassword'], form.setError)),
  })
  const { errors } = form.formState

  return (
    <Card>
      <CardHeader>
        <CardTitle>Password</CardTitle>
        <CardDescription>Changing it signs you out everywhere except this device.</CardDescription>
      </CardHeader>
      <form
        noValidate
        onSubmit={form.handleSubmit(({ currentPassword, newPassword }) => {
          setFormError(null)
          change.mutate({ currentPassword, newPassword })
        })}
        className="grid gap-6"
      >
        <CardContent className="grid max-w-sm gap-4">
          {formError && <FormAlert>{formError}</FormAlert>}
          <FormField
            label="Current password"
            type="password"
            autoComplete="current-password"
            error={errors.currentPassword?.message}
            {...form.register('currentPassword')}
          />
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
        </CardContent>
        <CardFooter className="justify-end">
          <Button type="submit" disabled={change.isPending}>
            {change.isPending ? 'Changing…' : 'Change password'}
          </Button>
        </CardFooter>
      </form>
    </Card>
  )
}

const deleteSchema = z.object({ password: z.string().min(1, 'Enter your password') })
type DeleteValues = z.infer<typeof deleteSchema>

export function DeleteAccountCard() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const form = useForm<DeleteValues>({
    resolver: zodResolver(deleteSchema),
    defaultValues: { password: '' },
  })
  const remove = useMutation({
    mutationFn: accountApi.deleteAccount,
    onSuccess: () => {
      queryClient.clear()
      queryClient.setQueryData(queryKeys.me, null)
      toast.success('Your account and all its data have been deleted.')
      void navigate('/login', { replace: true })
    },
    onError: (error) => setFormError(applyServerErrors(error, ['password'], form.setError)),
  })

  return (
    <Card className="border-destructive/40">
      <CardHeader>
        <CardTitle>Delete account</CardTitle>
        <CardDescription>
          Permanently deletes your account, profile, ideas and roadmaps. This cannot be undone.
        </CardDescription>
      </CardHeader>
      <CardFooter className="justify-end">
        <Dialog
          open={open}
          onOpenChange={(next) => {
            setOpen(next)
            if (!next) {
              form.reset()
              setFormError(null)
            }
          }}
        >
          <DialogTrigger asChild>
            <Button variant="destructive">Delete account…</Button>
          </DialogTrigger>
          <DialogContent>
            <DialogTitle>Delete your account?</DialogTitle>
            <DialogDescription>
              Everything you created in DevForge will be removed immediately. Enter your password to
              confirm.
            </DialogDescription>
            <form
              noValidate
              className="grid gap-4"
              onSubmit={form.handleSubmit((values) => {
                setFormError(null)
                remove.mutate(values)
              })}
            >
              {formError && <FormAlert>{formError}</FormAlert>}
              <FormField
                label="Password"
                type="password"
                autoComplete="current-password"
                error={form.formState.errors.password?.message}
                {...form.register('password')}
              />
              <div className="flex justify-end gap-2">
                <DialogClose asChild>
                  <Button type="button" variant="outline">
                    Cancel
                  </Button>
                </DialogClose>
                <Button type="submit" variant="destructive" disabled={remove.isPending}>
                  {remove.isPending ? 'Deleting…' : 'Delete permanently'}
                </Button>
              </div>
            </form>
          </DialogContent>
        </Dialog>
      </CardFooter>
    </Card>
  )
}

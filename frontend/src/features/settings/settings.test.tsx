import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import type { UpdateSettingsRequest } from '@/api/types'
import { renderApp } from '@/test/render'
import { problem, server, signIn } from '@/test/server'

describe('settings', () => {
  it('saves preferences', async () => {
    const user = userEvent.setup()
    signIn()
    let body: UpdateSettingsRequest | undefined
    server.use(
      http.put('/api/v1/settings', async ({ request }) => {
        body = (await request.json()) as UpdateSettingsRequest
        return HttpResponse.json(body)
      }),
    )
    renderApp('/settings')

    await user.click(await screen.findByRole('radio', { name: 'Dark' }))
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(body).toEqual({ theme: 'DARK', defaultDiscoveryMode: 'SEARCH' }))
  })

  it('shows a field error when the current password is wrong', async () => {
    const user = userEvent.setup()
    signIn()
    server.use(
      http.put('/api/v1/me/password', () =>
        problem(400, 'VALIDATION_FAILED', 'currentPassword is incorrect', {
          errors: [{ field: 'currentPassword', message: 'is incorrect' }],
        }),
      ),
    )
    renderApp('/settings')

    await user.type(await screen.findByLabelText('Current password'), 'wrong-password')
    await user.type(screen.getByLabelText('New password'), 'a-brand-new-passphrase')
    await user.type(screen.getByLabelText('Confirm new password'), 'a-brand-new-passphrase')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    expect(await screen.findByText('Is incorrect')).toBeInTheDocument()
    expect(screen.getByLabelText('Current password')).toHaveAttribute('aria-invalid', 'true')
  })

  it('deletes the account after password confirmation and returns to sign-in', async () => {
    const user = userEvent.setup()
    signIn()
    let deletedWith: unknown
    server.use(
      http.delete('/api/v1/me', async ({ request }) => {
        deletedWith = await request.json()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderApp('/settings')

    await user.click(await screen.findByRole('button', { name: 'Delete account…' }))
    const dialog = await screen.findByRole('dialog', { name: 'Delete your account?' })
    await user.type(within(dialog).getByLabelText('Password'), 'correct-horse-battery')
    await user.click(within(dialog).getByRole('button', { name: 'Delete permanently' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(deletedWith).toEqual({ password: 'correct-horse-battery' })
  })
})

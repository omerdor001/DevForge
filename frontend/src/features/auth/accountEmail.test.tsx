import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import { renderApp } from '@/test/render'
import { problem, server, signIn, testUser } from '@/test/server'

const unverified = { ...testUser, emailVerified: false }

describe('email verification', () => {
  it('confirms the address once from the email link and hides the token', async () => {
    const tokens: string[] = []
    server.use(
      http.post('/api/v1/auth/verify-email', async ({ request }) => {
        tokens.push(((await request.json()) as { token: string }).token)
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderApp('/verify-email?token=abc123')

    expect(await screen.findByText('Your email address is confirmed.')).toBeInTheDocument()
    expect(tokens).toEqual(['abc123'])
    expect(router.state.location.search).toBe('')
    expect(screen.getByRole('link', { name: 'Sign in' })).toBeInTheDocument()
  })

  it('explains an expired or used link', async () => {
    server.use(
      http.post('/api/v1/auth/verify-email', () =>
        problem(400, 'TOKEN_INVALID', 'This link is invalid or has expired. Request a new one.'),
      ),
    )
    renderApp('/verify-email?token=old')

    expect(await screen.findByRole('alert')).toHaveTextContent('invalid or has expired')
  })

  it('shows a banner for unverified users that resends the email', async () => {
    const user = userEvent.setup()
    let resent = 0
    signIn(unverified)
    server.use(
      http.post('/api/v1/me/verification-email', () => {
        resent += 1
        return new HttpResponse(null, { status: 202 })
      }),
    )
    renderApp('/settings')

    const banner = await screen.findByRole('region', { name: 'Email verification' })
    expect(banner).toHaveTextContent(testUser.email)
    await user.click(screen.getByRole('button', { name: 'Resend email' }))

    expect(await screen.findByText(/Sent\. Check/)).toBeInTheDocument()
    expect(resent).toBe(1)
    expect(screen.getByRole('button', { name: 'Resend email' })).toBeDisabled()
  })

  it('shows no banner once the address is verified', async () => {
    signIn(testUser)
    renderApp('/settings')

    expect(await screen.findByRole('heading', { name: 'Settings' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Email verification' })).not.toBeInTheDocument()
  })
})

describe('password reset', () => {
  it('requests a reset link from the login page', async () => {
    const user = userEvent.setup()
    let requested: unknown
    server.use(
      http.post('/api/v1/auth/password-reset', async ({ request }) => {
        requested = await request.json()
        return new HttpResponse(null, { status: 202 })
      }),
    )
    renderApp('/login')

    await user.click(await screen.findByRole('link', { name: 'Forgot your password?' }))
    // The page is lazy-loaded; until it renders, the login form's Email field is still there.
    await screen.findByRole('heading', { name: 'Reset your password' })
    await user.type(screen.getByLabelText('Email'), 'ada@example.com')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))

    expect(await screen.findByRole('status')).toHaveTextContent(
      'If ada@example.com has a DevForge account',
    )
    expect(requested).toEqual({ email: 'ada@example.com' })
  })

  it('sets a new password with the link token', async () => {
    const user = userEvent.setup()
    let confirmed: unknown
    server.use(
      http.post('/api/v1/auth/password-reset/confirm', async ({ request }) => {
        confirmed = await request.json()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderApp('/reset-password?token=tok-1')

    await waitFor(() => expect(router.state.location.search).toBe(''))
    await user.type(await screen.findByLabelText('New password'), 'a-brand-new-passphrase')
    await user.type(screen.getByLabelText('Confirm new password'), 'a-brand-new-passphrase')
    await user.click(screen.getByRole('button', { name: 'Set new password' }))

    expect(await screen.findByText(/every device has been signed out/)).toBeInTheDocument()
    expect(confirmed).toEqual({ token: 'tok-1', newPassword: 'a-brand-new-passphrase' })
  })

  it('validates matching passwords and reports an invalid link', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/v1/auth/password-reset/confirm', () =>
        problem(400, 'TOKEN_INVALID', 'This link is invalid or has expired. Request a new one.'),
      ),
    )
    renderApp('/reset-password?token=expired')

    await user.type(await screen.findByLabelText('New password'), 'a-brand-new-passphrase')
    await user.type(screen.getByLabelText('Confirm new password'), 'something-else-entirely')
    await user.click(screen.getByRole('button', { name: 'Set new password' }))
    expect(await screen.findByText('Passwords do not match')).toBeInTheDocument()

    await user.clear(screen.getByLabelText('Confirm new password'))
    await user.type(screen.getByLabelText('Confirm new password'), 'a-brand-new-passphrase')
    await user.click(screen.getByRole('button', { name: 'Set new password' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('invalid or has expired')
    expect(screen.getByRole('link', { name: 'Request a new link' })).toBeInTheDocument()
  })

  it('handles a link without a token', async () => {
    renderApp('/reset-password')
    expect(await screen.findByRole('alert')).toHaveTextContent('This link is incomplete')
  })
})

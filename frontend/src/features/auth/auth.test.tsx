import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import { renderApp } from '@/test/render'
import { problem, server, testUser } from '@/test/server'

describe('authentication flow', () => {
  it('redirects signed-out users from protected pages to the login page', async () => {
    const { router } = renderApp('/settings')

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/login')
  })

  it('validates the login form before calling the API', async () => {
    const user = userEvent.setup()
    let loginCalls = 0
    server.use(
      http.post('/api/v1/auth/login', () => {
        loginCalls += 1
        return HttpResponse.json(testUser)
      }),
    )
    renderApp('/login')

    await user.click(await screen.findByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument()
    expect(screen.getByText('Enter your password')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
    expect(loginCalls).toBe(0)
  })

  it('shows a form-level error for bad credentials', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/v1/auth/login', () =>
        problem(401, 'BAD_CREDENTIALS', 'Invalid email or password.'),
      ),
    )
    renderApp('/login')

    await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'wrong-password')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.')
  })

  it('signs in and returns to the originally requested page', async () => {
    const user = userEvent.setup()
    server.use(http.post('/api/v1/auth/login', () => HttpResponse.json(testUser)))
    const { router } = renderApp('/settings')

    await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct-horse-battery')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/settings'))
    expect(await screen.findByRole('heading', { name: 'Settings' })).toBeInTheDocument()
  })

  it('maps server-side field errors onto the registration form', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/v1/auth/register', () =>
        problem(400, 'VALIDATION_FAILED', 'One or more fields are invalid.', {
          errors: [
            { field: 'password', message: 'is too common; choose a less predictable password' },
          ],
        }),
      ),
    )
    renderApp('/register')

    await user.type(await screen.findByLabelText('Name'), 'Ada Lovelace')
    await user.type(screen.getByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.type(screen.getByLabelText('Confirm password'), 'password123')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(
      await screen.findByText('Is too common; choose a less predictable password'),
    ).toBeInTheDocument()
  })

  it('shows the app shell with navigation for signed-in users', async () => {
    server.use(http.get('/api/v1/me', () => HttpResponse.json(testUser)))
    renderApp('/dashboard')

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
    const nav = screen.getAllByRole('navigation', { name: 'Main' })[0]!
    expect(nav).toHaveTextContent('Discover Projects')
    expect(nav).toHaveTextContent('Saved Ideas')
  })
})

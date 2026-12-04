import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import type { ProfileRequest } from '@/api/types'
import { savedProfile } from '@/test/fixtures'
import { renderApp } from '@/test/render'
import { server, signIn, testUser } from '@/test/server'

const next = () => screen.getByRole('button', { name: 'Next' })

describe('onboarding', () => {
  it('sends users who have not onboarded to the wizard', async () => {
    signIn({ ...testUser, onboardingCompleted: false })
    const { router } = renderApp('/dashboard')

    expect(await screen.findByRole('heading', { name: 'Experience' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/onboarding')
  })

  it('walks through every step and saves the profile', async () => {
    const user = userEvent.setup()
    signIn({ ...testUser, onboardingCompleted: false })
    let saved: ProfileRequest | undefined
    server.use(
      http.put('/api/v1/profile', async ({ request }) => {
        saved = (await request.json()) as ProfileRequest
        return HttpResponse.json(savedProfile)
      }),
    )
    const { router } = renderApp('/onboarding')

    // Step 1: experience is required.
    await screen.findByRole('heading', { name: 'Experience' })
    expect(next()).toBeDisabled()
    await user.click(screen.getByRole('radio', { name: /Intermediate/ }))
    await user.click(next())

    // Step 2: curated chip plus an "Other" entry.
    await screen.findByRole('heading', { name: 'Your stack' })
    await user.click(screen.getByRole('button', { name: 'Java' }))
    expect(screen.getByRole('button', { name: 'Java' })).toHaveAttribute('aria-pressed', 'true')
    await user.type(screen.getByLabelText('Add another programming languages'), 'Zig{Enter}')
    expect(screen.getByRole('button', { name: 'Zig' })).toHaveAttribute('aria-pressed', 'true')
    await user.click(next())

    await screen.findByRole('heading', { name: 'Interests' })
    await user.click(screen.getByRole('button', { name: 'DevOps' }))
    await user.click(next())

    await screen.findByRole('heading', { name: 'Learning goals' })
    await user.click(screen.getByRole('button', { name: 'Explore AI development' }))
    await user.click(next())

    await screen.findByRole('heading', { name: 'Practice & learn' })
    await user.type(screen.getByLabelText('Technologies to practice'), 'kubernetes{Enter}')
    expect(screen.getByRole('button', { name: 'Remove Kubernetes' })).toBeInTheDocument()
    await user.click(next())

    await screen.findByRole('heading', { name: 'Preferences' })
    await user.click(screen.getByRole('radio', { name: '1 month' }))
    await user.click(next())

    await screen.findByRole('heading', { name: 'Review your profile' })
    expect(screen.getByText('Java, Zig')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Finish' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
    expect(saved).toEqual({
      experienceLevel: 'INTERMEDIATE',
      preferredDuration: 'ONE_MONTH',
      interests: ['DEVOPS'],
      learningObjectives: ['EXPLORE_AI'],
      orientations: [],
      technologies: [
        { name: 'Java', category: 'LANGUAGE', relation: 'KNOWN' },
        { name: 'Zig', category: 'LANGUAGE', relation: 'KNOWN' },
        // Matched to the catalog entry, so the canonical name and category are used.
        { name: 'Kubernetes', category: 'TOOL', relation: 'PRACTICE' },
      ],
    })
  })

  it('can be skipped', async () => {
    const user = userEvent.setup()
    signIn({ ...testUser, onboardingCompleted: false })
    let skipped = false
    server.use(
      http.post('/api/v1/profile/skip-onboarding', () => {
        skipped = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderApp('/onboarding')

    await user.click(await screen.findByRole('button', { name: 'Skip for now' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
    expect(skipped).toBe(true)
    expect(await screen.findByRole('link', { name: /Set up your profile/ })).toHaveAttribute(
      'href',
      '/onboarding',
    )
  })
})

describe('profile page', () => {
  it('offers to create a profile when none exists', async () => {
    signIn()
    renderApp('/profile')

    expect(await screen.findByRole('link', { name: 'Create your profile' })).toHaveAttribute(
      'href',
      '/onboarding',
    )
  })

  it('edits and saves the existing profile', async () => {
    const user = userEvent.setup()
    signIn()
    let saved: ProfileRequest | undefined
    server.use(
      http.get('/api/v1/profile', () => HttpResponse.json(savedProfile)),
      http.put('/api/v1/profile', async ({ request }) => {
        saved = (await request.json()) as ProfileRequest
        return HttpResponse.json({
          ...savedProfile,
          interests: saved.interests,
          updatedAt: 'later',
        })
      }),
    )
    renderApp('/profile')

    const save = await screen.findByRole('button', { name: 'Save changes' })
    expect(save).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Backend Development' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    await user.click(screen.getByRole('button', { name: 'DevOps' }))
    expect(screen.getByText('You have unsaved changes.')).toBeInTheDocument()
    await user.click(save)

    await waitFor(() => expect(saved?.interests).toEqual(['BACKEND', 'DEVOPS']))
    expect(saved?.technologies).toEqual([{ name: 'Java', category: 'LANGUAGE', relation: 'KNOWN' }])
    expect(await screen.findByText('All changes saved.')).toBeInTheDocument()
  })
})

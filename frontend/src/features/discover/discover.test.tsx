import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import type { RefineRequest, SearchRequest, WizardConfig } from '@/api/types'
import { discoveryRequest, ideaDetail } from '@/test/fixtures'
import { renderApp } from '@/test/render'
import { problem, server, signIn } from '@/test/server'

const REQUEST_ID = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'

/** POST returns PENDING; the follow-up poll returns the finished request. */
function acceptSearches(finished = discoveryRequest()) {
  const bodies: SearchRequest[] = []
  server.use(
    http.post('/api/v1/discovery/search', async ({ request }) => {
      bodies.push((await request.json()) as SearchRequest)
      return HttpResponse.json(discoveryRequest({ status: 'PENDING', ideas: [] }), { status: 202 })
    }),
    http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () => HttpResponse.json(finished)),
  )
  return bodies
}

describe('discover: search mode', () => {
  it('searches, shows progress, then the ranked ideas with interpretation and assumptions', async () => {
    const user = userEvent.setup()
    signIn()
    const bodies = acceptSearches()
    const { router } = renderApp('/discover')

    await user.type(
      await screen.findByLabelText('Describe what you want to build, learn, or explore.'),
      'A developer tool for CI',
    )
    await user.click(screen.getByRole('button', { name: 'Search' }))

    expect(await screen.findByText('Generating project ideas…')).toBeInTheDocument()
    expect(
      await screen.findByRole('dialog', { name: 'AI is generating your project ideas' }),
    ).toBeInTheDocument()
    expect(
      await screen.findByRole('heading', { name: 'Flaky Test Detective' }, { timeout: 4000 }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(bodies).toEqual([{ query: 'A developer tool for CI' }])
    expect(router.state.location.search).toContain(`request=${REQUEST_ID}`)
    expect(screen.getByText('Interpreted as:')).toBeInTheDocument()
    expect(screen.getByText('Software teams')).toBeInTheDocument()
    expect(screen.getByText('Assumed a solo developer.')).toBeInTheDocument()
    const card = screen
      .getByRole('heading', { name: 'Flaky Test Detective' })
      .closest('[data-slot="card"]')!
    expect(
      within(card as HTMLElement).getByText('Uses Java and teaches background processing.'),
    ).toBeInTheDocument()
    expect(within(card as HTMLElement).getByRole('link', { name: 'View details' })).toHaveAttribute(
      'href',
      '/ideas/11111111-1111-1111-1111-111111111111',
    )
  })

  it('sends filters with the query and lets examples start a search', async () => {
    const user = userEvent.setup()
    signIn()
    const bodies = acceptSearches()
    renderApp('/discover')

    await user.click(await screen.findByRole('button', { name: 'Filters' }))
    await user.selectOptions(screen.getByLabelText('Difficulty'), 'ADVANCED')
    await user.click(screen.getByLabelText('AI integration required'))
    await user.click(
      screen.getByRole('button', {
        name: 'Suggest a developer tool that could become a SaaS product.',
      }),
    )

    await waitFor(() => expect(bodies).toHaveLength(1))
    expect(bodies[0]).toEqual({
      query: 'Suggest a developer tool that could become a SaaS product.',
      filters: {
        technologies: [],
        aiRequired: true,
        externalApisRequired: false,
        portfolioOriented: false,
        realWorldProduct: false,
        difficulty: 'ADVANCED',
      },
    })
  })

  it('explains when AI is not configured', async () => {
    const user = userEvent.setup()
    signIn()
    server.use(
      http.post('/api/v1/discovery/surprise', () =>
        problem(
          503,
          'AI_PROVIDER_NOT_CONFIGURED',
          'AI features are not configured on this server.',
        ),
      ),
    )
    renderApp('/discover')

    await user.click(await screen.findByRole('button', { name: 'Surprise me' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'AI features are not configured on this server.',
    )
  })

  it('shows failures with the reason and retries with the same input', async () => {
    const user = userEvent.setup()
    signIn()
    const failed = discoveryRequest({
      status: 'FAILED',
      ideas: [],
      interpretation: null,
      assumptions: [],
      errorCode: 'AI_INVALID_OUTPUT',
      errorMessage: 'The AI returned an unusable answer. Please try again.',
    })
    const bodies = acceptSearches(failed)
    server.use(
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () => HttpResponse.json(failed)),
    )
    renderApp(`/discover?request=${REQUEST_ID}`)

    expect(
      await screen.findByText('The AI returned an unusable answer. Please try again.'),
    ).toBeInTheDocument()
    // The search box is pre-filled from the stored request.
    expect(
      screen.getByLabelText('Describe what you want to build, learn, or explore.'),
    ).toHaveValue('A developer tool for CI')
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    await waitFor(() => expect(bodies).toHaveLength(1))
    expect(bodies[0]?.query).toBe('A developer tool for CI')
  })

  it('refines results without starting over', async () => {
    const user = userEvent.setup()
    signIn()
    let refine: RefineRequest | undefined
    server.use(
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () =>
        HttpResponse.json(discoveryRequest()),
      ),
      http.post(`/api/v1/discovery/requests/${REQUEST_ID}/refine`, async ({ request }) => {
        refine = (await request.json()) as RefineRequest
        return HttpResponse.json(
          discoveryRequest({
            id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
            status: 'PENDING',
            ideas: [],
          }),
          { status: 202 },
        )
      }),
      http.get('/api/v1/discovery/requests/bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', () =>
        HttpResponse.json(
          discoveryRequest({
            id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
            status: 'RUNNING',
            parentId: REQUEST_ID,
            ideas: [],
          }),
        ),
      ),
    )
    const { router } = renderApp(`/discover?request=${REQUEST_ID}`)

    await user.click(await screen.findByRole('button', { name: 'Use Java instead of Python.' }))

    await waitFor(() => expect(refine).toEqual({ instruction: 'Use Java instead of Python.' }))
    await waitFor(() =>
      expect(router.state.location.search).toContain(
        'request=bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
      ),
    )
    expect(await screen.findByText('Generating project ideas…')).toBeInTheDocument()
  })
})

describe('discover: generating pop-up', () => {
  it('can be dismissed while the job keeps running', async () => {
    const user = userEvent.setup()
    signIn()
    server.use(
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () =>
        HttpResponse.json(discoveryRequest({ status: 'RUNNING', ideas: [] })),
      ),
    )
    renderApp(`/discover?request=${REQUEST_ID}`)

    const dialog = await screen.findByRole('dialog', {
      name: 'AI is generating your project ideas',
    })
    await user.click(within(dialog).getByRole('button', { name: 'Keep browsing' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(screen.getByText('Generating project ideas…')).toBeInTheDocument()
  })
})

describe('discover: generate mode', () => {
  it('walks the wizard and sends the chosen configuration', async () => {
    const user = userEvent.setup()
    signIn()
    let config: WizardConfig | undefined
    server.use(
      http.post('/api/v1/discovery/generate', async ({ request }) => {
        config = (await request.json()) as WizardConfig
        return HttpResponse.json(
          discoveryRequest({ mode: 'GENERATE', status: 'PENDING', ideas: [] }),
          {
            status: 202,
          },
        )
      }),
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () =>
        HttpResponse.json(discoveryRequest({ mode: 'GENERATE', status: 'RUNNING', ideas: [] })),
      ),
    )
    renderApp('/discover?mode=generate')

    await user.click(await screen.findByRole('radio', { name: /^Advanced/ }))
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.click(screen.getByRole('radio', { name: /^Mix familiar/ }))
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await user.click(screen.getByRole('button', { name: 'AI capabilities' }))
    await user.type(screen.getByLabelText('Anything else? (optional)'), 'For maintainers')
    await user.click(screen.getByRole('button', { name: 'Generate ideas' }))

    await waitFor(() =>
      expect(config).toEqual({
        mustInclude: ['AI_CAPABILITIES'],
        difficulty: 'ADVANCED',
        technologyPreference: 'MIX',
        freeText: 'For maintainers',
      }),
    )
  })

  it('opens on the default mode from settings', async () => {
    signIn()
    server.use(
      http.get('/api/v1/settings', () =>
        HttpResponse.json({ theme: 'SYSTEM', defaultDiscoveryMode: 'GENERATE' }),
      ),
    )
    renderApp('/discover')

    expect(await screen.findByRole('tab', { name: 'Generate', selected: true })).toBeInTheDocument()
  })
})

describe('idea details', () => {
  it('renders every section and links back to the results', async () => {
    signIn()
    server.use(
      http.get('/api/v1/ideas/11111111-1111-1111-1111-111111111111', () =>
        HttpResponse.json(ideaDetail),
      ),
    )
    renderApp('/ideas/11111111-1111-1111-1111-111111111111')

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Flaky Test Detective' }),
    ).toBeInTheDocument()
    for (const title of [
      'Problem',
      'Features',
      'Recommended stack',
      'Architecture',
      'Why this difficulty',
      'Future improvements',
    ]) {
      expect(screen.getByRole('heading', { level: 2, name: title })).toBeInTheDocument()
    }
    expect(screen.getByText('Flaky tests waste hours every week.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'MVP' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Back to results/ })).toHaveAttribute(
      'href',
      `/discover?request=${REQUEST_ID}`,
    )
  })

  it('shows not-found for ideas of other users', async () => {
    signIn()
    server.use(http.get('/api/v1/ideas/:id', () => problem(404, 'NOT_FOUND', 'Idea not found')))
    renderApp('/ideas/33333333-3333-3333-3333-333333333333')

    expect(await screen.findByRole('heading', { name: 'Idea not found' })).toBeInTheDocument()
  })
})

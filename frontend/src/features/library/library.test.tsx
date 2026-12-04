import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import type { UpdateSavedProjectRequest } from '@/api/types'
import {
  discoveryRequest,
  historyItem,
  ideaDetail,
  ideaSummaries,
  page,
  savedProject,
} from '@/test/fixtures'
import { renderApp } from '@/test/render'
import { problem, server, signIn } from '@/test/server'

const REQUEST_ID = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'
const IDEA = ideaSummaries[0]!
const IDEA_ID = IDEA.id

function card(title: string): HTMLElement {
  return screen.getByRole('heading', { name: title }).closest('[data-slot="card"]') as HTMLElement
}

describe('saving ideas', () => {
  it('saves optimistically and rolls back when the server rejects the save', async () => {
    const user = userEvent.setup()
    signIn()
    server.use(
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () =>
        HttpResponse.json(discoveryRequest()),
      ),
      http.put(`/api/v1/saved-projects/${IDEA_ID}`, async () => {
        await delay(150)
        return problem(500, 'INTERNAL_ERROR', 'Boom')
      }),
    )
    renderApp(`/discover?request=${REQUEST_ID}`)

    await screen.findByRole('heading', { name: IDEA.title })
    await user.click(within(card(IDEA.title)).getByRole('button', { name: `Save ${IDEA.title}` }))

    // Optimistic: shown as saved before the server answers…
    expect(
      within(card(IDEA.title)).getByRole('button', {
        name: `Remove ${IDEA.title} from saved ideas`,
      }),
    ).toHaveAttribute('aria-pressed', 'true')
    // …and rolled back once it fails.
    expect(
      await within(card(IDEA.title)).findByRole('button', { name: `Save ${IDEA.title}` }),
    ).toHaveAttribute('aria-pressed', 'false')
  })

  it('favoriting an unsaved idea saves it, then patches with the returned version', async () => {
    const user = userEvent.setup()
    signIn()
    const patches: UpdateSavedProjectRequest[] = []
    server.use(
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () =>
        HttpResponse.json(discoveryRequest()),
      ),
      http.put(`/api/v1/saved-projects/${IDEA_ID}`, () =>
        HttpResponse.json(savedProject(IDEA, { version: 3 })),
      ),
      http.patch(`/api/v1/saved-projects/${IDEA_ID}`, async ({ request }) => {
        const body = (await request.json()) as UpdateSavedProjectRequest
        patches.push(body)
        return HttpResponse.json(savedProject(IDEA, { favorite: true, version: 4 }))
      }),
    )
    renderApp(`/discover?request=${REQUEST_ID}`)

    await screen.findByRole('heading', { name: IDEA.title })
    await user.click(
      within(card(IDEA.title)).getByRole('button', { name: `Favorite ${IDEA.title}` }),
    )

    await waitFor(() => expect(patches).toEqual([{ favorite: true, version: 3 }]))
    expect(
      within(card(IDEA.title)).getByRole('button', { name: `Unfavorite ${IDEA.title}` }),
    ).toHaveAttribute('aria-pressed', 'true')
    expect(
      within(card(IDEA.title)).getByRole('button', {
        name: `Remove ${IDEA.title} from saved ideas`,
      }),
    ).toBeInTheDocument()
  })
})

describe('library pages', () => {
  it('sends the view, text, technology and difficulty filters to the server', async () => {
    const user = userEvent.setup()
    signIn()
    const urls: URL[] = []
    server.use(
      http.get('/api/v1/saved-projects', ({ request }) => {
        urls.push(new URL(request.url))
        return HttpResponse.json(page([savedProject(IDEA)]))
      }),
    )
    renderApp('/saved')

    expect(await screen.findByRole('heading', { name: IDEA.title })).toBeInTheDocument()
    expect(urls.at(-1)!.searchParams.getAll('status')).toEqual(['IDEA'])

    await user.click(screen.getByRole('tab', { name: 'Favorites' }))
    await waitFor(() => expect(urls.at(-1)!.searchParams.get('favorite')).toBe('true'))
    expect(urls.at(-1)!.searchParams.getAll('status')).toEqual([])

    await user.type(screen.getByLabelText('Search title and summary'), 'flaky')
    await user.type(screen.getByLabelText('Technology'), 'Java')
    await user.selectOptions(screen.getByLabelText('Difficulty'), 'ADVANCED')
    await waitFor(() => {
      const last = urls.at(-1)!.searchParams
      expect(last.get('q')).toBe('flaky')
      expect(last.get('tech')).toBe('Java')
      expect(last.get('difficulty')).toBe('ADVANCED')
      expect(last.get('favorite')).toBe('true')
    })
  })

  it('shows an empty state for a new user and a no-match state when filtered', async () => {
    const user = userEvent.setup()
    signIn()
    renderApp('/projects')

    expect(await screen.findByText('No projects in this view')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Discover projects/ })).toHaveAttribute(
      'href',
      '/discover',
    )

    await user.type(screen.getByLabelText('Search title and summary'), 'nothing')
    expect(await screen.findByText('Nothing matches these filters')).toBeInTheDocument()
  })

  it('changes status with the current version and rolls back on a version conflict', async () => {
    const user = userEvent.setup()
    signIn()
    const patches: UpdateSavedProjectRequest[] = []
    server.use(
      http.get('/api/v1/saved-projects', () =>
        HttpResponse.json(page([savedProject(IDEA, { status: 'PLANNED', version: 7 })])),
      ),
      http.patch(`/api/v1/saved-projects/${IDEA_ID}`, async ({ request }) => {
        patches.push((await request.json()) as UpdateSavedProjectRequest)
        await delay(100)
        return problem(409, 'CONFLICT_VERSION', 'Changed elsewhere.')
      }),
    )
    renderApp('/projects')

    const select = await screen.findByLabelText(`Status of ${IDEA.title}`)
    await screen.findByRole('option', { name: 'In progress' })
    await user.selectOptions(select, 'IN_PROGRESS')

    expect(select).toHaveValue('IN_PROGRESS')
    await waitFor(() => expect(patches).toEqual([{ status: 'IN_PROGRESS', version: 7 }]))
    await waitFor(() =>
      expect(screen.getByLabelText(`Status of ${IDEA.title}`)).toHaveValue('PLANNED'),
    )
  })

  it('saves notes from the notes dialog', async () => {
    const user = userEvent.setup()
    signIn()
    const patches: UpdateSavedProjectRequest[] = []
    let notes: string | null = null
    server.use(
      http.get('/api/v1/saved-projects', () =>
        HttpResponse.json(page([savedProject(IDEA, { version: 1, notes })])),
      ),
      http.patch(`/api/v1/saved-projects/${IDEA_ID}`, async ({ request }) => {
        const body = (await request.json()) as UpdateSavedProjectRequest
        patches.push(body)
        notes = body.notes ?? null
        return HttpResponse.json(savedProject(IDEA, { version: 2, notes }))
      }),
    )
    renderApp('/saved')

    await user.click(await screen.findByRole('button', { name: 'Add notes' }))
    await user.type(screen.getByLabelText('Notes'), 'Start with the importer.')
    await user.click(screen.getByRole('button', { name: 'Save notes' }))

    await waitFor(() =>
      expect(patches).toEqual([{ notes: 'Start with the importer.', version: 1 }]),
    )
    expect(await screen.findByText('Start with the importer.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})

describe('dashboard', () => {
  it('shows the empty workspace for a new user', async () => {
    signIn()
    renderApp('/dashboard')
    expect(await screen.findByText('Your workspace is empty')).toBeInTheDocument()
  })

  it('shows active projects, favorites, recent ideas and recent searches', async () => {
    signIn()
    const second = ideaSummaries[1]!
    server.use(
      http.get('/api/v1/saved-projects', ({ request }) => {
        const params = new URL(request.url).searchParams
        return HttpResponse.json(
          params.get('favorite') === 'true'
            ? page([savedProject(second, { favorite: true })])
            : page([savedProject(IDEA, { status: 'IN_PROGRESS' })]),
        )
      }),
      http.get('/api/v1/ideas', () => HttpResponse.json(page(ideaSummaries))),
      http.get('/api/v1/discovery/requests', () =>
        HttpResponse.json(page([historyItem({ query: 'Kafka practice project' })])),
      ),
    )
    renderApp('/dashboard')

    const active = await screen.findByRole('region', { name: 'Active projects' })
    expect(within(active).getByRole('link', { name: IDEA.title })).toBeInTheDocument()
    expect(within(active).getByText('In progress')).toBeInTheDocument()
    const favorites = screen.getByRole('region', { name: 'Favorites' })
    expect(within(favorites).getByRole('link', { name: second.title })).toBeInTheDocument()
    const recent = screen.getByRole('region', { name: 'Recent ideas' })
    expect(within(recent).getAllByRole('listitem')).toHaveLength(2)
    const searches = screen.getByRole('region', { name: 'Recent searches' })
    expect(within(searches).getByRole('link', { name: /Kafka practice project/ })).toHaveAttribute(
      'href',
      `/discover?mode=search&request=${REQUEST_ID}`,
    )
  })
})

describe('history and idea actions', () => {
  it('reopens a past search from the history drawer', async () => {
    const user = userEvent.setup()
    signIn()
    const pastId = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'
    server.use(
      http.get('/api/v1/discovery/requests', () =>
        HttpResponse.json(
          page([
            historyItem({ id: pastId, query: 'Kafka practice project', refinement: 'Smaller' }),
          ]),
        ),
      ),
      http.get(`/api/v1/discovery/requests/${pastId}`, () =>
        HttpResponse.json(discoveryRequest({ id: pastId, query: 'Kafka practice project' })),
      ),
    )
    const { router } = renderApp('/discover')

    await user.click(await screen.findByRole('button', { name: 'History' }))
    await user.click(await screen.findByRole('button', { name: /^Kafka practice project/ }))

    await waitFor(() => expect(router.state.location.search).toContain(`request=${pastId}`))
    expect(await screen.findByRole('heading', { name: IDEA.title })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Refine/ })).toBeInTheDocument()
  })

  it('deletes a history entry after confirmation', async () => {
    const user = userEvent.setup()
    signIn()
    let deleted = false
    server.use(
      http.get('/api/v1/discovery/requests', () =>
        HttpResponse.json(deleted ? page([]) : page([historyItem()])),
      ),
      http.delete(`/api/v1/discovery/requests/${REQUEST_ID}`, () => {
        deleted = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderApp('/discover')

    await user.click(await screen.findByRole('button', { name: 'History' }))
    await user.click(
      await screen.findByRole('button', { name: /Delete “A developer tool for CI” from history/ }),
    )
    await user.click(screen.getByRole('button', { name: 'Delete' }))

    await waitFor(() => expect(deleted).toBe(true))
    expect(await screen.findByText(/Nothing here yet/)).toBeInTheDocument()
  })

  it('deletes an idea from its detail page after confirmation', async () => {
    const user = userEvent.setup()
    signIn()
    let deleted = false
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}`, () => HttpResponse.json(ideaDetail)),
      http.delete(`/api/v1/ideas/${IDEA_ID}`, () => {
        deleted = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderApp(`/ideas/${IDEA_ID}`)

    await user.click(await screen.findByRole('button', { name: 'Delete idea' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Delete idea' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/dashboard'))
    expect(deleted).toBe(true)
  })

  it('generates alternative versions and opens their results', async () => {
    const user = userEvent.setup()
    signIn()
    const variantId = 'cccccccc-cccc-cccc-cccc-cccccccccccc'
    const bodies: unknown[] = []
    server.use(
      http.get(`/api/v1/ideas/${IDEA_ID}`, () => HttpResponse.json(ideaDetail)),
      http.post(`/api/v1/ideas/${IDEA_ID}/variants`, async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json(
          discoveryRequest({
            id: variantId,
            mode: 'VARIANT',
            status: 'PENDING',
            parentIdeaId: IDEA_ID,
            query: 'Make it a CLI',
            ideas: [],
          }),
          { status: 202 },
        )
      }),
      http.get(`/api/v1/discovery/requests/${variantId}`, () =>
        HttpResponse.json(
          discoveryRequest({
            id: variantId,
            mode: 'VARIANT',
            parentIdeaId: IDEA_ID,
            query: 'Make it a CLI',
          }),
        ),
      ),
    )
    const { router } = renderApp(`/ideas/${IDEA_ID}`)

    await user.click(await screen.findByRole('button', { name: /Generate alternative versions/ }))
    await user.type(screen.getByLabelText('Direction (optional)'), 'Make it a CLI')
    await user.click(screen.getByRole('button', { name: 'Generate' }))

    await waitFor(() => expect(router.state.location.search).toContain(`request=${variantId}`))
    expect(bodies).toEqual([{ instruction: 'Make it a CLI' }])
    expect(await screen.findByText(/Alternative versions of/)).toBeInTheDocument()
  })
})

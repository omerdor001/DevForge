import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import {
  architectureExploration,
  comparisonExploration,
  discoveryRequest,
  EXPLORATION_ID,
  ideaDetail,
  ideaSummaries,
  stackExploration,
} from '@/test/fixtures'
import { renderApp } from '@/test/render'
import { server, signIn } from '@/test/server'

import { layout } from './diagramLayout'
import { compareTray } from './compareStore'
import { parseStacks } from './stacks'

const REQUEST_ID = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'
const [IDEA_A, IDEA_B] = [ideaSummaries[0]!, ideaSummaries[1]!]

function card(title: string): HTMLElement {
  return screen.getByRole('heading', { name: title }).closest('[data-slot="card"]') as HTMLElement
}

describe('compare tray', () => {
  it('collects ideas from result cards and starts a comparison', async () => {
    const user = userEvent.setup()
    signIn()
    const bodies: unknown[] = []
    server.use(
      http.get(`/api/v1/discovery/requests/${REQUEST_ID}`, () =>
        HttpResponse.json(discoveryRequest()),
      ),
      http.post('/api/v1/explore/compare', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json(comparisonExploration({ status: 'PENDING', comparison: null }), {
          status: 202,
        })
      }),
      http.get(`/api/v1/explorations/${EXPLORATION_ID}`, () =>
        HttpResponse.json(comparisonExploration()),
      ),
    )
    const { router } = renderApp(`/discover?request=${REQUEST_ID}`)

    await screen.findByRole('heading', { name: IDEA_A.title })
    await user.click(
      within(card(IDEA_A.title)).getByRole('button', { name: `Add ${IDEA_A.title} to comparison` }),
    )
    const tray = screen.getByRole('complementary', { name: 'Comparison tray' })
    expect(within(tray).getByRole('button', { name: /pick 2–3/ })).toBeDisabled()

    await user.click(
      within(card(IDEA_B.title)).getByRole('button', { name: `Add ${IDEA_B.title} to comparison` }),
    )
    await user.click(within(tray).getByRole('button', { name: /Compare now/ }))

    await waitFor(() =>
      expect(router.state.location.pathname).toBe(`/explorations/${EXPLORATION_ID}`),
    )
    expect(bodies).toEqual([{ ideaIds: [IDEA_A.id, IDEA_B.id] }])
    expect(compareTray.items()).toEqual([])
    expect(
      await screen.findByRole('heading', { name: `Best match for you: ${IDEA_A.title}` }),
    ).toBeInTheDocument()
  })

  it('holds at most three ideas', () => {
    expect(compareTray.add({ id: '1', title: 'One' })).toBe(true)
    expect(compareTray.add({ id: '2', title: 'Two' })).toBe(true)
    expect(compareTray.add({ id: '3', title: 'Three' })).toBe(true)
    expect(compareTray.add({ id: '4', title: 'Four' })).toBe(false)
    expect(compareTray.add({ id: '2', title: 'Two' })).toBe(true)
    expect(compareTray.items().map((i) => i.id)).toEqual(['1', '2', '3'])
  })
})

describe('exploration results', () => {
  it('shows facts, labelled estimates with the rubric, and the recommendation', async () => {
    const user = userEvent.setup()
    signIn()
    server.use(
      http.get(`/api/v1/explorations/${EXPLORATION_ID}`, () =>
        HttpResponse.json(comparisonExploration()),
      ),
    )
    renderApp(`/explorations/${EXPLORATION_ID}`)

    expect(await screen.findByRole('heading', { name: 'Idea comparison' })).toBeInTheDocument()
    const table = screen.getByRole('table')
    expect(within(table).getByRole('rowheader', { name: 'Difficulty' })).toBeInTheDocument()
    expect(
      within(table).getByLabelText(`${IDEA_A.title}, Learning value: 5 out of 5`),
    ).toBeInTheDocument()
    expect(within(table).getByText('Learning 3.')).toBeInTheDocument()
    expect(within(table).getAllByText('estimate')).toHaveLength(2)
    expect(screen.getByText(/AI estimates against a published rubric/)).toBeInTheDocument()

    await user.click(screen.getByText('How we score'))
    expect(screen.getByText('Low learning value', { exact: false })).toBeVisible()
  })

  it('shows the three architecture levels with a diagram drawn from nodes and edges', async () => {
    const user = userEvent.setup()
    signIn()
    server.use(
      http.get(`/api/v1/explorations/${EXPLORATION_ID}`, () =>
        HttpResponse.json(architectureExploration()),
      ),
    )
    renderApp(`/explorations/${EXPLORATION_ID}`)

    expect(await screen.findByRole('tab', { name: 'Junior' })).toHaveAttribute(
      'aria-selected',
      'true',
    )
    expect(
      screen.getByRole('img', { name: 'Junior architecture: JUNIOR design' }),
    ).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'Senior' }))
    const diagram = screen.getByRole('img', { name: 'Senior architecture: SENIOR design' })
    expect(within(diagram).getByText('Queue 1')).toBeInTheDocument()
    expect(screen.getByText('Use the senior design when it fits.')).toBeInTheDocument()
  })

  it('compares stacks and adopts one as a new variant', async () => {
    const user = userEvent.setup()
    signIn()
    const variantId = 'cccccccc-cccc-cccc-cccc-cccccccccccc'
    server.use(
      http.get(`/api/v1/explorations/${EXPLORATION_ID}`, () =>
        HttpResponse.json(stackExploration()),
      ),
      http.post(`/api/v1/explorations/${EXPLORATION_ID}/stacks/S2/adopt`, () =>
        HttpResponse.json(
          discoveryRequest({ id: variantId, mode: 'VARIANT', status: 'PENDING', ideas: [] }),
          { status: 202 },
        ),
      ),
      http.get(`/api/v1/discovery/requests/${variantId}`, () =>
        HttpResponse.json(discoveryRequest({ id: variantId, mode: 'VARIANT' })),
      ),
    )
    const { router } = renderApp(`/explorations/${EXPLORATION_ID}`)

    const python = await screen.findByRole('heading', { name: 'Python + FastAPI' })
    const stackCard = python.closest('[data-slot="card"]') as HTMLElement
    expect(screen.getByText('Best fit for you')).toBeInTheDocument()
    expect(screen.getByText('Java is steadier; Python is quicker to start.')).toBeInTheDocument()

    await user.click(within(stackCard).getByRole('button', { name: /Adopt this stack/ }))
    await waitFor(() => expect(router.state.location.search).toContain(`request=${variantId}`))
  })
})

describe('idea page explore panel', () => {
  it('starts an architecture challenge and a stack experiment with the typed stacks', async () => {
    const user = userEvent.setup()
    signIn()
    const stackBodies: unknown[] = []
    server.use(
      http.get(`/api/v1/ideas/${IDEA_A.id}`, () => HttpResponse.json(ideaDetail)),
      http.post(`/api/v1/ideas/${IDEA_A.id}/stack-experiments`, async ({ request }) => {
        stackBodies.push(await request.json())
        return HttpResponse.json(
          { ...stackExploration(), status: 'PENDING', stackExperiment: null },
          {
            status: 202,
          },
        )
      }),
      http.get(`/api/v1/explorations/${EXPLORATION_ID}`, () =>
        HttpResponse.json(stackExploration()),
      ),
    )
    const { router } = renderApp(`/ideas/${IDEA_A.id}`)

    await user.click(await screen.findByRole('button', { name: /Try other stacks/ }))
    await user.type(screen.getByLabelText('Stack 1'), 'Java, Spring Boot')
    expect(screen.getByText('Add a second stack, or clear the field.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Stack 2'), 'Go,  ')
    await user.click(screen.getByRole('button', { name: /Compare stacks/ }))

    await waitFor(() =>
      expect(router.state.location.pathname).toBe(`/explorations/${EXPLORATION_ID}`),
    )
    expect(stackBodies).toEqual([{ stacks: [['Java', 'Spring Boot'], ['Go']] }])
  })

  it('lists previous explorations of the idea', async () => {
    signIn()
    server.use(
      http.get(`/api/v1/ideas/${IDEA_A.id}`, () => HttpResponse.json(ideaDetail)),
      http.get(`/api/v1/ideas/${IDEA_A.id}/explorations`, () =>
        HttpResponse.json([
          {
            id: EXPLORATION_ID,
            kind: 'COMPARISON',
            status: 'SUCCEEDED',
            ideas: [
              { id: IDEA_A.id, title: IDEA_A.title },
              { id: IDEA_B.id, title: IDEA_B.title },
            ],
            createdAt: '2026-12-04T10:00:00Z',
            completedAt: '2026-12-04T10:00:30Z',
          },
        ]),
      ),
    )
    renderApp(`/ideas/${IDEA_A.id}`)

    const list = await screen.findByRole('list', { name: 'Previous explorations' })
    expect(
      within(list).getByRole('link', { name: /Comparison with Home Energy Tracker/ }),
    ).toHaveAttribute('href', `/explorations/${EXPLORATION_ID}`)
  })
})

describe('helpers', () => {
  it('parses comma-separated stacks and skips empty fields', () => {
    expect(parseStacks(['Java, Spring Boot ,', '', ' Go '])).toEqual([
      ['Java', 'Spring Boot'],
      ['Go'],
    ])
  })

  it('lays out diagram nodes in type columns', () => {
    const { placed, width } = layout([
      { key: 'db', name: 'DB', type: 'DATABASE', responsibility: '' },
      { key: 'web', name: 'Web', type: 'CLIENT', responsibility: '' },
      { key: 'w1', name: 'Worker', type: 'WORKER', responsibility: '' },
      { key: 'api', name: 'API', type: 'SERVICE', responsibility: '' },
    ])
    const x = (key: string) => placed.get(key.toUpperCase())!.x
    expect(x('web')).toBeLessThan(x('api'))
    expect(x('api')).toBe(x('w1'))
    expect(x('api')).toBeLessThan(x('db'))
    expect(placed.get('API')!.y).toBeGreaterThan(placed.get('W1')!.y)
    expect(width).toBe(16 * 2 + 3 * 150 + 2 * 80)
  })
})

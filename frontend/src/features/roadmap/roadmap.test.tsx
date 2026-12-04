import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'

import type { GenerateRoadmapRequest, Roadmap, UpdateTaskRequest } from '@/api/types'
import { ideaDetail, page, ROADMAP_ID, roadmap, savedProject, ideaSummaries } from '@/test/fixtures'
import { renderApp } from '@/test/render'
import { problem, server, signIn } from '@/test/server'

const IDEA_ID = ideaDetail.summary.id
const PATH = `/ideas/${IDEA_ID}/roadmap`

function withIdea() {
  server.use(http.get(`/api/v1/ideas/${IDEA_ID}`, () => HttpResponse.json(ideaDetail)))
}

function withRoadmap(data: Roadmap = roadmap()) {
  server.use(
    http.get(`/api/v1/ideas/${IDEA_ID}/roadmap`, () => HttpResponse.json(data)),
    http.get(`/api/v1/ideas/${IDEA_ID}/roadmaps`, () =>
      HttpResponse.json([
        {
          id: data.id,
          versionNo: data.versionNo,
          current: true,
          status: 'SUCCEEDED',
          timeframe: data.timeframe,
          hoursPerWeek: data.hoursPerWeek,
          refinement: null,
          createdAt: data.createdAt,
          completedAt: data.completedAt,
        },
      ]),
    ),
  )
}

/** Marks a task DONE in a copy of the fixture, as the server would answer. */
function doneVersion(taskId: string): Roadmap {
  const base = roadmap()
  return {
    ...base,
    phases: base.phases.map((p) => ({
      ...p,
      tasks: p.tasks.map((t) =>
        t.id === taskId ? { ...t, status: 'DONE' as const, version: 1 } : t,
      ),
    })),
    progress: { ...base.progress, doneTasks: 1, mvpDone: 1, effortDone: 5, percent: 17 },
  }
}

describe('roadmap page', () => {
  it('generates a roadmap with the chosen timeframe and shows it when ready', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    const bodies: GenerateRoadmapRequest[] = []
    let ready = false
    server.use(
      http.post(`/api/v1/ideas/${IDEA_ID}/roadmaps`, async ({ request }) => {
        bodies.push((await request.json()) as GenerateRoadmapRequest)
        return HttpResponse.json(roadmap({ status: 'PENDING', phases: [], current: false }), {
          status: 202,
        })
      }),
      http.get(`/api/v1/roadmaps/${ROADMAP_ID}`, () => {
        ready = true
        return HttpResponse.json(roadmap())
      }),
      http.get(`/api/v1/ideas/${IDEA_ID}/roadmap`, () =>
        ready ? HttpResponse.json(roadmap()) : problem(404, 'NOT_FOUND', 'Roadmap not found'),
      ),
    )
    renderApp(PATH)

    expect(await screen.findByRole('heading', { name: 'Plan this project' })).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Timeframe'), 'ONE_TO_TWO_WEEKS')
    await user.clear(screen.getByLabelText('Hours per week'))
    await user.type(screen.getByLabelText('Hours per week'), '15')
    await user.click(screen.getByRole('button', { name: 'Generate roadmap' }))

    expect(await screen.findByText('Generating your roadmap…')).toBeInTheDocument()
    expect(bodies).toEqual([{ timeframe: 'ONE_TO_TWO_WEEKS', hoursPerWeek: 15 }])
    expect(
      await screen.findByRole('heading', { name: 'Planning' }, { timeout: 8000 }),
    ).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Overall progress' })).toHaveAttribute(
      'aria-valuenow',
      '0',
    )
    expect(screen.getByText('After: Write user stories')).toBeInTheDocument()
  })

  it('checks off a task optimistically and sends the task version', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    withRoadmap()
    const patches: UpdateTaskRequest[] = []
    server.use(
      http.patch('/api/v1/tasks/t-stories', async ({ request }) => {
        patches.push((await request.json()) as UpdateTaskRequest)
        await delay(100)
        return HttpResponse.json(doneVersion('t-stories'))
      }),
    )
    renderApp(PATH)

    const checkbox = await screen.findByRole('checkbox', {
      name: 'Mark Write user stories as done',
    })
    await user.click(checkbox)

    // Optimistic: progress moves before the server answers (5 of 30 hours).
    const planning = screen.getByRole('region', { name: 'Planning' })
    expect(within(planning).getByText('1/2 done')).toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Overall progress' })).toHaveAttribute(
      'aria-valuenow',
      '17',
    )
    await waitFor(() => expect(patches).toEqual([{ status: 'DONE', version: 0 }]))
    expect(
      await screen.findByRole('checkbox', { name: 'Mark Write user stories as not done' }),
    ).toBeChecked()
  })

  it('rolls a check-off back when the server rejects it', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    withRoadmap()
    server.use(
      http.patch('/api/v1/tasks/t-stories', async () => {
        await delay(100)
        return problem(409, 'CONFLICT_VERSION', 'Changed elsewhere.')
      }),
    )
    renderApp(PATH)

    await user.click(
      await screen.findByRole('checkbox', { name: 'Mark Write user stories as done' }),
    )
    expect(
      screen.getByRole('checkbox', { name: 'Mark Write user stories as not done' }),
    ).toBeChecked()
    expect(
      await screen.findByRole('checkbox', { name: 'Mark Write user stories as done' }),
    ).not.toBeChecked()
  })

  it('reorders with the keyboard-accessible move buttons', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    withRoadmap()
    const orders: unknown[] = []
    const planningId = roadmap().phases[0]!.id
    server.use(
      http.put(`/api/v1/roadmaps/${ROADMAP_ID}/phases/${planningId}/order`, async ({ request }) => {
        orders.push(await request.json())
        const base = roadmap()
        const planning = base.phases[0]!
        return HttpResponse.json({
          ...base,
          phases: [{ ...planning, tasks: [...planning.tasks].reverse() }, ...base.phases.slice(1)],
        })
      }),
    )
    renderApp(PATH)

    await user.click(await screen.findByRole('button', { name: 'Move Write user stories down' }))

    await waitFor(() => expect(orders).toEqual([{ taskIds: ['t-scope', 't-stories'] }]))
    const planning = screen.getByRole('region', { name: 'Planning' })
    const items = within(planning).getAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Define MVP scope')
    expect(items[1]).toHaveTextContent('Write user stories')
  })

  it('adds a custom task to a phase', async () => {
    const user = userEvent.setup()
    signIn()
    withIdea()
    withRoadmap()
    const bodies: unknown[] = []
    server.use(
      http.post(`/api/v1/roadmaps/${ROADMAP_ID}/tasks`, async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json(roadmap())
      }),
    )
    renderApp(PATH)

    const testing = await screen.findByRole('region', { name: 'Testing' })
    await user.click(within(testing).getByRole('button', { name: 'Add task' }))
    await user.type(within(testing).getByLabelText('New task title'), 'Load test the importer')
    await user.click(within(testing).getByRole('button', { name: 'Add' }))

    await waitFor(() =>
      expect(bodies).toEqual([
        {
          phaseId: roadmap().phases[3]!.id,
          title: 'Load test the importer',
          scope: 'OPTIONAL',
        },
      ]),
    )
  })
})

describe('roadmap progress elsewhere', () => {
  it('shows progress and a continue link for active projects on the dashboard', async () => {
    signIn()
    const idea = ideaSummaries[0]!
    server.use(
      http.get('/api/v1/saved-projects', () =>
        HttpResponse.json(
          page([
            savedProject(idea, {
              status: 'PLANNED',
              roadmap: { roadmapId: ROADMAP_ID, doneTasks: 3, totalTasks: 10, percent: 25 },
            }),
          ]),
        ),
      ),
    )
    renderApp('/dashboard')

    const active = await screen.findByRole('region', { name: 'Active projects' })
    expect(
      within(active).getByRole('progressbar', { name: `${idea.title} progress` }),
    ).toHaveAttribute('aria-valuenow', '25')
    expect(within(active).getByRole('link', { name: `Continue ${idea.title}` })).toHaveAttribute(
      'href',
      `/ideas/${idea.id}/roadmap`,
    )
  })
})

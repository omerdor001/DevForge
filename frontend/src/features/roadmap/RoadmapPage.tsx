import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowLeftIcon, BotIcon, LoaderCircleIcon, MapIcon, RefreshCwIcon } from 'lucide-react'
import { useEffect, useId, useState } from 'react'
import { Link, useParams } from 'react-router'

import { ApiError } from '@/api/client'
import { ideaApi, queryKeys } from '@/api/endpoints'
import type {
  GenerateRoadmapRequest,
  ProjectDuration,
  Roadmap,
  RoadmapOptions,
  RoadmapTask,
} from '@/api/types'
import { ErrorState } from '@/components/common/ErrorState'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'

import { selectClass } from '../library/LibraryControls'
import { ExportMenu } from './ExportMenu'
import { formatEstimate } from './estimate'
import { PhaseSection } from './PhaseSection'
import { ProgressBar } from './ProgressBar'
import { TaskSheet } from './TaskSheet'
import {
  isRoadmapActive,
  useCurrentRoadmap,
  useGenerateRoadmap,
  useRoadmapJob,
  useRoadmapOptions,
  useRoadmapVersions,
  useTaskActions,
} from './useRoadmap'

function startErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === 'RATE_LIMITED') {
      return 'You have generated a lot of roadmaps recently. Try again later.'
    }
    if (error.code === 'VALIDATION_FAILED' && error.fieldErrors[0]) {
      return `${error.fieldErrors[0].field} ${error.fieldErrors[0].message}`
    }
    return error.message
  }
  return 'Something went wrong. Please try again.'
}

/** Timeframe, weekly hours and (for regeneration) an optional change request. */
function GenerateForm({
  options,
  defaults,
  withRefinement,
  pending,
  error,
  submitLabel,
  onSubmit,
}: {
  options: RoadmapOptions | undefined
  defaults: { timeframe: ProjectDuration; hoursPerWeek: number }
  withRefinement: boolean
  pending: boolean
  error: unknown
  submitLabel: string
  onSubmit: (body: GenerateRoadmapRequest) => void
}) {
  const id = useId()
  const [timeframe, setTimeframe] = useState<ProjectDuration>(defaults.timeframe)
  const [hours, setHours] = useState(String(defaults.hoursPerWeek))
  const [refinement, setRefinement] = useState('')
  const hoursPerWeek = Number(hours)
  const validHours = Number.isInteger(hoursPerWeek) && hoursPerWeek >= 1 && hoursPerWeek <= 80
  return (
    <form
      className="grid gap-4"
      onSubmit={(event) => {
        event.preventDefault()
        if (!validHours) return
        onSubmit({
          timeframe,
          hoursPerWeek,
          refinement: withRefinement && refinement.trim() ? refinement.trim() : undefined,
        })
      }}
    >
      {Boolean(error) && <FormAlert>{startErrorMessage(error)}</FormAlert>}
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-timeframe`}>Timeframe</Label>
          <select
            id={`${id}-timeframe`}
            className={`${selectClass} w-full`}
            value={timeframe}
            onChange={(event) => setTimeframe(event.target.value as ProjectDuration)}
          >
            {(options?.timeframes ?? [{ value: timeframe, label: timeframe }]).map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-hours`}>Hours per week</Label>
          <Input
            id={`${id}-hours`}
            type="number"
            min={1}
            max={80}
            value={hours}
            disabled={timeframe === 'WEEKEND'}
            aria-invalid={!validHours}
            onChange={(event) => setHours(event.target.value)}
          />
        </div>
      </div>
      {withRefinement && (
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-refinement`}>What should change? (optional)</Label>
          <Textarea
            id={`${id}-refinement`}
            rows={3}
            maxLength={500}
            placeholder="e.g. Drop the mobile app, focus on the API and a CLI"
            value={refinement}
            onChange={(event) => setRefinement(event.target.value)}
          />
        </div>
      )}
      <div className="flex justify-end">
        <Button type="submit" disabled={pending || !validHours}>
          <MapIcon /> {submitLabel}
        </Button>
      </div>
    </form>
  )
}

function Generating() {
  return (
    <div
      role="status"
      aria-live="polite"
      className="flex items-center gap-3 rounded-xl border bg-card p-6 text-sm"
    >
      <LoaderCircleIcon className="size-5 animate-spin text-primary" aria-hidden="true" />
      <div>
        <p className="font-medium">Generating your roadmap…</p>
        <p className="text-muted-foreground">This usually takes 30–90 seconds.</p>
      </div>
    </div>
  )
}

function RoadmapBoard({
  roadmap,
  options,
  onRegenerate,
}: {
  roadmap: Roadmap
  options: RoadmapOptions | undefined
  onRegenerate: () => void
}) {
  const actions = useTaskActions(roadmap)
  const [editing, setEditing] = useState<RoadmapTask | null>(null)
  const titles = new Map(roadmap.phases.flatMap((p) => p.tasks).map((t) => [t.id, t.title]))
  const label = (list: 'phases' | 'priorities', value: string) =>
    options?.[list].find((o) => o.value === value)?.label ?? value
  const p = roadmap.progress
  const schedule = roadmap.schedule
  const taskFinish = new Map(schedule?.tasks.map((t) => [t.taskId, t.finish]))
  const phaseFinish = new Map(schedule?.phases.map((ph) => [ph.phaseId, ph.finish]))

  return (
    <div className="grid gap-6">
      <Card className="gap-4 px-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="grid gap-1">
            <p className="text-sm text-muted-foreground">
              Version {roadmap.versionNo} ·{' '}
              {options?.timeframes.find((t) => t.value === roadmap.timeframe)?.label ??
                roadmap.timeframe}{' '}
              · budget {roadmap.budgetHours} h
            </p>
            {roadmap.summary && <p className="max-w-3xl text-sm">{roadmap.summary}</p>}
          </div>
          <div className="flex flex-wrap gap-2">
            <Button asChild variant="outline">
              <Link to={`/ideas/${roadmap.ideaId}/mentor`}>
                <BotIcon /> Ask the mentor
              </Link>
            </Button>
            <Button variant="outline" onClick={onRegenerate}>
              <RefreshCwIcon /> Regenerate or refine
            </Button>
            <ExportMenu
              roadmapId={roadmap.id}
              githubEnabled={options?.githubExportEnabled ?? false}
            />
          </div>
        </div>
        <div className="grid gap-2">
          <div className="flex flex-wrap items-baseline justify-between gap-2 text-sm">
            <span className="font-medium">{p.percent}% complete</span>
            <span className="text-muted-foreground">
              {p.doneTasks}/{p.totalTasks} tasks · MVP {p.mvpDone}/{p.mvpTotal} · {p.effortDone}/
              {p.effortTotal} h
            </span>
          </div>
          <ProgressBar percent={p.percent} label="Overall progress" className="h-3" />
          {schedule && (
            <p className="text-sm text-muted-foreground">
              {schedule.finish ? (
                <>
                  Estimated finish{' '}
                  <span className="font-medium text-foreground">
                    {formatEstimate(schedule.finish)}
                  </span>{' '}
                  · {schedule.remainingHours} h left at {roadmap.hoursPerWeek} h/week
                </>
              ) : (
                'All tasks are done or skipped.'
              )}
            </p>
          )}
        </div>
        {roadmap.assumptions.length > 0 && (
          <details className="text-sm">
            <summary className="cursor-pointer text-muted-foreground">
              Assumptions ({roadmap.assumptions.length})
            </summary>
            <ul className="mt-2 list-disc pl-5">
              {roadmap.assumptions.map((a) => (
                <li key={a}>{a}</li>
              ))}
            </ul>
          </details>
        )}
      </Card>

      <div className="grid gap-4 xl:auto-cols-[minmax(19rem,1fr)] xl:grid-flow-col xl:overflow-x-auto xl:pb-2">
        {roadmap.phases.map((phase) => (
          <PhaseSection
            key={phase.id}
            phase={phase}
            label={label('phases', phase.phase)}
            titles={titles}
            finish={phaseFinish.get(phase.id) ?? undefined}
            taskFinish={taskFinish}
            priorityLabel={(value) => label('priorities', value)}
            run={(action) => actions.mutate(action)}
            onEdit={setEditing}
          />
        ))}
      </div>

      <TaskSheet
        task={editing}
        roadmap={roadmap}
        options={options}
        run={(action) => actions.mutate(action)}
        onClose={() => setEditing(null)}
      />
    </div>
  )
}

/** `/ideas/:ideaId/roadmap`: generate, track and edit the idea's roadmap. */
export function RoadmapPage() {
  const { ideaId = '' } = useParams()
  const queryClient = useQueryClient()
  const options = useRoadmapOptions()
  const idea = useQuery({
    queryKey: queryKeys.idea(ideaId),
    queryFn: ({ signal }) => ideaApi.get(ideaId, signal),
  })
  const current = useCurrentRoadmap(ideaId)
  const versions = useRoadmapVersions(ideaId)
  const [startedId, setStartedId] = useState<string | null>(null)
  const [dismissedFailure, setDismissedFailure] = useState<string | null>(null)
  const [regenerateOpen, setRegenerateOpen] = useState(false)

  // The newest version is worth following while it runs, or when it failed after the current one.
  const latest = versions.data?.[0]
  const followLatest =
    latest &&
    (isRoadmapActive(latest) ||
      (latest.status === 'FAILED' && latest.versionNo > (current.data?.versionNo ?? 0)))
  const jobId = startedId ?? (followLatest ? latest.id : null)
  const job = useRoadmapJob(jobId)

  const jobStatus = job.data?.status
  useEffect(() => {
    if (jobStatus === 'SUCCEEDED' || jobStatus === 'FAILED') {
      void queryClient.invalidateQueries({ queryKey: queryKeys.currentRoadmap(ideaId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.roadmapVersions(ideaId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.library })
    }
  }, [jobStatus, ideaId, queryClient])

  const start = useGenerateRoadmap(ideaId, (roadmap) => {
    setStartedId(roadmap.id)
    setRegenerateOpen(false)
  })

  const title = idea.data?.summary.title
  const header = (
    <header className="grid gap-3">
      <Link
        to={`/ideas/${ideaId}`}
        className="inline-flex w-fit items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
      >
        <ArrowLeftIcon className="size-4" aria-hidden="true" /> Back to the idea
      </Link>
      <h1 className="text-2xl font-semibold tracking-tight">Roadmap{title ? `: ${title}` : ''}</h1>
    </header>
  )

  if (idea.isError || current.isError) {
    const error = idea.error ?? current.error
    const notFound = error instanceof ApiError && error.status === 404
    return (
      <div className="grid gap-8">
        {header}
        <div className="flex justify-center rounded-xl border p-8">
          <ErrorState
            title={notFound ? 'Idea not found' : "Couldn't load the roadmap"}
            message={
              notFound
                ? 'It may have been deleted, or it belongs to another account.'
                : error?.message
            }
            onRetry={notFound ? undefined : () => void current.refetch()}
          />
        </div>
      </div>
    )
  }
  if (idea.isPending || current.isPending || options.isPending) {
    return (
      <div className="grid gap-6" aria-busy="true">
        {header}
        <Card className="h-40 animate-pulse" />
      </div>
    )
  }

  const defaults = {
    timeframe: current.data?.timeframe ?? idea.data.summary.duration,
    hoursPerWeek: current.data?.hoursPerWeek ?? options.data?.defaultHoursPerWeek ?? 10,
  }
  const running = isRoadmapActive(job.data) || start.isPending
  const failed = job.data?.status === 'FAILED' && dismissedFailure !== job.data.id ? job.data : null

  return (
    <div className="grid gap-6">
      {header}
      {running && <Generating />}
      {failed && !running && (
        <div className="flex flex-col items-center gap-3 rounded-xl border p-6">
          <ErrorState
            title="We couldn't generate the roadmap"
            message={failed.errorMessage ?? undefined}
            onRetry={() =>
              start.mutate({
                timeframe: failed.timeframe,
                hoursPerWeek: failed.hoursPerWeek,
                refinement: failed.refinement ?? undefined,
              })
            }
          />
          {current.data && (
            <Button variant="ghost" size="sm" onClick={() => setDismissedFailure(failed.id)}>
              Dismiss
            </Button>
          )}
        </div>
      )}

      {current.data ? (
        <RoadmapBoard
          roadmap={current.data}
          options={options.data}
          onRegenerate={() => setRegenerateOpen(true)}
        />
      ) : (
        !running && (
          <Card className="gap-4 px-6">
            <div className="grid gap-1">
              <h2 className="text-lg font-semibold">Plan this project</h2>
              <p className="text-sm text-muted-foreground">
                Get a phased roadmap (planning, design, development, testing and deployment) with
                MVP and optional tasks, sized to the time you have.
              </p>
            </div>
            <GenerateForm
              options={options.data}
              defaults={defaults}
              withRefinement={false}
              pending={start.isPending}
              error={start.error}
              submitLabel="Generate roadmap"
              onSubmit={(body) => start.mutate(body)}
            />
          </Card>
        )
      )}

      <Dialog open={regenerateOpen} onOpenChange={setRegenerateOpen}>
        <DialogContent className="max-w-lg">
          <DialogTitle>Regenerate or refine the roadmap</DialogTitle>
          <DialogDescription>
            Your current roadmap is kept as version {current.data?.versionNo}. The new version
            replaces it once it is ready; tasks you finished stay finished when the new roadmap
            keeps them.
          </DialogDescription>
          <GenerateForm
            options={options.data}
            defaults={defaults}
            withRefinement
            pending={start.isPending}
            error={start.error}
            submitLabel="Generate new version"
            onSubmit={(body) => start.mutate(body)}
          />
        </DialogContent>
      </Dialog>
    </div>
  )
}

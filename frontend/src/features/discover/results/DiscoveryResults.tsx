import { InfoIcon, LoaderCircleIcon, WandSparklesIcon } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router'

import type { DiscoveryOptions, DiscoveryRequest } from '@/api/types'
import { ErrorState } from '@/components/common/ErrorState'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

import { actionFor, type DiscoveryAction, labelFor } from '../useDiscovery'
import { ProjectCard } from './ProjectCard'

const REFINEMENTS = [
  'Make the ideas more advanced.',
  'Use Java instead of Python.',
  'Focus on something I could personally use.',
  'Reduce the scope to a two-week project.',
]

function Progress() {
  return (
    <div
      role="status"
      aria-live="polite"
      className="flex items-center gap-3 rounded-xl border bg-card p-6 text-sm"
    >
      <LoaderCircleIcon className="size-5 animate-spin text-primary" aria-hidden="true" />
      <div>
        <p className="font-medium">Generating project ideas…</p>
        <p className="text-muted-foreground">This usually takes 20–60 seconds.</p>
      </div>
    </div>
  )
}

function InterpretationChips({
  request,
  options,
}: {
  request: DiscoveryRequest
  options: DiscoveryOptions | undefined
}) {
  const i = request.interpretation
  if (!i) return null
  const chips = [
    i.category,
    labelFor(options, 'difficulties', i.difficulty),
    labelFor(options, 'durations', i.duration),
    labelFor(options, 'projectTypes', i.projectType),
    i.domain,
    ...i.technologies,
  ].filter(Boolean)
  return (
    <div className="flex flex-wrap items-center gap-2 text-sm">
      <span className="text-muted-foreground">Interpreted as:</span>
      <ul className="flex flex-wrap gap-1.5">
        {chips.map((chip) => (
          <li key={chip} className="rounded-full border px-2.5 py-0.5">
            {chip}
          </li>
        ))}
      </ul>
    </div>
  )
}

function RefineForm({
  pending,
  onRefine,
}: {
  pending: boolean
  onRefine: (instruction: string) => void
}) {
  const id = useId()
  const [instruction, setInstruction] = useState('')
  const submit = (text: string) => {
    if (text.trim()) onRefine(text.trim())
  }
  return (
    <section aria-labelledby={id} className="grid gap-3 rounded-xl border p-4">
      <h3 id={id} className="font-semibold">
        Refine these results
      </h3>
      <form
        className="flex flex-col gap-2 sm:flex-row"
        onSubmit={(event) => {
          event.preventDefault()
          submit(instruction)
        }}
      >
        <label htmlFor={`${id}-input`} className="sr-only">
          How should the ideas change?
        </label>
        <Input
          id={`${id}-input`}
          value={instruction}
          maxLength={500}
          placeholder="How should the ideas change?"
          onChange={(event) => setInstruction(event.target.value)}
        />
        <Button type="submit" disabled={pending || !instruction.trim()}>
          <WandSparklesIcon /> Refine
        </Button>
      </form>
      <div className="flex flex-wrap gap-2">
        {REFINEMENTS.map((r) => (
          <button
            key={r}
            type="button"
            disabled={pending}
            onClick={() => submit(r)}
            className="rounded-full border px-3 py-1 text-sm hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:opacity-50"
          >
            {r}
          </button>
        ))}
      </div>
    </section>
  )
}

/** Status, interpretation, assumptions, ranked ideas and refinement for one request. */
export function DiscoveryResults({
  request,
  options,
  pending,
  onStart,
}: {
  request: DiscoveryRequest
  options: DiscoveryOptions | undefined
  pending: boolean
  onStart: (action: DiscoveryAction) => void
}) {
  if (request.status === 'PENDING' || request.status === 'RUNNING') return <Progress />

  if (request.status === 'FAILED') {
    return (
      <div className="flex justify-center rounded-xl border p-8">
        <ErrorState
          title="We couldn't generate ideas"
          message={request.errorMessage ?? undefined}
          onRetry={pending ? undefined : () => onStart(actionFor(request))}
        />
      </div>
    )
  }

  return (
    <section className="grid gap-6" aria-labelledby="results-heading">
      <div className="grid gap-3">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 id="results-heading" className="text-xl font-semibold">
            {request.ideas.length} project ideas
          </h2>
          {request.parentId && (
            <Link
              to={`/discover?request=${request.parentId}`}
              className="text-sm text-primary underline-offset-4 hover:underline"
            >
              ← Previous results
            </Link>
          )}
        </div>
        {request.mode === 'VARIANT' && request.parentIdeaId && (
          <p className="text-sm text-muted-foreground">
            Alternative versions of{' '}
            <Link
              to={`/ideas/${request.parentIdeaId}`}
              className="text-primary underline-offset-4 hover:underline"
            >
              the original idea
            </Link>
            {request.query ? `: “${request.query}”` : '.'}
          </p>
        )}
        {request.refinement && (
          <p className="text-sm text-muted-foreground">Refined: “{request.refinement}”</p>
        )}
        <InterpretationChips request={request} options={options} />
        {request.assumptions.length > 0 && (
          <div className="flex gap-3 rounded-lg border border-sky-200 bg-sky-50 p-3 text-sm text-sky-950 dark:border-sky-900 dark:bg-sky-950/40 dark:text-sky-100">
            <InfoIcon className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <div>
              <p className="font-medium">Assumptions we made</p>
              <ul className="mt-1 list-disc pl-4">
                {request.assumptions.map((a) => (
                  <li key={a}>{a}</li>
                ))}
              </ul>
            </div>
          </div>
        )}
      </div>
      <div className="grid gap-4 md:grid-cols-2">
        {request.ideas.map((idea) => (
          <ProjectCard key={idea.id} idea={idea} options={options} />
        ))}
      </div>
      <RefineForm
        pending={pending}
        onRefine={(instruction) =>
          onStart({ kind: 'refine', parentId: request.id, body: { instruction } })
        }
      />
    </section>
  )
}

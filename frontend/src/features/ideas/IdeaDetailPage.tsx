import { useQuery } from '@tanstack/react-query'
import {
  ArrowLeftIcon,
  BotIcon,
  ClockIcon,
  CopyPlusIcon,
  GitForkIcon,
  MapIcon,
  Trash2Icon,
} from 'lucide-react'
import type * as React from 'react'
import { useId, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'

import { ApiError } from '@/api/client'
import { ideaApi, queryKeys } from '@/api/endpoints'
import type { DiscoveryOptions, IdeaDetail } from '@/api/types'
import { DifficultyBadge, Tag } from '@/components/common/DifficultyBadge'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { ErrorState } from '@/components/common/ErrorState'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { labelFor, useDiscoveryOptions } from '@/features/discover/useDiscovery'
import {
  FavoriteButton,
  NotesEditor,
  SaveButton,
  StatusSelect,
} from '@/features/library/LibraryControls'
import { useSavedProject } from '@/features/library/useLibrary'
import { IdeaExplorePanel } from '@/features/explore/IdeaExplorePanel'
import { useCurrentRoadmap } from '@/features/roadmap/useRoadmap'

import { useDeleteIdea, useGenerateVariants } from './useIdeaActions'

const ROLE_LABELS: Record<string, string> = {
  LANGUAGE: 'Language',
  BACKEND: 'Backend',
  FRONTEND: 'Frontend',
  DATABASE: 'Database',
  INFRASTRUCTURE: 'Infrastructure',
  AI: 'AI',
  TESTING: 'Testing',
  OTHER: 'Other',
}

interface Section {
  id: string
  title: string
  content: React.ReactNode
}

/** AI text is shown as plain text (never HTML); paragraphs keep their line breaks. */
function Prose({ children }: { children: string }) {
  return <p className="text-sm leading-relaxed whitespace-pre-line">{children}</p>
}

function Bullets({ items }: { items: string[] }) {
  if (items.length === 0) return <p className="text-sm text-muted-foreground">None listed.</p>
  return (
    <ul className="grid list-disc gap-1 pl-5 text-sm">
      {items.map((item) => (
        <li key={item}>{item}</li>
      ))}
    </ul>
  )
}

function sectionsFor(idea: IdeaDetail): Section[] {
  const { details } = idea
  const mvp = idea.features.filter((f) => f.mvp)
  const optional = idea.features.filter((f) => !f.mvp)
  const featureList = (features: IdeaDetail['features']) => (
    <ul className="grid gap-2">
      {features.map((f) => (
        <li key={f.title} className="text-sm">
          <span className="font-medium">{f.title}.</span>{' '}
          <span className="text-muted-foreground">{f.description}</span>
        </li>
      ))}
    </ul>
  )
  return [
    { id: 'problem', title: 'Problem', content: <Prose>{details.problemStatement}</Prose> },
    {
      id: 'audience',
      title: 'Audience & use case',
      content: (
        <div className="grid gap-3">
          <Prose>{details.targetAudience}</Prose>
          <Prose>{details.realWorldUseCase}</Prose>
        </div>
      ),
    },
    {
      id: 'features',
      title: 'Features',
      content: (
        <div className="grid gap-4">
          <div className="grid gap-2">
            <h3 className="text-sm font-semibold">MVP</h3>
            {featureList(mvp)}
          </div>
          {optional.length > 0 && (
            <div className="grid gap-2">
              <h3 className="text-sm font-semibold">Later enhancements</h3>
              {featureList(optional)}
            </div>
          )}
        </div>
      ),
    },
    {
      id: 'stack',
      title: 'Recommended stack',
      content: (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="text-muted-foreground">
              <tr>
                <th scope="col" className="py-2 pr-4 font-medium">
                  Technology
                </th>
                <th scope="col" className="py-2 pr-4 font-medium">
                  Role
                </th>
                <th scope="col" className="py-2 font-medium">
                  Why
                </th>
              </tr>
            </thead>
            <tbody className="divide-y">
              {idea.technologies.map((t) => (
                <tr key={`${t.technology.id}-${t.role}`}>
                  <td className="py-2 pr-4 font-medium">{t.technology.name}</td>
                  <td className="py-2 pr-4">{ROLE_LABELS[t.role] ?? t.role}</td>
                  <td className="py-2 text-muted-foreground">{t.reason}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ),
    },
    {
      id: 'alternatives',
      title: 'Alternatives',
      content:
        details.alternatives.length === 0 ? (
          <p className="text-sm text-muted-foreground">None suggested.</p>
        ) : (
          <ul className="grid gap-2 text-sm">
            {details.alternatives.map((a) => (
              <li key={`${a.name}-${a.replaces}`}>
                <span className="font-medium">{a.name}</span> instead of {a.replaces}:{' '}
                <span className="text-muted-foreground">{a.tradeoff}</span>
              </li>
            ))}
          </ul>
        ),
    },
    {
      id: 'architecture',
      title: 'Architecture',
      content: <Prose>{details.architectureOverview}</Prose>,
    },
    {
      id: 'database',
      title: 'Database',
      content: <Prose>{details.databaseRecommendations}</Prose>,
    },
    {
      id: 'integrations',
      title: 'APIs & integrations',
      content: <Bullets items={details.integrations.map((i) => `${i.name}: ${i.purpose}`)} />,
    },
    {
      id: 'difficulty',
      title: 'Why this difficulty',
      content: <Bullets items={details.difficultyRationale} />,
    },
    {
      id: 'learning',
      title: 'What you will learn',
      content: <Bullets items={details.learningOutcomes} />,
    },
    {
      id: 'challenges',
      title: 'Technical challenges',
      content: <Bullets items={details.challenges} />,
    },
    {
      id: 'future',
      title: 'Future improvements',
      content: <Bullets items={details.futureImprovements} />,
    },
  ]
}

function IdeaHeader({
  idea,
  options,
}: {
  idea: IdeaDetail
  options: DiscoveryOptions | undefined
}) {
  const s = idea.summary
  return (
    <header className="grid gap-4">
      <div className="flex flex-wrap gap-4 text-sm">
        {idea.discoveryRequestId && (
          <Link
            to={`/discover?request=${idea.discoveryRequestId}`}
            className="inline-flex w-fit items-center gap-1 text-muted-foreground hover:text-foreground"
          >
            <ArrowLeftIcon className="size-4" aria-hidden="true" /> Back to results
          </Link>
        )}
        {idea.parentIdeaId && (
          <Link
            to={`/ideas/${idea.parentIdeaId}`}
            className="inline-flex w-fit items-center gap-1 text-muted-foreground hover:text-foreground"
          >
            <GitForkIcon className="size-4" aria-hidden="true" /> Alternative of another idea
          </Link>
        )}
      </div>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="grid max-w-3xl gap-2">
          <h1 className="text-3xl font-semibold tracking-tight">{s.title}</h1>
          <p className="text-muted-foreground">{s.summary}</p>
        </div>
        <IdeaActions idea={idea} />
      </div>
      <div className="flex flex-wrap items-center gap-2 text-sm">
        <DifficultyBadge difficulty={s.difficulty} />
        <span className="inline-flex items-center gap-1 text-muted-foreground">
          <ClockIcon className="size-4" aria-hidden="true" />
          {labelFor(options, 'durations', s.duration)} · ~{s.estimatedHours} hours
        </span>
        <Tag>{labelFor(options, 'projectTypes', s.projectType)}</Tag>
        <Tag>{labelFor(options, 'complexities', s.complexity)}</Tag>
        <Tag>{s.category}</Tag>
      </div>
      <div className="rounded-lg bg-accent/50 p-4 text-sm">
        <p className="mb-1 font-medium">Why it matches</p>
        <p className="text-muted-foreground">{s.matchExplanation}</p>
      </div>
    </header>
  )
}

function VariantsDialog({
  ideaId,
  open,
  onOpenChange,
}: {
  ideaId: string
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const id = useId()
  const navigate = useNavigate()
  const [instruction, setInstruction] = useState('')
  const start = useGenerateVariants((request) =>
    navigate(`/discover?mode=search&request=${request.id}`),
  )
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogTitle>Generate alternative versions</DialogTitle>
        <DialogDescription>
          Get three other takes on this idea: a different shape, scope or stack. The original is
          kept.
        </DialogDescription>
        <form
          className="grid gap-3"
          onSubmit={(event) => {
            event.preventDefault()
            start.mutate({ ideaId, body: { instruction: instruction.trim() || undefined } })
          }}
        >
          {start.isError && <FormAlert>{start.error.message}</FormAlert>}
          <div className="grid gap-1.5">
            <Label htmlFor={id}>Direction (optional)</Label>
            <Textarea
              id={id}
              rows={3}
              maxLength={500}
              placeholder="e.g. Make it a CLI, or use Go instead of Java"
              value={instruction}
              onChange={(event) => setInstruction(event.target.value)}
            />
          </div>
          <div className="flex justify-end">
            <Button type="submit" disabled={start.isPending}>
              <CopyPlusIcon /> Generate
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  )
}

function IdeaActions({ idea }: { idea: IdeaDetail }) {
  const navigate = useNavigate()
  const [variantsOpen, setVariantsOpen] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const deleteIdea = useDeleteIdea(() => navigate('/dashboard', { replace: true }))
  const s = idea.summary
  const roadmap = useCurrentRoadmap(s.id)
  const hasRoadmap = Boolean(roadmap.data)
  return (
    <div className="flex flex-wrap items-center gap-2">
      <Button asChild>
        <Link to={`/ideas/${s.id}/roadmap`}>
          <MapIcon /> {hasRoadmap ? 'Open roadmap' : 'Create roadmap'}
        </Link>
      </Button>
      <SaveButton idea={s} saveLabel="Save project" />
      <FavoriteButton idea={s} />
      {s.saved && <StatusSelect ideaId={s.id} status={s.saved.status} />}
      <Button asChild variant="outline">
        <Link to={`/ideas/${s.id}/mentor`}>
          <BotIcon /> Mentor
        </Link>
      </Button>
      <Button variant="outline" onClick={() => setVariantsOpen(true)}>
        <CopyPlusIcon /> Generate alternative versions
      </Button>
      <Button
        variant="ghost"
        size="icon"
        aria-label="Delete idea"
        title="Delete idea"
        onClick={() => setConfirmDelete(true)}
      >
        <Trash2Icon />
      </Button>
      <VariantsDialog ideaId={s.id} open={variantsOpen} onOpenChange={setVariantsOpen} />
      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Delete this idea?"
        description={`“${s.title}” will be permanently deleted${s.saved ? ', including your notes' : ''}.`}
        confirmLabel="Delete idea"
        pending={deleteIdea.isPending}
        onConfirm={() => deleteIdea.mutate(s.id)}
      />
    </div>
  )
}

/** Notes of a saved idea; they come from the library entry (idea summaries carry no notes). */
function NotesSection({ ideaId }: { ideaId: string }) {
  const project = useSavedProject(ideaId)
  return (
    <Card aria-labelledby="notes-title" className="gap-3 px-6">
      <h2 id="notes-title" className="text-lg font-semibold">
        Your notes
      </h2>
      {project.isPending ? (
        <div className="h-32 animate-pulse rounded-md bg-muted" aria-busy="true" />
      ) : (
        <NotesEditor key={project.data?.notes ?? ''} ideaId={ideaId} notes={project.data?.notes} />
      )}
    </Card>
  )
}

export function IdeaDetailPage() {
  const { ideaId = '' } = useParams()
  const options = useDiscoveryOptions()
  const idea = useQuery({
    queryKey: queryKeys.idea(ideaId),
    queryFn: ({ signal }) => ideaApi.get(ideaId, signal),
  })

  if (idea.isError) {
    const notFound = idea.error instanceof ApiError && idea.error.status === 404
    return (
      <div className="flex min-h-[50svh] items-center justify-center">
        <ErrorState
          title={notFound ? 'Idea not found' : "Couldn't load this idea"}
          message={
            notFound
              ? 'It may have been deleted, or it belongs to another account.'
              : idea.error.message
          }
          onRetry={notFound ? undefined : () => void idea.refetch()}
        />
      </div>
    )
  }
  if (idea.isPending) {
    return (
      <div className="grid gap-6" aria-busy="true">
        <Card className="h-40 animate-pulse" />
        <Card className="h-96 animate-pulse" />
      </div>
    )
  }

  const sections = sectionsFor(idea.data)
  return (
    <article className="grid gap-8">
      <IdeaHeader idea={idea.data} options={options.data} />
      <div className="grid gap-8 lg:grid-cols-[13rem_1fr]">
        <nav aria-label="On this page" className="hidden lg:block">
          <ul className="sticky top-20 grid gap-1 text-sm">
            {sections.map((s) => (
              <li key={s.id}>
                <a
                  href={`#${s.id}`}
                  className="block rounded px-2 py-1 text-muted-foreground hover:bg-accent hover:text-foreground"
                >
                  {s.title}
                </a>
              </li>
            ))}
          </ul>
        </nav>
        <div className="grid gap-4">
          {idea.data.summary.saved && <NotesSection ideaId={idea.data.summary.id} />}
          <IdeaExplorePanel idea={idea.data} />
          {sections.map((s) => (
            <Card
              key={s.id}
              id={s.id}
              aria-labelledby={`${s.id}-title`}
              className="scroll-mt-20 gap-3 px-6"
            >
              <h2 id={`${s.id}-title`} className="text-lg font-semibold">
                {s.title}
              </h2>
              {s.content}
            </Card>
          ))}
        </div>
      </div>
    </article>
  )
}

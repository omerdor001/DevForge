import { useMutation, useQueryClient } from '@tanstack/react-query'
import { LoaderCircleIcon, Trash2Icon } from 'lucide-react'
import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { toast } from 'sonner'

import { ApiError } from '@/api/client'
import { exploreApi, queryKeys } from '@/api/endpoints'
import type { Exploration } from '@/api/types'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { ErrorState } from '@/components/common/ErrorState'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { useDiscoveryOptions } from '@/features/discover/useDiscovery'

import { ArchitectureView } from './ArchitectureView'
import { ComparisonView } from './ComparisonView'
import { StackView } from './StackView'
import {
  type ExploreAction,
  exploreErrorMessage,
  isExplorationActive,
  useExploration,
  useExploreOptions,
  useStartExploration,
} from './useExplore'

const TITLES: Record<Exploration['kind'], string> = {
  COMPARISON: 'Idea comparison',
  ARCHITECTURE_CHALLENGE: 'Architecture challenge',
  STACK_EXPERIMENT: 'Tech stack experiment',
}

const PROGRESS: Record<Exploration['kind'], string> = {
  COMPARISON: 'Comparing your ideas…',
  ARCHITECTURE_CHALLENGE: 'Designing three architecture levels…',
  STACK_EXPERIMENT: 'Comparing technology stacks…',
}

/** How to run the same exploration again (for "Try again"), if its ideas still exist. */
function retryAction(e: Exploration): ExploreAction | null {
  const ids = e.ideas.map((i) => i.id)
  switch (e.kind) {
    case 'COMPARISON':
      return ids.length >= 2 ? { kind: 'compare', ideaIds: ids } : null
    case 'ARCHITECTURE_CHALLENGE':
      return ids[0] ? { kind: 'architecture', ideaId: ids[0] } : null
    case 'STACK_EXPERIMENT':
      return ids[0] ? { kind: 'stacks', ideaId: ids[0], stacks: e.requestedStacks } : null
  }
}

/** `/explorations/:explorationId`: one comparison, architecture challenge or stack experiment. */
export function ExplorationPage() {
  const { explorationId = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const exploration = useExploration(explorationId)
  const options = useExploreOptions()
  const discoveryOptions = useDiscoveryOptions()
  const [confirmDelete, setConfirmDelete] = useState(false)
  const retry = useStartExploration((started) => navigate(`/explorations/${started.id}`))
  const remove = useMutation({
    mutationFn: () => exploreApi.delete(explorationId),
    onSuccess: () => {
      queryClient.removeQueries({ queryKey: queryKeys.exploration(explorationId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.explorations })
      toast.success('Deleted')
      navigate(exploration.data?.ideas[0] ? `/ideas/${exploration.data.ideas[0].id}` : '/dashboard')
    },
    onError: (error) => toast.error(exploreErrorMessage(error)),
  })

  if (exploration.isError) {
    const notFound = exploration.error instanceof ApiError && exploration.error.status === 404
    return (
      <div className="flex min-h-[50svh] items-center justify-center">
        <ErrorState
          title={notFound ? 'Not found' : "Couldn't load this analysis"}
          message={
            notFound
              ? 'It may have been deleted, or it belongs to another account.'
              : exploration.error.message
          }
          onRetry={notFound ? undefined : () => void exploration.refetch()}
        />
      </div>
    )
  }
  if (exploration.isPending) {
    return <Card className="h-64 animate-pulse" aria-busy="true" />
  }

  const e = exploration.data
  const action = retryAction(e)
  return (
    <div className="grid gap-6">
      <header className="flex flex-wrap items-start justify-between gap-4">
        <div className="grid gap-2">
          <h1 className="text-2xl font-semibold tracking-tight">{TITLES[e.kind]}</h1>
          {e.ideas.length > 0 && (
            <p className="text-sm text-muted-foreground">
              {e.kind === 'COMPARISON' ? 'Ideas: ' : 'For: '}
              {e.ideas.map((idea, i) => (
                <span key={idea.id}>
                  {i > 0 && ', '}
                  <Link to={`/ideas/${idea.id}`} className="text-primary hover:underline">
                    {idea.title}
                  </Link>
                </span>
              ))}
            </p>
          )}
        </div>
        {!isExplorationActive(e) && (
          <Button variant="ghost" onClick={() => setConfirmDelete(true)}>
            <Trash2Icon /> Delete
          </Button>
        )}
      </header>

      {isExplorationActive(e) && (
        <div
          role="status"
          aria-live="polite"
          className="flex items-center gap-3 rounded-xl border bg-card p-6 text-sm"
        >
          <LoaderCircleIcon className="size-5 animate-spin text-primary" aria-hidden="true" />
          <div>
            <p className="font-medium">{PROGRESS[e.kind]}</p>
            <p className="text-muted-foreground">This usually takes 20–60 seconds.</p>
          </div>
        </div>
      )}
      {e.status === 'FAILED' && (
        <div className="flex justify-center rounded-xl border p-8">
          <ErrorState
            title="We couldn't complete this analysis"
            message={e.errorMessage ?? undefined}
            onRetry={action && !retry.isPending ? () => retry.mutate(action) : undefined}
          />
        </div>
      )}

      {e.comparison && (
        <ComparisonView
          comparison={e.comparison}
          criteria={options.data?.compareCriteria ?? []}
          discoveryOptions={discoveryOptions.data}
          existingIdeaIds={new Set(e.ideas.map((i) => i.id))}
        />
      )}
      {e.architecture && <ArchitectureView architecture={e.architecture} options={options.data} />}
      {e.stackExperiment && (
        <StackView
          explorationId={e.id}
          experiment={e.stackExperiment}
          criteria={options.data?.stackCriteria ?? []}
          canAdopt={e.ideas.length > 0}
        />
      )}

      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Delete this analysis?"
        description="The ideas themselves are not affected."
        confirmLabel="Delete"
        pending={remove.isPending}
        onConfirm={() => remove.mutate()}
      />
    </div>
  )
}

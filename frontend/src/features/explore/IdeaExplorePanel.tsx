import { BlocksIcon, ChevronRightIcon, Layers3Icon } from 'lucide-react'
import { useId, useState } from 'react'
import { Link, useNavigate } from 'react-router'

import type { ExplorationSummary, IdeaDetail } from '@/api/types'
import { FormAlert } from '@/components/common/FormAlert'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

import { CompareToggle } from './CompareTray'
import { parseStacks } from './stacks'
import { exploreErrorMessage, useIdeaExplorations, useStartExploration } from './useExplore'

const KIND_LABELS: Record<ExplorationSummary['kind'], string> = {
  COMPARISON: 'Comparison',
  ARCHITECTURE_CHALLENGE: 'Architecture challenge',
  STACK_EXPERIMENT: 'Stack experiment',
}

const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

function StackDialog({
  idea,
  open,
  onOpenChange,
}: {
  idea: IdeaDetail
  open: boolean
  onOpenChange: (open: boolean) => void
}) {
  const id = useId()
  const navigate = useNavigate()
  const [fields, setFields] = useState(['', '', ''])
  const start = useStartExploration((e) => navigate(`/explorations/${e.id}`))
  const stacks = parseStacks(fields)
  const invalid = stacks.length === 1
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogTitle>Try other stacks</DialogTitle>
        <DialogDescription>
          Compare how this project would be built with two or three stacks. Leave the fields empty
          to get suggestions based on the project and your goals.
        </DialogDescription>
        <form
          className="grid gap-3"
          onSubmit={(event) => {
            event.preventDefault()
            if (invalid) return
            start.mutate({ kind: 'stacks', ideaId: idea.summary.id, stacks })
          }}
        >
          {start.isError && <FormAlert>{exploreErrorMessage(start.error)}</FormAlert>}
          {fields.map((value, i) => (
            <div key={i} className="grid gap-1.5">
              <Label htmlFor={`${id}-${i}`}>Stack {i + 1}</Label>
              <Input
                id={`${id}-${i}`}
                value={value}
                placeholder={
                  ['Java, Spring Boot, PostgreSQL', 'Python, FastAPI, PostgreSQL', 'Optional'][i]
                }
                onChange={(event) =>
                  setFields((current) => current.map((f, j) => (j === i ? event.target.value : f)))
                }
              />
            </div>
          ))}
          {invalid && (
            <p className="text-sm text-destructive">Add a second stack, or clear the field.</p>
          )}
          <div className="flex justify-end">
            <Button type="submit" disabled={start.isPending || invalid}>
              <Layers3Icon /> {stacks.length === 0 ? 'Suggest and compare' : 'Compare stacks'}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  )
}

/** "Explore" card on the idea page: the three tools and this idea's exploration history. */
export function IdeaExplorePanel({ idea }: { idea: IdeaDetail }) {
  const navigate = useNavigate()
  const history = useIdeaExplorations(idea.summary.id)
  const [stackOpen, setStackOpen] = useState(false)
  const architecture = useStartExploration((e) => navigate(`/explorations/${e.id}`))

  return (
    <Card aria-labelledby="explore-title" className="gap-4 px-6">
      <div className="grid gap-1">
        <h2 id="explore-title" className="text-lg font-semibold">
          Explore and learn
        </h2>
        <p className="text-sm text-muted-foreground">
          Compare it with other ideas, see it designed at three architecture levels, or try other
          technology stacks.
        </p>
      </div>
      {architecture.isError && <FormAlert>{exploreErrorMessage(architecture.error)}</FormAlert>}
      <div className="flex flex-wrap gap-2">
        <CompareToggle idea={{ id: idea.summary.id, title: idea.summary.title }} />
        <Button
          variant="outline"
          disabled={architecture.isPending}
          onClick={() => architecture.mutate({ kind: 'architecture', ideaId: idea.summary.id })}
        >
          <BlocksIcon /> Architecture challenge
        </Button>
        <Button variant="outline" onClick={() => setStackOpen(true)}>
          <Layers3Icon /> Try other stacks
        </Button>
      </div>
      {history.data && history.data.length > 0 && (
        <div className="grid gap-2">
          <h3 className="text-sm font-semibold">Previous explorations</h3>
          <ul className="grid gap-1.5" aria-label="Previous explorations">
            {history.data.map((e) => (
              <li key={e.id}>
                <Link
                  to={`/explorations/${e.id}`}
                  className="flex items-center justify-between gap-2 rounded-md border px-3 py-2 text-sm hover:bg-accent"
                >
                  <span>
                    <span className="font-medium">{KIND_LABELS[e.kind]}</span>{' '}
                    {e.kind === 'COMPARISON' && (
                      <>
                        <span className="text-muted-foreground">
                          with{' '}
                          {e.ideas
                            .filter((i) => i.id !== idea.summary.id)
                            .map((i) => i.title)
                            .join(', ') || 'deleted ideas'}
                        </span>{' '}
                      </>
                    )}
                    <span className="text-muted-foreground">
                      · {dateFormat.format(new Date(e.createdAt))}
                      {e.status === 'FAILED' && ' · failed'}
                      {(e.status === 'PENDING' || e.status === 'RUNNING') && ' · running'}
                    </span>
                  </span>
                  <ChevronRightIcon className="size-4 shrink-0" aria-hidden="true" />
                </Link>
              </li>
            ))}
          </ul>
        </div>
      )}
      <StackDialog idea={idea} open={stackOpen} onOpenChange={setStackOpen} />
    </Card>
  )
}

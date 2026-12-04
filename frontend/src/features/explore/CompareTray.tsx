import { CheckIcon, ColumnsIcon, XIcon } from 'lucide-react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'

import { Button } from '@/components/ui/button'

import { compareTray, MAX_COMPARE, useCompareTray } from './compareStore'
import { exploreErrorMessage, useStartExploration } from './useExplore'

/** "Compare" toggle for an idea; at most three ideas can be in the tray. */
export function CompareToggle({
  idea,
  size = 'default',
}: {
  idea: { id: string; title: string }
  size?: 'default' | 'sm'
}) {
  const items = useCompareTray()
  const selected = items.some((i) => i.id === idea.id)
  return (
    <Button
      variant="ghost"
      size={size}
      aria-pressed={selected}
      aria-label={
        selected ? `Remove ${idea.title} from comparison` : `Add ${idea.title} to comparison`
      }
      title={selected ? 'Remove from comparison' : 'Add to comparison'}
      onClick={() => {
        if (selected) {
          compareTray.remove(idea.id)
        } else if (!compareTray.add({ id: idea.id, title: idea.title })) {
          toast.info(`You can compare up to ${MAX_COMPARE} ideas. Remove one from the tray first.`)
        }
      }}
    >
      {selected ? <CheckIcon /> : <ColumnsIcon />}
      Compare
    </Button>
  )
}

/** Floating tray listing the ideas picked for comparison, with the action to compare them. */
export function CompareTray() {
  const navigate = useNavigate()
  const items = useCompareTray()
  const start = useStartExploration((exploration) => {
    compareTray.clear()
    navigate(`/explorations/${exploration.id}`)
  })
  if (items.length === 0) return null
  return (
    <aside
      aria-label="Comparison tray"
      className="fixed inset-x-0 bottom-0 z-40 border-t bg-background/95 px-4 py-3 shadow-lg backdrop-blur"
    >
      <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-3">
        <span className="text-sm font-medium">
          Compare ({items.length}/{MAX_COMPARE})
        </span>
        <ul className="flex flex-1 flex-wrap gap-2">
          {items.map((item) => (
            <li
              key={item.id}
              className="flex items-center gap-1 rounded-full border bg-card py-0.5 pr-1 pl-3 text-sm"
            >
              <span className="max-w-48 truncate">{item.title}</span>
              <Button
                variant="ghost"
                size="icon"
                className="size-6"
                aria-label={`Remove ${item.title} from comparison`}
                onClick={() => compareTray.remove(item.id)}
              >
                <XIcon />
              </Button>
            </li>
          ))}
        </ul>
        <Button variant="ghost" size="sm" onClick={() => compareTray.clear()}>
          Clear
        </Button>
        <Button
          size="sm"
          disabled={items.length < 2 || start.isPending}
          title={items.length < 2 ? 'Pick at least two ideas' : undefined}
          onClick={() =>
            start.mutate(
              { kind: 'compare', ideaIds: items.map((i) => i.id) },
              { onError: (error) => toast.error(exploreErrorMessage(error)) },
            )
          }
        >
          <ColumnsIcon /> Compare {items.length < 2 ? '(pick 2–3)' : 'now'}
        </Button>
      </div>
    </aside>
  )
}

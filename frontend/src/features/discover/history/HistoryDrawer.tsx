import { useMutation, useQueryClient } from '@tanstack/react-query'
import { HistoryIcon, Trash2Icon } from 'lucide-react'
import { useId, useState } from 'react'
import { toast } from 'sonner'

import { discoveryApi, queryKeys } from '@/api/endpoints'
import type { DiscoveryHistoryItem, DiscoveryRequestMode } from '@/api/types'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { ErrorState } from '@/components/common/ErrorState'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Sheet, SheetContent, SheetTrigger } from '@/components/ui/sheet'
import { selectClass } from '@/features/library/LibraryControls'
import { libraryErrorMessage } from '@/features/library/useLibrary'

import { historyTitle, useDiscoveryHistory } from './useHistory'

const PAGE_SIZE = 15
/** The server caps page sizes at 50. */
const MAX_SIZE = 45

const MODES: { value: '' | DiscoveryRequestMode; label: string }[] = [
  { value: '', label: 'Everything' },
  { value: 'SEARCH', label: 'Searches' },
  { value: 'GENERATE', label: 'Guided generations' },
  { value: 'SURPRISE', label: 'Surprise me' },
  { value: 'VARIANT', label: 'Alternative versions' },
]

const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

function HistoryEntry({
  item,
  onOpen,
  onDelete,
}: {
  item: DiscoveryHistoryItem
  onOpen: () => void
  onDelete: () => void
}) {
  const running = item.status === 'PENDING' || item.status === 'RUNNING'
  return (
    <li className="group flex items-start gap-2 rounded-lg border p-3">
      <button
        type="button"
        onClick={onOpen}
        className="grid min-w-0 flex-1 gap-1 rounded text-left focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
      >
        <span className="line-clamp-2 text-sm font-medium">{historyTitle(item)}</span>
        {item.refinement && (
          <span className="line-clamp-1 text-xs text-muted-foreground">
            Refined: “{item.refinement}”
          </span>
        )}
        <span className="text-xs text-muted-foreground">
          {dateFormat.format(new Date(item.createdAt))} ·{' '}
          {running
            ? 'Running…'
            : item.status === 'FAILED'
              ? 'Failed'
              : `${item.ideaCount} ${item.ideaCount === 1 ? 'idea' : 'ideas'}`}
        </span>
        {item.ideaTitles.length > 0 && (
          <span className="line-clamp-1 text-xs text-muted-foreground">
            {item.ideaTitles.join(' · ')}
          </span>
        )}
      </button>
      <Button
        variant="ghost"
        size="icon"
        disabled={running}
        aria-label={`Delete “${historyTitle(item)}” from history`}
        onClick={onDelete}
      >
        <Trash2Icon />
      </Button>
    </li>
  )
}

/** Past searches and generations; selecting one reopens its results for further refining. */
export function HistoryDrawer({ onOpen }: { onOpen: (item: DiscoveryHistoryItem) => void }) {
  const id = useId()
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [mode, setMode] = useState<'' | DiscoveryRequestMode>('')
  const [size, setSize] = useState(PAGE_SIZE)
  const [pendingDelete, setPendingDelete] = useState<DiscoveryHistoryItem | null>(null)
  const history = useDiscoveryHistory({ mode: mode || undefined, size }, open)

  const remove = useMutation({
    mutationFn: (item: DiscoveryHistoryItem) => discoveryApi.delete(item.id),
    onSuccess: (_result, item) => {
      setPendingDelete(null)
      queryClient.removeQueries({ queryKey: queryKeys.discoveryRequest(item.id) })
      void queryClient.invalidateQueries({ queryKey: ['discovery'] })
      void queryClient.invalidateQueries({ queryKey: queryKeys.ideas })
      void queryClient.invalidateQueries({ queryKey: queryKeys.library })
      toast.success('Removed from history')
    },
    onError: (error) => toast.error(libraryErrorMessage(error)),
  })

  return (
    <>
      <Sheet open={open} onOpenChange={setOpen}>
        <SheetTrigger asChild>
          <Button variant="outline">
            <HistoryIcon /> History
          </Button>
        </SheetTrigger>
        <SheetContent
          title="Discovery history"
          className="right-0 left-auto w-full max-w-md overflow-y-auto border-r-0 border-l"
        >
          <h2 className="pr-8 text-lg font-semibold">Discovery history</h2>
          <div className="grid gap-1.5">
            <Label htmlFor={id}>Show</Label>
            <select
              id={id}
              className={selectClass}
              value={mode}
              onChange={(event) => setMode(event.target.value as '' | DiscoveryRequestMode)}
            >
              {MODES.map((m) => (
                <option key={m.value} value={m.value}>
                  {m.label}
                </option>
              ))}
            </select>
          </div>
          {history.isError ? (
            <ErrorState message={history.error.message} onRetry={() => void history.refetch()} />
          ) : history.isPending ? (
            <p className="text-sm text-muted-foreground" aria-busy="true">
              Loading…
            </p>
          ) : history.data.items.length === 0 ? (
            <p className="text-sm text-muted-foreground">
              Nothing here yet. Your searches and generations will be listed here.
            </p>
          ) : (
            <>
              <ul className="grid gap-2" aria-label="Past discoveries">
                {history.data.items.map((item) => (
                  <HistoryEntry
                    key={item.id}
                    item={item}
                    onOpen={() => {
                      setOpen(false)
                      onOpen(item)
                    }}
                    onDelete={() => setPendingDelete(item)}
                  />
                ))}
              </ul>
              {history.data.totalItems > history.data.items.length && size < MAX_SIZE && (
                <Button variant="outline" onClick={() => setSize((s) => s + PAGE_SIZE)}>
                  Show more
                </Button>
              )}
            </>
          )}
        </SheetContent>
      </Sheet>
      <ConfirmDialog
        open={pendingDelete !== null}
        onOpenChange={(next) => !next && setPendingDelete(null)}
        title="Delete from history?"
        description="The ideas it produced are deleted too, except the ones you saved."
        confirmLabel="Delete"
        pending={remove.isPending}
        onConfirm={() => pendingDelete && remove.mutate(pendingDelete)}
      />
    </>
  )
}

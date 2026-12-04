import { BookmarkCheckIcon, BookmarkIcon, StarIcon } from 'lucide-react'
import { useId, useState } from 'react'

import type { IdeaSummary, ProjectStatus } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { cn } from '@/lib/utils'

import { useLibraryActions, useLibraryOptions } from './useLibrary'

export const NOTES_MAX = 10_000

export const selectClass =
  'h-9 rounded-md border border-input bg-background px-3 text-sm shadow-xs outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 dark:bg-input/30'

/** Save / Saved toggle. Saving is idempotent on the server; the UI updates optimistically. */
export function SaveButton({
  idea,
  size = 'default',
  saveLabel = 'Save',
}: {
  idea: IdeaSummary
  size?: 'default' | 'sm'
  saveLabel?: string
}) {
  const { run } = useLibraryActions(idea.id)
  const saved = idea.saved !== null && idea.saved !== undefined
  return (
    <Button
      variant={saved ? 'secondary' : 'outline'}
      size={size}
      aria-pressed={saved}
      aria-label={saved ? `Remove ${idea.title} from saved ideas` : `Save ${idea.title}`}
      onClick={() => run({ kind: saved ? 'unsave' : 'save' })}
    >
      {saved ? <BookmarkCheckIcon /> : <BookmarkIcon />}
      {saved ? 'Saved' : saveLabel}
    </Button>
  )
}

/** Favorite star. Favoriting an unsaved idea saves it first. */
export function FavoriteButton({
  idea,
  size = 'icon',
}: {
  idea: IdeaSummary
  size?: 'icon' | 'sm'
}) {
  const { run } = useLibraryActions(idea.id)
  const favorite = idea.saved?.favorite ?? false
  return (
    <Button
      variant="ghost"
      size={size}
      aria-pressed={favorite}
      aria-label={favorite ? `Unfavorite ${idea.title}` : `Favorite ${idea.title}`}
      title={favorite ? 'Remove from favorites' : 'Add to favorites'}
      onClick={() => run({ kind: 'update', changes: { favorite: !favorite } })}
    >
      <StarIcon className={cn(favorite && 'fill-amber-400 text-amber-500')} />
    </Button>
  )
}

export function StatusSelect({
  ideaId,
  status,
  label = 'Status',
}: {
  ideaId: string
  status: ProjectStatus
  label?: string
}) {
  const id = useId()
  const options = useLibraryOptions()
  const { run } = useLibraryActions(ideaId)
  return (
    <div className="flex items-center gap-2">
      <Label htmlFor={id} className="text-sm text-muted-foreground">
        {label}
      </Label>
      <select
        id={id}
        className={selectClass}
        value={status}
        onChange={(event) =>
          run({ kind: 'update', changes: { status: event.target.value as ProjectStatus } })
        }
      >
        {(options.data?.statuses ?? [{ value: status, label: status, description: null }]).map(
          (o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ),
        )}
      </select>
    </div>
  )
}

/** Plain-text notes; saved explicitly so typing does not create a version per keystroke. */
export function NotesEditor({
  ideaId,
  notes,
  onDone,
}: {
  ideaId: string
  notes: string | null | undefined
  onDone?: () => void
}) {
  const id = useId()
  const [draft, setDraft] = useState(notes ?? '')
  const { runAsync, isPending } = useLibraryActions(ideaId)
  const dirty = draft !== (notes ?? '')
  return (
    <form
      className="grid gap-2"
      onSubmit={(event) => {
        event.preventDefault()
        void runAsync({ kind: 'update', changes: { notes: draft } })
          .then(() => onDone?.())
          .catch(() => undefined)
      }}
    >
      <Label htmlFor={id}>Notes</Label>
      <Textarea
        id={id}
        value={draft}
        maxLength={NOTES_MAX}
        rows={6}
        placeholder="Ideas, decisions, links to your repository…"
        onChange={(event) => setDraft(event.target.value)}
      />
      <div className="flex items-center justify-between gap-2">
        <span className="text-xs text-muted-foreground">
          {draft.length.toLocaleString()} / {NOTES_MAX.toLocaleString()}
        </span>
        <Button type="submit" size="sm" disabled={!dirty || isPending}>
          Save notes
        </Button>
      </div>
    </form>
  )
}

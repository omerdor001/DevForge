import { MoreHorizontalIcon, NotebookPenIcon, Trash2Icon } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router'

import type { SavedProject } from '@/api/types'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { DifficultyBadge } from '@/components/common/DifficultyBadge'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Dialog, DialogContent, DialogDescription, DialogTitle } from '@/components/ui/dialog'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'

import { CompareToggle } from '../explore/CompareTray'
import { useDeleteIdea } from '../ideas/useIdeaActions'
import { ProgressBar } from '../roadmap/ProgressBar'
import { FavoriteButton, NotesEditor, StatusSelect } from './LibraryControls'
import { useLibraryActions } from './useLibrary'

/** One library entry with inline status, favorite, notes and removal. */
export function SavedProjectCard({ project }: { project: SavedProject }) {
  const { idea } = project
  const headingId = `saved-${project.ideaId}`
  const [notesOpen, setNotesOpen] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const { run } = useLibraryActions(project.ideaId)
  const deleteIdea = useDeleteIdea(() => setConfirmDelete(false))
  // The idea summary carries the live saved state used by the favorite toggle.
  const summary = {
    ...idea,
    saved: { status: project.status, favorite: project.favorite, version: project.version },
  }

  return (
    <Card aria-labelledby={headingId} className="gap-3 px-5 py-4">
      <div className="flex items-start justify-between gap-3">
        <div className="grid gap-1">
          <h3 id={headingId} className="leading-snug font-semibold">
            <Link to={`/ideas/${project.ideaId}`} className="hover:underline">
              {idea.title}
            </Link>
          </h3>
          <p className="line-clamp-2 text-sm text-muted-foreground">{idea.summary}</p>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          <FavoriteButton idea={summary} />
          <CompareToggle idea={summary} size="sm" />
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button variant="ghost" size="icon" aria-label={`More actions for ${idea.title}`}>
                <MoreHorizontalIcon />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end">
              <DropdownMenuItem onSelect={() => run({ kind: 'unsave' })}>
                Remove from library
              </DropdownMenuItem>
              <DropdownMenuItem
                className="text-destructive focus:text-destructive"
                onSelect={() => setConfirmDelete(true)}
              >
                <Trash2Icon /> Delete idea
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </div>
      <div className="flex flex-wrap items-center gap-2 text-sm">
        <DifficultyBadge difficulty={idea.difficulty} />
        {idea.mainTechnologies.slice(0, 4).map((tech) => (
          <span key={tech} className="rounded-md bg-secondary px-2 py-0.5 text-xs">
            {tech}
          </span>
        ))}
      </div>
      {project.roadmap && (
        <div className="grid gap-1">
          <div className="flex items-center justify-between text-xs text-muted-foreground">
            <Link to={`/ideas/${project.ideaId}/roadmap`} className="hover:underline">
              Roadmap
            </Link>
            <span>
              {project.roadmap.percent}% · {project.roadmap.doneTasks}/{project.roadmap.totalTasks}{' '}
              tasks
            </span>
          </div>
          <ProgressBar percent={project.roadmap.percent} label={`${idea.title} progress`} />
        </div>
      )}
      {project.notes && (
        <p className="line-clamp-2 rounded-md bg-muted/60 px-3 py-2 text-sm whitespace-pre-line">
          {project.notes}
        </p>
      )}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <StatusSelect
          ideaId={project.ideaId}
          status={project.status}
          label={`Status of ${idea.title}`}
        />
        <Button variant="outline" size="sm" onClick={() => setNotesOpen(true)}>
          <NotebookPenIcon /> {project.notes ? 'Edit notes' : 'Add notes'}
        </Button>
      </div>

      <Dialog open={notesOpen} onOpenChange={setNotesOpen}>
        <DialogContent className="max-w-lg">
          <DialogTitle>Edit notes</DialogTitle>
          <DialogDescription>{idea.title}</DialogDescription>
          <NotesEditor
            ideaId={project.ideaId}
            notes={project.notes}
            onDone={() => setNotesOpen(false)}
          />
        </DialogContent>
      </Dialog>
      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Delete this idea?"
        description={`“${idea.title}” and your notes on it will be permanently deleted.`}
        confirmLabel="Delete idea"
        pending={deleteIdea.isPending}
        onConfirm={() => deleteIdea.mutate(project.ideaId)}
      />
    </Card>
  )
}

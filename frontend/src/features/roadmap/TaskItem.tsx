import { useSortable } from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import { ArrowDownIcon, ArrowUpIcon, GripVerticalIcon, PencilIcon } from 'lucide-react'

import type { RoadmapTask, TaskPriority } from '@/api/types'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { formatEstimate } from './estimate'

const PRIORITY_STYLES: Record<TaskPriority, string> = {
  CRITICAL: 'bg-rose-100 text-rose-900 dark:bg-rose-950 dark:text-rose-200',
  HIGH: 'bg-amber-100 text-amber-900 dark:bg-amber-950 dark:text-amber-200',
  MEDIUM: 'bg-sky-100 text-sky-900 dark:bg-sky-950 dark:text-sky-200',
  LOW: 'bg-secondary text-secondary-foreground',
}

export function TaskItem({
  task,
  priorityLabel,
  finish,
  dependencyTitles,
  canMoveUp,
  canMoveDown,
  onToggle,
  onMove,
  onEdit,
}: {
  task: RoadmapTask
  priorityLabel: string
  /** Estimated finish date (open tasks only). */
  finish?: string
  dependencyTitles: string[]
  canMoveUp: boolean
  canMoveDown: boolean
  onToggle: () => void
  onMove: (direction: -1 | 1) => void
  onEdit: () => void
}) {
  const {
    attributes,
    listeners,
    setNodeRef,
    setActivatorNodeRef,
    transform,
    transition,
    isDragging,
  } = useSortable({ id: task.id })
  const done = task.status === 'DONE'
  const skipped = task.status === 'SKIPPED'
  const checkboxId = `task-${task.id}`

  return (
    <li
      ref={setNodeRef}
      style={{ transform: CSS.Transform.toString(transform), transition }}
      className={cn(
        'group flex items-start gap-2 rounded-lg border bg-card p-2.5 text-sm',
        isDragging && 'z-10 shadow-lg',
        (done || skipped) && 'bg-muted/40',
      )}
    >
      <button
        ref={setActivatorNodeRef}
        type="button"
        aria-label={`Drag to reorder ${task.title}`}
        className="mt-0.5 cursor-grab rounded text-muted-foreground hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
        {...attributes}
        {...listeners}
      >
        <GripVerticalIcon className="size-4" aria-hidden="true" />
      </button>
      <input
        id={checkboxId}
        type="checkbox"
        className="mt-0.5 size-4 shrink-0 accent-primary"
        checked={done}
        disabled={skipped}
        onChange={onToggle}
        aria-label={done ? `Mark ${task.title} as not done` : `Mark ${task.title} as done`}
      />
      <div className="grid min-w-0 flex-1 gap-1">
        <label
          htmlFor={checkboxId}
          className={cn(
            'leading-snug font-medium',
            done && 'text-muted-foreground line-through',
            skipped && 'text-muted-foreground italic',
          )}
        >
          {task.title}
        </label>
        <div className="flex flex-wrap items-center gap-1.5 text-xs text-muted-foreground">
          <span>{task.effortHours} h</span>
          <span
            className={cn('rounded-full px-2 py-0.5 font-medium', PRIORITY_STYLES[task.priority])}
          >
            {priorityLabel}
          </span>
          {task.status === 'IN_PROGRESS' && (
            <span className="rounded-full border px-2 py-0.5">In progress</span>
          )}
          {skipped && <span className="rounded-full border px-2 py-0.5">Skipped</span>}
          {task.custom && <span className="rounded-full border px-2 py-0.5">Custom</span>}
          {finish && <span title="Estimated finish">≈ {formatEstimate(finish)}</span>}
        </div>
        {dependencyTitles.length > 0 && (
          <p className="text-xs text-muted-foreground">After: {dependencyTitles.join(', ')}</p>
        )}
      </div>
      <div className="flex shrink-0 items-center opacity-70 group-focus-within:opacity-100 group-hover:opacity-100">
        <Button
          variant="ghost"
          size="icon"
          className="size-7"
          disabled={!canMoveUp}
          aria-label={`Move ${task.title} up`}
          onClick={() => onMove(-1)}
        >
          <ArrowUpIcon />
        </Button>
        <Button
          variant="ghost"
          size="icon"
          className="size-7"
          disabled={!canMoveDown}
          aria-label={`Move ${task.title} down`}
          onClick={() => onMove(1)}
        >
          <ArrowDownIcon />
        </Button>
        <Button
          variant="ghost"
          size="icon"
          className="size-7"
          aria-label={`Edit ${task.title}`}
          onClick={onEdit}
        >
          <PencilIcon />
        </Button>
      </div>
    </li>
  )
}

import {
  closestCenter,
  DndContext,
  type DragEndEvent,
  KeyboardSensor,
  PointerSensor,
  useSensor,
  useSensors,
} from '@dnd-kit/core'
import {
  arrayMove,
  SortableContext,
  sortableKeyboardCoordinates,
  verticalListSortingStrategy,
} from '@dnd-kit/sortable'
import { PlusIcon } from 'lucide-react'
import { useId, useState } from 'react'

import type { RoadmapPhase, RoadmapTask, TaskScope } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

import { selectClass } from '../library/LibraryControls'
import { formatEstimate } from './estimate'
import { ProgressBar } from './ProgressBar'
import { TaskItem } from './TaskItem'
import type { TaskAction } from './useRoadmap'

function TaskGroup({
  title,
  tasks,
  otherGroup,
  mvpFirst,
  phase,
  titles,
  taskFinish,
  priorityLabel,
  run,
  onEdit,
}: {
  title: string
  tasks: RoadmapTask[]
  otherGroup: RoadmapTask[]
  mvpFirst: boolean
  phase: RoadmapPhase
  titles: Map<string, string>
  taskFinish: Map<string, string>
  priorityLabel: (value: string) => string
  run: (action: TaskAction) => void
  onEdit: (task: RoadmapTask) => void
}) {
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 4 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  )
  const reorder = (ids: string[]) => {
    const others = otherGroup.map((t) => t.id)
    run({
      kind: 'reorder',
      phaseId: phase.id,
      taskIds: mvpFirst ? [...ids, ...others] : [...others, ...ids],
    })
  }
  const ids = tasks.map((t) => t.id)
  const onDragEnd = (event: DragEndEvent) => {
    const { active, over } = event
    if (!over || active.id === over.id) return
    reorder(arrayMove(ids, ids.indexOf(String(active.id)), ids.indexOf(String(over.id))))
  }

  if (tasks.length === 0) return null
  return (
    <div className="grid gap-2">
      <h4 className="text-xs font-semibold tracking-wide text-muted-foreground uppercase">
        {title}
      </h4>
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={onDragEnd}>
        <SortableContext items={ids} strategy={verticalListSortingStrategy}>
          <ul className="grid gap-2" aria-label={`${phase.phase} ${title} tasks`}>
            {tasks.map((task, index) => (
              <TaskItem
                key={task.id}
                task={task}
                priorityLabel={priorityLabel(task.priority)}
                finish={taskFinish.get(task.id)}
                dependencyTitles={task.dependsOn
                  .map((id) => titles.get(id))
                  .filter((t): t is string => Boolean(t))}
                canMoveUp={index > 0}
                canMoveDown={index < tasks.length - 1}
                onToggle={() =>
                  run({
                    kind: 'update',
                    taskId: task.id,
                    changes: { status: task.status === 'DONE' ? 'TODO' : 'DONE' },
                  })
                }
                onMove={(direction) => reorder(arrayMove(ids, index, index + direction))}
                onEdit={() => onEdit(task)}
              />
            ))}
          </ul>
        </SortableContext>
      </DndContext>
    </div>
  )
}

function AddTaskForm({ phase, run }: { phase: RoadmapPhase; run: (action: TaskAction) => void }) {
  const id = useId()
  const [open, setOpen] = useState(false)
  const [title, setTitle] = useState('')
  const [scope, setScope] = useState<TaskScope>('OPTIONAL')
  if (!open) {
    return (
      <Button variant="ghost" size="sm" className="justify-start" onClick={() => setOpen(true)}>
        <PlusIcon /> Add task
      </Button>
    )
  }
  return (
    <form
      className="grid gap-2 rounded-lg border border-dashed p-2.5"
      onSubmit={(event) => {
        event.preventDefault()
        if (!title.trim()) return
        run({ kind: 'add', body: { phaseId: phase.id, title: title.trim(), scope } })
        setTitle('')
        setOpen(false)
      }}
    >
      <Label htmlFor={`${id}-title`} className="sr-only">
        New task title
      </Label>
      <Input
        id={`${id}-title`}
        autoFocus
        value={title}
        maxLength={160}
        placeholder="New task title"
        onChange={(event) => setTitle(event.target.value)}
      />
      <div className="flex items-center gap-2">
        <Label htmlFor={`${id}-scope`} className="sr-only">
          Scope
        </Label>
        <select
          id={`${id}-scope`}
          className={selectClass}
          value={scope}
          onChange={(event) => setScope(event.target.value as TaskScope)}
        >
          <option value="MVP">MVP</option>
          <option value="OPTIONAL">Optional</option>
        </select>
        <Button type="submit" size="sm" disabled={!title.trim()}>
          Add
        </Button>
        <Button type="button" size="sm" variant="ghost" onClick={() => setOpen(false)}>
          Cancel
        </Button>
      </div>
    </form>
  )
}

/** One phase: progress, summary, MVP and optional tasks (each sortable), and "Add task". */
export function PhaseSection({
  phase,
  label,
  titles,
  finish,
  taskFinish,
  priorityLabel,
  run,
  onEdit,
}: {
  phase: RoadmapPhase
  label: string
  titles: Map<string, string>
  /** Estimated finish of the phase's last open task. */
  finish?: string
  taskFinish: Map<string, string>
  priorityLabel: (value: string) => string
  run: (action: TaskAction) => void
  onEdit: (task: RoadmapTask) => void
}) {
  const headingId = `phase-${phase.id}`
  const mvp = phase.tasks.filter((t) => t.scope === 'MVP')
  const optional = phase.tasks.filter((t) => t.scope !== 'MVP')
  const p = phase.progress
  return (
    <section
      aria-labelledby={headingId}
      className="grid content-start gap-3 rounded-xl border bg-background p-4"
    >
      <div className="grid gap-2">
        <div className="flex items-baseline justify-between gap-2">
          <h3 id={headingId} className="font-semibold">
            {label}
          </h3>
          <span className="text-xs text-muted-foreground">
            {p.doneTasks}/{p.totalTasks} done
          </span>
        </div>
        {finish && (
          <p className="text-xs text-muted-foreground">Estimated finish {formatEstimate(finish)}</p>
        )}
        <ProgressBar percent={p.percent} label={`${label} progress`} />
        <p className="text-sm text-muted-foreground">{phase.summary}</p>
      </div>
      <TaskGroup
        title="MVP"
        tasks={mvp}
        otherGroup={optional}
        mvpFirst
        phase={phase}
        titles={titles}
        taskFinish={taskFinish}
        priorityLabel={priorityLabel}
        run={run}
        onEdit={onEdit}
      />
      <TaskGroup
        title="Optional"
        tasks={optional}
        otherGroup={mvp}
        mvpFirst={false}
        phase={phase}
        titles={titles}
        taskFinish={taskFinish}
        priorityLabel={priorityLabel}
        run={run}
        onEdit={onEdit}
      />
      {phase.tasks.length === 0 && (
        <p className="text-sm text-muted-foreground">No tasks in this phase.</p>
      )}
      <AddTaskForm phase={phase} run={run} />
    </section>
  )
}

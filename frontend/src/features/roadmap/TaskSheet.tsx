import { BotIcon, Trash2Icon } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router'

import type {
  Roadmap,
  RoadmapOptions,
  RoadmapTask,
  TaskPriority,
  TaskScope,
  TaskStatus,
} from '@/api/types'
import { ConfirmDialog } from '@/components/common/ConfirmDialog'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Sheet, SheetContent } from '@/components/ui/sheet'
import { Textarea } from '@/components/ui/textarea'

import { selectClass } from '../library/LibraryControls'
import { phaseOrder, type TaskAction } from './useRoadmap'

function Select<T extends string>({
  id,
  label,
  value,
  options,
  onChange,
}: {
  id: string
  label: string
  value: T
  options: { value: string; label: string }[]
  onChange: (value: T) => void
}) {
  return (
    <div className="grid gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      <select
        id={id}
        className={`${selectClass} w-full`}
        value={value}
        onChange={(event) => onChange(event.target.value as T)}
      >
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </div>
  )
}

function TaskForm({
  task,
  roadmap,
  options,
  run,
  onClose,
}: {
  task: RoadmapTask
  roadmap: Roadmap
  options: RoadmapOptions | undefined
  run: (action: TaskAction) => void
  onClose: () => void
}) {
  const id = useId()
  const [title, setTitle] = useState(task.title)
  const [description, setDescription] = useState(task.description)
  const [effort, setEffort] = useState(String(task.effortHours))
  const [priority, setPriority] = useState<TaskPriority>(task.priority)
  const [status, setStatus] = useState<TaskStatus>(task.status)
  const [scope, setScope] = useState<TaskScope>(task.scope)
  const [phaseId, setPhaseId] = useState(task.phaseId)
  const [criteria, setCriteria] = useState(task.acceptanceCriteria.join('\n'))
  const [dependsOn, setDependsOn] = useState<string[]>(task.dependsOn)
  const [confirmDelete, setConfirmDelete] = useState(false)

  const effortHours = Number(effort)
  const valid =
    title.trim().length > 0 &&
    Number.isInteger(effortHours) &&
    effortHours >= 0 &&
    effortHours <= 200
  const phaseLabel = (value: string) =>
    options?.phases.find((p) => p.value === value)?.label ?? value

  return (
    <form
      className="grid gap-4"
      onSubmit={(event) => {
        event.preventDefault()
        if (!valid) return
        run({
          kind: 'update',
          taskId: task.id,
          changes: {
            title: title.trim(),
            description,
            effortHours,
            priority,
            status,
            scope,
            acceptanceCriteria: criteria
              .split('\n')
              .map((c) => c.trim())
              .filter(Boolean),
            dependsOn,
          },
        })
        if (phaseId !== task.phaseId) {
          const target = roadmap.phases.find((p) => p.id === phaseId)
          if (target) run({ kind: 'reorder', phaseId, taskIds: [...phaseOrder(target), task.id] })
        }
        onClose()
      }}
    >
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-title`}>Title</Label>
        <Input
          id={`${id}-title`}
          value={title}
          maxLength={160}
          onChange={(event) => setTitle(event.target.value)}
        />
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-description`}>Description</Label>
        <Textarea
          id={`${id}-description`}
          rows={4}
          maxLength={2000}
          value={description}
          onChange={(event) => setDescription(event.target.value)}
        />
      </div>
      <div className="grid grid-cols-2 gap-3">
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-effort`}>Effort (hours)</Label>
          <Input
            id={`${id}-effort`}
            type="number"
            min={0}
            max={200}
            value={effort}
            onChange={(event) => setEffort(event.target.value)}
          />
        </div>
        <Select
          id={`${id}-status`}
          label="Status"
          value={status}
          options={options?.statuses ?? [{ value: status, label: status }]}
          onChange={setStatus}
        />
        <Select
          id={`${id}-priority`}
          label="Priority"
          value={priority}
          options={options?.priorities ?? [{ value: priority, label: priority }]}
          onChange={setPriority}
        />
        <Select
          id={`${id}-scope`}
          label="Scope"
          value={scope}
          options={options?.scopes ?? [{ value: scope, label: scope }]}
          onChange={setScope}
        />
      </div>
      <Select
        id={`${id}-phase`}
        label="Phase"
        value={phaseId}
        options={roadmap.phases.map((p) => ({ value: p.id, label: phaseLabel(p.phase) }))}
        onChange={setPhaseId}
      />
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-criteria`}>Acceptance criteria (one per line)</Label>
        <Textarea
          id={`${id}-criteria`}
          rows={3}
          value={criteria}
          onChange={(event) => setCriteria(event.target.value)}
        />
      </div>
      <fieldset className="grid gap-2">
        <legend className="mb-1 text-sm font-medium">Depends on</legend>
        <div className="grid max-h-56 gap-3 overflow-y-auto rounded-md border p-2">
          {roadmap.phases.map((p) => {
            const candidates = p.tasks.filter((t) => t.id !== task.id)
            if (candidates.length === 0) return null
            return (
              <div key={p.id} className="grid gap-1">
                <p className="text-xs font-semibold text-muted-foreground">{phaseLabel(p.phase)}</p>
                {candidates.map((t) => (
                  <label key={t.id} className="flex items-start gap-2 text-sm">
                    <input
                      type="checkbox"
                      className="mt-0.5 accent-primary"
                      checked={dependsOn.includes(t.id)}
                      onChange={(event) =>
                        setDependsOn((current) =>
                          event.target.checked
                            ? [...current, t.id]
                            : current.filter((d) => d !== t.id),
                        )
                      }
                    />
                    {t.title}
                  </label>
                ))}
              </div>
            )
          })}
        </div>
      </fieldset>
      <div className="grid gap-2 rounded-md border p-3">
        <p className="text-sm font-medium">Ask the mentor about this task</p>
        <div className="flex flex-wrap gap-2">
          <Button asChild size="sm" variant="outline">
            <Link to={`/ideas/${roadmap.ideaId}/mentor?task=${task.id}&action=breakdown`}>
              <BotIcon /> Break it down
            </Link>
          </Button>
          <Button asChild size="sm" variant="outline">
            <Link to={`/ideas/${roadmap.ideaId}/mentor?task=${task.id}&action=tests`}>
              <BotIcon /> Suggest tests
            </Link>
          </Button>
        </div>
      </div>
      <div className="flex items-center justify-between gap-2">
        <Button type="button" variant="ghost" onClick={() => setConfirmDelete(true)}>
          <Trash2Icon /> Delete task
        </Button>
        <Button type="submit" disabled={!valid}>
          Save task
        </Button>
      </div>
      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Delete this task?"
        description={`“${task.title}” will be removed from the roadmap.`}
        confirmLabel="Delete task"
        onConfirm={() => {
          setConfirmDelete(false)
          run({ kind: 'delete', taskId: task.id })
          onClose()
        }}
      />
    </form>
  )
}

/** Side sheet for editing one task. */
export function TaskSheet({
  task,
  roadmap,
  options,
  run,
  onClose,
}: {
  task: RoadmapTask | null
  roadmap: Roadmap
  options: RoadmapOptions | undefined
  run: (action: TaskAction) => void
  onClose: () => void
}) {
  return (
    <Sheet open={task !== null} onOpenChange={(open) => !open && onClose()}>
      <SheetContent
        title="Edit task"
        className="right-0 left-auto w-full max-w-md overflow-y-auto border-r-0 border-l"
      >
        <h2 className="pr-8 text-lg font-semibold">Edit task</h2>
        {task && (
          <TaskForm
            key={task.id}
            task={task}
            roadmap={roadmap}
            options={options}
            run={run}
            onClose={onClose}
          />
        )}
      </SheetContent>
    </Sheet>
  )
}

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'

import { ApiError } from '@/api/client'
import { queryKeys, roadmapApi } from '@/api/endpoints'
import type {
  GenerateRoadmapRequest,
  NewTaskRequest,
  Roadmap,
  RoadmapPhase,
  RoadmapProgress,
  RoadmapTask,
  UpdateTaskRequest,
} from '@/api/types'

export const ROADMAP_POLL_MS = 1500

export function isRoadmapActive(roadmap: { status: Roadmap['status'] } | undefined | null) {
  return roadmap?.status === 'PENDING' || roadmap?.status === 'RUNNING'
}

export function useRoadmapOptions() {
  return useQuery({
    queryKey: queryKeys.roadmapOptions,
    queryFn: ({ signal }) => roadmapApi.options(signal),
    staleTime: Infinity,
  })
}

export function useCurrentRoadmap(ideaId: string) {
  return useQuery({
    queryKey: queryKeys.currentRoadmap(ideaId),
    queryFn: ({ signal }) => roadmapApi.current(ideaId, signal),
  })
}

export function useRoadmapVersions(ideaId: string) {
  return useQuery({
    queryKey: queryKeys.roadmapVersions(ideaId),
    queryFn: ({ signal }) => roadmapApi.versions(ideaId, signal),
  })
}

/** A roadmap version, polled while it is being generated. */
export function useRoadmapJob(roadmapId: string | null) {
  return useQuery({
    queryKey: queryKeys.roadmap(roadmapId ?? 'none'),
    queryFn: ({ signal }) => roadmapApi.get(roadmapId as string, signal),
    enabled: roadmapId !== null,
    refetchInterval: (query) => (isRoadmapActive(query.state.data) ? ROADMAP_POLL_MS : false),
  })
}

export function useGenerateRoadmap(ideaId: string, onStarted: (roadmap: Roadmap) => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: GenerateRoadmapRequest) => roadmapApi.generate(ideaId, body),
    onSuccess: (roadmap) => {
      queryClient.setQueryData(queryKeys.roadmap(roadmap.id), roadmap)
      void queryClient.invalidateQueries({ queryKey: queryKeys.roadmapVersions(ideaId) })
      onStarted(roadmap)
    },
  })
}

/* ------------------------------------------------------------------------------------------------
 * Client-side progress, mirroring the server: SKIPPED tasks are excluded, percent is by effort.
 * Used for instant feedback; the server response replaces it.
 * --------------------------------------------------------------------------------------------- */

export function computeProgress(tasks: RoadmapTask[]): RoadmapProgress {
  const counted = tasks.filter((t) => t.status !== 'SKIPPED')
  const done = counted.filter((t) => t.status === 'DONE')
  const mvp = counted.filter((t) => t.scope === 'MVP')
  const effortTotal = counted.reduce((sum, t) => sum + t.effortHours, 0)
  const effortDone = done.reduce((sum, t) => sum + t.effortHours, 0)
  const percent =
    effortTotal > 0
      ? Math.round((100 * effortDone) / effortTotal)
      : counted.length > 0
        ? Math.round((100 * done.length) / counted.length)
        : 0
  return {
    doneTasks: done.length,
    totalTasks: counted.length,
    mvpDone: mvp.filter((t) => t.status === 'DONE').length,
    mvpTotal: mvp.length,
    effortDone,
    effortTotal,
    percent,
  }
}

/** Rebuilds phase and overall progress after tasks changed locally. */
export function withPhases(roadmap: Roadmap, phases: RoadmapPhase[]): Roadmap {
  const updated = phases.map((p) => ({
    ...p,
    tasks: p.tasks.map((t, i) => ({ ...t, position: i, phaseId: p.id })),
    progress: computeProgress(p.tasks),
  }))
  return { ...roadmap, phases: updated, progress: computeProgress(updated.flatMap((p) => p.tasks)) }
}

export function findTask(roadmap: Roadmap, taskId: string): RoadmapTask | undefined {
  for (const phase of roadmap.phases) {
    const task = phase.tasks.find((t) => t.id === taskId)
    if (task) return task
  }
  return undefined
}

/** The order a phase is sent to the server in: MVP tasks first, then optional ones. */
export function phaseOrder(phase: RoadmapPhase): string[] {
  return [
    ...phase.tasks.filter((t) => t.scope === 'MVP'),
    ...phase.tasks.filter((t) => t.scope !== 'MVP'),
  ].map((t) => t.id)
}

export type TaskAction =
  | { kind: 'update'; taskId: string; changes: Omit<UpdateTaskRequest, 'version'> }
  | { kind: 'add'; body: NewTaskRequest }
  | { kind: 'delete'; taskId: string }
  /** The full new order of `phaseId`; ids from other phases move those tasks into it. */
  | { kind: 'reorder'; phaseId: string; taskIds: string[] }

function optimistic(roadmap: Roadmap, action: TaskAction): Roadmap {
  switch (action.kind) {
    case 'update': {
      const { dependsOn, ...rest } = action.changes
      return withPhases(
        roadmap,
        roadmap.phases.map((p) => ({
          ...p,
          tasks: p.tasks.map((t) =>
            t.id === action.taskId
              ? {
                  ...t,
                  ...Object.fromEntries(Object.entries(rest).filter(([, v]) => v !== undefined)),
                  dependsOn: dependsOn ?? t.dependsOn,
                }
              : t,
          ),
        })),
      )
    }
    case 'delete':
      return withPhases(
        roadmap,
        roadmap.phases.map((p) => ({
          ...p,
          tasks: p.tasks
            .filter((t) => t.id !== action.taskId)
            .map((t) => ({ ...t, dependsOn: t.dependsOn.filter((d) => d !== action.taskId) })),
        })),
      )
    case 'reorder': {
      const all = new Map(roadmap.phases.flatMap((p) => p.tasks).map((t) => [t.id, t]))
      const moving = new Set(action.taskIds)
      return withPhases(
        roadmap,
        roadmap.phases.map((p) =>
          p.id === action.phaseId
            ? {
                ...p,
                tasks: action.taskIds.map((id) => all.get(id)).filter((t) => t !== undefined),
              }
            : { ...p, tasks: p.tasks.filter((t) => !moving.has(t.id)) },
        ),
      )
    }
    case 'add':
      return roadmap
  }
}

export function taskErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === 'CONFLICT_VERSION') {
      return 'This task was changed in another tab. We reloaded the roadmap, please try again.'
    }
    if (error.code === 'VALIDATION_FAILED' && error.fieldErrors[0]) {
      return `${error.fieldErrors[0].field} ${error.fieldErrors[0].message}`
    }
    return error.message
  }
  return 'Something went wrong. Please try again.'
}

/**
 * Edits on the current roadmap. Mutations run one after another (shared scope) so each PATCH uses
 * the task version returned by the previous response. Every response is the full roadmap.
 */
export function useTaskActions(roadmap: Roadmap) {
  const queryClient = useQueryClient()
  const keys = [queryKeys.currentRoadmap(roadmap.ideaId), queryKeys.roadmap(roadmap.id)]
  const latest = () =>
    queryClient.getQueryData<Roadmap>(queryKeys.currentRoadmap(roadmap.ideaId)) ?? roadmap
  const write = (next: Roadmap) => keys.forEach((key) => queryClient.setQueryData(key, next))

  return useMutation({
    scope: { id: `roadmap-${roadmap.id}` },
    mutationFn: async (action: TaskAction): Promise<Roadmap> => {
      switch (action.kind) {
        case 'update': {
          const task = findTask(latest(), action.taskId)
          if (!task)
            throw new ApiError({ status: 404, code: 'NOT_FOUND', message: 'Task not found' })
          return roadmapApi.updateTask(action.taskId, { ...action.changes, version: task.version })
        }
        case 'add':
          return roadmapApi.addTask(roadmap.id, action.body)
        case 'delete':
          return roadmapApi.deleteTask(action.taskId)
        case 'reorder':
          return roadmapApi.reorder(roadmap.id, action.phaseId, action.taskIds)
      }
    },
    onMutate: async (action) => {
      await Promise.all(keys.map((queryKey) => queryClient.cancelQueries({ queryKey })))
      const previous = latest()
      write(optimistic(previous, action))
      return { previous }
    },
    onError: (error, _action, context) => {
      if (context) write(context.previous)
      toast.error(taskErrorMessage(error))
      if (error instanceof ApiError && error.code === 'CONFLICT_VERSION') {
        void queryClient.invalidateQueries({ queryKey: queryKeys.currentRoadmap(roadmap.ideaId) })
      }
    },
    onSuccess: (next) => write(next),
    // Progress also shows on library cards and the dashboard.
    onSettled: () => queryClient.invalidateQueries({ queryKey: queryKeys.library }),
  })
}

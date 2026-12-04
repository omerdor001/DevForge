import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { ApiError } from '@/api/client'
import { exploreApi, queryKeys } from '@/api/endpoints'
import type { Exploration } from '@/api/types'

export const EXPLORATION_POLL_MS = 1500

export function isExplorationActive(e: { status: Exploration['status'] } | undefined) {
  return e?.status === 'PENDING' || e?.status === 'RUNNING'
}

export function useExploreOptions() {
  return useQuery({
    queryKey: queryKeys.exploreOptions,
    queryFn: ({ signal }) => exploreApi.options(signal),
    staleTime: Infinity,
  })
}

/** An exploration, polled while it runs. */
export function useExploration(id: string) {
  return useQuery({
    queryKey: queryKeys.exploration(id),
    queryFn: ({ signal }) => exploreApi.get(id, signal),
    refetchInterval: (query) =>
      isExplorationActive(query.state.data) ? EXPLORATION_POLL_MS : false,
  })
}

export function useIdeaExplorations(ideaId: string) {
  return useQuery({
    queryKey: queryKeys.ideaExplorations(ideaId),
    queryFn: ({ signal }) => exploreApi.forIdea(ideaId, undefined, signal),
  })
}

export type ExploreAction =
  | { kind: 'compare'; ideaIds: string[] }
  | { kind: 'architecture'; ideaId: string }
  | { kind: 'stacks'; ideaId: string; stacks?: string[][] }

/** Starts an exploration and seeds its cache entry so polling starts immediately. */
export function useStartExploration(onStarted: (exploration: Exploration) => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (action: ExploreAction) => {
      switch (action.kind) {
        case 'compare':
          return exploreApi.compare(action.ideaIds)
        case 'architecture':
          return exploreApi.architecture(action.ideaId)
        case 'stacks':
          return exploreApi.stacks(action.ideaId, action.stacks)
      }
    },
    onSuccess: (exploration) => {
      queryClient.setQueryData(queryKeys.exploration(exploration.id), exploration)
      void queryClient.invalidateQueries({ queryKey: queryKeys.explorations })
      onStarted(exploration)
    },
  })
}

export function exploreErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === 'RATE_LIMITED')
      return 'You have run a lot of analyses recently. Try again later.'
    if (error.status === 404) return 'One of these ideas no longer exists.'
    if (error.code === 'VALIDATION_FAILED' && error.fieldErrors[0]) {
      return `${error.fieldErrors[0].field} ${error.fieldErrors[0].message}`
    }
    return error.message
  }
  return 'Something went wrong. Please try again.'
}

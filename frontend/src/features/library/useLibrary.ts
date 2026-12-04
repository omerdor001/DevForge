import {
  keepPreviousData,
  type QueryClient,
  type QueryKey,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { toast } from 'sonner'

import { ApiError } from '@/api/client'
import { libraryApi, type LibraryParams, queryKeys } from '@/api/endpoints'
import type {
  DiscoveryRequest,
  IdeaDetail,
  IdeaSummary,
  Page,
  ProjectStatus,
  SavedProject,
  SavedState,
} from '@/api/types'

export function useLibraryOptions() {
  return useQuery({
    queryKey: queryKeys.libraryOptions,
    queryFn: ({ signal }) => libraryApi.options(signal),
    staleTime: Infinity,
  })
}

export function useSavedProjects(params: LibraryParams) {
  return useQuery({
    queryKey: queryKeys.libraryList(params),
    queryFn: ({ signal }) => libraryApi.list(params, signal),
    placeholderData: keepPreviousData,
  })
}

/** One library entry (with notes). */
export function useSavedProject(ideaId: string) {
  return useQuery({
    queryKey: queryKeys.libraryItem(ideaId),
    queryFn: ({ signal }) => libraryApi.get(ideaId, signal),
  })
}

/* ------------------------------------------------------------------------------------------------
 * Saved state lives inside several caches (discovery results, idea detail, recent ideas, library
 * lists). Library edits patch all of them optimistically and roll back on error.
 * --------------------------------------------------------------------------------------------- */

/** Query prefixes whose data may contain the saved state of an idea. */
const AFFECTED: QueryKey[] = [queryKeys.discoveryRequests, queryKeys.ideas, queryKeys.library]

/** What changed: `null` means "no longer saved". `notes` is only known for library entries. */
interface Patch {
  saved: SavedState | null
  notes?: string | null
}

function patchSummary(summary: IdeaSummary, ideaId: string, patch: Patch): IdeaSummary {
  return summary.id === ideaId ? { ...summary, saved: patch.saved } : summary
}

function isPage(data: unknown): data is Page<unknown> {
  return typeof data === 'object' && data !== null && Array.isArray((data as Page<unknown>).items)
}

function isSavedProject(item: unknown): item is SavedProject {
  return typeof item === 'object' && item !== null && 'ideaId' in item && 'idea' in item
}

/** Applies a patch to any cached shape that can contain the idea. Unknown shapes pass through. */
function patchProject(project: SavedProject, ideaId: string, saved: SavedState, patch: Patch) {
  if (project.ideaId !== ideaId) return project
  return {
    ...project,
    status: saved.status,
    favorite: saved.favorite,
    version: saved.version,
    notes: patch.notes === undefined ? project.notes : patch.notes,
    idea: patchSummary(project.idea, ideaId, patch),
  }
}

function patchData(data: unknown, ideaId: string, patch: Patch): unknown {
  if (!data || typeof data !== 'object') return data
  if (isSavedProject(data)) {
    // A single entry: once unsaved it is gone; the query is invalidated afterwards.
    return patch.saved === null ? data : patchProject(data, ideaId, patch.saved, patch)
  }
  if ('ideas' in data && Array.isArray((data as DiscoveryRequest).ideas)) {
    const request = data as DiscoveryRequest
    return { ...request, ideas: request.ideas.map((i) => patchSummary(i, ideaId, patch)) }
  }
  if ('summary' in data && 'details' in data) {
    const detail = data as IdeaDetail
    return { ...detail, summary: patchSummary(detail.summary, ideaId, patch) }
  }
  if (isPage(data)) {
    if (data.items.every(isSavedProject)) {
      const items = data.items as SavedProject[]
      if (patch.saved === null) {
        const kept = items.filter((i) => i.ideaId !== ideaId)
        return { ...data, items: kept, totalItems: data.totalItems - (items.length - kept.length) }
      }
      const saved = patch.saved
      return { ...data, items: items.map((i) => patchProject(i, ideaId, saved, patch)) }
    }
    return {
      ...data,
      items: (data.items as IdeaSummary[]).map((i) =>
        'saved' in i ? patchSummary(i, ideaId, patch) : i,
      ),
    }
  }
  return data
}

export function applyToCaches(queryClient: QueryClient, ideaId: string, patch: Patch) {
  for (const queryKey of AFFECTED) {
    queryClient.setQueriesData({ queryKey }, (data: unknown) => patchData(data, ideaId, patch))
  }
}

/** The most recent saved state of an idea known to any cache (highest version wins). */
export function knownSavedState(queryClient: QueryClient, ideaId: string): SavedState | undefined {
  let best: SavedState | undefined
  const consider = (state: SavedState | null | undefined) => {
    if (state && (!best || state.version > best.version)) best = state
  }
  for (const queryKey of AFFECTED) {
    for (const [, data] of queryClient.getQueriesData<unknown>({ queryKey })) {
      if (!data || typeof data !== 'object') continue
      if (isSavedProject(data)) {
        if (data.ideaId === ideaId) consider(data)
      } else if ('ideas' in data && Array.isArray((data as DiscoveryRequest).ideas)) {
        ;(data as DiscoveryRequest).ideas
          .filter((i) => i.id === ideaId)
          .forEach((i) => consider(i.saved))
      } else if ('summary' in data && 'details' in data) {
        const summary = (data as IdeaDetail).summary
        if (summary.id === ideaId) consider(summary.saved)
      } else if (isPage(data)) {
        for (const item of data.items) {
          if (isSavedProject(item) && item.ideaId === ideaId) consider(item)
          else if (!isSavedProject(item) && (item as IdeaSummary).id === ideaId)
            consider((item as IdeaSummary).saved)
        }
      }
    }
  }
  return best
}

function toState(project: SavedProject): SavedState {
  return { status: project.status, favorite: project.favorite, version: project.version }
}

export interface LibraryChanges {
  status?: ProjectStatus
  favorite?: boolean
  notes?: string
}

export type LibraryAction =
  | { kind: 'save' }
  | { kind: 'unsave' }
  /** Saves the idea first when it is not saved yet (e.g. favoriting an unsaved idea). */
  | { kind: 'update'; changes: LibraryChanges }

export function libraryErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === 'CONFLICT_VERSION') {
      return 'This project was changed in another tab. We reloaded it, please try again.'
    }
    if (error.status === 404) return 'This idea no longer exists.'
    return error.message
  }
  return 'Something went wrong. Please try again.'
}

/**
 * Save, unsave and edit one idea's library entry. Mutations for the same idea run one after
 * another (shared scope), so each PATCH is sent with the version returned by the previous one.
 */
export function useLibraryActions(ideaId: string) {
  const queryClient = useQueryClient()
  const mutation = useMutation({
    scope: { id: `library-${ideaId}` },
    mutationFn: async (action: LibraryAction): Promise<SavedProject | null> => {
      switch (action.kind) {
        case 'save':
          return libraryApi.save(ideaId)
        case 'unsave':
          await libraryApi.unsave(ideaId)
          return null
        case 'update': {
          let version = knownSavedState(queryClient, ideaId)?.version
          if (version === undefined || version < 0)
            version = (await libraryApi.save(ideaId)).version
          return libraryApi.update(ideaId, { ...action.changes, version })
        }
      }
    },
    onMutate: async (action) => {
      await Promise.all(AFFECTED.map((queryKey) => queryClient.cancelQueries({ queryKey })))
      const snapshot = AFFECTED.flatMap((queryKey) =>
        queryClient.getQueriesData<unknown>({ queryKey }),
      )
      const current = knownSavedState(queryClient, ideaId)
      // Version -1 marks an optimistic entry whose real version is not known yet.
      const base: SavedState = current ?? { status: 'IDEA', favorite: false, version: -1 }
      if (action.kind === 'save') applyToCaches(queryClient, ideaId, { saved: base })
      if (action.kind === 'unsave') applyToCaches(queryClient, ideaId, { saved: null })
      if (action.kind === 'update') {
        const { notes, ...rest } = action.changes
        applyToCaches(queryClient, ideaId, {
          saved: { ...base, ...rest },
          notes: notes === undefined ? undefined : notes.trim() || null,
        })
      }
      return { snapshot }
    },
    onError: (error, _action, context) => {
      context?.snapshot.forEach(([queryKey, data]) => queryClient.setQueryData(queryKey, data))
      toast.error(libraryErrorMessage(error))
      if (error instanceof ApiError && error.code === 'CONFLICT_VERSION') {
        void Promise.all(AFFECTED.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
      }
    },
    onSuccess: (project) => {
      applyToCaches(
        queryClient,
        ideaId,
        project ? { saved: toState(project), notes: project.notes ?? null } : { saved: null },
      )
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: queryKeys.library }),
  })
  return {
    run: mutation.mutate,
    runAsync: mutation.mutateAsync,
    isPending: mutation.isPending,
  }
}

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { discoveryApi, ideaApi, queryKeys } from '@/api/endpoints'
import type {
  DiscoveryOptions,
  DiscoveryRequest,
  Option,
  RefineRequest,
  SearchRequest,
  VariantRequest,
  WizardConfig,
} from '@/api/types'

/** How often a running request is polled. */
export const POLL_INTERVAL_MS = 1500

export function isTerminal(request: DiscoveryRequest | undefined): boolean {
  return request?.status === 'SUCCEEDED' || request?.status === 'FAILED'
}

export function useDiscoveryOptions() {
  return useQuery({
    queryKey: queryKeys.discoveryOptions,
    queryFn: ({ signal }) => discoveryApi.options(signal),
    staleTime: Infinity,
  })
}

/** Loads a request and keeps polling until it succeeds or fails. */
export function useDiscoveryRequest(id: string | null) {
  return useQuery({
    queryKey: queryKeys.discoveryRequest(id ?? 'none'),
    queryFn: ({ signal }) => discoveryApi.get(id as string, signal),
    enabled: id !== null,
    refetchInterval: (query) => (isTerminal(query.state.data) ? false : POLL_INTERVAL_MS),
  })
}

export type DiscoveryAction =
  | { kind: 'search'; body: SearchRequest }
  | { kind: 'generate'; body: WizardConfig }
  | { kind: 'surprise' }
  | { kind: 'refine'; parentId: string; body: RefineRequest }
  | { kind: 'variants'; ideaId: string; body: VariantRequest }

function run(action: DiscoveryAction): Promise<DiscoveryRequest> {
  switch (action.kind) {
    case 'search':
      return discoveryApi.search(action.body)
    case 'generate':
      return discoveryApi.generate(action.body)
    case 'surprise':
      return discoveryApi.surprise()
    case 'refine':
      return discoveryApi.refine(action.parentId, action.body)
    case 'variants':
      return ideaApi.variants(action.ideaId, action.body)
  }
}

/** Starts a discovery job and seeds the request cache so polling starts immediately. */
export function useStartDiscovery(onStarted: (request: DiscoveryRequest) => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: run,
    onSuccess: (request) => {
      queryClient.setQueryData(queryKeys.discoveryRequest(request.id), request)
      void queryClient.invalidateQueries({ queryKey: queryKeys.discoveryHistoryAll })
      onStarted(request)
    },
  })
}

/** Re-runs a finished request with the same inputs (used by "Try again"). */
export function actionFor(request: DiscoveryRequest): DiscoveryAction {
  if (request.parentId && request.refinement) {
    return {
      kind: 'refine',
      parentId: request.parentId,
      body: { instruction: request.refinement },
    }
  }
  switch (request.mode) {
    case 'SEARCH':
      return {
        kind: 'search',
        body: { query: request.query ?? '', filters: request.filters ?? undefined },
      }
    case 'GENERATE':
      return { kind: 'generate', body: request.wizardConfig ?? { mustInclude: [] } }
    case 'VARIANT':
      return request.parentIdeaId
        ? { kind: 'variants', ideaId: request.parentIdeaId, body: { instruction: request.query } }
        : { kind: 'surprise' }
    default:
      return { kind: 'surprise' }
  }
}

type OptionList = {
  [K in keyof DiscoveryOptions]: DiscoveryOptions[K] extends Option[] ? K : never
}[keyof DiscoveryOptions]

/** Display label for an enum value, falling back to the raw value. */
export function labelFor(
  options: DiscoveryOptions | undefined,
  list: OptionList,
  value: string | null | undefined,
): string {
  if (!value) return ''
  return options?.[list].find((o) => o.value === value)?.label ?? value
}

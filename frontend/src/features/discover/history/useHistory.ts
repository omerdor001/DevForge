import { keepPreviousData, useQuery } from '@tanstack/react-query'

import { discoveryApi, type HistoryParams, queryKeys } from '@/api/endpoints'
import type { DiscoveryHistoryItem } from '@/api/types'

/** A one-line label for a past search or generation. */
export function historyTitle(item: DiscoveryHistoryItem): string {
  switch (item.mode) {
    case 'SEARCH':
      return item.query ?? 'Search'
    case 'GENERATE':
      return 'Guided generation'
    case 'SURPRISE':
      return 'Surprise me'
    case 'VARIANT':
      return item.parentIdeaTitle
        ? `Alternatives to “${item.parentIdeaTitle}”`
        : 'Alternative versions'
  }
}

export function useDiscoveryHistory(params: HistoryParams, enabled = true) {
  return useQuery({
    queryKey: queryKeys.discoveryHistory(params),
    queryFn: ({ signal }) => discoveryApi.history(params, signal),
    placeholderData: keepPreviousData,
    enabled,
  })
}

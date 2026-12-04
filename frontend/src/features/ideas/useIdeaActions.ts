import { useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'

import { ideaApi, queryKeys } from '@/api/endpoints'
import type { DiscoveryRequest, VariantRequest } from '@/api/types'

import { libraryErrorMessage } from '../library/useLibrary'

/** Deletes an idea and drops it from every list that may show it. */
export function useDeleteIdea(onDeleted?: () => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (ideaId: string) => ideaApi.delete(ideaId),
    onSuccess: (_result, ideaId) => {
      queryClient.removeQueries({ queryKey: queryKeys.idea(ideaId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.ideas })
      void queryClient.invalidateQueries({ queryKey: queryKeys.library })
      void queryClient.invalidateQueries({ queryKey: ['discovery'] })
      toast.success('Idea deleted')
      onDeleted?.()
    },
    onError: (error) => toast.error(libraryErrorMessage(error)),
  })
}

/** Starts "Generate alternative versions"; the result is a discovery request to poll. */
export function useGenerateVariants(onStarted: (request: DiscoveryRequest) => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ ideaId, body }: { ideaId: string; body: VariantRequest }) =>
      ideaApi.variants(ideaId, body),
    onSuccess: (request) => {
      queryClient.setQueryData(queryKeys.discoveryRequest(request.id), request)
      void queryClient.invalidateQueries({ queryKey: queryKeys.discoveryHistoryAll })
      onStarted(request)
    },
  })
}

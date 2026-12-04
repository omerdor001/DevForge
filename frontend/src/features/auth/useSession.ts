import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { ApiError } from '@/api/client'
import { authApi, queryKeys } from '@/api/endpoints'
import type { Me } from '@/api/types'

/** The current user, or `null` when there is no session. */
export function useSession() {
  return useQuery<Me | null>({
    queryKey: queryKeys.me,
    queryFn: async ({ signal }) => {
      try {
        return await authApi.me(signal)
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return null
        throw error
      }
    },
    staleTime: 5 * 60 * 1000,
    retry: false,
  })
}

export function useLogout() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: authApi.logout,
    onSettled: () => {
      // Drop every cached user-owned query, then mark the session as gone.
      queryClient.clear()
      queryClient.setQueryData(queryKeys.me, null)
    },
  })
}

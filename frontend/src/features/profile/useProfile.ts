import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'

import { profileApi, queryKeys } from '@/api/endpoints'
import type { Me } from '@/api/types'

export function useProfile() {
  return useQuery({ queryKey: queryKeys.profile, queryFn: ({ signal }) => profileApi.get(signal) })
}

/** Enum labels and the curated catalog rarely change: fetch once per session. */
export function useProfileOptions() {
  return useQuery({
    queryKey: queryKeys.profileOptions,
    queryFn: ({ signal }) => profileApi.options(signal),
    staleTime: Infinity,
  })
}

function markOnboarded(me: Me | null | undefined): Me | null | undefined {
  return me ? { ...me, onboardingCompleted: true } : me
}

export function useSaveProfile() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: profileApi.save,
    onSuccess: (profile) => {
      queryClient.setQueryData(queryKeys.profile, profile)
      queryClient.setQueryData<Me | null>(queryKeys.me, markOnboarded)
    },
  })
}

export function useSkipOnboarding() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: profileApi.skipOnboarding,
    onSuccess: () => queryClient.setQueryData<Me | null>(queryKeys.me, markOnboarded),
  })
}

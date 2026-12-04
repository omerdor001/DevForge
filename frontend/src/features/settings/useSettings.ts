import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'

import { queryKeys, settingsApi } from '@/api/endpoints'
import type { Settings, Theme } from '@/api/types'
import { useTheme } from '@/app/theme'

export function useSettings() {
  return useQuery({
    queryKey: queryKeys.settings,
    queryFn: ({ signal }) => settingsApi.get(signal),
  })
}

export function useUpdateSettings() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: settingsApi.update,
    onSuccess: (settings) => queryClient.setQueryData(queryKeys.settings, settings),
  })
}

/** Applies the server-stored theme once settings load (server copy is authoritative). */
export function useServerThemeSync() {
  const { data } = useSettings()
  const { setTheme } = useTheme()
  const serverTheme = data?.theme
  useEffect(() => {
    if (serverTheme) setTheme(serverTheme)
  }, [serverTheme, setTheme])
}

/** Changes the theme immediately and persists it to the user's settings. */
export function useChangeTheme() {
  const { setTheme } = useTheme()
  const { data } = useSettings()
  const update = useUpdateSettings()
  return (theme: Theme) => {
    setTheme(theme)
    const current: Settings = data ?? { theme, defaultDiscoveryMode: 'SEARCH' }
    update.mutate({ ...current, theme })
  }
}

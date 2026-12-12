import { SearchIcon, WandSparklesIcon } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router'

import { ApiError } from '@/api/client'
import type { DiscoveryRequest } from '@/api/types'
import { ErrorState } from '@/components/common/ErrorState'
import { FormAlert } from '@/components/common/FormAlert'
import { PageHeader } from '@/components/common/PageHeader'
import { Card } from '@/components/ui/card'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { useSettings } from '@/features/settings/useSettings'

import { GeneratingDialog } from './GeneratingDialog'
import { GeneratorWizard } from './generate/GeneratorWizard'
import { HistoryDrawer } from './history/HistoryDrawer'
import { DiscoveryResults } from './results/DiscoveryResults'
import { SearchPanel } from './search/SearchPanel'
import { useDiscoveryOptions, useDiscoveryRequest, useStartDiscovery } from './useDiscovery'

type Mode = 'search' | 'generate'

function startErrorMessage(error: unknown): string {
  if (!(error instanceof ApiError)) return 'Something went wrong. Please try again.'
  switch (error.code) {
    case 'RATE_LIMITED':
      return `You've started a lot of discoveries recently. Try again${
        error.retryAfterSeconds ? ` in ${Math.ceil(error.retryAfterSeconds / 60)} min` : ' later'
      }.`
    case 'VALIDATION_FAILED':
      return error.fieldErrors[0]
        ? `${error.fieldErrors[0].field} ${error.fieldErrors[0].message}`
        : error.message
    default:
      // Server messages for AI errors (not configured, busy, budget, too many jobs) are user-safe.
      return error.message
  }
}

/** "Discover Your Next Project": Search and Generate modes, with results kept in the URL. */
export function DiscoverPage() {
  const [params, setParams] = useSearchParams()
  const settings = useSettings()
  const options = useDiscoveryOptions()
  const requestId = params.get('request')
  const request = useDiscoveryRequest(requestId)

  const defaultMode: Mode =
    settings.data?.defaultDiscoveryMode === 'GENERATE' ? 'generate' : 'search'
  const mode: Mode =
    params.get('mode') === 'generate' || params.get('mode') === 'search'
      ? (params.get('mode') as Mode)
      : defaultMode

  // The pop-up shows while a job is being sent or is running; dismissing hides it for that job.
  const [dismissed, setDismissed] = useState<string | null>(null)
  const start = useStartDiscovery((started: DiscoveryRequest) => {
    // Dismissed while sending: keep it hidden for the job that was just started.
    setDismissed((d) => (d === 'sending' ? started.id : d))
    setParams({ mode, request: started.id })
  })
  const working =
    start.isPending ||
    request.data?.status === 'PENDING' ||
    request.data?.status === 'RUNNING'
  const jobKey = start.isPending ? 'sending' : (requestId ?? 'none')
  const showGenerating = working && dismissed !== jobKey

  const header = (
    <PageHeader
      title="Discover your next project"
      description="Search with your own words, or let the guided generator ask the right questions."
      actions={
        <HistoryDrawer
          onOpen={(item) =>
            setParams({ mode: item.mode === 'GENERATE' ? 'generate' : 'search', request: item.id })
          }
        />
      }
    />
  )

  if (options.isError) {
    return (
      <div className="grid gap-8">
        {header}
        <ErrorState message={options.error.message} onRetry={() => void options.refetch()} />
      </div>
    )
  }
  if (options.isPending) {
    return (
      <div className="grid gap-8" aria-busy="true">
        {header}
        <Card className="h-56 animate-pulse" />
      </div>
    )
  }

  const loaded = request.data
  const searchKey = loaded?.mode === 'SEARCH' ? loaded.id : 'new'

  return (
    <div className="grid gap-8">
      {header}
      <GeneratingDialog open={showGenerating} onDismiss={() => setDismissed(jobKey)} />

      <Tabs
        value={mode}
        onValueChange={(next) => {
          const nextParams: Record<string, string> = { mode: next }
          if (requestId) nextParams.request = requestId
          setParams(nextParams)
        }}
        className="grid gap-6"
      >
        <TabsList aria-label="Discovery mode" className="w-fit">
          <TabsTrigger value="search">
            <SearchIcon /> Search
          </TabsTrigger>
          <TabsTrigger value="generate">
            <WandSparklesIcon /> Generate
          </TabsTrigger>
        </TabsList>

        {start.isError && <FormAlert>{startErrorMessage(start.error)}</FormAlert>}

        <TabsContent value="search">
          <Card className="p-6">
            <SearchPanel
              key={searchKey}
              options={options.data}
              initialQuery={loaded?.mode === 'SEARCH' ? (loaded.query ?? '') : ''}
              initialFilters={loaded?.mode === 'SEARCH' ? (loaded.filters ?? undefined) : undefined}
              pending={start.isPending}
              onStart={(action) => start.mutate(action)}
              onClear={() => {
                start.reset()
                setParams({ mode: 'search' })
              }}
            />
          </Card>
        </TabsContent>
        <TabsContent value="generate">
          <Card className="p-6">
            <GeneratorWizard
              key={loaded?.mode === 'GENERATE' ? loaded.id : 'new'}
              options={options.data}
              initialConfig={
                loaded?.mode === 'GENERATE' ? (loaded.wizardConfig ?? undefined) : undefined
              }
              pending={start.isPending}
              onStart={(action) => start.mutate(action)}
            />
          </Card>
        </TabsContent>
      </Tabs>

      {requestId && request.isError && (
        <ErrorState
          title="These results are unavailable"
          message={
            request.error instanceof ApiError && request.error.status === 404
              ? 'They may have been deleted, or belong to another account.'
              : request.error.message
          }
        />
      )}
      {loaded && (
        <DiscoveryResults
          request={loaded}
          options={options.data}
          pending={start.isPending}
          onStart={(action) => start.mutate(action)}
        />
      )}
    </div>
  )
}

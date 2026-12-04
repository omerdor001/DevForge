import { SearchIcon, SlidersHorizontalIcon, SparklesIcon, XIcon } from 'lucide-react'
import { useId, useState } from 'react'

import type { DiscoveryOptions, SearchFilters } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Textarea } from '@/components/ui/textarea'

import type { DiscoveryAction } from '../useDiscovery'
import { activeFilterCount, emptyFilters, FiltersPanel } from './FiltersPanel'

export const MAX_QUERY_LENGTH = 1000

/** Mode A: natural-language search with optional filters, examples and "Surprise me". */
export function SearchPanel({
  options,
  initialQuery = '',
  initialFilters = emptyFilters,
  pending,
  onStart,
  onClear,
}: {
  options: DiscoveryOptions
  initialQuery?: string
  initialFilters?: SearchFilters
  pending: boolean
  onStart: (action: DiscoveryAction) => void
  onClear: () => void
}) {
  const queryId = useId()
  const filtersId = useId()
  const [query, setQuery] = useState(initialQuery)
  const [filters, setFilters] = useState<SearchFilters>(initialFilters)
  const [showFilters, setShowFilters] = useState(activeFilterCount(initialFilters) > 0)
  // Remounts the filters panel on "Clear" so uncontrolled inputs reset too.
  const [resetKey, setResetKey] = useState(0)
  const filterCount = activeFilterCount(filters)

  const search = (text: string) => {
    const trimmed = text.trim()
    if (!trimmed) return
    onStart({
      kind: 'search',
      body: { query: trimmed, filters: filterCount > 0 ? filters : undefined },
    })
  }

  const clear = () => {
    setQuery('')
    setFilters(emptyFilters)
    setResetKey((k) => k + 1)
    onClear()
  }

  return (
    <form
      className="grid gap-4"
      onSubmit={(event) => {
        event.preventDefault()
        search(query)
      }}
    >
      <div className="grid gap-2">
        <label htmlFor={queryId} className="text-sm font-medium">
          Describe what you want to build, learn, or explore.
        </label>
        <Textarea
          id={queryId}
          value={query}
          maxLength={MAX_QUERY_LENGTH}
          rows={3}
          placeholder="e.g. I want to practice microservices, Kafka, Redis, and Docker."
          className="text-base"
          onChange={(event) => setQuery(event.target.value)}
          onKeyDown={(event) => {
            // Enter searches; Shift+Enter inserts a newline.
            if (event.key === 'Enter' && !event.shiftKey) {
              event.preventDefault()
              search(query)
            }
          }}
        />
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <Button type="submit" disabled={pending || !query.trim()}>
          <SearchIcon /> Search
        </Button>
        <Button
          type="button"
          variant="outline"
          disabled={pending}
          onClick={() => onStart({ kind: 'surprise' })}
        >
          <SparklesIcon /> Surprise me
        </Button>
        <Button
          type="button"
          variant="ghost"
          aria-expanded={showFilters}
          aria-controls={filtersId}
          onClick={() => setShowFilters((s) => !s)}
        >
          <SlidersHorizontalIcon /> Filters{filterCount > 0 ? ` (${filterCount})` : ''}
        </Button>
        {(query || filterCount > 0) && (
          <Button type="button" variant="ghost" onClick={clear}>
            <XIcon /> Clear
          </Button>
        )}
      </div>

      {showFilters && (
        <FiltersPanel
          key={resetKey}
          id={filtersId}
          options={options}
          filters={filters}
          onChange={setFilters}
        />
      )}

      <div className="grid gap-2">
        <p className="text-sm text-muted-foreground" id={`${queryId}-examples`}>
          Try one of these:
        </p>
        <ul className="flex flex-wrap gap-2" aria-labelledby={`${queryId}-examples`}>
          {options.exampleQueries.map((example) => (
            <li key={example}>
              <button
                type="button"
                disabled={pending}
                onClick={() => {
                  setQuery(example)
                  search(example)
                }}
                className="rounded-full border bg-background px-3 py-1.5 text-left text-sm transition-colors hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:opacity-50"
              >
                {example}
              </button>
            </li>
          ))}
        </ul>
      </div>
    </form>
  )
}

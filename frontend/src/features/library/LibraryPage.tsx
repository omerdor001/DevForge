import { CompassIcon, type LucideIcon, SearchIcon } from 'lucide-react'
import { useEffect, useId, useState } from 'react'
import { Link, useSearchParams } from 'react-router'

import type { LibraryParams } from '@/api/endpoints'
import type { Difficulty, LibrarySort, ProjectStatus } from '@/api/types'
import { EmptyState } from '@/components/common/EmptyState'
import { ErrorState } from '@/components/common/ErrorState'
import { PageHeader } from '@/components/common/PageHeader'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { useDiscoveryOptions } from '@/features/discover/useDiscovery'

import { selectClass } from './LibraryControls'
import { SavedProjectCard } from './SavedProjectCard'
import { useSavedProjects } from './useLibrary'

export interface LibraryView {
  value: string
  label: string
  statuses?: ProjectStatus[]
  favorite?: boolean
}

const PAGE_SIZE = 12
const TEXT_DEBOUNCE_MS = 300

const SORTS: { value: LibrarySort; label: string }[] = [
  { value: 'UPDATED', label: 'Recently updated' },
  { value: 'CREATED', label: 'Recently saved' },
  { value: 'TITLE', label: 'Title' },
]

type TextFilters = { q: string; tech: string }

/**
 * The free-text filters, written to the URL together after the user stops typing. One update for
 * both fields: react-router's functional updates see the params of the last render, so two
 * separate timers firing back to back would overwrite each other.
 */
function useDebouncedTextFilters() {
  const [params, setParams] = useSearchParams()
  const [values, setValues] = useState<TextFilters>({
    q: params.get('q') ?? '',
    tech: params.get('tech') ?? '',
  })
  useEffect(() => {
    const handle = setTimeout(() => {
      setParams(
        (current) => {
          const next = new URLSearchParams(current)
          let changed = false
          for (const name of ['q', 'tech'] as const) {
            const value = values[name].trim()
            if ((next.get(name) ?? '') === value) continue
            changed = true
            if (value) next.set(name, value)
            else next.delete(name)
          }
          if (!changed) return current
          next.delete('page')
          return next
        },
        { replace: true },
      )
    }, TEXT_DEBOUNCE_MS)
    return () => clearTimeout(handle)
  }, [values, setParams])
  const set = (name: keyof TextFilters) => (value: string) =>
    setValues((current) => ({ ...current, [name]: value }))
  return { values, setText: set('q'), setTech: set('tech') }
}

/**
 * The library with status-based views, search, filters and paging. "Saved Ideas" and
 * "My Projects" are two configurations of this page.
 */
export function LibraryPage({
  title,
  description,
  views,
  empty,
}: {
  title: string
  description: string
  views: LibraryView[]
  empty: { icon: LucideIcon; title: string; description: string }
}) {
  const formId = useId()
  const [params, setParams] = useSearchParams()
  const discoveryOptions = useDiscoveryOptions()
  const {
    values: { q: text, tech },
    setText,
    setTech,
  } = useDebouncedTextFilters()

  const view = views.find((v) => v.value === params.get('view')) ?? views[0]!
  const difficulty = (params.get('difficulty') as Difficulty | null) ?? undefined
  const sort = (params.get('sort') as LibrarySort | null) ?? 'UPDATED'
  const page = Math.max(0, Number(params.get('page') ?? 0) || 0)

  const query: LibraryParams = {
    status: view.statuses,
    favorite: view.favorite,
    difficulty,
    tech: params.get('tech') ?? undefined,
    q: params.get('q') ?? undefined,
    sort,
    page,
    size: PAGE_SIZE,
  }
  const list = useSavedProjects(query)
  const filtered = Boolean(query.q || query.tech || difficulty)

  const setParam = (name: string, value: string | undefined) =>
    setParams((current) => {
      const next = new URLSearchParams(current)
      if (value) next.set(name, value)
      else next.delete(name)
      if (name !== 'page') next.delete('page')
      return next
    })

  return (
    <div className="grid gap-6">
      <PageHeader title={title} description={description} />

      <Tabs value={view.value} onValueChange={(value) => setParam('view', value)}>
        <TabsList aria-label={`${title} views`} className="w-fit flex-wrap">
          {views.map((v) => (
            <TabsTrigger key={v.value} value={v.value}>
              {v.label}
            </TabsTrigger>
          ))}
        </TabsList>
      </Tabs>

      <form
        aria-label="Search and filter"
        className="grid gap-3 sm:grid-cols-[1fr_12rem_10rem_11rem]"
        onSubmit={(event) => event.preventDefault()}
      >
        <div className="relative">
          <Label htmlFor={`${formId}-q`} className="sr-only">
            Search title and summary
          </Label>
          <SearchIcon
            className="pointer-events-none absolute top-2.5 left-3 size-4 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            id={`${formId}-q`}
            type="search"
            className="pl-9"
            placeholder="Search title and summary"
            value={text}
            maxLength={100}
            onChange={(event) => setText(event.target.value)}
          />
        </div>
        <div>
          <Label htmlFor={`${formId}-tech`} className="sr-only">
            Technology
          </Label>
          <Input
            id={`${formId}-tech`}
            placeholder="Technology, e.g. Java"
            value={tech}
            maxLength={48}
            onChange={(event) => setTech(event.target.value)}
          />
        </div>
        <div>
          <Label htmlFor={`${formId}-difficulty`} className="sr-only">
            Difficulty
          </Label>
          <select
            id={`${formId}-difficulty`}
            className={`${selectClass} w-full`}
            value={difficulty ?? ''}
            onChange={(event) => setParam('difficulty', event.target.value || undefined)}
          >
            <option value="">Any difficulty</option>
            {discoveryOptions.data?.difficulties.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </div>
        <div>
          <Label htmlFor={`${formId}-sort`} className="sr-only">
            Sort by
          </Label>
          <select
            id={`${formId}-sort`}
            className={`${selectClass} w-full`}
            value={sort}
            onChange={(event) =>
              setParam('sort', event.target.value === 'UPDATED' ? undefined : event.target.value)
            }
          >
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>
                {s.label}
              </option>
            ))}
          </select>
        </div>
      </form>

      {list.isError ? (
        <div className="flex justify-center rounded-xl border p-8">
          <ErrorState message={list.error.message} onRetry={() => void list.refetch()} />
        </div>
      ) : list.isPending ? (
        <div className="grid gap-4 md:grid-cols-2" aria-busy="true">
          <Card className="h-44 animate-pulse" />
          <Card className="h-44 animate-pulse" />
        </div>
      ) : list.data.items.length === 0 ? (
        filtered ? (
          <EmptyState
            icon={SearchIcon}
            title="Nothing matches these filters"
            description="Try a different search term, technology or difficulty."
            action={
              <Button
                variant="outline"
                onClick={() => {
                  setText('')
                  setTech('')
                  setParams(view === views[0] ? {} : { view: view.value })
                }}
              >
                Clear filters
              </Button>
            }
          />
        ) : (
          <EmptyState
            icon={empty.icon}
            title={empty.title}
            description={empty.description}
            action={
              <Button asChild>
                <Link to="/discover">
                  <CompassIcon /> Discover projects
                </Link>
              </Button>
            }
          />
        )
      ) : (
        <section aria-label={`${view.label} results`} className="grid gap-4">
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {list.data.totalItems} {list.data.totalItems === 1 ? 'project' : 'projects'}
          </p>
          <div className="grid gap-4 md:grid-cols-2">
            {list.data.items.map((project) => (
              <SavedProjectCard key={project.ideaId} project={project} />
            ))}
          </div>
          {list.data.totalPages > 1 && (
            <nav aria-label="Pagination" className="flex items-center justify-center gap-3">
              <Button
                variant="outline"
                size="sm"
                disabled={page === 0}
                onClick={() => setParam('page', page - 1 > 0 ? String(page - 1) : undefined)}
              >
                Previous
              </Button>
              <span className="text-sm text-muted-foreground">
                Page {page + 1} of {list.data.totalPages}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={page + 1 >= list.data.totalPages}
                onClick={() => setParam('page', String(page + 1))}
              >
                Next
              </Button>
            </nav>
          )}
        </section>
      )}
    </div>
  )
}

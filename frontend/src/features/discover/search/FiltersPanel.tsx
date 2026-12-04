import { useId } from 'react'

import type { DiscoveryOptions, Option, SearchFilters } from '@/api/types'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

export const emptyFilters: SearchFilters = {
  technologies: [],
  aiRequired: false,
  externalApisRequired: false,
  portfolioOriented: false,
  realWorldProduct: false,
}

export function activeFilterCount(filters: SearchFilters): number {
  return [
    filters.difficulty,
    filters.duration,
    filters.projectType,
    filters.teamSize,
    filters.category,
    filters.technologies.length > 0,
    filters.aiRequired,
    filters.externalApisRequired,
    filters.portfolioOriented,
    filters.realWorldProduct,
  ].filter(Boolean).length
}

const selectClass =
  'h-9 w-full rounded-md border border-input bg-background px-3 text-sm shadow-xs outline-none focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 dark:bg-input/30'

function SelectField<K extends keyof SearchFilters>({
  label,
  field,
  options,
  filters,
  onChange,
}: {
  label: string
  field: K
  options: Option[]
  filters: SearchFilters
  onChange: (filters: SearchFilters) => void
}) {
  const id = useId()
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>{label}</Label>
      <select
        id={id}
        className={selectClass}
        value={(filters[field] as string | undefined | null) ?? ''}
        onChange={(event) =>
          onChange({ ...filters, [field]: event.target.value || undefined } as SearchFilters)
        }
      >
        <option value="">Any</option>
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </div>
  )
}

const toggles: { field: keyof SearchFilters; label: string }[] = [
  { field: 'aiRequired', label: 'AI integration required' },
  { field: 'externalApisRequired', label: 'External API integration required' },
  { field: 'portfolioOriented', label: 'Portfolio-oriented' },
  { field: 'realWorldProduct', label: 'Real-world product' },
]

/** Optional refinements for a free-text search. The query stays the primary input. */
export function FiltersPanel({
  id,
  options,
  filters,
  onChange,
}: {
  id: string
  options: DiscoveryOptions
  filters: SearchFilters
  onChange: (filters: SearchFilters) => void
}) {
  const techId = useId()
  const categoryId = useId()
  return (
    <div id={id} className="grid gap-6 rounded-lg border bg-muted/30 p-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <SelectField
          label="Difficulty"
          field="difficulty"
          options={options.difficulties}
          filters={filters}
          onChange={onChange}
        />
        <SelectField
          label="Duration"
          field="duration"
          options={options.durations}
          filters={filters}
          onChange={onChange}
        />
        <SelectField
          label="Project type"
          field="projectType"
          options={options.projectTypes}
          filters={filters}
          onChange={onChange}
        />
        <SelectField
          label="Solo or team"
          field="teamSize"
          options={options.teamSizes}
          filters={filters}
          onChange={onChange}
        />
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="grid gap-2">
          <Label htmlFor={techId}>Technology stack</Label>
          <Input
            id={techId}
            placeholder="e.g. Java, Kafka, Redis"
            defaultValue={filters.technologies.join(', ')}
            onBlur={(event) =>
              onChange({
                ...filters,
                technologies: event.target.value
                  .split(',')
                  .map((t) => t.trim())
                  .filter(Boolean)
                  .slice(0, 10),
              })
            }
          />
          <p className="text-xs text-muted-foreground">Comma-separated, up to 10.</p>
        </div>
        <div className="grid gap-2">
          <Label htmlFor={categoryId}>Project category</Label>
          <Input
            id={categoryId}
            maxLength={80}
            placeholder="e.g. Developer tooling"
            value={filters.category ?? ''}
            onChange={(event) =>
              onChange({ ...filters, category: event.target.value || undefined })
            }
          />
        </div>
      </div>
      <fieldset className="grid gap-3 sm:grid-cols-2">
        <legend className="sr-only">Requirements</legend>
        {toggles.map(({ field, label }) => (
          <label key={field} className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              className="size-4 accent-[var(--primary)]"
              checked={Boolean(filters[field])}
              onChange={(event) => onChange({ ...filters, [field]: event.target.checked })}
            />
            {label}
          </label>
        ))}
      </fieldset>
    </div>
  )
}

import { PlusIcon } from 'lucide-react'
import { useId, useState } from 'react'

import type { Option, Technology, TechnologyCategory } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

import { type DraftTechnology, MAX_TECHNOLOGIES, sameTechnology, toggleTechnology } from '../draft'
import { Chip } from './ChipToggleGroup'

/**
 * "What do you use today?" — curated chips per category plus an "Other" field per category for
 * anything not in the catalog.
 */
export function KnownTechnologiesEditor({
  categories,
  catalog,
  technologies,
  onChange,
}: {
  categories: Option[]
  catalog: Technology[]
  technologies: DraftTechnology[]
  onChange: (technologies: DraftTechnology[]) => void
}) {
  return (
    <div className="grid gap-6">
      {categories.map((category) => (
        <CategorySection
          key={category.value}
          label={category.label}
          category={category.value as TechnologyCategory}
          catalog={catalog.filter((t) => t.category === category.value)}
          technologies={technologies}
          onChange={onChange}
        />
      ))}
    </div>
  )
}

function CategorySection({
  label,
  category,
  catalog,
  technologies,
  onChange,
}: {
  label: string
  category: TechnologyCategory
  catalog: Technology[]
  technologies: DraftTechnology[]
  onChange: (technologies: DraftTechnology[]) => void
}) {
  const inputId = useId()
  const [other, setOther] = useState('')
  const known = technologies.filter((t) => t.relation === 'KNOWN')
  const catalogNames = new Set(catalog.map((t) => t.name.toLowerCase()))
  // Custom entries the user added in this category (not in the curated list).
  const custom = known.filter(
    (t) => t.category === category && !catalogNames.has(t.name.trim().toLowerCase()),
  )
  const full = technologies.length >= MAX_TECHNOLOGIES

  const toggle = (name: string) =>
    onChange(toggleTechnology(technologies, { name, category, relation: 'KNOWN' }))

  const addOther = () => {
    const name = other.trim()
    if (!name || full) return
    if (!known.some((t) => sameTechnology(t, { name, relation: 'KNOWN' }))) {
      onChange([...technologies, { name, category, relation: 'KNOWN' }])
    }
    setOther('')
  }

  return (
    <section aria-labelledby={`${inputId}-heading`} className="grid gap-3">
      <h3 id={`${inputId}-heading`} className="text-sm font-semibold">
        {label}
      </h3>
      <div role="group" aria-label={label} className="flex flex-wrap gap-2">
        {[...catalog.map((t) => t.name), ...custom.map((t) => t.name)].map((name) => (
          <Chip
            key={name}
            pressed={known.some((t) => sameTechnology(t, { name, relation: 'KNOWN' }))}
            onClick={() => toggle(name)}
          >
            {name}
          </Chip>
        ))}
      </div>
      <form
        className="flex max-w-sm gap-2"
        onSubmit={(event) => {
          event.preventDefault()
          addOther()
        }}
      >
        <label htmlFor={inputId} className="sr-only">
          Add another {label.toLowerCase()}
        </label>
        <Input
          id={inputId}
          value={other}
          maxLength={40}
          placeholder="Other…"
          onChange={(event) => setOther(event.target.value)}
          disabled={full}
        />
        <Button type="submit" variant="outline" size="icon" aria-label={`Add to ${label}`}>
          <PlusIcon />
        </Button>
      </form>
    </section>
  )
}

import { PlusIcon, XIcon } from 'lucide-react'
import { useId, useState } from 'react'

import type { Option, Technology, TechnologyCategory, TechnologyRelation } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

import { type DraftTechnology, MAX_TECHNOLOGIES, sameTechnology } from '../draft'

/**
 * Picks technologies for one relation (practice / learn) from the whole catalog via a
 * suggestion list, or adds anything else as a custom entry with a chosen category.
 */
export function TechnologyGoalsEditor({
  relation,
  label,
  hint,
  categories,
  catalog,
  technologies,
  onChange,
}: {
  relation: TechnologyRelation
  label: string
  hint: string
  categories: Option[]
  catalog: Technology[]
  technologies: DraftTechnology[]
  onChange: (technologies: DraftTechnology[]) => void
}) {
  const id = useId()
  const [text, setText] = useState('')
  const [category, setCategory] = useState<TechnologyCategory>('TOOL')
  const selected = technologies.filter((t) => t.relation === relation)
  const full = technologies.length >= MAX_TECHNOLOGIES
  const match = catalog.find((t) => t.name.toLowerCase() === text.trim().toLowerCase())

  const add = () => {
    const name = match?.name ?? text.trim()
    if (!name || full) return
    if (!selected.some((t) => sameTechnology(t, { name, relation }))) {
      onChange([...technologies, { name, category: match?.category ?? category, relation }])
    }
    setText('')
  }

  const remove = (entry: DraftTechnology) =>
    onChange(technologies.filter((t) => !sameTechnology(t, entry)))

  return (
    <div className="grid gap-3">
      <div className="grid gap-1">
        <Label htmlFor={`${id}-input`}>{label}</Label>
        <p id={`${id}-hint`} className="text-sm text-muted-foreground">
          {hint}
        </p>
      </div>
      <form
        className="flex flex-wrap gap-2"
        onSubmit={(event) => {
          event.preventDefault()
          add()
        }}
      >
        <Input
          id={`${id}-input`}
          list={`${id}-catalog`}
          value={text}
          maxLength={40}
          placeholder="e.g. Kubernetes"
          aria-describedby={`${id}-hint`}
          className="max-w-xs"
          onChange={(event) => setText(event.target.value)}
          disabled={full}
        />
        <datalist id={`${id}-catalog`}>
          {catalog.map((t) => (
            <option key={t.id} value={t.name} />
          ))}
        </datalist>
        {text.trim() && !match && (
          <select
            aria-label="Category for this technology"
            value={category}
            onChange={(event) => setCategory(event.target.value as TechnologyCategory)}
            className="h-9 rounded-md border border-input bg-background px-2 text-sm dark:bg-input/30"
          >
            {categories.map((c) => (
              <option key={c.value} value={c.value}>
                {c.label}
              </option>
            ))}
          </select>
        )}
        <Button type="submit" variant="outline" disabled={!text.trim() || full}>
          <PlusIcon /> Add
        </Button>
      </form>
      {selected.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label={`${label}: selected`}>
          {selected.map((t) => (
            <li
              key={t.name}
              className="inline-flex items-center gap-1 rounded-full bg-secondary py-1 pr-1 pl-3 text-sm"
            >
              {t.name}
              <button
                type="button"
                onClick={() => remove(t)}
                aria-label={`Remove ${t.name}`}
                className="rounded-full p-1 hover:bg-background/60 focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
              >
                <XIcon className="size-3.5" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

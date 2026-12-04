import { CheckIcon } from 'lucide-react'
import type * as React from 'react'

import { cn } from '@/lib/utils'

export interface ChipOption<T extends string> {
  value: T
  label: string
}

/** Multi-select as a row of toggle buttons (aria-pressed), usable with keyboard and screen readers. */
export function ChipToggleGroup<T extends string>({
  label,
  options,
  selected,
  onToggle,
}: {
  label: string
  options: ChipOption<T>[]
  selected: readonly T[]
  onToggle: (value: T) => void
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2">
      {options.map((option) => (
        <Chip
          key={option.value}
          pressed={selected.includes(option.value)}
          onClick={() => onToggle(option.value)}
        >
          {option.label}
        </Chip>
      ))}
    </div>
  )
}

export function Chip({
  pressed,
  onClick,
  children,
}: {
  pressed: boolean
  onClick: () => void
  children: React.ReactNode
}) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      onClick={onClick}
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-sm transition-colors outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50',
        pressed
          ? 'border-primary bg-primary text-primary-foreground hover:bg-primary/90'
          : 'bg-background hover:bg-accent hover:text-accent-foreground',
      )}
    >
      {pressed && <CheckIcon className="size-3.5" aria-hidden="true" />}
      {children}
    </button>
  )
}

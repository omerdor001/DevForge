import type * as React from 'react'

import type { Difficulty } from '@/api/types'
import { cn } from '@/lib/utils'

const styles: Record<Difficulty, string> = {
  BEGINNER: 'bg-emerald-100 text-emerald-900 dark:bg-emerald-950 dark:text-emerald-200',
  INTERMEDIATE: 'bg-sky-100 text-sky-900 dark:bg-sky-950 dark:text-sky-200',
  ADVANCED: 'bg-amber-100 text-amber-900 dark:bg-amber-950 dark:text-amber-200',
  EXPERT: 'bg-rose-100 text-rose-900 dark:bg-rose-950 dark:text-rose-200',
}

const labels: Record<Difficulty, string> = {
  BEGINNER: 'Beginner',
  INTERMEDIATE: 'Intermediate',
  ADVANCED: 'Advanced',
  EXPERT: 'Expert',
}

/** Difficulty pill. Colour is decorative: the label always carries the meaning. */
export function DifficultyBadge({ difficulty }: { difficulty: Difficulty }) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-medium',
        styles[difficulty],
      )}
    >
      {labels[difficulty]}
    </span>
  )
}

export function Tag({ children }: { children: React.ReactNode }) {
  return (
    <span className="inline-flex items-center rounded-md border px-2 py-0.5 text-xs text-muted-foreground">
      {children}
    </span>
  )
}

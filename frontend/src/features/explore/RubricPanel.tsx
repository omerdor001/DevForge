import type { Criterion } from '@/api/types'

/** Score pill: "3/5". Scores are estimates, so the pill is neutral rather than traffic-light coloured. */
export function Score({ value, label }: { value: number; label: string }) {
  return (
    <span
      className="inline-flex items-center rounded-md border bg-secondary px-1.5 py-0.5 text-xs font-semibold tabular-nums"
      aria-label={`${label}: ${value} out of 5`}
    >
      {value}/5
    </span>
  )
}

/** The expandable "How we score" explanation of every criterion. */
export function RubricPanel({ criteria }: { criteria: Criterion[] }) {
  return (
    <details className="rounded-lg border p-4 text-sm">
      <summary className="cursor-pointer font-medium">How we score</summary>
      <div className="mt-3 grid gap-3">
        <p className="text-muted-foreground">
          Each criterion is scored from 1 to 5 by the AI against the rubric below, using the idea
          descriptions and your profile. Scores are estimates to support your judgement, not
          measurements. Higher is not always better: read what each end of the scale means.
        </p>
        <dl className="grid gap-3">
          {criteria.map((c) => (
            <div key={c.value} className="grid gap-0.5">
              <dt className="font-medium">{c.label}</dt>
              <dd className="text-muted-foreground">{c.question}</dd>
              <dd className="text-muted-foreground">
                <span className="font-medium text-foreground">1</span> = {c.scoreOne} ·{' '}
                <span className="font-medium text-foreground">5</span> = {c.scoreFive}
              </dd>
            </div>
          ))}
        </dl>
      </div>
    </details>
  )
}

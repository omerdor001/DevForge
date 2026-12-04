import { useMutation, useQueryClient } from '@tanstack/react-query'
import { StarIcon, WandSparklesIcon } from 'lucide-react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'

import { exploreApi, queryKeys } from '@/api/endpoints'
import type { Criterion, StackExperiment } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'

import { RubricPanel, Score } from './RubricPanel'
import { exploreErrorMessage } from './useExplore'

/** Stack options side by side, rubric scores per criterion, and "Adopt this stack". */
export function StackView({
  explorationId,
  experiment,
  criteria,
  canAdopt,
}: {
  explorationId: string
  experiment: StackExperiment
  criteria: Criterion[]
  canAdopt: boolean
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { stacks, verdict, bestFitKey } = experiment.result
  const adopt = useMutation({
    mutationFn: (key: string) => exploreApi.adopt(explorationId, key),
    onSuccess: (request) => {
      queryClient.setQueryData(queryKeys.discoveryRequest(request.id), request)
      navigate(`/discover?mode=search&request=${request.id}`)
    },
    onError: (error) => toast.error(exploreErrorMessage(error)),
  })
  const best = bestFitKey?.toUpperCase()

  return (
    <div className="grid gap-6">
      <p className="text-sm text-muted-foreground">
        {experiment.suggested
          ? 'You did not pick stacks, so these were suggested for this project and your goals.'
          : 'The stacks you asked for, compared for this project.'}{' '}
        Scores are AI estimates against the rubric below.
      </p>
      <div className="grid gap-4 lg:grid-cols-3">
        {stacks.map((stack) => (
          <Card key={stack.key} aria-labelledby={`stack-${stack.key}`} className="gap-3 px-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 id={`stack-${stack.key}`} className="font-semibold">
                {stack.name}
              </h2>
              {best === stack.key.toUpperCase() && (
                <span className="inline-flex items-center gap-1 rounded-full bg-primary/10 px-2 py-0.5 text-xs font-medium text-primary">
                  <StarIcon className="size-3" aria-hidden="true" /> Best fit for you
                </span>
              )}
            </div>
            <ul className="flex flex-wrap gap-1.5" aria-label={`${stack.name} technologies`}>
              {stack.technologies.map((t) => (
                <li key={t} className="rounded-md bg-secondary px-2 py-0.5 text-xs">
                  {t}
                </li>
              ))}
            </ul>
            <p className="text-sm">{stack.summary}</p>
            <div className="rounded-md bg-accent/50 p-3 text-sm">
              <p className="mb-1 font-medium">For you</p>
              <p className="text-muted-foreground">{stack.fitForYou}</p>
            </div>
            <div className="grid gap-2 text-sm sm:grid-cols-2 lg:grid-cols-1">
              <div>
                <p className="font-medium">Pros</p>
                <ul className="list-disc pl-4 text-muted-foreground">
                  {stack.pros.map((p) => (
                    <li key={p}>{p}</li>
                  ))}
                </ul>
              </div>
              <div>
                <p className="font-medium">Cons</p>
                <ul className="list-disc pl-4 text-muted-foreground">
                  {stack.cons.map((c) => (
                    <li key={c}>{c}</li>
                  ))}
                </ul>
              </div>
            </div>
            {canAdopt && (
              <Button
                variant="outline"
                className="mt-auto"
                disabled={adopt.isPending}
                onClick={() => adopt.mutate(stack.key)}
              >
                <WandSparklesIcon /> Adopt this stack
              </Button>
            )}
          </Card>
        ))}
      </div>

      <div className="overflow-x-auto rounded-xl border">
        <table className="w-full min-w-[40rem] border-collapse text-sm">
          <caption className="sr-only">Stack scores by criterion</caption>
          <thead>
            <tr className="border-b bg-muted/40">
              <td className="p-3" />
              {stacks.map((s) => (
                <th key={s.key} scope="col" className="p-3 text-left">
                  {s.name}
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y">
            {criteria.map((criterion) => (
              <tr key={criterion.value} className="align-top">
                <th scope="row" className="w-48 p-3 text-left font-medium">
                  {criterion.label}
                  <span className="block text-xs font-normal text-muted-foreground">estimate</span>
                </th>
                {stacks.map((s) => {
                  const rating = s.ratings.find((r) => r.criterion === criterion.value)
                  return (
                    <td key={s.key} className="p-3">
                      {rating ? (
                        <div className="grid gap-1">
                          <Score value={rating.score} label={`${s.name}, ${criterion.label}`} />
                          <span className="text-muted-foreground">{rating.rationale}</span>
                        </div>
                      ) : (
                        <span className="text-muted-foreground">Not rated</span>
                      )}
                    </td>
                  )
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <section aria-labelledby="verdict-title" className="rounded-xl border p-5 text-sm">
        <h2 id="verdict-title" className="mb-1 font-semibold">
          Trade-offs
        </h2>
        <p>{verdict}</p>
      </section>
      <RubricPanel criteria={criteria} />
    </div>
  )
}

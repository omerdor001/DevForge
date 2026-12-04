import { TrophyIcon } from 'lucide-react'
import type * as React from 'react'
import { Link } from 'react-router'

import type { Comparison, Criterion, DiscoveryOptions } from '@/api/types'
import { DifficultyBadge } from '@/components/common/DifficultyBadge'
import { labelFor } from '@/features/discover/useDiscovery'

import { RubricPanel, Score } from './RubricPanel'

function Row({ header, children }: { header: React.ReactNode; children: React.ReactNode }) {
  return (
    <tr className="align-top">
      <th scope="row" className="w-48 py-3 pr-4 text-left text-sm font-medium">
        {header}
      </th>
      {children}
    </tr>
  )
}

/** Side-by-side comparison: facts from the ideas, rubric scores (estimates) and the recommendation. */
export function ComparisonView({
  comparison,
  criteria,
  discoveryOptions,
  existingIdeaIds,
}: {
  comparison: Comparison
  criteria: Criterion[]
  discoveryOptions: DiscoveryOptions | undefined
  existingIdeaIds: Set<string>
}) {
  const { ideas, assessment } = comparison
  const byKey = new Map(assessment.ideas.map((a) => [a.key.toUpperCase(), a]))
  const recommended = ideas.find((i) => i.key === assessment.recommendation.key.toUpperCase())

  return (
    <div className="grid gap-6">
      {recommended && (
        <section
          aria-labelledby="recommendation-title"
          className="flex gap-3 rounded-xl border border-primary/30 bg-primary/5 p-5"
        >
          <TrophyIcon className="mt-0.5 size-5 shrink-0 text-primary" aria-hidden="true" />
          <div className="grid gap-2 text-sm">
            <h2 id="recommendation-title" className="text-base font-semibold">
              Best match for you: {recommended.title}
            </h2>
            <p>{assessment.recommendation.reasoning}</p>
            <p className="text-muted-foreground">{assessment.recommendation.alternatives}</p>
          </div>
        </section>
      )}

      <p className="text-sm text-muted-foreground">
        Difficulty, duration and stack come from the ideas themselves. The 1–5 scores are AI
        estimates against a published rubric, not measurements.
      </p>

      <div className="overflow-x-auto rounded-xl border">
        <table className="w-full min-w-[40rem] border-collapse text-sm">
          <caption className="sr-only">
            Comparison of {ideas.map((i) => i.title).join(', ')}
          </caption>
          <thead>
            <tr className="border-b bg-muted/40">
              <td className="p-3" />
              {ideas.map((idea) => (
                <th key={idea.key} scope="col" className="p-3 text-left align-top">
                  {existingIdeaIds.has(idea.ideaId) ? (
                    <Link to={`/ideas/${idea.ideaId}`} className="font-semibold hover:underline">
                      {idea.title}
                    </Link>
                  ) : (
                    <span className="font-semibold">{idea.title} (deleted)</span>
                  )}
                  <p className="mt-1 text-xs font-normal text-muted-foreground">{idea.summary}</p>
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y [&_td]:p-3 [&_th]:px-3">
            <Row header="Difficulty">
              {ideas.map((idea) => (
                <td key={idea.key}>
                  <DifficultyBadge difficulty={idea.difficulty} />
                </td>
              ))}
            </Row>
            <Row header="Estimated duration">
              {ideas.map((idea) => (
                <td key={idea.key}>
                  {labelFor(discoveryOptions, 'durations', idea.duration)} · ~{idea.estimatedHours}{' '}
                  h
                </td>
              ))}
            </Row>
            <Row header="Technology stack">
              {ideas.map((idea) => (
                <td key={idea.key}>{idea.mainTechnologies.join(', ')}</td>
              ))}
            </Row>
            {criteria.map((criterion) => (
              <Row
                key={criterion.value}
                header={
                  <>
                    {criterion.label}
                    <span className="block text-xs font-normal text-muted-foreground">
                      estimate
                    </span>
                  </>
                }
              >
                {ideas.map((idea) => {
                  const rating = byKey
                    .get(idea.key)
                    ?.ratings.find((r) => r.criterion === criterion.value)
                  return (
                    <td key={idea.key}>
                      {rating ? (
                        <div className="grid gap-1">
                          <Score value={rating.score} label={`${idea.title}, ${criterion.label}`} />
                          <span className="text-muted-foreground">{rating.rationale}</span>
                        </div>
                      ) : (
                        <span className="text-muted-foreground">Not rated</span>
                      )}
                    </td>
                  )
                })}
              </Row>
            ))}
            <Row header="Strengths">
              {ideas.map((idea) => (
                <td key={idea.key}>
                  <ul className="list-disc pl-4">
                    {byKey.get(idea.key)?.strengths.map((s) => (
                      <li key={s}>{s}</li>
                    ))}
                  </ul>
                </td>
              ))}
            </Row>
            <Row header="Weaknesses">
              {ideas.map((idea) => (
                <td key={idea.key}>
                  <ul className="list-disc pl-4">
                    {byKey.get(idea.key)?.weaknesses.map((s) => (
                      <li key={s}>{s}</li>
                    ))}
                  </ul>
                </td>
              ))}
            </Row>
          </tbody>
        </table>
      </div>

      {assessment.caveats.length > 0 && (
        <section aria-labelledby="caveats-title" className="text-sm">
          <h2 id="caveats-title" className="mb-1 font-medium">
            Caveats
          </h2>
          <ul className="list-disc pl-5 text-muted-foreground">
            {assessment.caveats.map((c) => (
              <li key={c}>{c}</li>
            ))}
          </ul>
        </section>
      )}
      <RubricPanel criteria={criteria} />
    </div>
  )
}

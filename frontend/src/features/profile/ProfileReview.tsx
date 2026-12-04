import type { Option, ProfileOptions, TechnologyRelation } from '@/api/types'

import type { ProfileDraft } from './draft'

function labelsFor(options: Option[], values: readonly string[]): string[] {
  return options.filter((o) => values.includes(o.value)).map((o) => o.label)
}

function Row({ term, values }: { term: string; values: string[] }) {
  return (
    <div className="grid gap-1 py-3 sm:grid-cols-[12rem_1fr] sm:gap-4">
      <dt className="text-sm font-medium text-muted-foreground">{term}</dt>
      <dd className="text-sm">{values.length > 0 ? values.join(', ') : 'Not specified'}</dd>
    </div>
  )
}

/** Read-only summary of a draft, used as the wizard's final step. */
export function ProfileReview({
  draft,
  options,
}: {
  draft: ProfileDraft
  options: ProfileOptions
}) {
  const tech = (relation: TechnologyRelation) =>
    draft.technologies.filter((t) => t.relation === relation).map((t) => t.name)

  return (
    <dl className="divide-y rounded-lg border px-4">
      <Row
        term="Experience"
        values={labelsFor(
          options.experienceLevels,
          draft.experienceLevel ? [draft.experienceLevel] : [],
        )}
      />
      <Row term="Uses today" values={tech('KNOWN')} />
      <Row term="Interests" values={labelsFor(options.interests, draft.interests)} />
      <Row
        term="Learning goals"
        values={labelsFor(options.learningObjectives, draft.learningObjectives)}
      />
      <Row term="Wants to practice" values={tech('PRACTICE')} />
      <Row term="Wants to learn" values={tech('LEARN')} />
      <Row
        term="Project duration"
        values={labelsFor(
          options.durations,
          draft.preferredDuration ? [draft.preferredDuration] : [],
        )}
      />
      <Row term="Project types" values={labelsFor(options.orientations, draft.orientations)} />
    </dl>
  )
}

import { ClockIcon } from 'lucide-react'
import { Link } from 'react-router'

import type { DiscoveryOptions, IdeaSummary } from '@/api/types'
import { DifficultyBadge, Tag } from '@/components/common/DifficultyBadge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardFooter, CardHeader } from '@/components/ui/card'
import { CompareToggle } from '@/features/explore/CompareTray'
import { FavoriteButton, SaveButton } from '@/features/library/LibraryControls'

import { labelFor } from '../useDiscovery'

export function ProjectCard({
  idea,
  options,
}: {
  idea: IdeaSummary
  options: DiscoveryOptions | undefined
}) {
  const headingId = `idea-${idea.id}`
  return (
    <Card aria-labelledby={headingId} className="gap-4">
      <CardHeader className="gap-2">
        <div className="flex items-center justify-between gap-2">
          <span className="text-xs font-medium text-muted-foreground">#{idea.rank}</span>
          <DifficultyBadge difficulty={idea.difficulty} />
        </div>
        <h3 id={headingId} className="text-lg leading-snug font-semibold">
          {idea.title}
        </h3>
        <p className="text-sm text-muted-foreground">{idea.summary}</p>
      </CardHeader>
      <CardContent className="grid gap-3">
        <div className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
          <span className="inline-flex items-center gap-1">
            <ClockIcon className="size-4" aria-hidden="true" />
            {labelFor(options, 'durations', idea.duration)} · ~{idea.estimatedHours} h
          </span>
          <Tag>{labelFor(options, 'projectTypes', idea.projectType)}</Tag>
        </div>
        {idea.mainTechnologies.length > 0 && (
          <ul className="flex flex-wrap gap-1.5" aria-label="Main technologies">
            {idea.mainTechnologies.map((tech) => (
              <li key={tech} className="rounded-md bg-secondary px-2 py-0.5 text-xs">
                {tech}
              </li>
            ))}
          </ul>
        )}
        <div className="rounded-md bg-accent/50 p-3 text-sm">
          <p className="mb-1 font-medium">Why it matches</p>
          <p className="text-muted-foreground">{idea.matchExplanation}</p>
        </div>
      </CardContent>
      <CardFooter className="mt-auto gap-2">
        <Button asChild>
          <Link to={`/ideas/${idea.id}`} aria-describedby={headingId}>
            View details
          </Link>
        </Button>
        <SaveButton idea={idea} />
        <FavoriteButton idea={idea} />
        <CompareToggle idea={idea} size="sm" />
      </CardFooter>
    </Card>
  )
}

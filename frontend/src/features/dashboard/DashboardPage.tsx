import { useQuery } from '@tanstack/react-query'
import { ArrowRightIcon, CompassIcon, SparklesIcon, StarIcon, UserRoundIcon } from 'lucide-react'
import type * as React from 'react'
import { Link } from 'react-router'

import { ideaApi, queryKeys } from '@/api/endpoints'
import type { IdeaSummary, SavedProject } from '@/api/types'
import { DifficultyBadge } from '@/components/common/DifficultyBadge'
import { EmptyState } from '@/components/common/EmptyState'
import { ErrorState } from '@/components/common/ErrorState'
import { PageHeader } from '@/components/common/PageHeader'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { useSession } from '@/features/auth/useSession'
import { historyTitle, useDiscoveryHistory } from '@/features/discover/history/useHistory'
import { FavoriteButton, SaveButton } from '@/features/library/LibraryControls'
import { useLibraryOptions, useSavedProjects } from '@/features/library/useLibrary'
import { useProfile } from '@/features/profile/useProfile'
import { ProgressBar } from '@/features/roadmap/ProgressBar'

const ACTIVE_PARAMS = { status: ['PLANNED' as const, 'IN_PROGRESS' as const], size: 4 }
const FAVORITE_PARAMS = { favorite: true, size: 4 }
const RECENT_IDEAS = 6
const RECENT_SEARCHES = { size: 5 }

function Widget({
  title,
  to,
  linkLabel,
  children,
}: {
  title: string
  to?: string
  linkLabel?: string
  children: React.ReactNode
}) {
  const id = `widget-${title.toLowerCase().replace(/[^a-z]+/g, '-')}`
  return (
    <section aria-labelledby={id} className="grid content-start gap-3">
      <div className="flex items-baseline justify-between gap-2">
        <h2 id={id} className="text-lg font-semibold">
          {title}
        </h2>
        {to && (
          <Link
            to={to}
            className="inline-flex items-center gap-1 text-sm text-primary underline-offset-4 hover:underline"
          >
            {linkLabel} <ArrowRightIcon className="size-3.5" aria-hidden="true" />
          </Link>
        )}
      </div>
      {children}
    </section>
  )
}

function Muted({ children }: { children: React.ReactNode }) {
  return (
    <p className="rounded-lg border border-dashed p-4 text-sm text-muted-foreground">{children}</p>
  )
}

function ProjectRow({ project, statusLabel }: { project: SavedProject; statusLabel: string }) {
  return (
    <li>
      <Card className="flex-row items-center justify-between gap-3 px-4 py-3">
        <div className="grid min-w-0 gap-1">
          <Link to={`/ideas/${project.ideaId}`} className="truncate font-medium hover:underline">
            {project.idea.title}
          </Link>
          <div className="flex items-center gap-2 text-xs text-muted-foreground">
            <span className="rounded-full border px-2 py-0.5">{statusLabel}</span>
            <DifficultyBadge difficulty={project.idea.difficulty} />
          </div>
          {project.roadmap && (
            <div className="flex items-center gap-2 text-xs text-muted-foreground">
              <ProgressBar
                percent={project.roadmap.percent}
                label={`${project.idea.title} progress`}
                className="w-32"
              />
              <span>
                {project.roadmap.percent}% · {project.roadmap.doneTasks}/
                {project.roadmap.totalTasks} tasks
              </span>
            </div>
          )}
        </div>
        {project.roadmap && (
          <Button asChild size="sm" variant="outline" className="shrink-0">
            <Link
              to={`/ideas/${project.ideaId}/roadmap`}
              aria-label={`Continue ${project.idea.title}`}
            >
              Continue
            </Link>
          </Button>
        )}
        {project.favorite && (
          <StarIcon
            className="size-4 shrink-0 fill-amber-400 text-amber-500"
            aria-label="Favorite"
          />
        )}
      </Card>
    </li>
  )
}

function IdeaRow({ idea }: { idea: IdeaSummary }) {
  return (
    <li>
      <Card className="flex-row items-center justify-between gap-3 px-4 py-3">
        <div className="grid min-w-0 gap-1">
          <Link to={`/ideas/${idea.id}`} className="truncate font-medium hover:underline">
            {idea.title}
          </Link>
          <p className="line-clamp-1 text-xs text-muted-foreground">{idea.summary}</p>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          <FavoriteButton idea={idea} />
          <SaveButton idea={idea} size="sm" />
        </div>
      </Card>
    </li>
  )
}

export function DashboardPage() {
  const { data: me } = useSession()
  const profile = useProfile()
  const statusOptions = useLibraryOptions()
  const active = useSavedProjects(ACTIVE_PARAMS)
  const favorites = useSavedProjects(FAVORITE_PARAMS)
  const recentIdeas = useQuery({
    queryKey: queryKeys.recentIdeas(RECENT_IDEAS),
    queryFn: ({ signal }) => ideaApi.recent(RECENT_IDEAS, signal),
  })
  const history = useDiscoveryHistory(RECENT_SEARCHES)

  const firstName = me?.displayName.split(' ')[0] ?? 'there'
  const hasProfile = Boolean(profile.data)
  const statusLabel = (value: string) =>
    statusOptions.data?.statuses.find((s) => s.value === value)?.label ?? value

  const loading =
    active.isPending || favorites.isPending || recentIdeas.isPending || history.isPending
  const isNewUser =
    !loading &&
    (recentIdeas.data?.totalItems ?? 0) === 0 &&
    (history.data?.totalItems ?? 0) === 0 &&
    (active.data?.totalItems ?? 0) === 0 &&
    (favorites.data?.totalItems ?? 0) === 0

  const header = (
    <PageHeader
      title={`Welcome, ${firstName}`}
      description="Your active projects, favorites and recent discoveries."
      actions={
        <Button asChild>
          <Link to="/discover">
            <CompassIcon /> Discover projects
          </Link>
        </Button>
      }
    />
  )

  if (loading) {
    return (
      <div className="grid gap-8" aria-busy="true">
        {header}
        <div className="grid gap-6 lg:grid-cols-2">
          <Card className="h-48 animate-pulse" />
          <Card className="h-48 animate-pulse" />
        </div>
      </div>
    )
  }

  const failed = [active, favorites, recentIdeas, history].find((q) => q.isError)
  if (failed) {
    return (
      <div className="grid gap-8">
        {header}
        <div className="flex justify-center rounded-xl border p-8">
          <ErrorState
            title="Couldn't load your dashboard"
            message={failed.error?.message}
            onRetry={() =>
              [active, favorites, recentIdeas, history].forEach((q) => void q.refetch())
            }
          />
        </div>
      </div>
    )
  }

  if (isNewUser) {
    return (
      <div className="grid gap-8">
        {header}
        <EmptyState
          icon={SparklesIcon}
          title="Your workspace is empty"
          description={
            hasProfile
              ? 'Your profile is ready. Discover a project worth building; saved ideas, active projects and recent searches will show up here.'
              : 'Tell DevForge about your skills and goals, then discover a project worth building. Saved ideas, active projects and recent searches will show up here.'
          }
          action={
            <div className="flex flex-wrap justify-center gap-2">
              <Button asChild>
                <Link to="/discover">
                  <CompassIcon /> Discover projects
                </Link>
              </Button>
              {!profile.isPending && (
                <Button asChild variant="outline">
                  <Link to={hasProfile ? '/profile' : '/onboarding'}>
                    <UserRoundIcon /> {hasProfile ? 'Review your profile' : 'Set up your profile'}
                  </Link>
                </Button>
              )}
            </div>
          }
        />
      </div>
    )
  }

  return (
    <div className="grid gap-8">
      {header}
      <div className="grid gap-8 lg:grid-cols-2">
        <Widget title="Active projects" to="/projects" linkLabel="My Projects">
          {active.data?.items.length ? (
            <ul className="grid gap-2">
              {active.data.items.map((p) => (
                <ProjectRow key={p.ideaId} project={p} statusLabel={statusLabel(p.status)} />
              ))}
            </ul>
          ) : (
            <Muted>
              No active projects. Create a roadmap for a saved idea, or set it to “Planned” or “In
              progress”, to track it here.
            </Muted>
          )}
        </Widget>

        <Widget title="Favorites" to="/saved?view=favorites" linkLabel="All favorites">
          {favorites.data?.items.length ? (
            <ul className="grid gap-2">
              {favorites.data.items.map((p) => (
                <ProjectRow key={p.ideaId} project={p} statusLabel={statusLabel(p.status)} />
              ))}
            </ul>
          ) : (
            <Muted>Star an idea to keep it at hand here.</Muted>
          )}
        </Widget>

        <Widget title="Recent ideas">
          {recentIdeas.data?.items.length ? (
            <ul className="grid gap-2">
              {recentIdeas.data.items.map((idea) => (
                <IdeaRow key={idea.id} idea={idea} />
              ))}
            </ul>
          ) : (
            <Muted>Ideas from your searches and generations will appear here.</Muted>
          )}
        </Widget>

        <Widget title="Recent searches" to="/discover" linkLabel="Discover">
          {history.data?.items.length ? (
            <ul className="grid gap-2">
              {history.data.items.map((item) => (
                <li key={item.id}>
                  <Link
                    to={`/discover?mode=${item.mode === 'GENERATE' ? 'generate' : 'search'}&request=${item.id}`}
                    className="block rounded-lg border px-4 py-3 text-sm hover:bg-accent"
                  >
                    <span className="line-clamp-1 font-medium">{historyTitle(item)}</span>
                    <span className="text-xs text-muted-foreground">
                      {item.status === 'FAILED'
                        ? 'Failed'
                        : item.status === 'SUCCEEDED'
                          ? `${item.ideaCount} ideas`
                          : 'Running…'}
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          ) : (
            <Muted>Your searches and generations will appear here.</Muted>
          )}
        </Widget>
      </div>
    </div>
  )
}

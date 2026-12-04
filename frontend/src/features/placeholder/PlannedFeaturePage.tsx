import { ConstructionIcon } from 'lucide-react'

import { EmptyState } from '@/components/common/EmptyState'
import { PageHeader } from '@/components/common/PageHeader'

/**
 * Navigation target for areas delivered in later milestones. It says so honestly instead of
 * showing mock data.
 */
export function PlannedFeaturePage({
  title,
  description,
  milestone,
}: {
  title: string
  description: string
  milestone: string
}) {
  return (
    <div className="grid gap-8">
      <PageHeader title={title} description={description} />
      <EmptyState
        icon={ConstructionIcon}
        title="Coming in a later release"
        description={`This area is part of ${milestone} on the DevForge roadmap.`}
      />
    </div>
  )
}

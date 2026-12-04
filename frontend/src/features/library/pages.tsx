import { BookmarkIcon, FolderKanbanIcon } from 'lucide-react'

import { LibraryPage, type LibraryView } from './LibraryPage'

const SAVED_VIEWS: LibraryView[] = [
  { value: 'ideas', label: 'Ideas', statuses: ['IDEA'] },
  { value: 'favorites', label: 'Favorites', favorite: true },
  { value: 'all', label: 'All saved' },
]

const PROJECT_VIEWS: LibraryView[] = [
  { value: 'active', label: 'All projects', statuses: ['PLANNED', 'IN_PROGRESS', 'COMPLETED'] },
  { value: 'planned', label: 'Planned', statuses: ['PLANNED'] },
  { value: 'in-progress', label: 'In progress', statuses: ['IN_PROGRESS'] },
  { value: 'completed', label: 'Completed', statuses: ['COMPLETED'] },
  { value: 'archived', label: 'Archived', statuses: ['ARCHIVED'] },
]

/** `/saved`: ideas you kept but have not started, plus favorites. */
export function SavedIdeasPage() {
  return (
    <LibraryPage
      title="Saved Ideas"
      description="Ideas you saved for later, and your favorites."
      views={SAVED_VIEWS}
      empty={{
        icon: BookmarkIcon,
        title: 'No saved ideas here yet',
        description:
          'Save ideas from your discovery results to compare them later. Move one to “Planned” when you decide to build it.',
      }}
    />
  )
}

/** `/projects`: saved ideas you are planning, building or have finished. */
export function MyProjectsPage() {
  return (
    <LibraryPage
      title="My Projects"
      description="Projects you are planning, building or have completed."
      views={PROJECT_VIEWS}
      empty={{
        icon: FolderKanbanIcon,
        title: 'No projects in this view',
        description: 'Set a saved idea’s status to Planned or In progress and it shows up here.',
      }}
    />
  )
}

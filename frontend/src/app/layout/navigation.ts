import {
  BookmarkIcon,
  CompassIcon,
  FolderKanbanIcon,
  LayoutDashboardIcon,
  type LucideIcon,
  SettingsIcon,
  UserRoundIcon,
} from 'lucide-react'

export interface NavItem {
  to: string
  label: string
  icon: LucideIcon
}

export const primaryNav: NavItem[] = [
  { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboardIcon },
  { to: '/discover', label: 'Discover Projects', icon: CompassIcon },
  { to: '/projects', label: 'My Projects', icon: FolderKanbanIcon },
  { to: '/saved', label: 'Saved Ideas', icon: BookmarkIcon },
]

export const secondaryNav: NavItem[] = [
  { to: '/profile', label: 'Developer Profile', icon: UserRoundIcon },
  { to: '/settings', label: 'Settings', icon: SettingsIcon },
]

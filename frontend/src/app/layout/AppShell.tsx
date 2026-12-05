import { MenuIcon } from 'lucide-react'
import { useState } from 'react'
import { NavLink, Outlet } from 'react-router'

import { CompareTray } from '@/features/explore/CompareTray'
import { useCompareTray } from '@/features/explore/compareStore'
import { VerifyEmailBanner } from '@/features/auth/VerifyEmailBanner'

import { Logo } from '@/components/common/Logo'
import { Button } from '@/components/ui/button'
import { Sheet, SheetContent, SheetTrigger } from '@/components/ui/sheet'
import { useServerThemeSync } from '@/features/settings/useSettings'
import { cn } from '@/lib/utils'

import { type NavItem, primaryNav, secondaryNav } from './navigation'
import { ThemeMenu } from './ThemeMenu'
import { UserMenu } from './UserMenu'

function NavList({
  items,
  label,
  onNavigate,
}: {
  items: NavItem[]
  label: string
  onNavigate?: () => void
}) {
  return (
    <ul className="grid gap-1" aria-label={label}>
      {items.map(({ to, label: text, icon: Icon }) => (
        <li key={to}>
          <NavLink
            to={to}
            onClick={onNavigate}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-3 rounded-md px-3 py-2 text-sm font-medium transition-colors outline-none focus-visible:ring-[3px] focus-visible:ring-ring/50',
                isActive
                  ? 'bg-accent text-accent-foreground'
                  : 'text-muted-foreground hover:bg-accent/60 hover:text-foreground',
              )
            }
          >
            <Icon className="size-4" aria-hidden="true" />
            {text}
          </NavLink>
        </li>
      ))}
    </ul>
  )
}

function SidebarContent({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <nav className="flex h-full flex-col gap-6" aria-label="Main">
      <div className="px-3 pt-1">
        <Logo />
      </div>
      <NavList items={primaryNav} label="Workspace" onNavigate={onNavigate} />
      <div className="mt-auto">
        <NavList items={secondaryNav} label="Account" onNavigate={onNavigate} />
      </div>
    </nav>
  )
}

export function AppShell() {
  useServerThemeSync()
  const [mobileOpen, setMobileOpen] = useState(false)
  const compareItems = useCompareTray()

  return (
    <div className="flex min-h-svh">
      <a
        href="#main"
        className="sr-only z-50 rounded-md bg-background px-3 py-2 focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        Skip to content
      </a>
      <aside className="hidden w-64 shrink-0 border-r bg-sidebar p-4 lg:block">
        <div className="sticky top-4 h-[calc(100svh-2rem)]">
          <SidebarContent />
        </div>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-14 items-center gap-2 border-b bg-background/80 px-4 backdrop-blur">
          <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
            <SheetTrigger asChild>
              <Button
                variant="ghost"
                size="icon"
                className="lg:hidden"
                aria-label="Open navigation"
              >
                <MenuIcon />
              </Button>
            </SheetTrigger>
            <SheetContent title="Navigation">
              <SidebarContent onNavigate={() => setMobileOpen(false)} />
            </SheetContent>
          </Sheet>
          <div className="lg:hidden">
            <Logo />
          </div>
          <div className="ml-auto flex items-center gap-1">
            <ThemeMenu />
            <UserMenu />
          </div>
        </header>
        <main
          id="main"
          className={cn(
            'mx-auto w-full max-w-6xl flex-1 p-4 sm:p-6 lg:p-8',
            compareItems.length > 0 && 'pb-28 sm:pb-28 lg:pb-28',
          )}
        >
          <VerifyEmailBanner />
          <Outlet />
        </main>
        <CompareTray />
      </div>
    </div>
  )
}

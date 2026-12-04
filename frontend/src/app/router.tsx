import { createBrowserRouter, Navigate, type RouteObject } from 'react-router'

import { RedirectIfAuthenticated, RequireAuth, RequireOnboarding } from '@/features/auth/guards'
import { LoginPage } from '@/features/auth/LoginPage'
import { RegisterPage } from '@/features/auth/RegisterPage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { DiscoverPage } from '@/features/discover/DiscoverPage'
import { IdeaDetailPage } from '@/features/ideas/IdeaDetailPage'
import { ExplorationPage } from '@/features/explore/ExplorationPage'
import { MyProjectsPage, SavedIdeasPage } from '@/features/library/pages'
import { MentorPage } from '@/features/mentor/MentorPage'
import { RoadmapPage } from '@/features/roadmap/RoadmapPage'
import { OnboardingPage } from '@/features/onboarding/OnboardingPage'
import { ProfilePage } from '@/features/profile/ProfilePage'
import { SettingsPage } from '@/features/settings/SettingsPage'

import { AppShell } from './layout/AppShell'
import { RouteError } from './RouteError'

export const routes: RouteObject[] = [
  {
    errorElement: <RouteError />,
    children: [
      {
        element: <RedirectIfAuthenticated />,
        children: [
          { path: '/login', element: <LoginPage /> },
          { path: '/register', element: <RegisterPage /> },
        ],
      },
      {
        element: <RequireAuth />,
        children: [
          { path: '/onboarding', element: <OnboardingPage /> },
          {
            element: <RequireOnboarding />,
            children: [
              {
                element: <AppShell />,
                errorElement: <RouteError />,
                children: [
                  { index: true, element: <Navigate to="/dashboard" replace /> },
                  { path: '/dashboard', element: <DashboardPage /> },
                  { path: '/discover', element: <DiscoverPage /> },
                  { path: '/ideas/:ideaId', element: <IdeaDetailPage /> },
                  { path: '/ideas/:ideaId/roadmap', element: <RoadmapPage /> },
                  { path: '/ideas/:ideaId/mentor', element: <MentorPage /> },
                  { path: '/explorations/:explorationId', element: <ExplorationPage /> },
                  { path: '/projects', element: <MyProjectsPage /> },
                  { path: '/saved', element: <SavedIdeasPage /> },
                  { path: '/profile', element: <ProfilePage /> },
                  { path: '/settings', element: <SettingsPage /> },
                  { path: '*', element: <RouteError notFound /> },
                ],
              },
            ],
          },
        ],
      },
    ],
  },
]

export const router = createBrowserRouter(routes)

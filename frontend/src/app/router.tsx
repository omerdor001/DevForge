import { createBrowserRouter, Navigate, type RouteObject } from 'react-router'

import { RedirectIfAuthenticated, RequireAuth, RequireOnboarding } from '@/features/auth/guards'

import { AppShell } from './layout/AppShell'
import { RouteError } from './RouteError'

/**
 * Feature pages are code-split: each loads its own chunk on first visit, so the sign-in screens
 * and the app shell stay small. Even the sign-in pages are split, because they bring the form and
 * validation libraries that most other screens do not need.
 */
const page = (load: () => Promise<{ Component: React.ComponentType }>) => ({ lazy: load })

export const routes: RouteObject[] = [
  {
    errorElement: <RouteError />,
    children: [
      {
        element: <RedirectIfAuthenticated />,
        children: [
          {
            path: '/login',
            ...page(async () => ({
              Component: (await import('@/features/auth/LoginPage')).LoginPage,
            })),
          },
          {
            path: '/register',
            ...page(async () => ({
              Component: (await import('@/features/auth/RegisterPage')).RegisterPage,
            })),
          },
          {
            path: '/forgot-password',
            ...page(async () => ({
              Component: (await import('@/features/auth/ForgotPasswordPage')).ForgotPasswordPage,
            })),
          },
        ],
      },
      // Email links: they work whether or not the browser that opens them is signed in.
      {
        path: '/verify-email',
        ...page(async () => ({
          Component: (await import('@/features/auth/VerifyEmailPage')).VerifyEmailPage,
        })),
      },
      {
        path: '/reset-password',
        ...page(async () => ({
          Component: (await import('@/features/auth/ResetPasswordPage')).ResetPasswordPage,
        })),
      },
      {
        element: <RequireAuth />,
        children: [
          {
            path: '/onboarding',
            ...page(async () => ({
              Component: (await import('@/features/onboarding/OnboardingPage')).OnboardingPage,
            })),
          },
          {
            element: <RequireOnboarding />,
            children: [
              {
                element: <AppShell />,
                errorElement: <RouteError />,
                children: [
                  { index: true, element: <Navigate to="/dashboard" replace /> },
                  {
                    path: '/dashboard',
                    ...page(async () => ({
                      Component: (await import('@/features/dashboard/DashboardPage')).DashboardPage,
                    })),
                  },
                  {
                    path: '/discover',
                    ...page(async () => ({
                      Component: (await import('@/features/discover/DiscoverPage')).DiscoverPage,
                    })),
                  },
                  {
                    path: '/ideas/:ideaId',
                    ...page(async () => ({
                      Component: (await import('@/features/ideas/IdeaDetailPage')).IdeaDetailPage,
                    })),
                  },
                  {
                    path: '/ideas/:ideaId/roadmap',
                    ...page(async () => ({
                      Component: (await import('@/features/roadmap/RoadmapPage')).RoadmapPage,
                    })),
                  },
                  {
                    path: '/ideas/:ideaId/mentor',
                    ...page(async () => ({
                      Component: (await import('@/features/mentor/MentorPage')).MentorPage,
                    })),
                  },
                  {
                    path: '/explorations/:explorationId',
                    ...page(async () => ({
                      Component: (await import('@/features/explore/ExplorationPage'))
                        .ExplorationPage,
                    })),
                  },
                  {
                    path: '/projects',
                    ...page(async () => ({
                      Component: (await import('@/features/library/pages')).MyProjectsPage,
                    })),
                  },
                  {
                    path: '/saved',
                    ...page(async () => ({
                      Component: (await import('@/features/library/pages')).SavedIdeasPage,
                    })),
                  },
                  {
                    path: '/profile',
                    ...page(async () => ({
                      Component: (await import('@/features/profile/ProfilePage')).ProfilePage,
                    })),
                  },
                  {
                    path: '/settings',
                    ...page(async () => ({
                      Component: (await import('@/features/settings/SettingsPage')).SettingsPage,
                    })),
                  },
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

import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'

import type { ProfileOptions } from '@/api/types'
import { ErrorState } from '@/components/common/ErrorState'
import { FormAlert } from '@/components/common/FormAlert'
import { FullPageSpinner } from '@/components/common/FullPageSpinner'
import { Logo } from '@/components/common/Logo'
import { Button } from '@/components/ui/button'
import {
  draftFromProfile,
  emptyDraft,
  type ProfileDraft,
  toRequest,
} from '@/features/profile/draft'
import { ProfileReview } from '@/features/profile/ProfileReview'
import { profileSections } from '@/features/profile/sections'
import {
  useProfile,
  useProfileOptions,
  useSaveProfile,
  useSkipOnboarding,
} from '@/features/profile/useProfile'

export function OnboardingPage() {
  const options = useProfileOptions()
  const profile = useProfile()

  if (options.isError || profile.isError) {
    return (
      <div className="flex min-h-svh items-center justify-center p-6">
        <ErrorState
          message="We couldn't load the onboarding form."
          onRetry={() => {
            void options.refetch()
            void profile.refetch()
          }}
        />
      </div>
    )
  }
  if (options.isPending || profile.isPending) return <FullPageSpinner label="Loading" />

  return (
    <OnboardingWizard
      options={options.data}
      initial={profile.data ? draftFromProfile(profile.data) : emptyDraft}
    />
  )
}

const REVIEW_STEP = profileSections.length

function OnboardingWizard({
  options,
  initial,
}: {
  options: ProfileOptions
  initial: ProfileDraft
}) {
  const navigate = useNavigate()
  const save = useSaveProfile()
  const skip = useSkipOnboarding()
  const [step, setStep] = useState(0)
  const [draft, setDraft] = useState(initial)
  const headingRef = useRef<HTMLHeadingElement>(null)

  // Move focus to the new step's heading so keyboard and screen-reader users follow along.
  const firstRender = useRef(true)
  useEffect(() => {
    if (firstRender.current) {
      firstRender.current = false
      return
    }
    headingRef.current?.focus()
  }, [step])

  const totalSteps = profileSections.length + 1
  const section = profileSections[step]
  const isReview = step === REVIEW_STEP
  const needsExperience = section?.id === 'experience' && !draft.experienceLevel
  const request = toRequest(draft)

  const finish = () => {
    if (!request) return
    save.mutate(request, {
      onSuccess: () => {
        toast.success('Profile saved. Recommendations will be tailored to you.')
        void navigate('/dashboard', { replace: true })
      },
    })
  }

  const skipForNow = () =>
    skip.mutate(undefined, { onSuccess: () => void navigate('/dashboard', { replace: true }) })

  return (
    <div className="flex min-h-svh flex-col bg-muted/40">
      <header className="flex items-center justify-between gap-4 border-b bg-background px-4 py-3 sm:px-8">
        <Logo />
        <Button variant="ghost" onClick={skipForNow} disabled={skip.isPending}>
          Skip for now
        </Button>
      </header>

      <main className="mx-auto flex w-full max-w-3xl flex-1 flex-col gap-6 p-4 sm:p-8">
        <div className="grid gap-2">
          <p className="text-sm text-muted-foreground">
            Step {step + 1} of {totalSteps}
          </p>
          <div
            role="progressbar"
            aria-label="Onboarding progress"
            aria-valuemin={1}
            aria-valuemax={totalSteps}
            aria-valuenow={step + 1}
            className="h-1.5 overflow-hidden rounded-full bg-secondary"
          >
            <div
              className="h-full bg-primary transition-all"
              style={{ width: `${((step + 1) / totalSteps) * 100}%` }}
            />
          </div>
        </div>

        <section className="grid gap-6 rounded-xl border bg-card p-6 shadow-sm">
          <div className="grid gap-1">
            <h1 ref={headingRef} tabIndex={-1} className="text-2xl font-semibold outline-none">
              {isReview ? 'Review your profile' : section?.title}
            </h1>
            <p className="text-sm text-muted-foreground">
              {isReview
                ? 'You can change any of this later from your Developer Profile.'
                : section?.description}
            </p>
          </div>

          {save.isError && <FormAlert>{save.error.message}</FormAlert>}
          {skip.isError && <FormAlert>{skip.error.message}</FormAlert>}

          {isReview ? (
            <ProfileReview draft={draft} options={options} />
          ) : (
            section && (
              <section.Editor
                draft={draft}
                options={options}
                onChange={(patch) => setDraft((current) => ({ ...current, ...patch }))}
              />
            )
          )}
        </section>

        <footer className="flex items-center justify-between gap-2">
          <Button variant="outline" onClick={() => setStep(step - 1)} disabled={step === 0}>
            Back
          </Button>
          <div className="flex items-center gap-3">
            {needsExperience && (
              <p className="text-sm text-muted-foreground">Choose a level to continue.</p>
            )}
            {isReview ? (
              <Button onClick={finish} disabled={!request || save.isPending}>
                {save.isPending ? 'Saving…' : 'Finish'}
              </Button>
            ) : (
              <Button onClick={() => setStep(step + 1)} disabled={needsExperience}>
                Next
              </Button>
            )}
          </div>
        </footer>
      </main>
    </div>
  )
}

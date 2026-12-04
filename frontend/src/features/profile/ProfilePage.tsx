import { UserRoundIcon } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router'
import { toast } from 'sonner'

import type { Profile, ProfileOptions } from '@/api/types'
import { EmptyState } from '@/components/common/EmptyState'
import { ErrorState } from '@/components/common/ErrorState'
import { FormAlert } from '@/components/common/FormAlert'
import { PageHeader } from '@/components/common/PageHeader'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'

import { draftFromProfile, draftsEqual, toRequest } from './draft'
import { profileSections } from './sections'
import { useProfile, useProfileOptions, useSaveProfile } from './useProfile'

export function ProfilePage() {
  const profile = useProfile()
  const options = useProfileOptions()

  const header = (
    <PageHeader
      title="Developer Profile"
      description="Your experience, skills and goals. DevForge uses this to tailor recommendations."
    />
  )

  if (profile.isError || options.isError) {
    return (
      <div className="grid gap-8">
        {header}
        <ErrorState
          message="We couldn't load your profile."
          onRetry={() => {
            void profile.refetch()
            void options.refetch()
          }}
        />
      </div>
    )
  }
  if (profile.isPending || options.isPending) {
    return (
      <div className="grid gap-8" aria-busy="true">
        {header}
        <Card className="h-48 animate-pulse" />
        <Card className="h-64 animate-pulse" />
      </div>
    )
  }
  if (!profile.data) {
    return (
      <div className="grid gap-8">
        {header}
        <EmptyState
          icon={UserRoundIcon}
          title="You haven't set up a profile yet"
          description="A profile takes about two minutes and makes project recommendations match your skills, interests and available time."
          action={
            <Button asChild>
              <Link to="/onboarding">Create your profile</Link>
            </Button>
          }
        />
      </div>
    )
  }

  return (
    <div className="grid gap-8">
      {header}
      {/* Re-key on save so the editor re-initialises from the stored profile. */}
      <ProfileEditor key={profile.data.updatedAt} profile={profile.data} options={options.data} />
    </div>
  )
}

function ProfileEditor({ profile, options }: { profile: Profile; options: ProfileOptions }) {
  const saved = draftFromProfile(profile)
  const [draft, setDraft] = useState(saved)
  const save = useSaveProfile()
  const dirty = !draftsEqual(draft, saved)
  const request = toRequest(draft)

  const submit = () => {
    if (!request) return
    save.mutate(request, {
      onSuccess: () => toast.success('Profile saved'),
    })
  }

  return (
    <>
      {profileSections.map(({ id, title, description, Editor }) => (
        <Card key={id} aria-labelledby={`profile-${id}`}>
          <CardHeader>
            <CardTitle id={`profile-${id}`}>{title}</CardTitle>
            <CardDescription>{description}</CardDescription>
          </CardHeader>
          <CardContent>
            <Editor
              draft={draft}
              options={options}
              onChange={(patch) => setDraft((current) => ({ ...current, ...patch }))}
            />
          </CardContent>
        </Card>
      ))}

      <div className="sticky bottom-4 z-20 flex flex-wrap items-center justify-end gap-3 rounded-xl border bg-background/95 p-3 shadow-lg backdrop-blur">
        {save.isError && <FormAlert>{save.error.message}</FormAlert>}
        <p className="mr-auto text-sm text-muted-foreground" aria-live="polite">
          {dirty ? 'You have unsaved changes.' : 'All changes saved.'}
        </p>
        <Button
          variant="outline"
          onClick={() => setDraft(saved)}
          disabled={!dirty || save.isPending}
        >
          Discard
        </Button>
        <Button onClick={submit} disabled={!dirty || !request || save.isPending}>
          {save.isPending ? 'Saving…' : 'Save changes'}
        </Button>
      </div>
    </>
  )
}

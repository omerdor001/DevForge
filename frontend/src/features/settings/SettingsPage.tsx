import { useState } from 'react'
import { toast } from 'sonner'

import type { DiscoveryMode, Settings, Theme } from '@/api/types'
import { useTheme } from '@/app/theme'
import { ErrorState } from '@/components/common/ErrorState'
import { PageHeader } from '@/components/common/PageHeader'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Label } from '@/components/ui/label'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { useSession } from '@/features/auth/useSession'

import { ChangePasswordCard, DeleteAccountCard } from './AccountSecurity'

import { useSettings, useUpdateSettings } from './useSettings'

const themeOptions: { value: Theme; label: string }[] = [
  { value: 'LIGHT', label: 'Light' },
  { value: 'DARK', label: 'Dark' },
  { value: 'SYSTEM', label: 'Match my system' },
]

const modeOptions: { value: DiscoveryMode; label: string; description: string }[] = [
  { value: 'SEARCH', label: 'Search', description: 'Start from a free-text description.' },
  { value: 'GENERATE', label: 'Generate', description: 'Start from the guided wizard.' },
]

function OptionGroup<T extends string>({
  name,
  value,
  onChange,
  options,
}: {
  name: string
  value: T
  onChange: (value: T) => void
  options: { value: T; label: string; description?: string }[]
}) {
  return (
    <RadioGroup value={value} onValueChange={(v) => onChange(v as T)} aria-label={name}>
      {options.map((option) => {
        const id = `${name}-${option.value}`
        return (
          <div key={option.value} className="flex items-start gap-3">
            <RadioGroupItem id={id} value={option.value} className="mt-0.5" />
            <Label htmlFor={id} className="grid gap-1 font-normal">
              <span className="font-medium">{option.label}</span>
              {option.description && (
                <span className="text-muted-foreground">{option.description}</span>
              )}
            </Label>
          </div>
        )
      })}
    </RadioGroup>
  )
}

export function SettingsPage() {
  const settings = useSettings()
  const { data: me } = useSession()

  return (
    <div className="grid gap-8">
      <PageHeader title="Settings" description="Personalise how DevForge looks and behaves." />

      {settings.isError ? (
        <ErrorState message={settings.error.message} onRetry={() => void settings.refetch()} />
      ) : settings.data ? (
        // Keyed by the saved values so the form re-initialises if they change elsewhere.
        <PreferencesForm
          key={`${settings.data.theme}-${settings.data.defaultDiscoveryMode}`}
          saved={settings.data}
        />
      ) : (
        <Card aria-busy="true" className="h-64 animate-pulse" />
      )}

      <section aria-labelledby="account-heading" className="grid gap-4">
        <div className="grid gap-1">
          <h2 id="account-heading" className="text-lg font-semibold">
            Account
          </h2>
          <p className="text-sm text-muted-foreground">Signed in as {me?.email}</p>
        </div>
        <ChangePasswordCard />
        <DeleteAccountCard />
      </section>
    </div>
  )
}

function PreferencesForm({ saved }: { saved: Settings }) {
  const update = useUpdateSettings()
  const { setTheme } = useTheme()
  const [theme, setThemeChoice] = useState<Theme>(saved.theme)
  const [mode, setMode] = useState<DiscoveryMode>(saved.defaultDiscoveryMode)

  const dirty = saved.theme !== theme || saved.defaultDiscoveryMode !== mode

  const save = () =>
    update.mutate(
      { theme, defaultDiscoveryMode: mode },
      {
        onSuccess: (result) => {
          setTheme(result.theme)
          toast.success('Settings saved')
        },
        onError: (error) => toast.error(error.message),
      },
    )

  return (
    <Card>
      <CardHeader>
        <CardTitle>Preferences</CardTitle>
        <CardDescription>Saved to your account and applied on every device.</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-8 sm:grid-cols-2">
        <fieldset className="grid gap-3">
          <legend className="mb-3 text-sm font-semibold">Theme</legend>
          <OptionGroup
            name="theme"
            value={theme}
            onChange={setThemeChoice}
            options={themeOptions}
          />
        </fieldset>
        <fieldset className="grid gap-3">
          <legend className="mb-3 text-sm font-semibold">Default discovery mode</legend>
          <OptionGroup
            name="discovery-mode"
            value={mode}
            onChange={setMode}
            options={modeOptions}
          />
        </fieldset>
      </CardContent>
      <CardFooter className="justify-end">
        <Button onClick={save} disabled={!dirty || update.isPending}>
          {update.isPending ? 'Saving…' : 'Save changes'}
        </Button>
      </CardFooter>
    </Card>
  )
}

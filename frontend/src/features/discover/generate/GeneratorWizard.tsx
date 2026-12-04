import { WandSparklesIcon } from 'lucide-react'
import { useId, useState } from 'react'
import type * as React from 'react'

import type { DiscoveryOptions, MustInclude, Option, WizardConfig } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { toggleValue } from '@/features/profile/draft'
import { ChipToggleGroup } from '@/features/profile/editors/ChipToggleGroup'
import { OptionCards } from '@/features/profile/editors/OptionCards'

import type { DiscoveryAction } from '../useDiscovery'

const AI = 'AI'
const aiOption = { value: AI, label: 'Let AI recommend', description: 'Pick what fits best.' }

export const emptyConfig: WizardConfig = { mustInclude: [] }

/** A single-choice field where "Let AI recommend" maps to `undefined` in the config. */
function Choice<K extends keyof WizardConfig>({
  name,
  label,
  options,
  config,
  field,
  onChange,
  columns = 2,
}: {
  name: string
  label: string
  options: Option[]
  config: WizardConfig
  field: K
  onChange: (config: WizardConfig) => void
  columns?: 2 | 3
}) {
  const value = (config[field] as string | undefined | null) ?? AI
  return (
    <fieldset className="grid gap-3">
      <legend className="mb-3 text-sm font-semibold">{label}</legend>
      <OptionCards
        name={name}
        label={label}
        columns={columns}
        options={[aiOption, ...options]}
        value={value}
        onChange={(next) =>
          onChange({ ...config, [field]: next === AI ? undefined : next } as WizardConfig)
        }
      />
    </fieldset>
  )
}

interface Step {
  title: string
  description: string
  render: (props: {
    config: WizardConfig
    onChange: (config: WizardConfig) => void
    options: DiscoveryOptions
  }) => React.ReactNode
}

const steps: Step[] = [
  {
    title: 'Difficulty & time',
    description: 'How challenging should it be, and how long can you spend?',
    render: ({ config, onChange, options }) => (
      <div className="grid gap-8">
        <Choice
          name="difficulty"
          label="Difficulty"
          options={options.difficulties}
          config={config}
          field="difficulty"
          onChange={onChange}
          columns={3}
        />
        <Choice
          name="duration"
          label="Project duration"
          options={options.durations}
          config={config}
          field="duration"
          onChange={onChange}
          columns={3}
        />
      </div>
    ),
  },
  {
    title: 'Project type & size',
    description: 'What kind of software do you want to end up with?',
    render: ({ config, onChange, options }) => (
      <div className="grid gap-8">
        <Choice
          name="type"
          label="Project type"
          options={options.projectTypes}
          config={config}
          field="projectType"
          onChange={onChange}
          columns={3}
        />
        <Choice
          name="complexity"
          label="Project complexity"
          options={options.complexities}
          config={config}
          field="complexity"
          onChange={onChange}
          columns={3}
        />
      </div>
    ),
  },
  {
    title: 'Technology',
    description: 'Stick with what you know, or use this project to learn?',
    render: ({ config, onChange, options }) => (
      <Choice
        name="tech"
        label="Technology preference"
        options={options.technologyPreferences}
        config={config}
        field="technologyPreference"
        onChange={onChange}
      />
    ),
  },
  {
    title: 'Additional preferences',
    description: 'Optional extras. Leave anything you do not care about.',
    render: ({ config, onChange, options }) => (
      <ExtrasStep config={config} onChange={onChange} options={options} />
    ),
  },
]

function ExtrasStep({
  config,
  onChange,
  options,
}: {
  config: WizardConfig
  onChange: (config: WizardConfig) => void
  options: DiscoveryOptions
}) {
  const freeTextId = useId()
  return (
    <div className="grid gap-8">
      <Choice
        name="team"
        label="Solo or team"
        options={options.teamSizes}
        config={config}
        field="teamSize"
        onChange={onChange}
        columns={3}
      />
      <Choice
        name="orientation"
        label="Purpose"
        options={options.orientations.filter((o) => o.value !== 'COMMERCIAL')}
        config={config}
        field="orientation"
        onChange={onChange}
        columns={3}
      />
      <fieldset className="grid gap-3">
        <legend className="mb-3 text-sm font-semibold">Must include</legend>
        <ChipToggleGroup
          label="Must include"
          options={options.mustInclude.map((o) => ({
            value: o.value as MustInclude,
            label: o.label,
          }))}
          selected={config.mustInclude}
          onToggle={(value) =>
            onChange({ ...config, mustInclude: toggleValue(config.mustInclude, value) })
          }
        />
      </fieldset>
      <div className="grid gap-2">
        <Label htmlFor={freeTextId}>Anything else? (optional)</Label>
        <Textarea
          id={freeTextId}
          rows={3}
          maxLength={1000}
          placeholder="e.g. Something open-source maintainers would use."
          value={config.freeText ?? ''}
          onChange={(event) => onChange({ ...config, freeText: event.target.value || undefined })}
        />
      </div>
    </div>
  )
}

/** Mode B: a guided configuration wizard. Every step can be skipped; "Generate" is always available. */
export function GeneratorWizard({
  options,
  initialConfig = emptyConfig,
  pending,
  onStart,
}: {
  options: DiscoveryOptions
  initialConfig?: WizardConfig
  pending: boolean
  onStart: (action: DiscoveryAction) => void
}) {
  const [step, setStep] = useState(0)
  const [config, setConfig] = useState<WizardConfig>(initialConfig)
  const current = steps[step]!
  const last = step === steps.length - 1

  const generate = () => onStart({ kind: 'generate', body: config })

  return (
    <div className="grid gap-6">
      <ol className="flex flex-wrap gap-2 text-sm" aria-label="Generator steps">
        {steps.map((s, index) => (
          <li key={s.title}>
            <button
              type="button"
              onClick={() => setStep(index)}
              aria-current={index === step ? 'step' : undefined}
              className={
                index === step
                  ? 'rounded-full bg-primary px-3 py-1 text-primary-foreground'
                  : 'rounded-full px-3 py-1 text-muted-foreground hover:bg-accent'
              }
            >
              {index + 1}. {s.title}
            </button>
          </li>
        ))}
      </ol>

      <section className="grid gap-6" aria-labelledby="generator-step-title">
        <div className="grid gap-1">
          <h2 id="generator-step-title" className="text-lg font-semibold">
            {current.title}
          </h2>
          <p className="text-sm text-muted-foreground">{current.description}</p>
        </div>
        {current.render({ config, onChange: setConfig, options })}
      </section>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <Button variant="outline" onClick={() => setStep(step - 1)} disabled={step === 0}>
          Back
        </Button>
        <div className="flex gap-2">
          {!last && (
            <Button variant="outline" onClick={() => setStep(step + 1)}>
              Next
            </Button>
          )}
          <Button onClick={generate} disabled={pending}>
            <WandSparklesIcon /> Generate ideas
          </Button>
        </div>
      </div>
    </div>
  )
}

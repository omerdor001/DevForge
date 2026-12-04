import type * as React from 'react'

import type {
  ExperienceLevel,
  Interest,
  LearningObjective,
  ProfileOptions,
  ProjectDuration,
  ProjectOrientation,
} from '@/api/types'

import type { ProfileDraft } from './draft'
import { toggleValue } from './draft'
import { ChipToggleGroup } from './editors/ChipToggleGroup'
import { KnownTechnologiesEditor } from './editors/KnownTechnologiesEditor'
import { OptionCards } from './editors/OptionCards'
import { TechnologyGoalsEditor } from './editors/TechnologyGoalsEditor'

export interface SectionProps {
  draft: ProfileDraft
  onChange: (patch: Partial<ProfileDraft>) => void
  options: ProfileOptions
}

export interface ProfileSection {
  id: string
  title: string
  description: string
  Editor: (props: SectionProps) => React.ReactNode
}

function ExperienceEditor({ draft, onChange, options }: SectionProps) {
  return (
    <OptionCards
      name="experience"
      label="Experience level"
      options={options.experienceLevels.map((o) => ({ ...o, value: o.value as ExperienceLevel }))}
      value={draft.experienceLevel}
      onChange={(experienceLevel) => onChange({ experienceLevel })}
    />
  )
}

function SkillsEditor({ draft, onChange, options }: SectionProps) {
  return (
    <KnownTechnologiesEditor
      categories={options.technologyCategories}
      catalog={options.suggestedTechnologies}
      technologies={draft.technologies}
      onChange={(technologies) => onChange({ technologies })}
    />
  )
}

function InterestsEditor({ draft, onChange, options }: SectionProps) {
  return (
    <ChipToggleGroup
      label="Areas of interest"
      options={options.interests.map((o) => ({ value: o.value as Interest, label: o.label }))}
      selected={draft.interests}
      onToggle={(value) => onChange({ interests: toggleValue(draft.interests, value) })}
    />
  )
}

function GoalsEditor({ draft, onChange, options }: SectionProps) {
  return (
    <ChipToggleGroup
      label="Learning objectives"
      options={options.learningObjectives.map((o) => ({
        value: o.value as LearningObjective,
        label: o.label,
      }))}
      selected={draft.learningObjectives}
      onToggle={(value) =>
        onChange({ learningObjectives: toggleValue(draft.learningObjectives, value) })
      }
    />
  )
}

function GrowthEditor({ draft, onChange, options }: SectionProps) {
  const shared = {
    categories: options.technologyCategories,
    catalog: options.suggestedTechnologies,
    technologies: draft.technologies,
    onChange: (technologies: ProfileDraft['technologies']) => onChange({ technologies }),
  }
  return (
    <div className="grid gap-8">
      <TechnologyGoalsEditor
        {...shared}
        relation="PRACTICE"
        label="Technologies to practice"
        hint="Things you know a little and want more hands-on time with."
      />
      <TechnologyGoalsEditor
        {...shared}
        relation="LEARN"
        label="Technologies to learn"
        hint="New to you. Recommendations can include these even if you've never used them."
      />
    </div>
  )
}

function PreferencesEditor({ draft, onChange, options }: SectionProps) {
  return (
    <div className="grid gap-8">
      <fieldset className="grid gap-3">
        <legend className="mb-3 text-sm font-semibold">Preferred project duration</legend>
        <OptionCards
          name="duration"
          label="Preferred project duration"
          columns={3}
          options={options.durations.map((o) => ({
            value: o.value as ProjectDuration,
            label: o.label,
          }))}
          value={draft.preferredDuration}
          onChange={(preferredDuration) => onChange({ preferredDuration })}
        />
      </fieldset>
      <fieldset className="grid gap-3">
        <legend className="mb-3 text-sm font-semibold">What kind of projects?</legend>
        <ChipToggleGroup
          label="Project types"
          options={options.orientations.map((o) => ({
            value: o.value as ProjectOrientation,
            label: o.label,
          }))}
          selected={draft.orientations}
          onToggle={(value) => onChange({ orientations: toggleValue(draft.orientations, value) })}
        />
      </fieldset>
    </div>
  )
}

/** The profile, split into the sections used as wizard steps and profile-page cards. */
export const profileSections: ProfileSection[] = [
  {
    id: 'experience',
    title: 'Experience',
    description: 'How experienced are you? This calibrates project difficulty.',
    Editor: ExperienceEditor,
  },
  {
    id: 'skills',
    title: 'Your stack',
    description: 'Languages, frameworks, databases and tools you already use.',
    Editor: SkillsEditor,
  },
  {
    id: 'interests',
    title: 'Interests',
    description: 'Which areas of software excite you?',
    Editor: InterestsEditor,
  },
  {
    id: 'goals',
    title: 'Learning goals',
    description: 'What do you want to get out of your next project?',
    Editor: GoalsEditor,
  },
  {
    id: 'growth',
    title: 'Practice & learn',
    description: 'Technologies you want to get better at or try for the first time.',
    Editor: GrowthEditor,
  },
  {
    id: 'preferences',
    title: 'Preferences',
    description: 'How much time you have and what the project is for.',
    Editor: PreferencesEditor,
  },
]

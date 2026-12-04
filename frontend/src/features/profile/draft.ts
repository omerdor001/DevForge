import type {
  ExperienceLevel,
  Interest,
  LearningObjective,
  Profile,
  ProfileRequest,
  ProjectDuration,
  ProjectOrientation,
  TechnologyCategory,
  TechnologyRelation,
} from '@/api/types'

export interface DraftTechnology {
  name: string
  category: TechnologyCategory
  relation: TechnologyRelation
}

/** Editable profile state shared by the onboarding wizard and the profile page. */
export interface ProfileDraft {
  experienceLevel: ExperienceLevel | null
  preferredDuration: ProjectDuration | null
  interests: Interest[]
  learningObjectives: LearningObjective[]
  orientations: ProjectOrientation[]
  technologies: DraftTechnology[]
}

export const MAX_TECHNOLOGIES = 60

export const emptyDraft: ProfileDraft = {
  experienceLevel: null,
  preferredDuration: null,
  interests: [],
  learningObjectives: [],
  orientations: [],
  technologies: [],
}

export function draftFromProfile(profile: Profile): ProfileDraft {
  return {
    experienceLevel: profile.experienceLevel,
    preferredDuration: profile.preferredDuration,
    interests: [...profile.interests],
    learningObjectives: [...profile.learningObjectives],
    orientations: [...profile.orientations],
    technologies: profile.technologies.map(({ technology, relation }) => ({
      name: technology.name,
      category: technology.category,
      relation,
    })),
  }
}

/** Returns `null` while the only required field (experience level) is missing. */
export function toRequest(draft: ProfileDraft): ProfileRequest | null {
  if (!draft.experienceLevel) return null
  return {
    experienceLevel: draft.experienceLevel,
    preferredDuration: draft.preferredDuration ?? undefined,
    interests: draft.interests,
    learningObjectives: draft.learningObjectives,
    orientations: draft.orientations,
    technologies: draft.technologies,
  }
}

export function sameTechnology(a: DraftTechnology, b: Omit<DraftTechnology, 'category'>): boolean {
  return a.relation === b.relation && a.name.trim().toLowerCase() === b.name.trim().toLowerCase()
}

export function toggleTechnology(
  technologies: DraftTechnology[],
  entry: DraftTechnology,
): DraftTechnology[] {
  return technologies.some((t) => sameTechnology(t, entry))
    ? technologies.filter((t) => !sameTechnology(t, entry))
    : [...technologies, entry]
}

export function toggleValue<T>(values: T[], value: T): T[] {
  return values.includes(value) ? values.filter((v) => v !== value) : [...values, value]
}

/** Order-insensitive comparison used for "unsaved changes" detection. */
export function draftsEqual(a: ProfileDraft, b: ProfileDraft): boolean {
  const normalise = (d: ProfileDraft) =>
    JSON.stringify({
      ...d,
      interests: [...d.interests].sort(),
      learningObjectives: [...d.learningObjectives].sort(),
      orientations: [...d.orientations].sort(),
      technologies: d.technologies
        .map((t) => `${t.relation}:${t.name.trim().toLowerCase()}`)
        .sort(),
    })
  return normalise(a) === normalise(b)
}

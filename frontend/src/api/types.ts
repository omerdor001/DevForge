// Convenience aliases over the types generated from the backend OpenAPI document.
// Regenerate with `npm run gen:api` after backend API changes.
import type { components } from './schema'

type Schemas = components['schemas']

export type Me = Schemas['MeResponse']
export type RegisterRequest = Schemas['RegisterRequest']
export type LoginRequest = Schemas['LoginRequest']
export type VerifyEmailRequest = Schemas['VerifyEmailRequest']
export type PasswordResetRequest = Schemas['PasswordResetRequest']
export type PasswordResetConfirmRequest = Schemas['PasswordResetConfirmRequest']
export type Settings = Schemas['SettingsResponse']
export type UpdateSettingsRequest = Schemas['UpdateSettingsRequest']
export type Theme = Settings['theme']
export type DiscoveryMode = Settings['defaultDiscoveryMode']

export type ChangePasswordRequest = Schemas['ChangePasswordRequest']
export type DeleteAccountRequest = Schemas['DeleteAccountRequest']

export type Profile = Schemas['ProfileResponse']
export type ProfileRequest = Schemas['ProfileRequest']
export type ProfileOptions = Schemas['ProfileOptionsResponse']
export type Option = Schemas['OptionResponse']
export type Technology = Schemas['TechnologyResponse']
export type TechnologyEntry = Schemas['TechnologyEntry']
export type ExperienceLevel = Profile['experienceLevel']
export type ProjectDuration = NonNullable<Profile['preferredDuration']>
export type Interest = Profile['interests'][number]
export type LearningObjective = Profile['learningObjectives'][number]
export type ProjectOrientation = Profile['orientations'][number]
export type TechnologyCategory = Technology['category']
export type TechnologyRelation = TechnologyEntry['relation']

export type DiscoveryRequest = Schemas['DiscoveryRequestResponse']
export type DiscoveryStatus = DiscoveryRequest['status']
export type DiscoveryOptions = Schemas['DiscoveryOptionsResponse']
export type SearchFilters = Schemas['SearchFilters']
export type WizardConfig = Schemas['WizardConfig']
export type SearchRequest = Schemas['SearchRequest']
export type RefineRequest = Schemas['RefineRequest']
export type Interpretation = Schemas['InterpretationResponse']
export type IdeaSummary = Schemas['IdeaSummaryResponse']
export type IdeaDetail = Schemas['IdeaDetailResponse']
export type Difficulty = IdeaSummary['difficulty']
export type ProjectType = IdeaSummary['projectType']
export type Complexity = IdeaSummary['complexity']
export type TechnologyPreference = NonNullable<WizardConfig['technologyPreference']>
export type TeamSize = NonNullable<WizardConfig['teamSize']>
export type MustInclude = WizardConfig['mustInclude'][number]

export type SavedState = NonNullable<IdeaSummary['saved']>
export type ProjectStatus = SavedState['status']
export type SavedProject = Schemas['SavedProjectResponse']
export type UpdateSavedProjectRequest = Schemas['UpdateSavedProjectRequest']
export type LibraryOptions = Schemas['LibraryOptionsResponse']
export type LibrarySort = 'UPDATED' | 'CREATED' | 'TITLE'
export type DiscoveryHistoryItem = Schemas['DiscoveryHistoryItemResponse']
export type DiscoveryRequestMode = DiscoveryHistoryItem['mode']
export type VariantRequest = Schemas['VariantRequest']

/** The list envelope of every paginated endpoint (`page` is zero-based). */
export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export type Roadmap = Schemas['RoadmapResponse']
export type RoadmapPhase = Schemas['PhaseResponse']
export type RoadmapTask = Schemas['TaskResponse']
export type RoadmapProgress = Schemas['ProgressResponse']
export type RoadmapVersion = Schemas['RoadmapVersionResponse']
export type RoadmapOptions = Schemas['RoadmapOptionsResponse']
export type RoadmapSchedule = Schemas['ScheduleResponse']
export type GitHubExport = Schemas['GitHubExportResponse']
export type GenerateRoadmapRequest = Schemas['GenerateRoadmapRequest']
export type UpdateTaskRequest = Schemas['UpdateTaskRequest']
export type NewTaskRequest = Schemas['NewTaskRequest']
export type RoadmapStatus = Roadmap['status']
export type PhaseType = RoadmapPhase['phase']
export type TaskStatus = RoadmapTask['status']
export type TaskPriority = RoadmapTask['priority']
export type TaskScope = RoadmapTask['scope']

export type Exploration = Schemas['ExplorationResponse']
export type ExplorationSummary = Schemas['ExplorationSummaryResponse']
export type ExplorationKind = Exploration['kind']
export type ExplorationStatus = Exploration['status']
export type ExploreOptions = Schemas['ExploreOptionsResponse']
export type Criterion = Schemas['CriterionResponse']
export type Comparison = Schemas['Comparison']
export type ComparedIdea = Schemas['ComparedIdea']
export type IdeaAssessment = Schemas['IdeaAssessment']
export type ArchitectureResult = Schemas['ArchitectureOutput']
export type ArchitectureLevelResult = Schemas['LevelOutput']
export type ArchitectureComponent = Schemas['Component']
export type ArchitectureConnection = Schemas['Connection']
export type ComponentType = ArchitectureComponent['type']
export type StackExperiment = Schemas['StackExperiment']
export type StackOption = Schemas['StackOption']

export type MentorConversation = Schemas['ConversationResponse']
export type MentorMessage = Schemas['MessageResponse']
export type MentorMessagePage = Schemas['MessagePageResponse']
export type MentorExchange = Schemas['ExchangeResponse']
export type SendMessageRequest = Schemas['SendMessageRequest']

import { ApiError, apiDownload, apiRequest } from './client'
import type {
  ChangePasswordRequest,
  GitHubExport,
  DeleteAccountRequest,
  DiscoveryHistoryItem,
  DiscoveryOptions,
  DiscoveryRequest,
  DiscoveryRequestMode,
  Exploration,
  ExplorationKind,
  ExplorationSummary,
  ExploreOptions,
  Difficulty,
  IdeaDetail,
  IdeaSummary,
  GenerateRoadmapRequest,
  LibraryOptions,
  LibrarySort,
  MentorConversation,
  MentorExchange,
  MentorMessagePage,
  NewTaskRequest,
  LoginRequest,
  PasswordResetConfirmRequest,
  PasswordResetRequest,
  Me,
  Profile,
  ProfileOptions,
  Page,
  ProfileRequest,
  ProjectStatus,
  RefineRequest,
  Roadmap,
  RoadmapOptions,
  RoadmapVersion,
  SendMessageRequest,
  RegisterRequest,
  SearchRequest,
  SavedProject,
  Settings,
  UpdateSavedProjectRequest,
  UpdateSettingsRequest,
  UpdateTaskRequest,
  VariantRequest,
  VerifyEmailRequest,
  WizardConfig,
} from './types'

/** Filters of GET /saved-projects; omitted values do not filter. */
export interface LibraryParams {
  status?: ProjectStatus[]
  favorite?: boolean
  difficulty?: Difficulty
  tech?: string
  q?: string
  sort?: LibrarySort
  page?: number
  size?: number
}

export interface HistoryParams {
  mode?: DiscoveryRequestMode
  page?: number
  size?: number
}

/** Builds a query string, repeating array values and skipping empty ones. */
export function toQueryString(params: object): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === null || value === '') continue
    if (Array.isArray(value)) value.forEach((v) => search.append(key, String(v)))
    else search.append(key, String(value))
  }
  const text = search.toString()
  return text ? `?${text}` : ''
}

export const queryKeys = {
  me: ['me'] as const,
  settings: ['settings'] as const,
  profile: ['profile'] as const,
  profileOptions: ['profile', 'options'] as const,
  discoveryOptions: ['discovery', 'options'] as const,
  discoveryRequests: ['discovery', 'requests'] as const,
  discoveryRequest: (id: string) => ['discovery', 'requests', id] as const,
  discoveryHistoryAll: ['discovery', 'history'] as const,
  discoveryHistory: (params: HistoryParams) => ['discovery', 'history', params] as const,
  ideas: ['ideas'] as const,
  idea: (id: string) => ['ideas', 'detail', id] as const,
  recentIdeas: (size: number) => ['ideas', 'recent', size] as const,
  library: ['saved-projects'] as const,
  libraryOptions: ['saved-projects', 'options'] as const,
  libraryList: (params: LibraryParams) => ['saved-projects', 'list', params] as const,
  libraryItem: (ideaId: string) => ['saved-projects', 'item', ideaId] as const,
  roadmaps: ['roadmaps'] as const,
  roadmapOptions: ['roadmaps', 'options'] as const,
  roadmap: (roadmapId: string) => ['roadmaps', 'byId', roadmapId] as const,
  currentRoadmap: (ideaId: string) => ['roadmaps', 'current', ideaId] as const,
  roadmapVersions: (ideaId: string) => ['roadmaps', 'versions', ideaId] as const,
  explorations: ['explorations'] as const,
  exploreOptions: ['explorations', 'options'] as const,
  exploration: (id: string) => ['explorations', 'byId', id] as const,
  ideaExplorations: (ideaId: string) => ['explorations', 'idea', ideaId] as const,
  mentorConversations: (ideaId: string) => ['mentor', 'conversations', ideaId] as const,
  mentorMessages: (conversationId: string) => ['mentor', 'messages', conversationId] as const,
}

export const authApi = {
  me: (signal?: AbortSignal) => apiRequest<Me>('/me', { signal }),
  login: (body: LoginRequest) => apiRequest<Me>('/auth/login', { method: 'POST', body }),
  register: (body: RegisterRequest) => apiRequest<Me>('/auth/register', { method: 'POST', body }),
  logout: () => apiRequest<void>('/auth/logout', { method: 'POST' }),
  verifyEmail: (body: VerifyEmailRequest) =>
    apiRequest<void>('/auth/verify-email', { method: 'POST', body }),
  requestPasswordReset: (body: PasswordResetRequest) =>
    apiRequest<void>('/auth/password-reset', { method: 'POST', body }),
  confirmPasswordReset: (body: PasswordResetConfirmRequest) =>
    apiRequest<void>('/auth/password-reset/confirm', { method: 'POST', body }),
}

export const accountApi = {
  resendVerification: () => apiRequest<void>('/me/verification-email', { method: 'POST' }),
  changePassword: (body: ChangePasswordRequest) =>
    apiRequest<void>('/me/password', { method: 'PUT', body }),
  deleteAccount: (body: DeleteAccountRequest) =>
    apiRequest<void>('/me', { method: 'DELETE', body }),
}

export const settingsApi = {
  get: (signal?: AbortSignal) => apiRequest<Settings>('/settings', { signal }),
  update: (body: UpdateSettingsRequest) =>
    apiRequest<Settings>('/settings', { method: 'PUT', body }),
}

export const profileApi = {
  /** The profile, or `null` when the user has not created one yet. */
  get: async (signal?: AbortSignal): Promise<Profile | null> => {
    try {
      return await apiRequest<Profile>('/profile', { signal })
    } catch (error) {
      if (error instanceof ApiError && error.status === 404) return null
      throw error
    }
  },
  save: (body: ProfileRequest) => apiRequest<Profile>('/profile', { method: 'PUT', body }),
  skipOnboarding: () => apiRequest<void>('/profile/skip-onboarding', { method: 'POST' }),
  options: (signal?: AbortSignal) => apiRequest<ProfileOptions>('/profile/options', { signal }),
}

export const discoveryApi = {
  options: (signal?: AbortSignal) => apiRequest<DiscoveryOptions>('/discovery/options', { signal }),
  search: (body: SearchRequest) =>
    apiRequest<DiscoveryRequest>('/discovery/search', { method: 'POST', body }),
  generate: (body: WizardConfig) =>
    apiRequest<DiscoveryRequest>('/discovery/generate', { method: 'POST', body }),
  surprise: () => apiRequest<DiscoveryRequest>('/discovery/surprise', { method: 'POST' }),
  refine: (id: string, body: RefineRequest) =>
    apiRequest<DiscoveryRequest>(`/discovery/requests/${encodeURIComponent(id)}/refine`, {
      method: 'POST',
      body,
    }),
  get: (id: string, signal?: AbortSignal) =>
    apiRequest<DiscoveryRequest>(`/discovery/requests/${encodeURIComponent(id)}`, { signal }),
  history: (params: HistoryParams, signal?: AbortSignal) =>
    apiRequest<Page<DiscoveryHistoryItem>>(`/discovery/requests${toQueryString(params)}`, {
      signal,
    }),
  delete: (id: string) =>
    apiRequest<void>(`/discovery/requests/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}

export const ideaApi = {
  get: (id: string, signal?: AbortSignal) =>
    apiRequest<IdeaDetail>(`/ideas/${encodeURIComponent(id)}`, { signal }),
  recent: (size: number, signal?: AbortSignal) =>
    apiRequest<Page<IdeaSummary>>(`/ideas${toQueryString({ recent: true, size })}`, { signal }),
  delete: (id: string) =>
    apiRequest<void>(`/ideas/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  variants: (id: string, body: VariantRequest) =>
    apiRequest<DiscoveryRequest>(`/ideas/${encodeURIComponent(id)}/variants`, {
      method: 'POST',
      body,
    }),
}

export const libraryApi = {
  options: (signal?: AbortSignal) =>
    apiRequest<LibraryOptions>('/saved-projects/options', { signal }),
  list: (params: LibraryParams, signal?: AbortSignal) =>
    apiRequest<Page<SavedProject>>(`/saved-projects${toQueryString(params)}`, { signal }),
  get: (ideaId: string, signal?: AbortSignal) =>
    apiRequest<SavedProject>(`/saved-projects/${encodeURIComponent(ideaId)}`, { signal }),
  save: (ideaId: string) =>
    apiRequest<SavedProject>(`/saved-projects/${encodeURIComponent(ideaId)}`, { method: 'PUT' }),
  unsave: (ideaId: string) =>
    apiRequest<void>(`/saved-projects/${encodeURIComponent(ideaId)}`, { method: 'DELETE' }),
  update: (ideaId: string, body: UpdateSavedProjectRequest) =>
    apiRequest<SavedProject>(`/saved-projects/${encodeURIComponent(ideaId)}`, {
      method: 'PATCH',
      body,
    }),
}

export const roadmapApi = {
  options: (signal?: AbortSignal) => apiRequest<RoadmapOptions>('/roadmaps/options', { signal }),
  /** The idea's current roadmap, or `null` before one has been generated. */
  current: async (ideaId: string, signal?: AbortSignal): Promise<Roadmap | null> => {
    try {
      return await apiRequest<Roadmap>(`/ideas/${encodeURIComponent(ideaId)}/roadmap`, { signal })
    } catch (error) {
      if (error instanceof ApiError && error.status === 404) return null
      throw error
    }
  },
  versions: (ideaId: string, signal?: AbortSignal) =>
    apiRequest<RoadmapVersion[]>(`/ideas/${encodeURIComponent(ideaId)}/roadmaps`, { signal }),
  get: (roadmapId: string, signal?: AbortSignal) =>
    apiRequest<Roadmap>(`/roadmaps/${encodeURIComponent(roadmapId)}`, { signal }),
  generate: (ideaId: string, body: GenerateRoadmapRequest) =>
    apiRequest<Roadmap>(`/ideas/${encodeURIComponent(ideaId)}/roadmaps`, { method: 'POST', body }),
  updateTask: (taskId: string, body: UpdateTaskRequest) =>
    apiRequest<Roadmap>(`/tasks/${encodeURIComponent(taskId)}`, { method: 'PATCH', body }),
  deleteTask: (taskId: string) =>
    apiRequest<Roadmap>(`/tasks/${encodeURIComponent(taskId)}`, { method: 'DELETE' }),
  addTask: (roadmapId: string, body: NewTaskRequest) =>
    apiRequest<Roadmap>(`/roadmaps/${encodeURIComponent(roadmapId)}/tasks`, {
      method: 'POST',
      body,
    }),
  reorder: (roadmapId: string, phaseId: string, taskIds: string[]) =>
    apiRequest<Roadmap>(
      `/roadmaps/${encodeURIComponent(roadmapId)}/phases/${encodeURIComponent(phaseId)}/order`,
      { method: 'PUT', body: { taskIds } },
    ),
  exportMarkdown: (roadmapId: string) =>
    apiDownload(
      `/roadmaps/${encodeURIComponent(roadmapId)}/export/markdown`,
      'text/markdown',
      'roadmap.md',
    ),
  exportToGitHub: (roadmapId: string, repository: string) =>
    apiRequest<GitHubExport>(`/roadmaps/${encodeURIComponent(roadmapId)}/export/github`, {
      method: 'POST',
      body: { repository },
    }),
}

export const exploreApi = {
  options: (signal?: AbortSignal) => apiRequest<ExploreOptions>('/explore/options', { signal }),
  compare: (ideaIds: string[]) =>
    apiRequest<Exploration>('/explore/compare', { method: 'POST', body: { ideaIds } }),
  architecture: (ideaId: string) =>
    apiRequest<Exploration>(`/ideas/${encodeURIComponent(ideaId)}/architecture-challenge`, {
      method: 'POST',
    }),
  stacks: (ideaId: string, stacks?: string[][]) =>
    apiRequest<Exploration>(`/ideas/${encodeURIComponent(ideaId)}/stack-experiments`, {
      method: 'POST',
      body: stacks && stacks.length > 0 ? { stacks } : {},
    }),
  get: (id: string, signal?: AbortSignal) =>
    apiRequest<Exploration>(`/explorations/${encodeURIComponent(id)}`, { signal }),
  delete: (id: string) =>
    apiRequest<void>(`/explorations/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  forIdea: (ideaId: string, kind?: ExplorationKind, signal?: AbortSignal) =>
    apiRequest<ExplorationSummary[]>(
      `/ideas/${encodeURIComponent(ideaId)}/explorations${toQueryString({ kind })}`,
      { signal },
    ),
  adopt: (explorationId: string, stackKey: string) =>
    apiRequest<DiscoveryRequest>(
      `/explorations/${encodeURIComponent(explorationId)}/stacks/${encodeURIComponent(stackKey)}/adopt`,
      { method: 'POST' },
    ),
}

export const mentorApi = {
  list: (ideaId: string, signal?: AbortSignal) =>
    apiRequest<MentorConversation[]>(`/ideas/${encodeURIComponent(ideaId)}/mentor/conversations`, {
      signal,
    }),
  create: (ideaId: string, title?: string) =>
    apiRequest<MentorConversation>(`/ideas/${encodeURIComponent(ideaId)}/mentor/conversations`, {
      method: 'POST',
      body: title ? { title } : {},
    }),
  delete: (conversationId: string) =>
    apiRequest<void>(`/mentor/conversations/${encodeURIComponent(conversationId)}`, {
      method: 'DELETE',
    }),
  messages: (conversationId: string, before?: number, signal?: AbortSignal) =>
    apiRequest<MentorMessagePage>(
      `/mentor/conversations/${encodeURIComponent(conversationId)}/messages${toQueryString({ before, size: 30 })}`,
      { signal },
    ),
  send: (conversationId: string, body: SendMessageRequest) =>
    apiRequest<MentorExchange>(
      `/mentor/conversations/${encodeURIComponent(conversationId)}/messages`,
      { method: 'POST', body },
    ),
}

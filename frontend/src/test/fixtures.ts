import type {
  ArchitectureLevelResult,
  DiscoveryHistoryItem,
  Exploration,
  ExploreOptions,
  DiscoveryOptions,
  DiscoveryRequest,
  IdeaDetail,
  IdeaSummary,
  LibraryOptions,
  Page,
  Profile,
  ProfileOptions,
  Roadmap,
  RoadmapOptions,
  RoadmapPhase,
  RoadmapTask,
  SavedProject,
  Technology,
} from '@/api/types'

const tech = (id: number, name: string, category: Technology['category']): Technology => ({
  id: `00000000-0000-0000-0000-${String(id).padStart(12, '0')}`,
  name,
  slug: name.toLowerCase().replace(/[^a-z0-9]+/g, '-'),
  category,
  curated: true,
})

/** A trimmed-down copy of GET /profile/options. */
export const profileOptions: ProfileOptions = {
  experienceLevels: [
    { value: 'BEGINNER', label: 'Beginner', description: 'Learning the fundamentals.' },
    { value: 'INTERMEDIATE', label: 'Intermediate', description: 'Builds complete applications.' },
    { value: 'ADVANCED', label: 'Advanced', description: 'Designs systems.' },
    {
      value: 'PROFESSIONAL',
      label: 'Professional',
      description: 'Builds software professionally.',
    },
  ],
  interests: [
    { value: 'BACKEND', label: 'Backend Development', description: null },
    { value: 'DEVOPS', label: 'DevOps', description: null },
    { value: 'AI_MACHINE_LEARNING', label: 'AI / Machine Learning', description: null },
  ],
  learningObjectives: [
    { value: 'BUILD_PORTFOLIO', label: 'Build portfolio projects', description: null },
    { value: 'EXPLORE_AI', label: 'Explore AI development', description: null },
  ],
  durations: [
    { value: 'WEEKEND', label: 'Weekend project', description: null },
    { value: 'ONE_MONTH', label: '1 month', description: null },
  ],
  orientations: [
    { value: 'PERSONAL_USE', label: "Products I'll use myself", description: null },
    { value: 'PORTFOLIO', label: 'Portfolio projects', description: null },
  ],
  technologyCategories: [
    { value: 'LANGUAGE', label: 'Programming languages', description: null },
    { value: 'FRAMEWORK', label: 'Frameworks', description: null },
    { value: 'DATABASE', label: 'Databases', description: null },
    { value: 'TOOL', label: 'Tools & platforms', description: null },
  ],
  technologyRelations: [
    { value: 'KNOWN', label: 'I already use it', description: null },
    { value: 'PRACTICE', label: 'I want to practice it', description: null },
    { value: 'LEARN', label: 'I want to learn it', description: null },
  ],
  suggestedTechnologies: [
    tech(1, 'Java', 'LANGUAGE'),
    tech(2, 'Python', 'LANGUAGE'),
    tech(3, 'Spring Boot', 'FRAMEWORK'),
    tech(4, 'PostgreSQL', 'DATABASE'),
    tech(5, 'Docker', 'TOOL'),
    tech(6, 'Kubernetes', 'TOOL'),
  ],
}

export const savedProfile: Profile = {
  experienceLevel: 'INTERMEDIATE',
  preferredDuration: 'ONE_MONTH',
  interests: ['BACKEND'],
  learningObjectives: ['BUILD_PORTFOLIO'],
  orientations: ['PORTFOLIO'],
  technologies: [{ technology: tech(1, 'Java', 'LANGUAGE'), relation: 'KNOWN' }],
  updatedAt: '2026-11-28T10:00:00Z',
}

const opt = (value: string, label: string) => ({ value, label, description: null })

export const discoveryOptions: DiscoveryOptions = {
  difficulties: [
    opt('BEGINNER', 'Beginner'),
    opt('INTERMEDIATE', 'Intermediate'),
    opt('ADVANCED', 'Advanced'),
    opt('EXPERT', 'Expert'),
  ],
  durations: [
    opt('WEEKEND', 'Weekend project'),
    opt('ONE_TO_TWO_WEEKS', '1–2 weeks'),
    opt('ONE_MONTH', '1 month'),
  ],
  projectTypes: [opt('DEVELOPER_TOOL', 'Developer tool'), opt('SAAS', 'SaaS application')],
  complexities: [opt('SMALL', 'Small application'), opt('MEDIUM', 'Medium-sized application')],
  technologyPreferences: [
    opt('EXISTING_STACK', 'Use my existing stack'),
    opt('MIX', 'Mix familiar and unfamiliar technologies'),
  ],
  teamSizes: [opt('SOLO', 'Solo'), opt('TEAM', 'Team')],
  orientations: [
    opt('PERSONAL_USE', "Products I'll use myself"),
    opt('PORTFOLIO', 'Portfolio projects'),
    opt('COMMERCIAL', 'Commercial product ideas'),
  ],
  mustInclude: [
    opt('AI_CAPABILITIES', 'AI capabilities'),
    opt('TESTING_CICD', 'Testing and CI/CD'),
  ],
  exampleQueries: [
    'Give me a real-world automation tool that I can personally use.',
    'Suggest a developer tool that could become a SaaS product.',
  ],
}

export const ideaSummaries: IdeaSummary[] = [
  {
    id: '11111111-1111-1111-1111-111111111111',
    rank: 1,
    title: 'Flaky Test Detective',
    summary: 'Finds and quarantines flaky tests from CI history.',
    difficulty: 'ADVANCED',
    duration: 'ONE_MONTH',
    estimatedHours: 80,
    projectType: 'DEVELOPER_TOOL',
    category: 'Quality engineering',
    complexity: 'MEDIUM',
    matchExplanation: 'Uses Java and teaches background processing.',
    mainTechnologies: ['Java', 'Spring Boot', 'PostgreSQL'],
    createdAt: '2026-11-28T10:00:00Z',
    saved: null,
  },
  {
    id: '22222222-2222-2222-2222-222222222222',
    rank: 2,
    title: 'Home Energy Tracker',
    summary: 'Tracks appliance energy use from smart plugs.',
    difficulty: 'INTERMEDIATE',
    duration: 'ONE_MONTH',
    estimatedHours: 60,
    projectType: 'SAAS',
    category: 'Home automation',
    complexity: 'SMALL',
    matchExplanation: 'Something you would use at home.',
    mainTechnologies: ['Python'],
    createdAt: '2026-11-28T10:00:00Z',
    saved: null,
  },
]

export function discoveryRequest(overrides: Partial<DiscoveryRequest> = {}): DiscoveryRequest {
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    mode: 'SEARCH',
    status: 'SUCCEEDED',
    parentId: null,
    parentIdeaId: null,
    query: 'A developer tool for CI',
    refinement: null,
    filters: { technologies: [] },
    wizardConfig: null,
    interpretation: {
      category: 'Developer tooling',
      difficulty: 'ADVANCED',
      technologies: ['Java'],
      duration: null,
      learningObjectives: [],
      projectType: null,
      domain: 'Software teams',
      constraints: [],
    },
    assumptions: ['Assumed a solo developer.'],
    ideas: ideaSummaries,
    errorCode: null,
    errorMessage: null,
    createdAt: '2026-11-28T10:00:00Z',
    completedAt: '2026-11-28T10:00:30Z',
    ...overrides,
  }
}

export const ideaDetail: IdeaDetail = {
  summary: ideaSummaries[0]!,
  discoveryRequestId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  parentIdeaId: null,
  features: [
    { title: 'CI import', description: 'Reads test reports from CI.', mvp: true },
    { title: 'Slack alerts', description: 'Notifies owners.', mvp: false },
  ],
  technologies: [
    { technology: tech(1, 'Java', 'LANGUAGE'), role: 'LANGUAGE', reason: 'Team knows it.' },
  ],
  details: {
    problemStatement: 'Flaky tests waste hours every week.',
    targetAudience: 'Platform teams',
    realWorldUseCase: 'A lead reviews the weekly flake report.',
    architectureOverview: 'Modular monolith.\nBackground worker for imports.',
    databaseRecommendations: 'PostgreSQL with partitioned results.',
    integrations: [{ name: 'GitHub Actions API', purpose: 'Fetch runs.' }],
    alternatives: [{ name: 'Kotlin', replaces: 'Java', tradeoff: 'More concise.' }],
    difficultyRationale: ['Background processing at scale.'],
    learningOutcomes: ['Statistics on test runs'],
    challenges: ['Large report files'],
    futureImprovements: ['Auto-quarantine PRs'],
  },
}

export const emptyPage = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }

export function page<T>(items: T[]): Page<T> {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 }
}

export const libraryOptions: LibraryOptions = {
  statuses: [
    { value: 'IDEA', label: 'Idea', description: null },
    { value: 'PLANNED', label: 'Planned', description: null },
    { value: 'IN_PROGRESS', label: 'In progress', description: null },
    { value: 'COMPLETED', label: 'Completed', description: null },
    { value: 'ARCHIVED', label: 'Archived', description: null },
  ],
}

export function savedProject(
  idea: IdeaSummary,
  overrides: Partial<SavedProject> = {},
): SavedProject {
  const status = overrides.status ?? 'IDEA'
  const favorite = overrides.favorite ?? false
  const version = overrides.version ?? 0
  return {
    ideaId: idea.id,
    status,
    favorite,
    notes: null,
    version,
    createdAt: '2026-11-28T11:00:00Z',
    updatedAt: '2026-11-28T11:00:00Z',
    statusChangedAt: '2026-11-28T11:00:00Z',
    roadmap: null,
    ...overrides,
    idea: { ...idea, saved: { status, favorite, version } },
  }
}

export function historyItem(overrides: Partial<DiscoveryHistoryItem> = {}): DiscoveryHistoryItem {
  return {
    id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    mode: 'SEARCH',
    status: 'SUCCEEDED',
    parentId: null,
    parentIdeaId: null,
    parentIdeaTitle: null,
    query: 'A developer tool for CI',
    refinement: null,
    ideaCount: 2,
    ideaTitles: ['Flaky Test Detective', 'Home Energy Tracker'],
    createdAt: '2026-11-28T10:00:00Z',
    completedAt: '2026-11-28T10:00:30Z',
    ...overrides,
  }
}

export const roadmapOptions: RoadmapOptions = {
  phases: [
    opt('PLANNING', 'Planning'),
    opt('DESIGN', 'Design'),
    opt('DEVELOPMENT', 'Development'),
    opt('TESTING', 'Testing'),
    opt('DEPLOYMENT', 'Deployment'),
  ],
  priorities: [
    opt('LOW', 'Low'),
    opt('MEDIUM', 'Medium'),
    opt('HIGH', 'High'),
    opt('CRITICAL', 'Critical'),
  ],
  statuses: [
    opt('TODO', 'To do'),
    opt('IN_PROGRESS', 'In progress'),
    opt('DONE', 'Done'),
    opt('SKIPPED', 'Skipped'),
  ],
  scopes: [opt('MVP', 'MVP'), opt('OPTIONAL', 'Optional')],
  timeframes: [
    opt('WEEKEND', 'Weekend project'),
    opt('ONE_TO_TWO_WEEKS', '1–2 weeks'),
    opt('ONE_MONTH', '1 month'),
  ],
  defaultHoursPerWeek: 10,
  githubExportEnabled: true,
}

export const ROADMAP_ID = 'dddddddd-dddd-dddd-dddd-dddddddddddd'

export function roadmapTask(
  id: string,
  phaseId: string,
  title: string,
  overrides: Partial<RoadmapTask> = {},
): RoadmapTask {
  return {
    id,
    phaseId,
    title,
    description: `Do ${title}.`,
    effortHours: 5,
    priority: 'HIGH',
    status: 'TODO',
    scope: 'MVP',
    acceptanceCriteria: [],
    dependsOn: [],
    position: 0,
    custom: false,
    completedAt: null,
    version: 0,
    ...overrides,
  }
}

const zero = {
  doneTasks: 0,
  totalTasks: 0,
  mvpDone: 0,
  mvpTotal: 0,
  effortDone: 0,
  effortTotal: 0,
  percent: 0,
}

/** A succeeded roadmap: Planning has two MVP tasks; every other phase one MVP task (5 h each). */
export function roadmap(overrides: Partial<Roadmap> = {}): Roadmap {
  const phaseTypes = ['PLANNING', 'DESIGN', 'DEVELOPMENT', 'TESTING', 'DEPLOYMENT'] as const
  const phases: RoadmapPhase[] = phaseTypes.map((phase, index) => {
    const id = `00000000-0000-0000-0000-00000000010${index}`
    const tasks =
      phase === 'PLANNING'
        ? [
            roadmapTask('t-stories', id, 'Write user stories'),
            roadmapTask('t-scope', id, 'Define MVP scope', {
              position: 1,
              dependsOn: ['t-stories'],
            }),
          ]
        : [roadmapTask(`t-${phase.toLowerCase()}`, id, `${phase.toLowerCase()} work`)]
    return {
      id,
      phase,
      summary: `Goal of ${phase.toLowerCase()}.`,
      tasks,
      progress: {
        ...zero,
        totalTasks: tasks.length,
        mvpTotal: tasks.length,
        effortTotal: tasks.length * 5,
      },
    }
  })
  return {
    id: ROADMAP_ID,
    ideaId: '11111111-1111-1111-1111-111111111111',
    versionNo: 1,
    current: true,
    status: 'SUCCEEDED',
    timeframe: 'ONE_MONTH',
    hoursPerWeek: 10,
    budgetHours: 40,
    refinement: null,
    summary: 'Build the importer first.',
    assumptions: ['Assumed a solo developer.'],
    phases,
    progress: { ...zero, totalTasks: 6, mvpTotal: 6, effortTotal: 30 },
    errorCode: null,
    errorMessage: null,
    createdAt: '2026-12-01T10:00:00Z',
    completedAt: '2026-12-01T10:01:00Z',
    // 5 h tasks at 10 h/week, from 2026-12-07.
    schedule: {
      startsOn: '2026-12-07',
      finish: '2026-12-28',
      remainingHours: 30,
      phases: phases.map((p, i) => ({
        phaseId: p.id,
        finish: ['2026-12-14', '2026-12-18', '2026-12-21', '2026-12-25', '2026-12-28'][i] ?? null,
      })),
      tasks: [
        ['t-stories', '2026-12-11'],
        ['t-scope', '2026-12-14'],
        ['t-design', '2026-12-18'],
        ['t-development', '2026-12-21'],
        ['t-testing', '2026-12-25'],
        ['t-deployment', '2026-12-28'],
      ].map(([taskId, finish]) => ({ taskId: taskId!, finish: finish! })),
    },
    ...overrides,
  }
}

const criterion = (value: string, label: string) => ({
  value,
  label,
  question: `How about ${label.toLowerCase()}?`,
  scoreOne: `Low ${label.toLowerCase()}`,
  scoreFive: `High ${label.toLowerCase()}`,
})

export const exploreOptions: ExploreOptions = {
  compareCriteria: [
    criterion('LEARNING_VALUE', 'Learning value'),
    criterion('PORTFOLIO_VALUE', 'Portfolio value'),
  ],
  stackCriteria: [
    criterion('ECOSYSTEM', 'Ecosystem and tooling'),
    criterion('PROJECT_FIT', 'Suitability'),
  ],
  architectureLevels: [opt('JUNIOR', 'Junior'), opt('MID', 'Mid-level'), opt('SENIOR', 'Senior')],
  componentTypes: [
    opt('CLIENT', 'Client'),
    opt('SERVICE', 'Service'),
    opt('QUEUE', 'Queue'),
    opt('WORKER', 'Worker'),
    opt('DATABASE', 'Database'),
  ],
  complexities: [opt('LOW', 'Low'), opt('MEDIUM', 'Medium'), opt('HIGH', 'High')],
  kinds: [
    opt('COMPARISON', 'Comparison'),
    opt('ARCHITECTURE_CHALLENGE', 'Architecture challenge'),
    opt('STACK_EXPERIMENT', 'Stack experiment'),
  ],
}

export const EXPLORATION_ID = 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee'

function baseExploration(overrides: Partial<Exploration>): Exploration {
  return {
    id: EXPLORATION_ID,
    kind: 'COMPARISON',
    status: 'SUCCEEDED',
    ideas: [],
    requestedStacks: [],
    comparison: null,
    architecture: null,
    stackExperiment: null,
    errorCode: null,
    errorMessage: null,
    createdAt: '2026-12-04T10:00:00Z',
    completedAt: '2026-12-04T10:00:30Z',
    ...overrides,
  }
}

export function comparisonExploration(overrides: Partial<Exploration> = {}): Exploration {
  const [a, b] = [ideaSummaries[0]!, ideaSummaries[1]!]
  const ratings = (score: number) => [
    { criterion: 'LEARNING_VALUE' as const, score, rationale: `Learning ${score}.` },
    {
      criterion: 'PORTFOLIO_VALUE' as const,
      score: score - 1,
      rationale: `Portfolio ${score - 1}.`,
    },
  ]
  return baseExploration({
    ideas: [
      { id: a.id, title: a.title },
      { id: b.id, title: b.title },
    ],
    comparison: {
      ideas: [a, b].map((idea, i) => ({
        key: i === 0 ? 'A' : 'B',
        ideaId: idea.id,
        title: idea.title,
        summary: idea.summary,
        difficulty: idea.difficulty,
        duration: idea.duration,
        estimatedHours: idea.estimatedHours,
        complexity: idea.complexity,
        mainTechnologies: idea.mainTechnologies,
      })),
      assessment: {
        ideas: [
          { key: 'A', ratings: ratings(5), strengths: ['Deep backend work'], weaknesses: ['Big'] },
          { key: 'B', ratings: ratings(3), strengths: ['Quick win'], weaknesses: ['Common'] },
        ],
        recommendation: {
          key: 'A',
          reasoning: 'It matches your goal of learning distributed systems.',
          alternatives: 'Choose B for a faster win.',
        },
        caveats: ['Scores are estimates.'],
      },
    },
    ...overrides,
  })
}

function level(level: ArchitectureLevelResult['level'], services: number): ArchitectureLevelResult {
  const components: ArchitectureLevelResult['components'] = [
    { key: 'web', name: 'Web app', type: 'CLIENT', responsibility: 'UI.' },
    { key: 'api', name: 'API', type: 'SERVICE', responsibility: 'Business logic.' },
    { key: 'db', name: 'PostgreSQL', type: 'DATABASE', responsibility: 'Storage.' },
  ]
  const connections: ArchitectureLevelResult['connections'] = [
    { from: 'web', to: 'api', label: 'REST' },
    { from: 'api', to: 'db', label: 'SQL' },
  ]
  for (let i = 0; i < services; i++) {
    components.push({ key: `q${i}`, name: `Queue ${i}`, type: 'QUEUE', responsibility: 'Events.' })
    connections.push({ from: 'api', to: `q${i}`, label: 'publishes' })
  }
  return {
    level,
    title: `${level} design`,
    overview: `Overview of the ${level.toLowerCase()} design.`,
    components,
    connections,
    technologies: [{ name: 'PostgreSQL', purpose: 'Storage' }],
    dataFlow: ['Client calls API.', 'API writes to the database.'],
    tradeoffs: ['Simple to run.'],
    complexity: services === 0 ? 'LOW' : 'HIGH',
    complexityNotes: 'More parts, more work.',
    operations: ['One container.'],
    whenAppropriate: `Use the ${level.toLowerCase()} design when it fits.`,
  }
}

export function architectureExploration(): Exploration {
  return baseExploration({
    kind: 'ARCHITECTURE_CHALLENGE',
    ideas: [{ id: ideaSummaries[0]!.id, title: ideaSummaries[0]!.title }],
    architecture: { levels: [level('JUNIOR', 0), level('MID', 1), level('SENIOR', 2)] },
  })
}

export function stackExploration(): Exploration {
  const stack = (key: string, technologies: string[]) => ({
    key,
    name: technologies.join(' + '),
    technologies,
    summary: `Build it with ${technologies.join(', ')}.`,
    ratings: [
      { criterion: 'ECOSYSTEM' as const, score: 4, rationale: 'Mature.' },
      { criterion: 'PROJECT_FIT' as const, score: 3, rationale: 'Fine.' },
    ],
    fitForYou: 'You know Java already.',
    pros: ['Mature'],
    cons: ['Verbose'],
  })
  return baseExploration({
    kind: 'STACK_EXPERIMENT',
    ideas: [{ id: ideaSummaries[0]!.id, title: ideaSummaries[0]!.title }],
    requestedStacks: [['Java'], ['Python']],
    stackExperiment: {
      suggested: false,
      result: {
        stacks: [stack('S1', ['Java', 'Spring Boot']), stack('S2', ['Python', 'FastAPI'])],
        verdict: 'Java is steadier; Python is quicker to start.',
        bestFitKey: 'S1',
      },
    },
  })
}

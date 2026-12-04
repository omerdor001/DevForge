# DevForge --- AI-Powered Software Project Discovery & Development Platform

## 1. Product Overview

Build **DevForge**, an AI-powered platform that helps developers
discover, evaluate, plan, and manage meaningful software projects.

The platform should act as a combination of: - An AI project idea
generator. - A personalized project discovery engine. - A technical
mentor and software architect. - A project roadmap and progress tracker.

The goal is to recommend realistic software products that developers can
build, use, deploy, and showcase in their portfolios---not generic
tutorial exercises.

The system should tailor recommendations to each developer's experience,
skills, preferred technologies, interests, learning goals, available
time, and real-world problems they want to solve.

## 2. Technology Stack

Use the following stack unless a strong technical reason justifies a
documented alternative.

### Frontend

-   React
-   TypeScript
-   Vite
-   Tailwind CSS
-   shadcn/ui
-   TanStack Query
-   React Router

### Backend

-   Java 21+
-   Spring Boot
-   Spring Security
-   Spring Data JPA
-   Hibernate
-   REST APIs

### Database

-   PostgreSQL
-   Flyway for database migrations

### AI

-   OpenAI API initially.
-   An abstraction layer that allows additional AI providers to be added
    later.
-   Structured JSON output for generated content.
-   Server-side validation of all AI responses.

### Infrastructure and tooling

-   Docker and Docker Compose.
-   Environment-based configuration.
-   Swagger / OpenAPI.
-   GitHub Actions for CI.
-   Automated tests.

## 3. Main Application Areas

Create a professional SaaS-style application with these main areas:

1.  Dashboard
2.  Discover Projects
3.  My Projects
4.  Saved Ideas
5.  Developer Profile
6.  Settings

The main discovery experience must offer two distinct modes: **Search**
and **Generate**.

## 4. Developer Profile and Onboarding

Create an onboarding flow where users define their developer profile.

Collect:

### Experience level

-   Beginner
-   Intermediate
-   Advanced
-   Professional

### Programming languages

-   Java
-   Python
-   JavaScript
-   TypeScript
-   C#
-   C++
-   Go
-   Other

### Frameworks

-   Spring Boot
-   React
-   Angular
-   Node.js
-   Django
-   Flask
-   .NET
-   Other

### Database experience

-   PostgreSQL
-   MySQL
-   MongoDB
-   Redis
-   Other

### Areas of interest

-   AI / Machine Learning
-   Backend Development
-   Full Stack Development
-   DevOps
-   Cybersecurity
-   Automation
-   Cloud Computing
-   Distributed Systems
-   Data Engineering
-   Mobile Development
-   Developer Tools

### Learning objectives

-   Learn a new technology.
-   Improve architecture and system design skills.
-   Practice backend or frontend development.
-   Build portfolio projects.
-   Explore AI development.
-   Solve real-world problems.
-   Improve testing and DevOps skills.

Also collect: - Preferred project duration. - Technologies the user
wants to practice. - Technologies the user wants to learn. - Whether the
user prefers personal-use products, portfolio projects, or commercial
product ideas.

Users must be able to edit their profile at any time. Profile
information should personalize recommendations but must not prevent
users from exploring unfamiliar technologies.

## 5. Project Discovery --- Search and Generate Modes

Build a central **Discover Your Next Project** page with two clearly
separated modes.

### Mode A: Search Projects

This mode is for users who already have an idea of what they want to
build.

Place a prominent natural-language search bar on the page with guidance
such as:

> Describe what you want to build, learn, or explore.

Example queries: - "I want to build an advanced Java Spring Boot project
involving AI agents." - "Give me a real-world automation tool that I can
personally use." - "I want to practice microservices, Kafka, Redis, and
Docker." - "Suggest an interesting full-stack project that solves a
real-world problem." - "I want an advanced project that I can complete
in two weeks." - "Give me a project involving computer vision and
machine learning." - "Suggest a developer tool that could become a SaaS
product."

#### Search behavior

1.  Accept natural-language queries.
2.  Use AI to interpret the user's intent.
3.  Extract relevant parameters:
    -   Project category.
    -   Difficulty level.
    -   Preferred or required technologies.
    -   Project duration.
    -   Learning objectives.
    -   Project type.
    -   Target audience or problem domain.
    -   Additional constraints.
4.  Combine the query with the user's developer profile when available.
5.  Generate 3--5 relevant project suggestions.
6.  Rank suggestions by relevance to the query and explain why each
    matches.
7.  Preserve the original query and allow users to revisit previous
    searches.
8.  Allow users to refine results without starting from scratch.

#### Optional search filters

Users can combine free-text search with filters: - Difficulty: Beginner
/ Intermediate / Advanced / Expert. - Technology stack. - Project
category. - Duration. - Project type. - AI integration required. -
External API integration required. - Portfolio-oriented. - Real-world
product. - Solo or team project.

The free-text query should remain the primary input. Filters refine the
query rather than replace it.

If some information is missing, make reasonable assumptions and show
them clearly. Do not force users through a long form before returning
useful ideas.

Include: - Suggested searches as clickable examples. - A **Search**
action. - A **Refine Search** input. - A **Surprise Me** action that
generates interesting ideas without requiring a query. - A way to clear
filters and start a new search.

Example refinement requests: - "Make the ideas more advanced." - "Use
Java instead of Python." - "Focus on something I could personally
use." - "Reduce the scope to a two-week project."

### Mode B: Generate Projects

This mode is for users who want the system to guide them through project
discovery.

Provide a guided configuration wizard with the following options.

#### Difficulty

-   Beginner
-   Intermediate
-   Advanced
-   Expert
-   Let AI recommend

#### Project duration

-   Weekend project
-   1--2 weeks
-   1 month
-   2--3 months
-   Long-term project

#### Project type

-   Real-world product
-   SaaS application
-   Developer tool
-   Automation tool
-   AI-powered application
-   Enterprise system
-   Distributed system
-   Open-source project
-   Personal productivity tool

#### Technology preferences

-   Use my existing stack.
-   Learn a new technology.
-   Mix familiar and unfamiliar technologies.
-   Let AI choose the optimal stack.

#### Project complexity

-   Small application
-   Medium-sized application
-   Large-scale system

#### Additional preferences

-   Solo or team development.
-   Portfolio-oriented or personal-use project.
-   Must include AI capabilities.
-   Must include external API integrations.
-   Must include authentication and authorization.
-   Must include deployment and cloud infrastructure.
-   Must include testing and CI/CD.

Allow optional free-text requirements. Users should be able to skip
nonessential fields.

Generate 3--5 distinct ideas based on the selected preferences and
developer profile.

## 6. Project Idea Generation

Every generated project must be specific, practical, and implementable
within the selected timeframe.

Avoid generic ideas such as basic To-Do applications, simple chat
applications, or basic CRUD systems unless they include meaningful
advanced functionality.

Each project idea should include:

1.  Project name.
2.  Short description.
3.  Problem statement.
4.  Target audience.
5.  Real-world use case.
6.  Main features.
7.  Recommended technology stack.
8.  Alternative technology choices where useful.
9.  Architecture overview.
10. Database recommendations.
11. API and third-party integration suggestions.
12. Estimated development time.
13. Difficulty level and explanation.
14. Learning outcomes.
15. Potential technical challenges.
16. Suggested future improvements.
17. Why this idea matches the user's query or preferences.

The generated ideas should be meaningfully different from one another,
not minor variations of the same concept.

## 7. Difficulty Levels and Complexity Assessment

Every project must have a clearly defined difficulty level. Difficulty
should reflect actual engineering complexity, not simply the number of
technologies used.

### Beginner

Typical characteristics: - Basic CRUD operations. - REST APIs. - Simple
database interactions. - Basic frontend. - Authentication
fundamentals. - Basic unit tests.

### Intermediate

Typical characteristics: - Multi-module architecture. - More advanced
database operations. - External API integrations. - Background jobs. -
Authentication and authorization. - Unit and integration testing. -
Basic deployment.

### Advanced

Typical characteristics: - Modular monolith or microservices where
justified. - Caching and performance optimization. - Message queues. -
AI integrations. - Distributed processing. - Docker and CI/CD. -
Monitoring and observability. - More sophisticated security and testing.

### Expert

Typical characteristics: - High availability and scalability. -
Distributed systems. - Event-driven architecture. - Advanced security. -
Infrastructure as Code. - Fault tolerance and resilience. - Complex
system design and operational concerns.

For each idea, explain which requirements make it belong to its
difficulty level. Do not recommend microservices or complex
infrastructure unless they solve a real problem in the proposed system.

## 8. Project Details and Development Roadmap

When a user selects an idea, allow them to generate a detailed
implementation plan.

Organize the roadmap into phases.

### Phase 1 --- Planning

-   Requirements gathering.
-   User stories.
-   Functional and non-functional requirements.
-   System architecture.
-   Technology decisions.
-   MVP scope.

### Phase 2 --- Design

-   Database schema and ERD.
-   API specifications.
-   Component architecture.
-   System diagrams.
-   Authentication and authorization design.

### Phase 3 --- Development

-   Backend implementation tasks.
-   Frontend implementation tasks.
-   Database implementation.
-   Integrations.
-   Infrastructure and configuration.

### Phase 4 --- Testing

-   Unit testing.
-   Integration testing.
-   API testing.
-   Performance testing where appropriate.
-   Security testing.

### Phase 5 --- Deployment

-   Dockerization.
-   CI/CD.
-   Cloud deployment.
-   Monitoring and logging.
-   Documentation.

Each roadmap task must include: - Title and description. - Estimated
effort. - Priority. - Dependencies. - Phase. - Completion status. -
Acceptance criteria where appropriate.

Allow users to: - Mark tasks as completed. - Edit task details. - Add
custom tasks. - Reorder tasks. - Track progress. - Regenerate or refine
a roadmap.

Ensure that the roadmap is realistic for the selected timeframe and
clearly distinguishes MVP tasks from optional enhancements.

## 9. Project Management Dashboard

Create a dashboard where users can: - View recently generated ideas. -
View saved and favorite ideas. - Track active projects. - See project
progress. - Revisit previous generations and searches. - Delete unwanted
ideas. - Generate alternative versions of an idea. - Continue working on
an existing roadmap.

Provide useful empty states for new users.

## 10. Save and Organize Projects

Allow users to save project ideas and organize them.

Support: - Save and unsave ideas. - Favorite projects. - Add personal
notes. - Assign statuses such as Idea, Planned, In Progress, Completed,
and Archived. - Search and filter saved projects. - Delete projects. -
Reopen project details and roadmaps.

Persist user-owned data and enforce ownership checks on the backend.

## 11. Compare Project Ideas

Allow users to select up to three projects and compare them.

Compare: - Difficulty. - Estimated duration. - Technology stack. -
Learning value. - Portfolio value. - Architecture complexity. -
Implementation challenges. - Scalability potential. - Estimated scope.

Provide an AI-generated recommendation explaining which project best
matches the user's goals and why.

Do not present subjective scores as objective facts. Explain the
criteria behind any scoring system.

## 12. Advanced Feature: Architecture Challenge Mode

Allow users to explore the same project at multiple architecture levels.

For example, generate three versions of a notification system: 1.
Junior: a straightforward monolithic application. 2. Mid-level: a
modular monolith with background processing and caching. 3. Senior: an
event-driven distributed system with message queues and independent
services.

For each version, explain: - Architecture and components. - Technology
choices. - Data flow. - Trade-offs. - Complexity. - Operational
requirements. - When this architecture is appropriate.

The purpose is to teach architecture through progressively more
challenging implementations.

## 13. Advanced Feature: AI Project Mentor

Once a user selects a project, provide an AI mentor that supports them
during development.

The mentor should be able to: - Explain architectural concepts. - Answer
questions about the project. - Review architecture decisions. - Suggest
implementation approaches. - Break large tasks into smaller tasks. -
Explain unfamiliar technologies. - Identify potential edge cases. -
Suggest tests. - Help debug issues based on user-provided context. -
Recommend improvements without unnecessarily increasing scope.

Keep mentor conversations associated with the relevant project.

The mentor should guide and explain rather than blindly generate large
amounts of code. It should respect the project's chosen stack and
current roadmap.

## 14. Advanced Feature: Tech Stack Experimenter

Allow users to generate the same project using different technology
stacks and compare the alternatives.

Example: - Java + Spring Boot + PostgreSQL. - Python + FastAPI +
PostgreSQL. - Node.js + NestJS + PostgreSQL.

Compare: - Development complexity. - Learning value. - Ecosystem and
tooling. - Performance considerations. - Scalability considerations. -
Deployment considerations. - Suitability for the project's requirements.

Explain trade-offs rather than declaring one stack universally best.
Take the user's existing skills and learning goals into account.

## 15. AI Architecture and Integration

Implement AI integration using clean abstractions and separate services.

Suggested components: - `AIProvider` interface. - `OpenAIProvider`
implementation. - `ProjectIdeaService`. - `ProjectSearchService`. -
`ProjectRoadmapService`. - `ProjectEvaluationService`. -
`ProjectMentorService`.

Requirements: - Keep AI provider calls on the backend. The frontend must
never call the provider directly. - Use versioned prompt templates. -
Request structured JSON responses where appropriate. - Validate and
sanitize AI outputs before persistence or display. - Handle malformed
responses. - Implement bounded retries for transient failures. - Add
timeouts and rate limiting. - Track token usage and estimated API costs
where supported. - Avoid logging secrets or sensitive user content. -
Store provider configuration in environment variables or a secure
configuration mechanism. - Make it possible to add another provider
without rewriting business logic. - Do not treat AI-generated content as
trusted executable instructions.

Design prompts so that generated ideas are varied, technically coherent,
realistic, and aligned with the user's constraints.

## 16. Initial Database Design

Design a normalized relational schema. Consider the following initial
entities:

-   `users`
-   `developer_profiles`
-   `user_skills`
-   `user_technology_preferences`
-   `project_ideas`
-   `project_technologies`
-   `project_features`
-   `project_roadmaps`
-   `roadmap_phases`
-   `roadmap_tasks`
-   `saved_projects`
-   `generation_history`
-   `search_history`
-   `mentor_conversations`
-   `mentor_messages`

Define appropriate: - Primary and foreign keys. - Relationships and
ownership rules. - Unique constraints. - Indexes. - Created and updated
timestamps. - Status fields and enums where appropriate.

Use Flyway migrations. Review the model before implementation and avoid
creating tables that do not support an actual feature.

## 17. UI/UX Requirements

Build a modern, clean, professional SaaS interface.

Design principles: - Clear information hierarchy. - Responsive desktop
and mobile layouts. - Consistent spacing and typography. - Accessible
controls and keyboard navigation. - Helpful loading, error, and empty
states. - Avoid clutter and unnecessary configuration. - Make the Search
and Generate modes easy to discover and switch between.

Include: - Sidebar navigation. - Dashboard. - Project discovery page. -
Search mode. - Generator wizard. - Project cards. - Project detail
pages. - Roadmap visualization. - Task tracking. - Project comparison
interface. - Developer profile. - Settings. - Dark and light themes.

Project cards should display: - Project title. - Short description. -
Difficulty. - Estimated duration. - Main technologies. - Match
explanation when generated from search. - View Details action. - Save
Project action.

## 18. Security and Code Quality

Implement: - Spring Security. - Secure authentication and session/token
handling. - Secure password hashing. - Authorization and ownership
checks. - Input validation. - Centralized exception handling. -
Environment variables for secrets. - Rate limiting for sensitive and
AI-powered endpoints. - Protection against common web vulnerabilities. -
Appropriate CORS and CSRF configuration for the chosen authentication
approach. - Safe handling of user-provided text and AI output. - Unit
and integration tests. - Structured logging without exposing secrets.

Follow: - SOLID principles. - Clean architecture and separation of
concerns. - DTOs rather than exposing JPA entities. - Consistent naming
and formatting. - Small, maintainable components. - Explicit error
handling.

Do not introduce microservices merely for the sake of complexity. Start
with a well-structured modular monolith unless requirements justify a
different architecture.

## 19. Suggested REST API Areas

Design and document REST endpoints for:

-   Authentication and user account.
-   Developer profile and skills.
-   Project search and generation.
-   Project idea details.
-   Saved projects.
-   Project comparison.
-   Roadmap generation and management.
-   Roadmap task updates.
-   AI mentor conversations and messages.
-   User settings.

Use consistent HTTP semantics, request validation, response DTOs,
pagination where appropriate, and meaningful error responses.

Document endpoints with OpenAPI/Swagger.

## 20. Development Milestones

Do not implement the entire system in one step. Work incrementally and
keep the application runnable after each milestone.

### Milestone 1 --- Foundation

-   Repository and project structure.
-   Docker Compose.
-   PostgreSQL.
-   Spring Boot setup.
-   React setup.
-   Flyway.
-   Basic authentication.
-   Initial application shell.

### Milestone 2 --- Developer Profiles

-   Onboarding.
-   Profile management.
-   Skills and technology preferences.
-   Profile persistence.

### Milestone 3 --- Discovery MVP

-   Search and Generate modes.
-   Search query interpretation.
-   Generator configuration.
-   AI provider abstraction.
-   Project idea generation.
-   Structured response validation.
-   Project idea persistence.
-   Project cards and detail page.

### Milestone 4 --- Project Management

-   Save and organize ideas.
-   Favorites and statuses.
-   Search and filter saved projects.
-   Generation and search history.

### Milestone 5 --- AI Roadmaps

-   Roadmap generation.
-   Phases and tasks.
-   Task tracking.
-   Roadmap editing and progress visualization.

### Milestone 6 --- Comparison and Learning

-   Project comparison.
-   Architecture Challenge Mode.
-   Tech Stack Experimenter.

### Milestone 7 --- AI Project Mentor

-   Project-specific conversations.
-   Context-aware assistance.
-   Architecture and task guidance.

### Milestone 8 --- Quality and Deployment

-   Automated tests.
-   Security review.
-   Performance improvements.
-   CI/CD.
-   Deployment documentation.
-   Production configuration.

Prioritize a functional Discovery MVP before implementing advanced
features.

## 21. Coding Agent Workflow and Instructions

Before writing code:

1.  Analyze the requirements.
2.  Identify ambiguities, assumptions, and risks.
3.  Propose the overall architecture.
4.  Define backend package structure.
5.  Define frontend folder structure.
6.  Design the initial database schema.
7.  Define the AI integration approach.
8.  Identify the initial API contracts.
9.  Create a phased implementation plan.
10. Explain important technical decisions.

**Do not start coding until the architecture and implementation plan
have been presented.**

After approval, implement one milestone at a time.

For every milestone: - Implement working functionality rather than
placeholder screens. - Write tests alongside the implementation. - Run
relevant tests and builds. - Fix compilation and runtime errors before
moving on. - Update README.md. - Document API changes. - Summarize
completed work and remaining tasks. - Explain how to run the application
locally.

Additional rules: - Do not generate the entire application in one
response. - Do not use mock data as a substitute for actual
functionality in completed features. - Do not hardcode API keys or
secrets. - Keep frontend and backend independently maintainable. - Do
not overengineer the MVP. - Make reasonable assumptions and document
them. - Ask questions only when a missing decision materially blocks
implementation. - Keep the project runnable after every milestone. -
Prefer simple, well-tested solutions over unnecessary abstractions.

## 22. MVP Acceptance Criteria

The first usable release is complete when a user can:

1.  Register and log in.
2.  Create and edit a developer profile.
3.  Open the Discover Projects page.
4.  Search using a natural-language description.
5.  Configure and use the guided project generator.
6.  Receive 3--5 distinct, relevant project ideas.
7.  See each idea's difficulty, duration, technology stack, features,
    and match explanation.
8.  Open a detailed project view.
9.  Save and revisit an idea.
10. Generate a practical roadmap for a selected idea.
11. Track roadmap task completion.
12. Use the application with data persisted in PostgreSQL.

The Search and Generate modes must both be functional in the MVP.

## 23. First Task

Start by analyzing this specification.

Present: 1. Proposed architecture and major components. 2. Backend and
frontend folder structures. 3. Initial database ERD or entity
relationship description. 4. AI provider and prompt design. 5. Initial
REST API contract. 6. Milestones and implementation order. 7. Risks,
assumptions, and important technical trade-offs.

Do not write application code yet. Wait for the architecture review
before beginning implementation.

-- Milestone 2: developer profiles and the technology catalog.
-- Enum-valued columns use CHECK constraints that mirror the Java enums (see profile.domain).

CREATE TABLE technologies (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(40) NOT NULL,
    slug       VARCHAR(48) NOT NULL,
    category   VARCHAR(20) NOT NULL,
    curated    BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_technologies_slug UNIQUE (slug),
    CONSTRAINT ck_technologies_category CHECK (category IN ('LANGUAGE', 'FRAMEWORK', 'DATABASE', 'TOOL'))
);

CREATE INDEX ix_technologies_curated_category ON technologies (curated, category);

CREATE TABLE developer_profiles (
    user_id            UUID        PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    experience_level   VARCHAR(20) NOT NULL,
    preferred_duration VARCHAR(30),
    version            BIGINT      NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_profiles_experience CHECK (experience_level IN
        ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'PROFESSIONAL')),
    CONSTRAINT ck_profiles_duration CHECK (preferred_duration IN
        ('WEEKEND', 'ONE_TO_TWO_WEEKS', 'ONE_MONTH', 'TWO_TO_THREE_MONTHS', 'LONG_TERM'))
);

CREATE TABLE profile_interests (
    user_id  UUID        NOT NULL REFERENCES developer_profiles (user_id) ON DELETE CASCADE,
    interest VARCHAR(40) NOT NULL,
    PRIMARY KEY (user_id, interest),
    CONSTRAINT ck_profile_interests CHECK (interest IN (
        'AI_MACHINE_LEARNING', 'BACKEND', 'FULL_STACK', 'DEVOPS', 'CYBERSECURITY', 'AUTOMATION',
        'CLOUD_COMPUTING', 'DISTRIBUTED_SYSTEMS', 'DATA_ENGINEERING', 'MOBILE', 'DEVELOPER_TOOLS'))
);

CREATE TABLE profile_learning_objectives (
    user_id   UUID        NOT NULL REFERENCES developer_profiles (user_id) ON DELETE CASCADE,
    objective VARCHAR(40) NOT NULL,
    PRIMARY KEY (user_id, objective),
    CONSTRAINT ck_profile_objectives CHECK (objective IN (
        'LEARN_NEW_TECHNOLOGY', 'ARCHITECTURE_AND_DESIGN', 'PRACTICE_BACKEND_OR_FRONTEND',
        'BUILD_PORTFOLIO', 'EXPLORE_AI', 'SOLVE_REAL_PROBLEMS', 'TESTING_AND_DEVOPS'))
);

CREATE TABLE profile_orientations (
    user_id     UUID        NOT NULL REFERENCES developer_profiles (user_id) ON DELETE CASCADE,
    orientation VARCHAR(20) NOT NULL,
    PRIMARY KEY (user_id, orientation),
    CONSTRAINT ck_profile_orientations CHECK (orientation IN ('PERSONAL_USE', 'PORTFOLIO', 'COMMERCIAL'))
);

-- Replaces the spec's user_skills + user_technology_preferences: one row per (technology, relation).
CREATE TABLE profile_technologies (
    user_id       UUID        NOT NULL REFERENCES developer_profiles (user_id) ON DELETE CASCADE,
    technology_id UUID        NOT NULL REFERENCES technologies (id),
    relation      VARCHAR(10) NOT NULL,
    PRIMARY KEY (user_id, technology_id, relation),
    CONSTRAINT ck_profile_technologies_relation CHECK (relation IN ('KNOWN', 'PRACTICE', 'LEARN'))
);

CREATE INDEX ix_profile_technologies_technology ON profile_technologies (technology_id);

-- Curated catalog. Slugs must equal Slugs.of(name) (verified by ProfileIT).
INSERT INTO technologies (name, slug, category, curated) VALUES
    ('Java', 'java', 'LANGUAGE', TRUE),
    ('Python', 'python', 'LANGUAGE', TRUE),
    ('JavaScript', 'javascript', 'LANGUAGE', TRUE),
    ('TypeScript', 'typescript', 'LANGUAGE', TRUE),
    ('C#', 'csharp', 'LANGUAGE', TRUE),
    ('C++', 'cpp', 'LANGUAGE', TRUE),
    ('Go', 'go', 'LANGUAGE', TRUE),
    ('Rust', 'rust', 'LANGUAGE', TRUE),
    ('Kotlin', 'kotlin', 'LANGUAGE', TRUE),
    ('Swift', 'swift', 'LANGUAGE', TRUE),
    ('PHP', 'php', 'LANGUAGE', TRUE),
    ('Ruby', 'ruby', 'LANGUAGE', TRUE),
    ('Scala', 'scala', 'LANGUAGE', TRUE),
    ('Dart', 'dart', 'LANGUAGE', TRUE),
    ('SQL', 'sql', 'LANGUAGE', TRUE),

    ('Spring Boot', 'spring-boot', 'FRAMEWORK', TRUE),
    ('React', 'react', 'FRAMEWORK', TRUE),
    ('Angular', 'angular', 'FRAMEWORK', TRUE),
    ('Vue.js', 'vuejs', 'FRAMEWORK', TRUE),
    ('Next.js', 'nextjs', 'FRAMEWORK', TRUE),
    ('Svelte', 'svelte', 'FRAMEWORK', TRUE),
    ('Node.js', 'nodejs', 'FRAMEWORK', TRUE),
    ('Express', 'express', 'FRAMEWORK', TRUE),
    ('NestJS', 'nestjs', 'FRAMEWORK', TRUE),
    ('Django', 'django', 'FRAMEWORK', TRUE),
    ('Flask', 'flask', 'FRAMEWORK', TRUE),
    ('FastAPI', 'fastapi', 'FRAMEWORK', TRUE),
    ('.NET', 'net', 'FRAMEWORK', TRUE),
    ('ASP.NET Core', 'aspnet-core', 'FRAMEWORK', TRUE),
    ('Quarkus', 'quarkus', 'FRAMEWORK', TRUE),
    ('Ruby on Rails', 'ruby-on-rails', 'FRAMEWORK', TRUE),
    ('Laravel', 'laravel', 'FRAMEWORK', TRUE),
    ('Flutter', 'flutter', 'FRAMEWORK', TRUE),
    ('React Native', 'react-native', 'FRAMEWORK', TRUE),
    ('PyTorch', 'pytorch', 'FRAMEWORK', TRUE),
    ('TensorFlow', 'tensorflow', 'FRAMEWORK', TRUE),
    ('LangChain', 'langchain', 'FRAMEWORK', TRUE),

    ('PostgreSQL', 'postgresql', 'DATABASE', TRUE),
    ('MySQL', 'mysql', 'DATABASE', TRUE),
    ('MongoDB', 'mongodb', 'DATABASE', TRUE),
    ('Redis', 'redis', 'DATABASE', TRUE),
    ('SQLite', 'sqlite', 'DATABASE', TRUE),
    ('Elasticsearch', 'elasticsearch', 'DATABASE', TRUE),
    ('Cassandra', 'cassandra', 'DATABASE', TRUE),
    ('DynamoDB', 'dynamodb', 'DATABASE', TRUE),
    ('Neo4j', 'neo4j', 'DATABASE', TRUE),
    ('ClickHouse', 'clickhouse', 'DATABASE', TRUE),

    ('Docker', 'docker', 'TOOL', TRUE),
    ('Kubernetes', 'kubernetes', 'TOOL', TRUE),
    ('Apache Kafka', 'apache-kafka', 'TOOL', TRUE),
    ('RabbitMQ', 'rabbitmq', 'TOOL', TRUE),
    ('Terraform', 'terraform', 'TOOL', TRUE),
    ('GitHub Actions', 'github-actions', 'TOOL', TRUE),
    ('AWS', 'aws', 'TOOL', TRUE),
    ('Google Cloud', 'google-cloud', 'TOOL', TRUE),
    ('Azure', 'azure', 'TOOL', TRUE),
    ('GraphQL', 'graphql', 'TOOL', TRUE),
    ('gRPC', 'grpc', 'TOOL', TRUE),
    ('Prometheus', 'prometheus', 'TOOL', TRUE),
    ('Grafana', 'grafana', 'TOOL', TRUE),
    ('OpenAI API', 'openai-api', 'TOOL', TRUE),
    ('Git', 'git', 'TOOL', TRUE),
    ('Linux', 'linux', 'TOOL', TRUE);

# OpsPilot

Operational intelligence for prioritizing B2B accounts with explainable analytics and AI-assisted interpretation.

**Live Demo:** [https://opspilot-9ja.pages.dev/](https://opspilot-9ja.pages.dev/)

[![Java 17](https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white)](backend/pom.xml)
[![Spring Boot 3.5](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=springboot&logoColor=white)](backend/pom.xml)
[![Angular 22](https://img.shields.io/badge/Angular-22-DD0031?logo=angular&logoColor=white)](frontend/package.json)
[![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)](backend/docker-compose.yml)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?logo=docker&logoColor=white)](backend/Dockerfile)

## Overview

OpsPilot is a full-stack operational intelligence platform for B2B account management. It consolidates revenue, orders, support activity, and engagement into a trusted operational view, then produces three deterministic analytics:

- **Risk** — operational exposure that may require intervention.
- **Potential** — commercial opportunity supported by account signals.
- **Priority** — a combined score used to rank which accounts need attention first.

The result is an explainable attention queue backed by operational evidence. An optional AI Account Analyst interprets the same trusted context without replacing the business rules.

## Live Demo

Explore the public demo at **[opspilot-9ja.pages.dev](https://opspilot-9ja.pages.dev/)**.

The demo uses fictional data and is intentionally read-only. You can navigate the account portfolio, inspect the priority ranking and score factors, review operational records, and request an AI Account Analyst report. Account and operational-data changes are disabled in both the Angular interface and the backend API.

To protect the public environment and the AI provider's free tier, AI analysis is governed by persistent usage controls:

- 3 analyses per visitor per day;
- 20 analyses globally per day;
- a 30-second cooldown per visitor.

The frontend is the primary demo entry point. The public backend is available at [https://147-15-32-26.sslip.io](https://147-15-32-26.sslip.io), with health status at [`/api/health`](https://147-15-32-26.sslip.io/api/health).

## Screenshots

Selected views from the live public demo.

### Home

Product entry point and positioning around explainable account prioritization.

![OpsPilot Home](docs/screenshots/home.webp)

### Attention Queue

Portfolio-level ranking based on deterministic Risk, Potential and Priority analytics.

![OpsPilot Attention Queue](docs/screenshots/dashboard.webp)

### Account Detail

Account-level operational signals, deterministic scores and visible scoring evidence.

![OpsPilot Account Detail](docs/screenshots/account-detail.webp)

### AI Account Analyst

AI-assisted interpretation of trusted deterministic analytics, with concerns and recommended actions.

![OpsPilot AI Account Analyst](docs/screenshots/ai-account-analyst.webp)

## Key Features

- B2B account portfolio management
- Deterministic Risk and Potential scoring with factor contributions
- Priority scoring and backend-ranked attention queue
- Revenue trend, order, support, engagement, and interaction analysis
- Account-level operational snapshots and history
- On-demand AI interpretation grounded in trusted backend context
- Read-only public demo with fictional data
- Persistent per-visitor and global AI usage controls
- Responsive Angular UI with light and dark themes
- PostgreSQL persistence with Flyway-managed migrations

## How It Works

```text
Operational data
      |
      v
Deterministic backend analytics
      |
      v
Risk + Potential + Priority
      |
      v
Ranked attention queue
      |
      v
Optional AI interpretation
```

**Risk, Potential, and Priority are not calculated by the LLM.** Spring services calculate them from explicit, tested rules. These results remain authoritative even when AI is unavailable.

The LLM receives the account snapshot, score levels, and factor contributions as trusted context. Its role is limited to summarizing the situation, highlighting evidence-based concerns, and recommending grounded next actions. The prompt explicitly prevents the model from recalculating or challenging the scores.

This boundary keeps business decisions reproducible and testable while using generative AI where natural-language interpretation is useful.

## Architecture

```text
                         +--------------------------+
                         | Cloudflare Pages         |
User ------------------> | Angular SPA              |
  |                      +--------------------------+
  |
  | HTTPS / REST / JSON
  v
+--------------------------+
| Caddy reverse proxy      |  Oracle Cloud VM
+--------------------------+
             |
             | localhost:8080
             v
+--------------------------+       +----------------------+
| Spring Boot API          | ----> | Neon PostgreSQL      |
| deterministic analytics |       | Flyway schema        |
+--------------------------+       +----------------------+
             |
             | optional AI request
             v
+--------------------------+
| Groq API                 |
| openai/gpt-oss-120b      |
+--------------------------+
```

- **Angular SPA:** presents accounts, operational evidence, analytics, ranking, and the on-demand analyst experience.
- **Spring Boot API:** owns validation, operational services, deterministic scoring, demo protections, and AI orchestration.
- **PostgreSQL / Neon:** persists business data and public-demo AI quotas; Flyway is the schema authority.
- **Groq:** serves the configured language model through a provider-neutral backend boundary. The browser never receives the API key.
- **Cloudflare Pages:** hosts the frontend build.
- **OCI, Caddy, and systemd:** run the backend behind HTTPS while keeping the application port private to the VM.

## Tech Stack

| Area | Technologies |
| --- | --- |
| Backend | Java 17, Spring Boot 3.5, Spring Web, Spring Data JPA, Hibernate, Bean Validation, Maven |
| Frontend | Angular 22, TypeScript 6, Angular Signals, RxJS, SCSS |
| Database | PostgreSQL 17 locally, Neon PostgreSQL in the public demo, Flyway |
| AI | Groq Chat Completions API, `openai/gpt-oss-120b`, Spring `RestClient`, structured JSON responses |
| Infrastructure | Oracle Cloud Infrastructure, Terraform, Oracle Linux, Caddy, systemd, Cloudflare Pages |
| Containers | Multi-stage backend Dockerfile; Docker Compose for local PostgreSQL |
| Testing | JUnit 5, Spring Boot Test, Mockito, MockMvc, Angular TestBed, Vitest |

## AI Architecture

Application services depend on the `LlmClient` interface rather than a provider SDK. `GroqLlmClient` is the current implementation, so another provider can be introduced without changing deterministic analytics or account business logic.

The integration has explicit contracts and failure boundaries:

- `AccountAnalysisContextBuilder` assembles operational data and authoritative analytics.
- `AccountAiAnalysis` defines a structured result with a summary, key concerns, and recommended actions with evidence.
- The provider is instructed to return a JSON object only; unknown or malformed fields are rejected.
- Groq requests use `response_format: { "type": "json_object" }` and `include_reasoning: false`.
- Connection and read timeouts are configurable.
- Missing configuration and provider availability failures return `503`; invalid provider responses return `502`.
- The API key and all other secrets are supplied at runtime and are not stored in the repository.

### Demo quota protection

Public-demo AI usage is persisted in PostgreSQL, so limits survive process restarts and are shared across application requests. The visitor identifier is derived from the client IP with HMAC-SHA-256; only the keyed hash is stored, never the raw IP.

The service enforces a visitor daily quota, a global daily quota, and a visitor-only cooldown. Transactional updates use pessimistic database locks for existing quota rows. Rejected requests return `429 Too Many Requests`; active cooldown responses also include `Retry-After`.

## Deterministic Analytics

Analytics are calculated from an account operational snapshot containing current and previous monthly revenue, revenue change, engagement, delayed orders, open and critical support tickets, and the latest interaction time.

- **Risk** considers revenue decline, delayed orders, open support load, critical tickets, low engagement, and inactivity.
- **Potential** considers revenue growth, engagement, revenue strength, interaction recency, and operational stability.
- **Priority** combines Risk and Potential with greater weight on Risk, assigns a level, and drives the attention queue.

Active and onboarding accounts are ranked by descending Priority, with account name as the deterministic tie-breaker. Inactive accounts are excluded from that queue. The API returns individual Risk and Potential factor contributions so the UI can explain why a score was produced.

Dedicated unit tests cover thresholds, levels, weighting, filtering, ordering, and factor contributions. The scoring path does not depend on an LLM or external AI availability.

## Public Demo Safety

- The Angular demo build hides account and operational write controls.
- The backend demo profile independently guards write endpoints and returns `403 Forbidden`.
- All demonstration business data is fictional.
- AI requests are protected by persisted daily quotas and cooldowns.
- Secrets and deployment-specific configuration are injected through environment variables.
- CORS accepts explicit configured origins rather than wildcards.
- Caddy terminates public HTTPS traffic; port `8080` is bound to localhost and is not exposed by the OCI network policy.
- PostgreSQL is hosted separately on Neon and is not exposed from the application VM.

The demo is designed for portfolio evaluation. It does not claim to be a multi-tenant commercial environment or use the quota layer as a substitute for authentication.

## API Overview

### Read endpoints

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/api/health` | Service health |
| `GET` | `/api/accounts` | Account portfolio |
| `GET` | `/api/accounts/{accountId}` | Account details |
| `GET` | `/api/accounts/{accountId}/snapshot` | Consolidated operational snapshot |
| `GET` | `/api/accounts/{accountId}/orders` | Account orders |
| `GET` | `/api/accounts/{accountId}/tickets` | Account support tickets |
| `GET` | `/api/accounts/{accountId}/interactions` | Account interactions |
| `GET` | `/api/accounts/{accountId}/analytics` | Risk, Potential, and Priority assessment |
| `GET` | `/api/accounts/priorities` | Ranked attention queue |

### Write and on-demand endpoints

| Method | Endpoint | Purpose | Public demo |
| --- | --- | --- | --- |
| `POST` | `/api/accounts` | Create an account | Blocked |
| `PUT` | `/api/accounts/{accountId}` | Update an account | Blocked |
| `POST` | `/api/accounts/{accountId}/orders` | Record an order | Blocked |
| `POST` | `/api/accounts/{accountId}/tickets` | Record a support ticket | Blocked |
| `POST` | `/api/accounts/{accountId}/interactions` | Record an interaction | Blocked |
| `POST` | `/api/accounts/{accountId}/ai-analysis` | Generate a structured interpretation | Available with usage limits |

## Local Development

### Prerequisites

- JDK 17
- A Node.js release supported by Angular 22 and npm
- Docker with Docker Compose, or an equivalent PostgreSQL instance
- Git

### 1. Clone the repository

```bash
git clone https://github.com/pauloemilio-tech/opsPilot.git
cd opsPilot
```

### 2. Start PostgreSQL

The provided Compose file starts PostgreSQL 17 with local development defaults:

```bash
cd backend
docker compose up -d
```

Flyway applies the schema automatically when the backend starts. Hibernate validates the resulting mappings rather than creating the schema.

### 3. Start the backend

Linux or macOS:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

The optional `dev` profile loads an idempotent fictional dataset. Omit the profile argument to start with an empty migrated database. The API runs at `http://localhost:8080`.

### 4. Start the frontend

In a second terminal:

```bash
cd frontend
npm ci
npm start
```

Open `http://localhost:4200`. The Angular development server proxies `/api` to `http://localhost:8080`.

AI configuration is optional for application startup. Without an API key, the deterministic product remains available and only AI analysis requests return `503 Service Unavailable`.

## Environment Variables

Only variable names and purposes are documented here; secrets must remain in runtime configuration.

### Application and database

| Variable | Purpose |
| --- | --- |
| `DB_URL` | Complete PostgreSQL JDBC URL; otherwise composed from the host variables below |
| `DB_HOST` | PostgreSQL host used by the default JDBC URL |
| `DB_PORT` | PostgreSQL port |
| `DB_NAME` | PostgreSQL database name |
| `DB_USER` | PostgreSQL username |
| `DB_PASSWORD` | PostgreSQL password |
| `SERVER_PORT` | Explicit Spring Boot HTTP port |
| `PORT` | Fallback platform-assigned HTTP port |
| `CORS_ALLOWED_ORIGINS` | Comma-separated, explicit frontend origins |
| `HIBERNATE_SQL_LOG_LEVEL` | Hibernate SQL logging level |
| `DEMO_READ_ONLY` | Enables or disables the backend demo write guard in the demo profile |

### AI and demo protection

| Variable | Purpose |
| --- | --- |
| `AI_API_KEY` | Groq API credential |
| `AI_MODEL` | Provider model identifier |
| `AI_BASE_URL` | OpenAI-compatible provider base URL |
| `AI_CONNECT_TIMEOUT` | Provider connection timeout |
| `AI_READ_TIMEOUT` | Provider response timeout |
| `AI_MAX_TOKENS` | Maximum completion token budget |
| `AI_DEMO_RATE_LIMIT_ENABLED` | Enables persisted demo quota enforcement |
| `AI_DEMO_MAX_REQUESTS_PER_VISITOR_PER_DAY` | Daily per-visitor allowance |
| `AI_DEMO_MAX_REQUESTS_PER_DAY` | Global daily allowance |
| `AI_DEMO_COOLDOWN_SECONDS` | Minimum interval between a visitor's requests |
| `AI_DEMO_TRUST_FORWARDED_HEADERS` | Allows client address resolution from trusted proxy headers |
| `AI_DEMO_VISITOR_HASH_SECRET` | Secret key used to HMAC visitor identifiers |

The current defaults are defined in [`application.yml`](backend/src/main/resources/application.yml), while demo overrides are defined in [`application-demo.yml`](backend/src/main/resources/application-demo.yml).

## Testing

Start the local PostgreSQL container before backend persistence and integration tests.

Backend, from `backend/`:

```bash
./mvnw test
```

Windows PowerShell:

```powershell
.\mvnw.cmd test
```

Frontend, from `frontend/`:

```bash
npm test
```

The suite covers deterministic scoring and ranking, service and controller behavior, Flyway/JPA persistence, demo write protection, AI context and prompt construction, provider request/response handling, AI quotas and cooldowns, API clients, routes, and Angular components.

Production builds can be checked with `./mvnw package` (or `.\mvnw.cmd package`) and `npm run build`.

## Deployment

The public portfolio environment uses:

- **Frontend:** Angular demo build on Cloudflare Pages.
- **Backend:** Java 17 on an Oracle Cloud Infrastructure Always Free VM running Oracle Linux, managed by systemd.
- **Edge:** Caddy as the HTTPS reverse proxy to the Spring Boot process on localhost.
- **Database:** Neon PostgreSQL with Flyway migrations.
- **AI:** Groq free tier using `openai/gpt-oss-120b`.

Terraform in [`infrastructure/terraform`](infrastructure/terraform) provisions the OCI network and compute foundation. Its network policy exposes only public web ports and administrator-restricted SSH; application and database ports are not opened publicly. Application secrets and environment-specific settings are supplied outside source control through environment variables.

The frontend demo is the intended entry point. The backend URL is published for API visibility and health checks, not as the primary user experience.

## Design Decisions and Engineering Highlights

- **Deterministic rules before generative AI:** auditable Java services own scores and ordering; AI only interprets their output.
- **Provider abstraction:** `LlmClient` isolates application logic from the current Groq implementation.
- **Defense-in-depth demo safety:** the frontend removes mutation controls and the API independently rejects writes.
- **Persistent quota coordination:** PostgreSQL-backed counters, transactions, and pessimistic row locks coordinate shared AI allowances.
- **Versioned schema evolution:** Flyway is the single source of truth for database structure.
- **Explicit provider failures:** timeouts, upstream availability, invalid responses, and quota rejections map to distinct API behavior.
- **Constrained cloud deployment:** the system runs across free-tier services with a private application port and HTTPS reverse proxy.
- **Infrastructure as code:** Terraform captures the OCI network and compute baseline without placing credentials in source control.

## Project Status

**Production-ready portfolio demo.** OpsPilot is publicly deployed for technical evaluation and demonstrates a complete backend Java / full-stack delivery path. It is a portfolio system, not a commercial SaaS product.

## Author

**Paulo Emilio**<br>
Backend Java / Full Stack Developer

- [GitHub](https://github.com/pauloemilio-tech)
- [LinkedIn](https://www.linkedin.com/in/paulo-emilio-tech/)
- [Project repository](https://github.com/pauloemilio-tech/opsPilot)

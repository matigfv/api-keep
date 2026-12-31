# api-keep

A file storage and sharing backend, built with Spring Boot. Each workspace gets its own file/folder tree on disk, with real-time updates over WebSocket and API-key connections for other systems. User identity and workspace membership are delegated to [api-identity](https://github.com/matiasferrerovilas/api-identity) — this service only owns files and folders.

## Features

- **File tree per workspace**: nested folders on local disk, addressed by an auto-created root (`Home`)
- **Upload / download**: multipart upload (50MB app-level limit), single-file download, and on-the-fly zip download for folders
- **Move, rename, delete**: full tree management, with descendants relocated automatically when a folder moves or is renamed
- **Search**: by name, and by content of `.txt`/`.md` files and PDFs. PDF text is extracted in the background with [LiteParse](https://github.com/run-llama/liteparse) (`lit` on the `PATH`, or `OCR_COMMAND`; `OCR_ENABLED=false` turns it off)
- **Checksums**: SHA-256 computed on upload and returned with file metadata
- **API connections**: an admin generates an API key that grants another system `READ` or `READ_WRITE` access to specific folders (`/v1/connected`, `X-API-Key` header)
- **Real-time updates**: WebSocket (STOMP/SockJS) push on upload, rename, move, and delete, so other sessions don't need to refetch the whole tree
- **User authentication**: Keycloak OAuth2 / JWT (RS256) resource server
- **API documentation**: Swagger/OpenAPI UI
- **Database migrations**: Liquibase (`ddl-auto: none`)

Not supported yet: video and SVG uploads, file versioning, trash/undo-delete.

## Tech Stack

- **Java 25** with **Spring Boot 4.1**
- **MySQL 8.0** database
- **Liquibase** for database migrations
- **MapStruct** for object mapping
- **Spring Security** with OAuth2 / Keycloak JWT
- **Spring Web** for REST endpoints
- **Spring Data JPA** for data access
- **RabbitMQ** for cross-app events (`file-sharing.topic` exchange)
- **WebSocket (STOMP/SockJS)** for real-time tree updates
- **Redis** for caching
- **JUnit 5 + Mockito** for testing

## Prerequisites

- Java 25 JDK
- Docker and Docker Compose
- MySQL 8.0+ (or use the provided Docker Compose setup)
- Gradle 9+
- A running [api-identity](https://github.com/matiasferrerovilas/api-identity) instance — every file operation verifies workspace membership against it

## Getting Started

### Local Development

1. **Clone the repository**
   ```bash
   git clone https://github.com/matiasferrerovilas/api-file-share.git api-keep
   cd api-keep
   ```

2. **Run api-identity** alongside this service (defaults to `http://localhost:8082`, configured via `identity.base-url`).

3. **Set up the database**
   - Create a MySQL database named `files`
   - Or use the provided Docker Compose setup:
     ```bash
     docker compose -f docker-compose/docker-compose.yml up -d
     ```

4. **Configure application properties**
   Create `src/main/resources/application-dev.yaml` (or export env vars) with your database, RabbitMQ, and storage settings. Key properties:
   ```yaml
   app:
     storage:
       base-path: /path/to/local/storage   # STORAGE_BASE_PATH
   spring:
     datasource:
       url: jdbc:mysql://localhost:3306/files
       username: your_username
       password: your_password
   ```

5. **Run the application**
   ```bash
   ./gradlew bootRun --args='--spring.profiles.active=dev'
   ```

### Demo Mode

Running with the `demo` profile enabled (alongside `dev`/`prod` — it only adds a seeder, it doesn't
replace the datasource/storage config those provide) seeds a handful of sample folders/files on
startup, against workspace id `1`:

```bash
./gradlew bootRun --args='--spring.profiles.active=dev,demo'
```

This is a suite-wide convention: workspace `1` is shared across every backend's own `demo`
profile (api-identity creates the workspace itself; this service and others only seed their own
domain rows against it). Seeding is idempotent — if any file already exists for that workspace,
the seeder skips and logs instead of duplicating data, so restarting in `demo` mode is safe.
`DemoDataSeeder` is gated behind `@Profile("demo")` and never runs otherwise.

### Docker Build

```bash
docker build -t api-keep .

docker run -p 8081:8081 \
  -e DB_URL=jdbc:mysql://db:3306/files \
  -e DB_USERNAME=your_username \
  -e DB_PASSWORD=your_password \
  -e STORAGE_BASE_PATH=/mnt/storage \
  -v /mnt/storage:/mnt/storage \
  api-keep
```

### All-in-one image

`mferrerovilas/keep` serves the API and the frontend on the same port. Images are published for `linux/arm64` only.

You also need an OIDC provider, Keycloak by default. In your realm:

- a public client `fe-keep` with PKCE, with `http://localhost:8080/*` as redirect URI and `http://localhost:8080` as web origin
- the roles `ROLE_ADMIN`, `ROLE_FAMILY` and `ROLE_GUEST`, assigned to your users
- an `email` claim in the access token

Create `compose.yml` and change the password:

```yaml
x-backend: &backend
  DB_USERNAME: root
  DB_PASSWORD: change-me
  RABBIT_URL: rabbitmq
  RABBIT_USERNAME: keep
  RABBIT_PASSWORD: change-me
  REDIS_URL: redis
  CORS_ALLOWED_ORIGINS: http://localhost:8080

services:
  keep:
    image: mferrerovilas/keep:latest
    ports:
      - "8080:8081"
    environment:
      <<: *backend
      DB_URL: jdbc:mysql://mysql:3306/files?createDatabaseIfNotExist=true
      IDENTITY_API_URL: http://identity:8081
    volumes:
      - files:/mnt/storage
    depends_on:
      mysql: { condition: service_healthy }
      storage-init: { condition: service_completed_successfully }
    restart: unless-stopped

  identity:
    image: mferrerovilas/api-identity:latest
    ports:
      - "127.0.0.1:8082:8081"
    environment:
      <<: *backend
      DB_URL: jdbc:mysql://mysql:3306/identity?createDatabaseIfNotExist=true
    depends_on:
      mysql: { condition: service_healthy }
    restart: unless-stopped

  storage-init:
    image: busybox
    command: chown -R 65532:65532 /mnt/storage
    volumes:
      - files:/mnt/storage

  mysql:
    image: mysql:8.4
    environment:
      MYSQL_ROOT_PASSWORD: change-me
    volumes:
      - mysql:/var/lib/mysql
    healthcheck:
      test: ["CMD", "mysqladmin", "ping", "-h", "127.0.0.1", "-pchange-me"]
      interval: 5s
      retries: 30
    restart: unless-stopped

  rabbitmq:
    image: rabbitmq:4
    environment:
      RABBITMQ_DEFAULT_USER: keep
      RABBITMQ_DEFAULT_PASS: change-me
    restart: unless-stopped

  redis:
    image: valkey/valkey:8-alpine
    restart: unless-stopped

volumes:
  files:
  mysql:
```

Start it with `docker compose up -d`. On the first start, `docker compose logs identity` shows `Setup token: ...`. Save your provider once with that token:

```bash
curl -X POST http://localhost:8082/v1/setup -H 'Content-Type: application/json' -d '{
  "token": "<setup token>",
  "settings": {
    "issuerUrl": "https://keycloak.example.com/realms/your-realm",
    "clients": { "keep": "fe-keep" }
  }
}'
```

Keep and its frontend read that configuration from identity. Setting `KC_URL_REALM` or `OIDC_ISSUER_URL` on the backends, or mounting your own `/app/web/config.js`, still overrides it.

```bash
docker compose up -d
```

Then open <http://localhost:8080>. The image is built from the latest frontend image; run the CI workflow again to pick up a newer frontend.

## API Overview

All endpoints are under `/v1` and require a valid Keycloak-issued JWT.

| Method | Path | Description |
|---|---|---|
| GET | `/v1/folders/tree` | Full file/folder tree for the current workspace |
| GET | `/v1/folders/{id}/download` | Download a file, or a zipped folder |
| POST | `/v1/folders/upload` | Upload a file (multipart) |
| POST | `/v1/folders` | Create a folder |
| PATCH | `/v1/folders/{id}` | Rename a file/folder |
| PATCH | `/v1/folders/{id}/move` | Move a file/folder to a new parent |
| DELETE | `/v1/folders/{id}` | Delete a file/folder |
| GET/PUT | `/v1/settings/defaults/{key}` | Per-user default settings |
| GET | `/v1/users/me` | Current authenticated user |
| POST/GET | `/v1/workspace` | Workspace creation/listing (proxied to api-identity) |
| POST/PUT | `/v1/onboarding` | Onboarding flow |

Full interactive documentation is available at `/swagger-ui.html` once the app is running.

## Authentication

Keycloak OAuth2 with JWT (RS256). Include the token in the `Authorization` header as `Bearer <token>`.

Keycloak is the default. Any OIDC provider that signs with RS256 works by setting `OIDC_ISSUER_URL`, `OIDC_JWKS_URL` and `OIDC_ROLES_CLAIM` (default `realm_access.roles`). Roles must be named `ROLE_ADMIN`, `ROLE_FAMILY` or `ROLE_GUEST`, and the token needs an `email` claim.

## Real-time events

Connect to `/ws` (SockJS) and subscribe to, per workspace:

- `/topic/files/{workspaceId}/new`
- `/topic/files/{workspaceId}/update`
- `/topic/files/{workspaceId}/delete`

Each message is `{ eventType, message }`, where `message` is the affected file's metadata.

## Architecture

Layer-first hexagonal layout under `api.m2.file`, with features inside each layer:

```
api/             REST controllers
application/     services and mappers
domain/          JPA entities, enums and ports
dto/             request and response records
event/           application events
infrastructure/  adapters; Spring Data under datasource/jpa
shared/          configuration, security, exceptions
```

Outbound ports live in `domain` (repositories, storage) or, when they exchange `dto` types, in `application/<feature>/port` (api-identity, document reader). `infrastructure` implements them.

File use cases are split into browse, upload, download, organization and trash services, with share expiry under `sharing`.

`PackageDependencyRulesTest` enforces the dependency rules between layers: `domain` imports no Spring and no other layer, and `application` imports neither `infrastructure` nor web types.

Calls to api-identity time out after `IDENTITY_CONNECT_TIMEOUT` (default `5s`) and `IDENTITY_READ_TIMEOUT` (default `10s`).

## Testing

```bash
./gradlew test
```

Run tests and checkstyle together:

```bash
./gradlew test checkstyleMain
```

## License

See the [LICENSE](LICENSE) file for details.

# dread-server

Self-hosted sync server for **dread** – stores your PDFs/EPUBs and keeps reading positions in sync between the web app ([`dread`](../dread)) and the mobile app ([`dread-mobile`](../dread-mobile)).

Quarkus 4 · Java 21 · PostgreSQL · files on disk.

Besides syncing, the server supports **friends** (added by exact username, request + accept), **loans** (borrow a single book or a friend's whole library, including future books; the owner accepts, declines or revokes; borrowers read with their own progress), **private books** (hidden from friends, not requestable and excluded from whole-library loans; making a book private ends its existing loans), per-reader 1–5 star **ratings**, a friend's daily **reading activity** (pages per day, no titles) and private **quotes** (saved text selections with an optional note).

## Run it (self-hosting)

```bash
cp .env.example .env              # set DREAD_DB_PASSWORD
docker compose up -d              # server on :8080
docker compose --profile web up -d   # + web app on :8000 (builds ../dread)
```

The first account you register becomes the owner; afterwards registration is closed unless `DREAD_REGISTRATION_OPEN=true`. To invite people without opening sign-ups to everyone, also set `DREAD_REGISTRATION_CODE` and share that code.
Put a TLS reverse proxy (Caddy, Traefik, nginx) in front – the iOS app requires HTTPS for non-LAN servers.

Backups: the `db` volume (metadata + positions) and the `books` volume (files + covers).

## Configuration

| Env | Default | |
|---|---|---|
| `DREAD_DB_URL` | `jdbc:postgresql://localhost:5432/dread` | JDBC URL |
| `DREAD_DB_USER` / `DREAD_DB_PASSWORD` | `dread` / `dread` | DB credentials |
| `DREAD_STORAGE_PATH` | `/data/books` | book files & covers |
| `DREAD_REGISTRATION_OPEN` | `false` | allow sign-ups after the first user |
| `DREAD_REGISTRATION_CODE` | – | invite code new users must enter (share it with people you invite) |
| `DREAD_MAX_UPLOAD` | `512M` | max upload size |
| `DREAD_CORS_ORIGINS` | `*` | allowed web origins |
| `DREAD_TOKEN_TTL` | `P180D` | sliding token lifetime |

## API

See [docs/API.md](docs/API.md) (including the friends, loans and quotes endpoints). `PATCH /api/books/{id}` also accepts `{"private": true|false}` (owner only, 403 otherwise) and `{"rating": 1-5}` (`0` clears it). Health: `GET /q/health`.

## Development

```bash
./mvnw quarkus:dev     # dev services start PostgreSQL in Docker, API on :8080
./mvnw test            # integration tests (Docker required)
./mvnw formatter:format impsort:sort
```

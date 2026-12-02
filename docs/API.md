# dread API (v1)

Base path: `/api`. JSON everywhere except file/cover transfer. Timestamps are ISO-8601 instants (UTC, e.g. `2026-11-25T21:14:03.120Z`). IDs are UUIDs.

## Auth

Opaque bearer tokens. Send `Authorization: Bearer <token>` on every endpoint except `GET /api/info`, `POST /api/auth/register`, `POST /api/auth/login`.

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/info` | – | `200 {"name":"dread","version":"1.0.0","registrationOpen":true,"registrationRequiresCode":false}` |
| POST | `/api/auth/register` | `{"username","password","registrationCode"?}` | `201 AuthResponse` · `403` registration closed or wrong/missing code · `409` username taken · `400` validation |
| POST | `/api/auth/login` | `{"username","password"}` | `200 AuthResponse` · `401` |
| POST | `/api/auth/logout` | – | `204` (revokes the presented token) |
| GET | `/api/auth/me` | – | `200 User` |

Registration is open while no user exists (first user bootstraps the instance — register right after deploying, before exposing the server publicly) or when `DREAD_REGISTRATION_OPEN=true`.
When `DREAD_REGISTRATION_CODE` is set (and registration is open), every sign-up after the first user must send it as `registrationCode` — the owner shares this invite code; `/api/info` then reports `registrationRequiresCode: true`. `DREAD_REGISTRATION_OPEN=false` closes sign-ups regardless of the code.
Validation: username 3–32 chars `[a-zA-Z0-9_.-]`, case-insensitive (stored lowercase), password ≥ 8 chars.

```json
// AuthResponse
{ "token": "b64url…", "user": { "id": "uuid", "username": "phil" } }
```

## Books

```json
// Book
{
  "id": "uuid",
  "title": "Dune",
  "author": "Frank Herbert",        // nullable
  "format": "PDF",                   // "PDF" | "EPUB"
  "sizeBytes": 1048576,
  "sha256": "hex",
  "hasCover": true,
  "status": "READING",              // "PLANNED" | "READING" | "DONE"
  "finishedAt": "instant",          // nullable, set while status is DONE
  "pageCount": 412,                 // nullable, last totalPages a reader reported
  "createdAt": "instant",
  "updatedAt": "instant",
  "progress": Progress               // nullable
}
```

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/books` | – | `200 Book[]`, ordered by last read (`progress.updatedAt` desc), then `createdAt` desc |
| POST | `/api/books` | `multipart/form-data`: `file` (required, PDF or EPUB), `cover` (optional image/jpeg\|png\|webp), `title` (optional, defaults to filename without extension), `author` (optional) | `201 Book` · `200 Book` if the same file (sha256) already exists for this user · `415` unsupported format |
| GET | `/api/books/{id}` | – | `200 Book` · `404` |
| PATCH | `/api/books/{id}` | `{"title"?, "author"?, "status"?}` | `200 Book` |
| DELETE | `/api/books/{id}` | – | `204` |
| GET | `/api/books/{id}/file` | – | `200` raw bytes, `Content-Type: application/pdf` or `application/epub+zip`, `ETag: "<sha256>"` |
| GET | `/api/books/{id}/cover` | – | `200` image bytes · `404` no cover |
| PUT | `/api/books/{id}/cover` | raw image body, `Content-Type: image/jpeg\|png\|webp` | `204` · `415` body is not a JPEG/PNG/WebP image |

`title`/`author` max 500 chars (`400` otherwise). Cover images are verified by magic bytes; an invalid upload cover is ignored. Format is detected from file magic bytes (`%PDF` / ZIP with `mimetype` = `application/epub+zip`), not from the filename.
Books of another user are always `404`.

### Shelves / status

New uploads start as `PLANNED`. The first accepted progress write moves a `PLANNED` book to `READING`.
`PATCH {"status":"DONE"}` marks a book finished and sets `finishedAt` to now; patching to any other status clears `finishedAt`.
Clients group the library into shelves by `status` (Planned · Reading · Done).

## Reading progress

```json
// Progress
{
  "locator": "page:12@0.375", // PDF: "page:<1-based page>" optionally followed by "@<offset>" = how far the viewport top is scrolled into that page (0.0–1.0, 4 decimals); EPUB: EPUB CFI string
  "percentage": 0.42,        // 0.0 – 1.0
  "updatedAt": "instant",    // client time when the reader was at this position
  "device": "iPhone",        // nullable, free text
  "page": 42,                // nullable, 1-based page (EPUB: epub.js location index + 1, ~1600 chars per page)
  "totalPages": 412,         // nullable, total pages in the same unit as page
  "jumped": true             // optional, write-only: the reader jumped here (scrubber, sync jump) instead of turning pages
}
```

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/books/{id}/progress` | – | `200 Progress` · `404` none yet |
| PUT | `/api/books/{id}/progress` | `Progress` | `200 Progress` (stored) · `400` `updatedAt` more than 5 min in the future · `409 Progress` if the server already holds a newer `updatedAt` – the body is the newer server state, clients should jump to it |

Conflict resolution is last-write-wins on the client-supplied `updatedAt`. Clients should debounce writes (~1.5 s) and queue them while offline.
When `totalPages` is sent, it becomes the book's `pageCount`. When both the stored and the incoming progress carry `page`, the forward page delta is recorded as reading activity (see Stats); writes marked `jumped` are never counted, unmarked moves faster than one page per 15 s are treated as jumps too, pages are only credited beyond the furthest page already credited (jumping back and re-reading does not count twice), and active time per write is capped at 10 min. `page`/`totalPages` ≤ 100000 and `page ≤ totalPages`, otherwise `400`. Activity of deleted books stays in `days`/`pagesRead` but not in `books`.

## Stats

`GET /api/stats?from=YYYY-MM-DD&to=YYYY-MM-DD` (both optional; default: the last 365 days up to today, server time zone `DREAD_TIMEZONE`, default `Europe/Berlin`).

```json
{
  "from": "2025-11-27",
  "to": "2026-11-26",
  "pagesRead": 1840,              // pages read in range
  "secondsRead": 201600,          // active reading time in range
  "booksFinished": 7,             // books whose finishedAt falls in range
  "totals": { "books": 12, "planned": 3, "reading": 2, "done": 7, "pagesRead": 2310 },
  "days": [ { "date": "2026-11-25", "pages": 34, "seconds": 2700 } ],   // only days with activity, ascending
  "books": [                      // books with activity in range, most pages first
    { "bookId": "uuid", "title": "Dune", "author": "Frank Herbert", "status": "DONE",
      "finishedAt": "instant", "pages": 412, "seconds": 43200, "pagesPerHour": 34.3 }  // pagesPerHour null when seconds = 0
  ]
}
```
`400` when `from` is after `to` or the range exceeds 3 years.

## Errors

Non-2xx responses (except `409` on progress) carry `{"error": "human readable message"}`.

## Limits & config

| Env | Default | Meaning |
|---|---|---|
| `DREAD_STORAGE_PATH` | `/data/books` | where book files and covers live |
| `DREAD_REGISTRATION_OPEN` | `false` | allow sign-ups after the first user |
| `DREAD_REGISTRATION_CODE` | – | invite code required for sign-ups (when set) |
| `DREAD_MAX_UPLOAD` | `512M` | max request body |
| `DREAD_CORS_ORIGINS` | `*` | allowed web origins |
| `DREAD_TOKEN_TTL` | `P180D` | token lifetime (sliding on use) |
| `DREAD_TIMEZONE` | `Europe/Berlin` | day boundaries for stats |

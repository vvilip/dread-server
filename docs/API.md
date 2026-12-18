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
  "rating": 4,                       // nullable, 1–5 stars of the current reader
  "private": false,                  // owner only: hidden from friends; always false for borrowed books
  "pageCount": 412,                 // nullable, last totalPages a reader reported
  "createdAt": "instant",
  "updatedAt": "instant",
  "progress": Progress,              // nullable
  "owner": User                      // null for your own books; the lender for borrowed books
}
```

`GET /api/books` lists your own books **and** books you currently borrow (`owner` set). For a borrowed book, `status`, `finishedAt`, `rating` and `progress` are your own – the owner's reading state is never shown or changed. Borrowers may read the file, read/write progress and EPUB locations and `PATCH` only `status` and `rating`; renaming, `private`, `DELETE` and `PUT /cover` answer `403`. Once a loan ends the book returns `404` for the borrower; their progress is kept and comes back if they borrow it again. Covers (`GET /api/books/{id}/cover`) are also visible to accepted friends of the owner, except for private books.

A private book is left out of `GET /api/friends/{userId}/books`, cannot be requested (`404`) and is not lent through a whole-library loan. Making a book private deletes the loans of that single book.

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/books` | – | `200 Book[]`, ordered by last read (`progress.updatedAt` desc), then `createdAt` desc |
| POST | `/api/books` | `multipart/form-data`: `file` (required, PDF or EPUB), `cover` (optional image/jpeg\|png\|webp), `title` (optional, defaults to filename without extension), `author` (optional) | `201 Book` · `200 Book` if the same file (sha256) already exists for this user · `415` unsupported format |
| GET | `/api/books/{id}` | – | `200 Book` · `404` |
| PATCH | `/api/books/{id}` | `{"title"?, "author"?, "status"?, "rating"?, "private"?}` – `rating` 1–5, `0` clears it | `200 Book` · `400` rating outside 0–5 |
| DELETE | `/api/books/{id}` | – | `204` |
| GET | `/api/books/{id}/file` | – | `200` raw bytes, `Content-Type: application/pdf` or `application/epub+zip`, `ETag: "<sha256>"` |
| GET | `/api/books/{id}/cover` | – | `200` image bytes · `404` no cover |
| PUT | `/api/books/{id}/cover` | raw image body, `Content-Type: image/jpeg\|png\|webp` | `204` · `415` body is not a JPEG/PNG/WebP image |
| GET | `/api/books/{id}/locations` | – | `200` JSON array of EPUB CFIs · `404` none shared yet |
| PUT | `/api/books/{id}/locations` | JSON array of 1–200 000 EPUB CFIs (`epubcfi(…)`, at most 1000 characters inside the parentheses), as produced by epub.js `locations.save()` with 1600 text characters per location | `204` · `400` not an EPUB, or not a non-empty list of CFIs |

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

## Friends

Find people by exact username (case-insensitive); there is no user directory. A friendship needs a request and an accept.

```json
// GET /api/friends
{
  "friends":  [ { "id": "uuid", "username": "bob", "since": "instant" } ],   // sorted by username
  "incoming": [ FriendRequest ],     // requests others sent you
  "outgoing": [ FriendRequest ]      // requests you sent
}
// FriendRequest
{ "id": "uuid", "user": User, "createdAt": "instant" }   // user = the other person
```

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/friends` | – | `200` as above |
| POST | `/api/friends` | `{"username"}` | `201 FriendRequest` · `200 Friend` if they had already asked you (the request is accepted) · `404` unknown username · `400` yourself · `409` already friends or already requested |
| POST | `/api/friends/requests/{id}/accept` | – | `200 Friend` · `404` unless you are the addressee of a pending request |
| DELETE | `/api/friends/requests/{id}` | – | `204` decline (addressee) or withdraw (sender) · `404` |
| DELETE | `/api/friends/{userId}` | – | `204` unfriend; ends all loans between you in both directions · `404` |
| GET | `/api/friends/{userId}/books` | – | `200 FriendBook[]` (their library without private books) · `404` unless you are friends |
| GET | `/api/friends/{userId}/activity` | – | `200 {from, to, days: [{date, pages, seconds}]}` their pages read per day over the last 365 days, no book titles · `404` unless you are friends |

```json
// FriendBook
{ "id": "uuid", "title": "Dune", "author": "Frank Herbert", "format": "EPUB", "hasCover": true,
  "pageCount": 412, "access": "NONE" }   // "NONE" | "REQUESTED" | "BORROWED" – your loan state for this book
```

## Loans

Borrowing means read access to the owner's file with your own progress; nothing is copied and the owner keeps reading. A loan covers one book (`book` set) or the owner's **whole library**, including books added later (`book` null).

```json
// Loan
{
  "id": "uuid",
  "owner": User,
  "borrower": User,
  "book": { "id": "uuid", "title": "Dune", "author": "Frank Herbert", "format": "EPUB", "hasCover": true },  // null = whole library
  "status": "PENDING",               // "PENDING" | "ACTIVE"
  "createdAt": "instant",
  "acceptedAt": "instant"            // nullable
}
```

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/loans` | – | `200 {"incoming": Loan[], "outgoing": Loan[]}` – incoming: you lend, outgoing: you borrow; newest first |
| POST | `/api/loans` | `{"bookId"}` or `{"ownerId"}` (whole library) | `201 Loan` (`PENDING`) · `400` neither/both or your own · `404` not friends or unknown book · `409` already requested/borrowed |
| POST | `/api/loans/{id}/accept` | – | `200 Loan` (`ACTIVE`) · `404` unless you own a pending loan |
| DELETE | `/api/loans/{id}` | – | `204` – owner: decline or revoke; borrower: withdraw or return · `404` |

## Quotes

Private highlights. A quote stores the selected text plus an `anchor` that clients use to re-highlight the passage and jump to it. Quotes outlive the book: if the book is deleted (or a loan ends) the quote stays with `readable: false`, `bookId` becomes `null` after deletion, and `bookTitle`/`bookAuthor` are a snapshot taken when the quote was saved.

```json
// Quote
{
  "id": "uuid",
  "bookId": "uuid",                  // null once the book was deleted
  "bookTitle": "Dune",
  "bookAuthor": "Frank Herbert",     // nullable
  "text": "Fear is the mind-killer.",
  "note": "for the fridge",          // nullable
  "anchor": "epubcfi(/6/14!/4/2,/1:0,/1:24)",
  "page": 12,                        // nullable, for display/sorting
  "percentage": 0.08,                // nullable, 0..1
  "readable": true,                  // you can currently open the book
  "createdAt": "instant",
  "updatedAt": "instant"
}
```

| Method | Path | Body | Response |
|---|---|---|---|
| GET | `/api/quotes?bookId=` | – | `200 Quote[]`, newest first; `bookId` optional filter |
| POST | `/api/quotes` | `{"bookId","text","anchor","page"?,"percentage"?,"note"?}` | `201 Quote` · `404` book you cannot read · `400` blank/oversized `text` (≤ 5000) or `anchor` (≤ 4000), `note` ≤ 1000 |
| PATCH | `/api/quotes/{id}` | `{"note"}` (blank clears) | `200 Quote` · `404` |
| DELETE | `/api/quotes/{id}` | – | `204` · `404` |

### Anchor format (shared by web and mobile)

- **EPUB:** the epub.js CFI range of the selection, e.g. `epubcfi(/6/14!/4/2,/1:0,/1:24)`; highlight with `rendition.annotations.highlight(cfi)`, jump with `rendition.display(cfi)`.
- **PDF:** `pdf:<page>:<start>-<end>` – 1-based page; `start`/`end` are character offsets (end exclusive) into the page's pdf.js text layer text, i.e. the concatenation of all text nodes inside `.textLayer` in DOM order, ignoring helper elements such as `.endOfContent`. Both clients use pdf.js 6.5.438 `TextLayer`, so offsets are stable across clients. A selection spanning pages is stored on the page where it starts and clamped to that page's end.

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
`400` when `from` is after `to` or the range exceeds 3 years. Totals, `booksFinished` and `books` include borrowed books with your own status.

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
